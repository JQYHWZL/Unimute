#!/usr/bin/env python3
"""把一次审计的读数写进 CI 的 step summary（`$GITHUB_STEP_SUMMARY`）。

为什么要有这一步：审计作业**不是 required check**（还没清完账，24 条会让所有 PR 堵死），
所以它的结论必须有个地方留着——否则「没设 required」就等于「读不读随缘」。
这一份每次都写：HIGH 总数 / 已分诊 / 未定 / 真缺陷、相对基线的新增与改判、豁免类别与理由、
以及还没分诊的那些命中（名字写全，方便直接派活）。

用法：
    python tools/audit/ci_summary.py --json build/audit/hidden-audit.json [--out <path>]
不给 --out 时写 stdout（CI 里重定向进 $GITHUB_STEP_SUMMARY）。

读数不可用（审计跑挂了、JSON 不在）时，写一行「读数不可用」并退出 0 —— 红由跑审计那一步负责，
这一步只负责「不管红绿都留一行」。它自己写不出 summary 才退出 2。
"""

from __future__ import annotations

import argparse
import json
import os
import sys

MAX_ROWS = 40


def load(path: str) -> dict | None:
    if not os.path.isfile(path):
        return None
    try:
        with open(path, encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, json.JSONDecodeError):
        return None


def render(report: dict) -> str:
    meta = report.get("meta") or {}
    triage = report.get("triage") or {}
    diff = report.get("baseline_diff") or {}
    lines: list[str] = []
    lines.append("## 隐藏错误审计（tools/audit/run.sh）")
    lines.append("")
    lines.append(f"- 树：`{(meta.get('sha') or 'unknown')[:10]}`（{meta.get('branch') or '?'}）"
                 f"，扫描 {meta.get('files_main', 0)} 个 main / {meta.get('files_test', 0)} 个 test 文件，"
                 f"{meta.get('loc', 0)} 行")
    lines.append(f"- 口径：垫片前缀表 v{meta.get('shim_prefix_version', '?')}；"
                 f"形态 {','.join(str(s) for s in (meta.get('shapes') or []))}；"
                 f"本作业**不是 required check**，读数只作可见性。")
    lines.append("")
    if triage:
        lines.append("| 口径 | 条数 |")
        lines.append("| --- | --- |")
        lines.append(f"| **HIGH 总数（分母，无条件）** | **{triage.get('high_total', 0)}** |")
        lines.append(f"| 已分诊 | {triage.get('triaged', 0)} |")
        lines.append(f"| —— 其中豁免类别（带理由） | {triage.get('exempted', 0)} |")
        lines.append(f"| **未定**（未分诊 {triage.get('untriaged', 0)} + "
                     f"标为未定 {triage.get('undetermined_marked', 0)}） | "
                     f"**{triage.get('undetermined', 0)}** |")
        lines.append(f"| **真缺陷**（待接线 / 重复或死代码 / 测试侧） | "
                     f"**{triage.get('real_defects', 0)}** |")
        lines.append("")
    if diff:
        lines.append(f"- 相对基线：`{(diff.get('baseline_sha') or '?')[:8]}` "
                     f"{diff.get('baseline_total', 0)} → {diff.get('current_total', 0)} 条 HIGH；"
                     f"**新增 {len(diff.get('regressions') or [])}** / "
                     f"改判 {len(diff.get('reclassified') or [])} / "
                     f"消失 {len(diff.get('fixed') or [])}")
        for note in diff.get("scope_notes") or []:
            lines.append(f"- 口径不同：{note}")
        lines.append("")

    regressions = diff.get("regressions") or []
    if regressions:
        lines.append("### 相对基线新增的 HIGH")
        lines.append("")
        lines.append("| 位置 | 成员 | 类别 |")
        lines.append("| --- | --- | --- |")
        for item in regressions[:MAX_ROWS]:
            lines.append(f"| `{item.get('file')}:{item.get('line')}` | `{item.get('member')}` | "
                         f"{item.get('category')} |")
        if len(regressions) > MAX_ROWS:
            lines.append(f"| … 其余 {len(regressions) - MAX_ROWS} 条见报告 | | |")
        lines.append("")

    categories = triage.get("exemption_categories") or {}
    applied = triage.get("exemptions_applied") or []
    if categories:
        counts: dict[str, int] = {}
        for item in applied:
            counts[item["category"]] = counts.get(item["category"], 0) + 1
        lines.append("### 豁免类别（每条都带理由，撤销 = 删登记）")
        lines.append("")
        lines.append("| 类别 | 命中 | 理由 |")
        lines.append("| --- | --- | --- |")
        for name, reason in categories.items():
            lines.append(f"| `{name}` | {counts.get(name, 0)} | {reason} |")
        lines.append("")

    problems = []
    for item in triage.get("rejected_exemptions") or []:
        problems.append(f"被拒的豁免 `{item.get('key')}`：{item.get('why')}")
    for item in triage.get("stale_exemptions") or []:
        problems.append(f"过期豁免 `{item.get('key')}`：对不上任何 HIGH，删掉或改键")
    for item in triage.get("noop_exemptions") or []:
        problems.append(f"无效豁免 `{item.get('key')}`：{item.get('why')}")
    for item in triage.get("triage_problems") or []:
        problems.append(f"分诊账问题：{item}")
    if problems:
        lines.append("### 豁免/分诊账的问题")
        lines.append("")
        for problem in problems[:MAX_ROWS]:
            lines.append(f"- {problem}")
        lines.append("")

    undetermined = triage.get("undetermined_rows") or []
    if undetermined:
        lines.append(f"### 还没分诊的 HIGH（{len(undetermined)} 条，一律算未定）")
        lines.append("")
        lines.append("| 位置 | 成员 | 类别 |")
        lines.append("| --- | --- | --- |")
        for item in undetermined[:MAX_ROWS]:
            lines.append(f"| `{item['file']}:{item['line']}` | `{item['member']}` | {item['category']} |")
        if len(undetermined) > MAX_ROWS:
            lines.append(f"| … 其余 {len(undetermined) - MAX_ROWS} 条见 artifact | | |")
        lines.append("")

    lines.append("产物：`build/audit/hidden-audit.md`（报告）、`hidden-audit.json`（机器可读）、"
                 "`hidden-audit-high.tsv`（命中清单，带分诊去向）。")
    lines.append("")
    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="把审计读数写进 step summary")
    ap.add_argument("--json", default="build/audit/hidden-audit.json")
    ap.add_argument("--out", default=None)
    args = ap.parse_args(argv)
    report = load(args.json)
    text = (render(report) if report else
            "## 隐藏错误审计（tools/audit/run.sh）\n\n"
            f"**读数不可用**：`{args.json}` 不存在或读不出来——审计那一步挂了，"
            "先看它的日志（退出码 1 反证失败 / 3 有文件没解析 / 4 命中指错行），不要读这一节的数。\n")
    if args.out:
        with open(args.out, "w", encoding="utf-8", newline="\n") as fh:
            fh.write(text)
    else:
        print(text)
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.exit(main())
