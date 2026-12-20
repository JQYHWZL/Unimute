#!/usr/bin/env python3
"""把「这次跑哪几件、分几个分片」写成一份 plan.json，分片作业只认它。

为什么要单独一步：错开一件制品最贵的地方不是跑，而是**跑完之后才发现清单里那件名字拼错了**。
plan 在派发时就解析并校验全部名字，任何一件在清单里找不到即失败停下（不静默跳过、不替换），
分片作业拿到的就是一份「名字 → 清单行」已经对齐的清单。

用法：
    python tools/oracle/plan.py --manifest scripts/corpus-1201.tsv \\
        --names "a.jar,b.jar" --shards 4 --parallel 4 --out oracle/plan.json

    --names 留空 = 取清单里**文件名不带 forge/neoforge 字样**的全部行（Fabric 一侧）。
    这条默认口径只用来少打字，不是判定：真正的装载格式由 run.py 读制品里的描述符决定，
    装载格式不符的件会在汇总表里单独占一行并写明原因，不会被静默丢掉。

退出码：0 成功 / 2 用法错 / 3 计划失败（名字不在清单里、清单为空、分片数为 0）。
"""
import argparse
import hashlib
import json
import os
import sys

# 文件名里出现这些字样就不进「默认 Fabric 选择」。它们是别的加载器的制品，
# 拿到 Fabric loader 上跑必然失败，而那个失败不能记到制品头上。
OTHER_LOADER_TOKENS = ("forge", "neoforge")


def fail(kind, detail):
    print("ORACLE_PLAN_FAILED kind=%s %s" % (kind, detail))
    sys.exit(3)


def read_manifest(path):
    rows = []
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        for line_number, line in enumerate(handle, start=2):
            line = line.rstrip("\n")
            if not line.strip():
                continue
            cells = line.split("\t")
            if len(cells) != len(header):
                fail("manifest-malformed", "line=%d cells=%d want=%d" % (line_number, len(cells), len(header)))
            row = dict(zip(header, cells))
            if not row.get("filename") or not row.get("url"):
                fail("manifest-missing-field", "line=%d filename/url" % line_number)
            if not (row.get("sha256") or row.get("sha512")):
                fail("manifest-missing-checksum", "line=%d filename=%s（sha256 与 sha512 至少要有一样）"
                     % (line_number, row.get("filename")))
            rows.append(row)
    if not rows:
        fail("manifest-empty", path)
    return rows


def looks_other_loader(filename):
    lowered = filename.lower()
    return any(token in lowered for token in OTHER_LOADER_TOKENS)


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", default="scripts/corpus-1201.tsv")
    parser.add_argument("--names", default="",
                        help="逗号分隔的制品文件名；`@default` = tools/oracle/default-artifacts.txt；"
                             "留空 = 清单里 Fabric 一侧的全部行")
    parser.add_argument("--shards", type=int, default=4)
    parser.add_argument("--parallel", type=int, default=4)
    parser.add_argument("--repeat-first", action="store_true",
                        help="把第一件再排一次（放到另一个分片），用「同一件跑两次结论是否一致」当自检")
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    if args.shards < 1:
        fail("shards", "分片数必须 ≥ 1，收到 %d" % args.shards)
    if not (1 <= args.parallel <= 8):
        # 上限写死在这里，也写在 workflow 的输入说明里：并行度不是「越大越好」，
        # 它对应的是同时开几个 Minecraft 客户端，而每个客户端在 2 核机器上就要吃掉一核。
        fail("parallel", "并行度只允许 1..8，收到 %d" % args.parallel)
    if not os.path.isfile(args.manifest):
        fail("manifest-missing", args.manifest)

    rows = read_manifest(args.manifest)
    by_name = {}
    for row in rows:
        by_name.setdefault(row["filename"], row)

    requested = [part.strip() for part in args.names.split(",") if part.strip()]
    selection_note = "explicit"
    if len(requested) == 1 and requested[0] == "@neoforge":
        path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "default-artifacts-neoforge.txt")
        requested = [line.strip() for line in open(path, encoding="utf-8")
                     if line.strip() and not line.strip().startswith("#")]
        selection_note = "default-list-neoforge"
    elif len(requested) == 1 and requested[0] == "@default":
        # 默认件是**一份文件里的清单**，不是工作流里的一个长字符串：24 个文件名写两处，
        # 迟早会有一处落后，而「跑的到底是哪 24 件」正是这张表要回答的问题。
        path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "default-artifacts.txt")
        requested = [line.strip() for line in open(path, encoding="utf-8")
                     if line.strip() and not line.strip().startswith("#")]
        selection_note = "default-list"
    elif not requested:
        requested = [row["filename"] for row in rows if not looks_other_loader(row["filename"])]
        selection_note = "manifest-fabric-side"
    if not requested:
        fail("empty-selection", "清单 %s 里没有任何一件可用制品" % args.manifest)

    items = []
    unknown = []
    for name in requested:
        row = by_name.get(name)
        if row is None:
            unknown.append(name)
            continue
        items.append({
            "index": len(items),
            "name": name,
            "group": row.get("group") or "",
            "url": row["url"],
            "sha256": (row.get("sha256") or "").lower(),
            "sha512": (row.get("sha512") or "").lower(),
            "bytes": int(row["size_bytes"]) if (row.get("size_bytes") or "").isdigit() else None,
            "shard": len(items) % args.shards,
        })
    if unknown:
        fail("names-not-in-manifest", "count=%d names=%s manifest=%s"
             % (len(unknown), ",".join(unknown), args.manifest))

    if args.repeat_first and len(items) >= 1:
        # 重复件必须落在**另一个**分片：同一分片里两次跑共用一台 runner、一个时钟，
        # 那样的「一致」证明不了什么（同一个进程环境当然一致）。跨分片才是两次独立运行的对照。
        repeat = dict(items[0])
        repeat["index"] = len(items)
        repeat["repeatOf"] = items[0]["index"]
        repeat["shard"] = (items[0]["shard"] + 1) % args.shards
        items.append(repeat)
        print("ORACLE_PLAN repeat-of=%d name=%s shard=%d" % (items[0]["index"], repeat["name"], repeat["shard"]))

    with open(args.manifest, "rb") as handle:
        manifest_sha256 = hashlib.sha256(handle.read()).hexdigest()

    plan = {
        "planVersion": "unimute-oracle-plan/1",
        "manifest": args.manifest,
        "manifestSha256": manifest_sha256,
        "selectionNote": selection_note,
        "shards": args.shards,
        "parallel": args.parallel,
        "items": items,
        "shardOf": {str(index): [item["name"] for item in items if item["shard"] == index]
                    for index in range(args.shards)},
    }
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(plan, handle, ensure_ascii=False, indent=1)

    print("ORACLE_PLAN ok=1 items=%d shards=%d parallel=%d manifest=%s sha256=%s selection=%s"
          % (len(items), args.shards, args.parallel, args.manifest, manifest_sha256, selection_note))
    for index in range(args.shards):
        names = plan["shardOf"][str(index)]
        print("ORACLE_PLAN shard=%d count=%d names=%s" % (index, len(names), ",".join(names)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
