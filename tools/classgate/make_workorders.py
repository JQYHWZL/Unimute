#!/usr/bin/env python3
"""把 classgate 的发现变成「可派的工单」：一行一个缺类，带证据、带上游规模、带缺口表处置。

这一层是把审计结果交给**人**的接口。`classgate` 回答"哪些类会被踩"，这里回答
"先修哪个、它有多大、仓库的缺口表是不是已经记过、谁的口径"。

列：
1. `priority`      P0（结构面：AT、launch plugin、语言适配器）/ P1（通用面）/ P2（datagen 面，只在 runData 里加载）
2. `class`         内部名
3. `artifacts`     引用它的制品数
4. `example`       一件具体制品（证据：谁真的会踩）
5. `gaps.disposition`  仓库 `libs/shim-surface/shim-surface-gaps.tsv` 里这一行的处置；`not-in-gaps` = 缺口表里根本没有
6. `upstream.members`  上游表面表里这个类的成员行数（= 这个垫片要写多大）
7. `upstream.jar`  上游来自哪只 jar（决定由谁负责）

用法：
    python3 tools/classgate/make_workorders.py \
        --report reports/1201-42件/classgate-report.json \
        --surface libs/shim-upstream-surface-fe28d5b9.tsv.gz \
        --gaps libs/shim-surface/shim-surface-gaps.tsv \
        --out tools/classgate/workorders/shims-to-fill.tsv
"""

from __future__ import annotations

import argparse
import collections
import gzip
import json
import os
import sys

# 结构面：缺了不是"少一个便利功能"，是整类模组进不来
STRUCTURAL_PREFIXES = (
    "net/minecraftforge/accesstransformer/", "cpw/mods/", "net/fabricmc/loader/language/",
    "net/fabricmc/loader/api/", "net/minecraftforge/forgespi/",
)

# datagen 面：这些类只在 runData / 数据生成时加载，玩家路径不碰
DATAGEN_MARKERS = (
    "/common/data/", "/client/model/generators/", "/datagen/", "DataProvider",
    "TagsProvider", "RecipeProvider", "LootTableProvider", "ModelProvider",
)


def priority_of(name: str) -> str:
    if name.startswith(STRUCTURAL_PREFIXES):
        return "P0"
    if any(marker in name for marker in DATAGEN_MARKERS):
        return "P2"
    return "P1"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="发现 → 可派工单")
    parser.add_argument("--report", required=True)
    parser.add_argument("--surface", required=True)
    parser.add_argument("--gaps", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    for path in (args.report, args.surface, args.gaps):
        if not os.path.exists(path):
            print("make_workorders: 输入不可用：%s" % path, file=sys.stderr)
            return 3

    with open(args.report, encoding="utf-8") as handle:
        report = json.load(handle)

    disposition: dict[str, str] = {}
    with open(args.gaps, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) > 8 and cells[0] == "CLASS":
                disposition.setdefault(cells[1], cells[8] or "(未处置)")

    members: collections.Counter = collections.Counter()
    jar_of: dict[str, str] = {}
    opener = gzip.open if args.surface.endswith(".gz") else open
    with opener(args.surface, "rt", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if cells[0] == "CLASS":
                jar_of.setdefault(cells[1], cells[9])
            elif cells[0] == "MEMBER":
                members[cells[1]] += 1

    rows: list[tuple] = []
    for entry in report["buckets"].get("SHIM_CLASS_ABSENT", []):
        name = entry["name"]
        artifacts = sorted(set(entry["artifacts"]))
        rows.append((
            priority_of(name), name, len(artifacts), artifacts[0] if artifacts else "",
            disposition.get(name, "not-in-gaps"), members.get(name, 0), jar_of.get(name, "?"),
        ))
    rows.sort(key=lambda row: (row[0], -row[2], row[1]))

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as handle:
        handle.write("# 由 tools/classgate/make_workorders.py 生成；每行都带「谁会踩」的证据\n")
        handle.write("# priority\tclass\tartifacts\texample\tgaps.disposition\tupstream.members\tupstream.jar\n")
        for row in rows:
            handle.write("\t".join(str(cell) for cell in row) + "\n")

    per_priority = collections.Counter(row[0] for row in rows)
    print("make_workorders rows=%d %s" % (len(rows), dict(sorted(per_priority.items()))))
    print("make_workorders not-in-gaps=%d" % sum(1 for row in rows if row[4] == "not-in-gaps"))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
