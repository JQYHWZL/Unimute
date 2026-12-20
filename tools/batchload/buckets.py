#!/usr/bin/env python3
"""从跑批产物直接算三桶件数与占比：加载器债 / 模组缺陷 / 冲突。

产物 = `tools/batchload/batchload.py` 写的 `build/batchload/batchload-<group>.txt`，每件一行
`artifact=<名> verdict=<PASS|PARTIAL|REFUSED|NO-VERDICT> refusal=<码|-> unmapped=<n> gaps=<n> attrib=<桶|none>`。
`attrib=` 由产品自己算好（`dev.unimute.failure.DashboardBucket`），本命令**只计件，不重新判归属**——
在这里按拒绝码再推一遍，就会出现「产物说模组缺陷、报表说加载器债」这种同一件两说。

用法:
  python tools/batchload/buckets.py build/batchload/batchload-B.txt
  python tools/batchload/buckets.py --json build/batchload/batchload-B.txt

三种拒绝出数而不是猜数：
  * 任何一行缺 `attrib=` → 退出码 3。缺字段记「未取到」，不许当 0（老产物就是这种形态）。
  * `verdict=REFUSED|PARTIAL` 却 `attrib=none` → 退出码 4。被拒或带缺口的件必有加载器债或别人的债，
    `none` 只属于干净通过；两者矛盾说明字段与判决不同步。
  * 产物自述（`attrib-summary` / `batch-attrib` 行）与本命令数出来的不一致 → 退出码 5。
    产物被手改过、或产品与统计口径分叉，都属于这一类。
"""
import argparse
import json
import sys
from collections import Counter

BUCKETS = ["加载器债", "模组缺陷", "冲突"]
CLEAN = "none"
JUDGED_VERDICTS = {"PASS", "PARTIAL", "REFUSED"}
DEFECT_VERDICTS = {"REFUSED", "PARTIAL"}


def parse(text):
    """把产物文本切成逐件记录 + 产物自述行。不认识的行走 `ignored`，不静默丢。"""
    rows = []
    self_reports = []
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("#"):
            continue
        if stripped.startswith("artifact="):
            fields = dict(part.split("=", 1) for part in stripped.split() if "=" in part)
            rows.append(fields)
        elif stripped.startswith("attrib-summary ") or stripped.startswith("batch-attrib "):
            self_reports.append(dict(part.split("=", 1) for part in stripped.split() if "=" in part))
    return rows, self_reports


def census(rows):
    """逐件计数。返回 (报告 dict, 错误码)；错误码 0 表示可以出数。"""
    unjudged = [row["artifact"] for row in rows if row.get("verdict") not in JUDGED_VERDICTS]
    judged = [row for row in rows if row.get("verdict") in JUDGED_VERDICTS]
    # 「没有判决行」的件不进分母，也不要求它有桶：给它编一个桶才是造假。
    missing = [row.get("artifact", "?") for row in judged if "attrib" not in row]
    if missing:
        return {"no_attrib": missing}, 3
    contradictory = [row["artifact"] for row in judged
                     if row.get("attrib") == CLEAN and row.get("verdict") in DEFECT_VERDICTS]
    if contradictory:
        return {"contradictory": contradictory}, 4
    known = {CLEAN, *BUCKETS}
    unknown = sorted({row["attrib"] for row in judged} - known)
    if unknown:
        return {"unknown_attrib": unknown}, 4
    counts = Counter(row["attrib"] for row in judged)
    codes = {bucket: Counter() for bucket in BUCKETS}
    for row in judged:
        if row["attrib"] in codes and row.get("refusal", "-") != "-":
            codes[row["attrib"]][row["refusal"]] += 1
    total = len(judged)
    report = {
        "artifacts": total,
        "unjudged": len(unjudged),
        "unjudged_names": unjudged,
        "clean": counts.get(CLEAN, 0),
        "by_bucket": {bucket: counts.get(bucket, 0) for bucket in BUCKETS},
        "ratio": {bucket: (round(counts.get(bucket, 0) / total, 4) if total else None) for bucket in BUCKETS},
        "codes": {bucket: dict(sorted(codes[bucket].items())) for bucket in BUCKETS},
    }
    return report, 0


def self_report_mismatch(report, self_reports):
    """产物自述与数出来的对不对得上；返回不一致的栏目（空表示一致）。"""
    problems = []
    for fields in self_reports:
        if "artifacts" in fields and int(fields["artifacts"]) != report["artifacts"]:
            problems.append("artifacts 自述=%s 实算=%d" % (fields["artifacts"], report["artifacts"]))
        for bucket, key in (("加载器债", "our_debt"), ("模组缺陷", "mod_defect"), ("冲突", "conflict")):
            if key in fields and int(fields[key]) != report["by_bucket"][bucket]:
                problems.append("%s 自述=%s 实算=%d" % (key, fields[key], report["by_bucket"][bucket]))
        if "clean" in fields and int(fields["clean"]) != report["clean"]:
            problems.append("clean 自述=%s 实算=%d" % (fields["clean"], report["clean"]))
    return problems


def render(report):
    total = report["artifacts"]
    lines = ["artifacts=%d unjudged=%d（未判决不进分母：没跑起来不是被拒绝）" % (total, report["unjudged"])]
    for bucket in BUCKETS:
        count = report["by_bucket"][bucket]
        ratio = report["ratio"][bucket]
        shown = "未取到" if ratio is None else "%.4f" % ratio
        lines.append("  %s %d 件 占比=%s  %s" % (bucket, count, shown, _code_summary(report["codes"][bucket])))
    lines.append("  clean %d 件" % report["clean"])
    if total:
        lines.append("our_debt_ratio=%s（加载器债件数 ÷ 全部已判决件）" % ("%.4f" % report["ratio"]["加载器债"]))
    return "\n".join(lines)


def _code_summary(codes):
    if not codes:
        return ""
    return "码: " + " ".join("%s×%d" % (code, count) for code, count in codes.items())


def main(argv=None):
    parser = argparse.ArgumentParser(description="从跑批产物算三桶件数与占比（只计件，不重判归属）")
    parser.add_argument("product", help="跑批产物路径，例如 build/batchload/batchload-B.txt")
    parser.add_argument("--json", action="store_true", help="输出 JSON（供别的报表消费）")
    args = parser.parse_args(argv)

    with open(args.product, encoding="utf-8") as handle:
        rows, self_reports = parse(handle.read())
    if not rows:
        print("FAIL 产物里没有 artifact= 行：这份产物不是跑批产物（或没跑起来）", file=sys.stderr)
        return 2
    report, code = census(rows)
    if code == 3:
        print("FAIL 归因字段未取到：%d 件没有 attrib=（老产物不带归属，记未取到，不许当 0）"
              % len(report["no_attrib"]), file=sys.stderr)
        for name in report["no_attrib"][:20]:
            print("  " + name, file=sys.stderr)
        return code
    if code == 4:
        for key in ("contradictory", "unknown_attrib"):
            if key in report:
                print("FAIL %s: %s" % (key, report[key]), file=sys.stderr)
        return code
    problems = self_report_mismatch(report, self_reports)
    if problems:
        print("FAIL 产物自述与实算不一致：", file=sys.stderr)
        for problem in problems:
            print("  " + problem, file=sys.stderr)
        return 5
    if args.json:
        print(json.dumps(report, ensure_ascii=False, indent=1))
    else:
        print(render(report))
    return 0


if __name__ == "__main__":
    sys.exit(main())
