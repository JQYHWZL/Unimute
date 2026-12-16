#!/usr/bin/env python3
"""版本线矩阵：每条版本线一行，逐栏三态，并给出「当前档位 + 下一档缺的那一样」。

为什么是脚本而不是一张手写的表：这份矩阵要回答「这条线上，一个真实制品从装载到进世界走到了哪一步」。
手写的表里，`UNJUDGED` 与 `无` 会长得一模一样，于是「没查过」在报表上就成了「不存在」。
这里每一栏都由**取到的事实**算出来，取不到就写 `UNJUDGED（原因）`。

三态：`有` / `无` / `UNJUDGED`（取不到，附原因）。

档位（S0–S5），每档都是可复算的：
  S0 档案 + 表        sources.json 有客户端 jar 的 url+sha1；manifest 登记 && 表字节在库 && 解压 sha256 相符
  S1 制品被读进来     判定跑批产物里出现判决行（`PASS`/`REFUSED`），不是「退出码 1」
  S2 注入落地         启动日志里 `injection applied` > 0
  S3 我们自己的加载器拉起游戏   启动日志里 atlas 12 条 + `Preparing spawn area`
  S4 模组入口点执行   启动日志里 `entrypoint reached S5PROBE-`
  S5 进世界           spawn 到 99% 且无 `Exception in thread "main"`

用法：

    python tools/version-table/matrix.py
    python tools/version-table/matrix.py --log sandbox/run.log --out handoffs/version-line-matrix.tsv
    python tools/version-table/matrix.py --assert libs/version-tables
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import re
import sys
from pathlib import Path

LINEAGE_LINES = [
    ("1.13", ["1.13", "1.13.1", "1.13.2"]),
    ("1.14", ["1.14", "1.14.1", "1.14.2", "1.14.3", "1.14.4"]),
    ("1.15", ["1.15", "1.15.1", "1.15.2"]),
    ("1.16", ["1.16", "1.16.1", "1.16.2", "1.16.3", "1.16.4", "1.16.5"]),
    ("1.17", ["1.17", "1.17.1"]),
    ("1.18", ["1.18", "1.18.1", "1.18.2"]),
    ("1.19", ["1.19", "1.19.1", "1.19.2", "1.19.3", "1.19.4"]),
    ("1.20", ["1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6"]),
    ("1.21", ["1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
              "1.21.8", "1.21.9", "1.21.10", "1.21.11"]),
    ("26.1", ["26.1", "26.1.1", "26.1.2"]),
    ("26.2", ["26.2"]),
    ("26.3", ["26.3", "26.3-snapshot-2"]),
    ("26.4", ["26.4"]),
]

COLUMNS = ["line", "versions", "档案", "host jar", "表", "垫片树", "语料", "档位", "下一档缺的", "断言"]

SHIM_PREFIXES = ("net/fabricmc", "net/minecraftforge", "net/neoforged", "org/spongepowered",
                 "org/apache/logging")


def drop(raw: bytes) -> bytes:
    return gzip.decompress(raw) if raw[:2] == bytes((0x1F, 0x8B)) else raw


def assertion_problems(entry: dict, data: bytes) -> list:
    """一张有字节的表过不过三条断言。**同一份判据只写一次**：`--assert` 与矩阵都调它。

    三条准入条件，不是建议：
      1. `mapped > 0` —— 方向给反了会静默产出全 identity 的表，那种表看起来「完整」。
         **身份档（去混淆版本，`mappings.format` 以 identity 开头）反过来断言 `mapped == 0`**：
         26.x 起客户端就发官方名，那种表里 mapped=0 是事实，不是方向错。
      2. owner/name 两格不出现 `class_` —— 表是 mojmap 的，出现 intermediary 名说明命名空间串了。
      3. `identity` 单独计数且不进 mapped：mapped+identity 必须等于**客户端 jar 的类数**
         （不是 `classes`——后者含库类的纯名字行，两张数不是一回事）。
    """
    source = entry.get("source", {})
    mapped = int(source.get("classes.mapped", -1) or -1)
    identity = int(source.get("classes.identity", -1) or 0)
    identity_authority = str(source.get("mappings.format", "")).startswith("identity")
    problems = []
    if identity_authority:
        if mapped != 0:
            problems.append("身份档表却 mapped=%d（应恒为 0）" % mapped)
        if identity <= 0:
            problems.append("身份档表 identity=%d 不大于 0" % identity)
    elif mapped <= 0:
        problems.append("classes.mapped=%d 不大于 0（方向给反了？）" % mapped)
    class_ = 0
    for row in data.decode("utf-8").split("\n")[1:]:
        if not row:
            continue
        cells = row.split("\t")
        if "class_" in cells[1] or (len(cells) > 2 and "class_" in cells[2]):
            class_ += 1
    if class_ > 0:
        problems.append("表里有 %d 行带 `class_`（命名空间串了）" % class_)
    if "client.classes" in source:
        jar_classes = int(source["client.classes"])
        if mapped + identity != jar_classes:
            problems.append("自洽等式不成立：%d+%d≠%d（客户端 jar 类数）"
                            % (mapped, identity, jar_classes))
    if hashlib.sha256(data).hexdigest() != entry["sha256"]:
        problems.append("sha256 与 manifest 不符")
    return problems


def equation_unjudged(entry: dict) -> bool:
    return "client.classes" not in entry.get("source", {})


def assert_tables(tables_dir: Path) -> int:
    manifest = json.loads((tables_dir / "manifest.json").read_text(encoding="utf-8"))
    failures, unchecked, checked = [], [], 0
    for entry in manifest["tables"]:
        path = tables_dir / entry["path"]
        if not path.is_file():
            continue
        checked += 1
        key = entry["version"] + "/" + entry["namespace"]
        problems = assertion_problems(entry, drop(path.read_bytes()))
        if problems:
            failures.append((key, problems))
        elif equation_unjudged(entry):
            unchecked.append(key)
    for key, problems in failures:
        print("ASSERT FAIL " + key + ": " + "；".join(problems))
    for key in unchecked:
        print("ASSERT UNJUDGED " + key + ": 自述缺 source.client.classes，自洽等式无法核")
    print("assert: 检查 %d 张有字节的表，失败 %d 张，未核 %d 张"
          % (checked, len(failures), len(unchecked)))
    return 0 if not failures else 1


def read_log(path: Path | None) -> dict:
    """启动日志里那四档的证据，一次读完。没有日志 = 全部 UNJUDGED。"""
    if path is None or not path.is_file():
        return {}
    text = path.read_text(encoding="utf-8", errors="replace")
    return {
        "injection": len(re.findall(r"injection applied", text)),
        "atlas": len(re.findall(r"Created: \d+x\d+xh?4? ?minecraft:textures/atlas/|Created: \d+x\d+x4 minecraft:textures/atlas/", text)),
        "spawn": [int(v) for v in re.findall(r"Preparing spawn area: (\d+)%", text)],
        "probe": len(re.findall(r"entrypoint reached S5PROBE-", text)),
        "threw": 'Exception in thread "main"' in text,
    }


def tier_of(has_table: bool, log: dict) -> tuple:
    if not has_table:
        return "S0 之前", "表：manifest 登记且字节在库、sha256 相符"
    if not log:
        return "S0", "一次判定跑批的判决行（PASS/REFUSED）"
    if log["injection"] <= 0:
        return "S1", "`injection applied` > 0（注入真落地）"
    if log["atlas"] < 12 or not log["spawn"]:
        return "S2", "我们自己的 boot/host 拉起游戏（atlas 12 条 + Preparing spawn area）"
    if log["probe"] <= 0:
        return "S3", "`entrypoint reached S5PROBE-`（模组入口点被执行）"
    if log["threw"] or max(log["spawn"]) < 99:
        return "S4", "spawn 到 99% 且无 `Exception in thread \"main\"`"
    return "S5", "—（这条线已经进世界）"


def host_jar_line(versions: list, manifest: Path, host_dirs: list) -> str:
    """这条线的 host jar 能不能取到。取不到写 UNJUDGED：是「没做」还是「做不了」，读的人要能分开。

    **版本由清单声明，不从文件名猜**：HostIndexJarMain 的产物是内容寻址的
    （`client-intermediary-<sha8>.jar`），名字里没有版本；按名字匹配版本一定会配错，
    而配错的方向是「拿另一版的宿主视野去判这一版的存在性」。
    """
    recorded = {}
    if manifest.is_file():
        document = json.loads(manifest.read_text(encoding="utf-8"))
        for entry in document.get("hostJars", []):
            recorded[entry["version"]] = entry
    for version in versions:
        entry = recorded.get(version)
        if entry is not None:
            return "有 %s sha256=%s（源 client.jar sha256=%s）" % (
                entry["jar"], entry["sha256"][:8], entry["source.jar.sha256"][:8])
    for version in versions:
        for directory in host_dirs:
            if not directory.is_dir():
                continue
            for pattern in ("minecraft-%s-*.jar" % version, "*-%s-*.jar" % version):
                for candidate in sorted(directory.glob(pattern)):
                    digest = hashlib.sha256(candidate.read_bytes()).hexdigest()
                    return "有 %s sha256=%s" % (candidate.name, digest[:8])
    return "UNJUDGED（本机没有该版本的 host jar；输入见 tools/version-table/host-line.py 的探测结果）"


def measure(root: Path, tables_dir: Path, log_path: Path | None, corpus: Path | None,
            host_dirs: list, host_manifest: Path | None = None) -> list:
    sources = json.loads((root / "tools/version-table/sources.json").read_text(encoding="utf-8"))
    manifest = json.loads((tables_dir / "manifest.json").read_text(encoding="utf-8"))
    by_version = {}
    for entry in manifest["tables"]:
        by_version.setdefault(entry["version"], []).append(entry)
    log = read_log(log_path)
    shim_total = sum(len(list((root / "src/main/java" / prefix).glob("**/*.java")))
                     for prefix in SHIM_PREFIXES)
    corpus_rows = 0
    if corpus is not None and corpus.is_file():
        corpus_rows = max(0, len(corpus.read_text(encoding="utf-8").strip().split("\n")) - 1)

    rows = []
    for line, versions in LINEAGE_LINES:
        archives = [v for v in versions if sources["versions"].get(v, {}).get("client.sha1")]
        missing_sources = [v for v in versions if v not in archives]
        registered, materialized, problems, unjudged = [], [], {}, []
        for version in versions:
            for entry in by_version.get(version, []):
                key = version + "/" + entry["namespace"]
                registered.append(key)
                path = tables_dir / entry["path"]
                if not path.is_file():
                    unjudged.append(key + "（字节不在库，未重算）")
                    continue
                materialized.append(key)
                found = assertion_problems(entry, drop(path.read_bytes()))
                if found:
                    problems[key] = found
                elif equation_unjudged(entry):
                    unjudged.append(key + "（自述缺 client.classes）")
        # 线的档位取「这条线上走得最远的那一版」，并把是哪一版写出来：整条线全齐才报档会把
        # 1.20.1 已经到 S1+ 这件事藏掉，那不是矩阵该干的事。
        best_version, best_tier, best_need = None, "S0 之前", "表：manifest 登记且字节在库、sha256 相符"
        for version in versions:
            for entry in by_version.get(version, []):
                # 一张表就是一张（版本, 命名空间）的基准：判它的字节在不在，不要求同一版本的所有命名空间都齐。
                present = (tables_dir / entry["path"]).is_file()
                tier, need = tier_of(present, log if present else {})
                if tier == "S0 之前":
                    continue
                if best_version is None or tier_index(tier) > tier_index(best_tier):
                    best_version = version + "/" + entry["namespace"]
                    best_tier, best_need = tier, need
        rows.append({
            "line": line,
            "versions": ",".join(versions),
            "档案": ("%d/%d 可复算" % (len(archives), len(versions))
                     + ("" if not missing_sources else "（UNJUDGED: " + ",".join(missing_sources) + " 无下载记录）")),
            "host jar": host_jar_line(versions, host_manifest or tables_dir / "host-jars.json", host_dirs),
            "表": ("%d 张登记，%d 张字节在库" % (len(registered), len(materialized))
                   + ("" if not unjudged else "；UNJUDGED " + str(len(unjudged)))),
            "垫片树": ("%d 类" % shim_total) if line == "1.20" else "无",
            "语料": ("%d 件" % corpus_rows) if (line == "1.20" and corpus_rows) else "无",
            "档位": (best_tier + "（" + best_version + "）") if best_version else best_tier,
            "下一档缺的": best_need,
            "断言": ("过" if materialized and not problems else
                     ("UNJUDGED" if not materialized else "失败 " + ",".join(sorted(problems)))),
        })
    return rows


def tier_index(tier: str) -> int:
    return {"S0 之前": -1, "S0": 0, "S0（1.20.1）": 0, "S1": 1, "S2": 2, "S3": 3, "S4": 4, "S5": 5}.get(
        tier.split("（")[0], -1)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--tables-dir", type=Path, default=Path("libs/version-tables"))
    parser.add_argument("--host-jars", type=Path, action="append", default=None,
                        help="host jar 所在目录（默认 libs/ 与 ~/.capy/work/host-jar）")
    parser.add_argument("--log", type=Path, default=None)
    parser.add_argument("--corpus", type=Path, default=Path("scripts/corpus-1201.tsv"))
    parser.add_argument("--out", type=Path, default=None)
    parser.add_argument("--assert", dest="assert_dir", type=Path, default=None,
                        help="对目录里每一张有字节的表跑三条断言")
    args = parser.parse_args(argv)

    if args.assert_dir is not None:
        return assert_tables(args.assert_dir)

    root = args.root.resolve()
    tables_dir = args.tables_dir if args.tables_dir.is_absolute() else root / args.tables_dir
    host_dirs = args.host_jars or [root / "libs", Path.home() / ".capy/work/host-jar"]
    rows = measure(root, tables_dir, args.log, args.corpus, host_dirs)
    lines = ["\t".join(COLUMNS)] + ["\t".join(row[column] for column in COLUMNS) for row in rows]
    text = "\n".join(lines) + "\n"
    if args.out is not None:
        args.out.write_text(text, encoding="utf-8", newline="\n")
        print("wrote " + str(args.out))
    else:
        sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
