#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""把 run-all.sh 的 results.tsv 转成 docs/robustness-scenarios.md 里那张表。

用法: python table.py <results.tsv> [--full]

默认输出 Markdown 表（场景 / 期望 / 结局 / 退出码 / 判决行原文节选 / 崩溃）；
--full 输出全部列（含秒与备注），给排查用。

判决行原文**只截断显示**，不重新措辞：表里出现的是产品自己打的字，不是我们的转述。
"""
import sys


def short(text, limit):
    text = text.replace("|", "\\|").strip()
    if text == "<none>" or text == "-":
        return "—"
    if len(text) <= limit:
        return "`" + text + "`"
    return "`" + text[: limit - 1] + "…`"


def main():
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    full = "--full" in sys.argv[2:]
    rows = []
    with open(sys.argv[1], encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line.strip():
                continue
            rows.append(line.split("\t"))
    if full:
        print("| 场景 | 期望 | 结局 | 退出码 | 判决行原文 | 崩溃 | 秒 | 备注 |")
        print("| --- | --- | --- | --- | --- | --- | --- | --- |")
        for row in rows:
            stage, ident, expect, outcome, exit_code, judge, crash, seconds, note = (row + [""] * 9)[:9]
            print("| `%s` | %s | **%s** | %s | %s | %s | %s | %s |"
                  % (ident, expect, outcome, exit_code, short(judge, 120), crash, seconds, note))
        return
    current = None
    for row in rows:
        stage, ident, expect, outcome, exit_code, judge, crash, seconds, note = (row + [""] * 9)[:9]
        if stage != current:
            if current is not None:
                print()
            print("### %s" % stage)
            print()
            print("| 场景 | 期望 | 结局 | 退出码 | stdout 判决行原文 | 崩溃 |")
            print("| --- | --- | --- | --- | --- | --- |")
            current = stage
        print("| `%s` | %s | **%s** | %s | %s | %s |"
              % (ident, expect, outcome, exit_code, short(judge, 96), crash))


if __name__ == "__main__":
    main()
