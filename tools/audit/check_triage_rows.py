#!/usr/bin/env python3
"""核对分诊表与分诊账一致：`docs/audit-triage-*.md` 里每一行的「去向」必须与 `tools/audit/triage.json` 同值。

为什么需要它：P4 的交付是**分类**，产出是「一张人读的表 + 一本机器读的账」。两边各写一份，
迟早分叉——表上写着 `needs-wiring`、账里是 `duplicate-delete`，读表的人去接线，读账的人去删代码。
这条用例把「两边说的是同一件事」变成可执行判据：改一边不改另一边就红。

用法：
    python tools/audit/check_triage_rows.py                 # 默认核 docs/audit-triage-2026-12-22.md
    python tools/audit/check_triage_rows.py --doc <path> --triage <path>
    python tools/audit/check_triage_rows.py --self-test     # 反例：造一份不一致的表，必须红

退出码：0 一致 / 1 不一致 / 2 读不成表（行格式坏了）。
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import tempfile

DISPOSITIONS = {
    "wired", "exemption", "needs-wiring", "duplicate-delete",
    "test-quality", "judgment-fix", "undetermined",
}

ROW = re.compile(r"^\|\s*(真缺陷|审计误报|环境红)\s*\|")


def parse_rows(text: str):
    """从 markdown 表里取 (档, 文件:行, 成员, 类别, 去向)。表头/分隔行不含第一列档名，天然被跳过。"""
    rows = []
    for line in text.splitlines():
        if not ROW.match(line):
            continue
        cells = [cell.strip() for cell in line.strip().strip("|").split("|")]
        if len(cells) < 7:
            raise SystemExit("行格式坏了（列数 %d < 7）：%s" % (len(cells), line[:80]))
        bucket, place, member, category, _reason, disposition, owner = cells[:7]
        place = place.strip("`")
        file_part = place.rsplit(":", 1)[0]
        rows.append((bucket, file_part, member, category, disposition, owner))
    return rows


def index_triage(doc: dict):
    by_suffix = {}
    for entry in doc.get("entries", []):
        key = entry.get("key", "")
        parts = key.split("|")
        if len(parts) < 4:
            continue
        by_suffix.setdefault("|".join(parts[1:]), []).append(entry)
    return by_suffix


def check(doc_path: str, triage_path: str) -> int:
    text = open(doc_path, encoding="utf-8").read()
    rows = parse_rows(text)
    if not rows:
        print("读不成表：%s 里一条分诊行都没有" % doc_path)
        return 2
    triage = json.load(open(triage_path, encoding="utf-8"))
    by_suffix = index_triage(triage)
    bad = []
    for bucket, file_part, member, category, disposition, _owner in rows:
        suffix = "|".join((category, file_part, member))
        # 成员在表里不带外层的 owner 前缀时，允许按最后一段匹配
        hits = by_suffix.get(suffix) or [
            entry for key, entries in by_suffix.items()
            if key.endswith("|" + member) and file_part in key and category in key
            for entry in entries
        ]
        if not hits:
            bad.append("账里没有这条：%s %s" % (file_part, member))
            continue
        if len(hits) > 1:
            bad.append("账里有多条同键（不许猜）：%s %s" % (file_part, member))
            continue
        if hits[0].get("disposition") != disposition:
            bad.append("去向不一致：%s %s 表=%s 账=%s"
                       % (file_part, member, disposition, hits[0].get("disposition")))
        if disposition not in DISPOSITIONS:
            bad.append("去向不在词表里：%s %s -> %s" % (file_part, member, disposition))
    for line in bad:
        print("  BAD " + line)
    counts = {}
    for bucket, *_ in rows:
        counts[bucket] = counts.get(bucket, 0) + 1
    print("triage-rows rows=%d buckets=%s mismatches=%d"
          % (len(rows), ",".join("%s:%d" % kv for kv in sorted(counts.items())), len(bad)))
    return 0 if not bad else 1


def self_test() -> int:
    tmp = tempfile.mkdtemp(prefix="triage-rows-selftest-")
    triage = {"entries": [
        {"key": "S1|test-only|src/main/java/a/B.java|B#one", "disposition": "needs-wiring"},
        {"key": "S1|test-only|src/main/java/a/C.java|C#two", "disposition": "duplicate-delete"},
    ]}
    tpath = os.path.join(tmp, "triage.json")
    with open(tpath, "w", encoding="utf-8") as fh:
        json.dump(triage, fh)
    head = ("| 档 | 位置 | 成员 | 审计类别 | 依据 | 去向 | owner |\n"
            "| --- | --- | --- | --- | --- | --- | --- |\n")
    ok_doc = head + (
        "| 真缺陷 | `src/main/java/a/B.java:1` | B#one | test-only | x | needs-wiring | L1 |\n"
        "| 真缺陷 | `src/main/java/a/C.java:2` | C#two | test-only | y | duplicate-delete | L1 |\n")
    bad_doc = head + (
        "| 真缺陷 | `src/main/java/a/B.java:1` | B#one | test-only | x | duplicate-delete | L1 |\n")
    op = os.path.join(tmp, "ok.md")
    bp = os.path.join(tmp, "bad.md")
    open(op, "w", encoding="utf-8").write(ok_doc)
    open(bp, "w", encoding="utf-8").write(bad_doc)
    good = check(op, tpath)
    bad = check(bp, tpath)
    print(("[OK] 自测通过" if (good == 0 and bad == 1) else "[FAIL] 自测失败")
          + " consistent=%d inconsistent=%d" % (good, bad))
    return 0 if (good == 0 and bad == 1) else 1


def main(argv=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--doc", default="docs/audit-triage-2026-12-22.md")
    parser.add_argument("--triage", default="tools/audit/triage.json")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args(argv)
    if args.self_test:
        return self_test()
    return check(args.doc, args.triage)


if __name__ == "__main__":
    sys.exit(main())
