#!/usr/bin/env python3
"""随机模组矩阵：50 组结论 → 一张表 + 两栏聚合。

用户口径（2026-12-18）：**不许只给总通过率**。所以这里按「结局」与「首帧码」各给一张计数表，
`UNVERIFIED`（未取到）单独一栏——它既不是通过也不是失败，混进任何一个数里都是撒谎。

用法：
  python3 scripts/mod-matrix-summary.py --dir matrix --out reports/mod-matrix-<head>.md \
      [--expect 50] [--head <sha>] [--seed <seed>]
"""
import argparse
import glob
import json
import re
import os
import sys
from collections import Counter

VERDICT_ORDER = ["RAN_HANDOVER", "REFUSED", "CRASHED", "UNVERIFIED"]

# 拒绝码按「谁的账」分桶。这不是新的判据，只是把 `refusal` 已带的码按既有三分法（我方债 / 模组缺陷 / 冲突）
# 与「未取到」分开，好让第一轮 1000 件的输出**一次给出分桶计数**而不是一长串码。
# 判据来源：码名自带前缀（MOD_ / DEPENDENCY_ / 互相冲突）与我方专有码（INTERNAL_DEFECT 等）。
LOADER_DEBT_CODES = {
    "INTERNAL_DEFECT", "WRITTEN_BYTECODE_INVALID", "HOST_LOADER_UNRESOLVED", "GAME_MAIN_ABSENT",
    "GAME_MAIN_THREW", "MAPPINGS_ABSENT", "MOD_MAPPINGS_ABSENT", "UNMAPPED_DECLARATIONS",
    "CLASS_REFERENCE_UNRESOLVED", "TRACE_INVALID", "AT_TARGET_MALFORMED", "MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT",
    "MIXIN_TARGET_CLASS_UNRESOLVED", "MERGE_SHADOW_MEMBER_ABSENT", "FRAME_HIERARCHY_UNRESOLVED",
    "ENTRYPOINT_INVOCATION_FAILED", "SHIM_MEMBER_UNIMPLEMENTED", "FORGE_ENTRYPOINT_ABSENT",
    "NEOFORGE_ENTRYPOINT_ABSENT", "STATIC_MEMBER_PATCH_UNAVAILABLE",
}
CONFLICT_PREFIXES = ("MOD_ID_DUPLICATE", "MOD_ID_DECLARED_TWICE", "DEPENDENCY_", "PROVIDES_IMPERSONATES")
MOD_DEFECT_PREFIXES = ("MOD_", "TARGET_VERSION_MISMATCH", "CLS-")


def artifact_rows(records, per_group):
    """把「组级结论」摊成「逐件行」：件级判决只来自判定面（`artifact … verdict=`），
    没有判定面（装配前就停了）的组，按取件清单把 20 件逐条记 `DID_NOT_RUN`。

    两条轴写在同一张表的两个列上：`stage` 说明这组走到哪一步、`verdict` 是加载器对这件怎么判。
    合成一条「件的通过率」就是把两条轴折成一条，那正是 197 与我都反对的。
    """
    rows = []
    for record in records:
        stage = record.get("stage") or "UNKNOWN"
        judged = record.get("artifacts") or []
        if judged:
            for art in judged:
                rows.append({"version": record.get("mc_version") or "1.20.1", "group": record.get("group"),
                             "artifact": art.get("name"), "stage": stage, "verdict": art.get("verdict"),
                             "gaps": art.get("gaps")})
        else:
            # 没有判定面（这一组在报表写出前就停了）：逐件行回退到**组级**判决，并标 `group-level`
            # 前缀——它不是「每件各自被这样判」，只是「这 20 件一起得到这个结局」。
            fallback = "GROUP:" + str(record.get("verdict"))
            for mod in (record.get("mods") or [])[:per_group]:
                rows.append({"version": record.get("mc_version") or "1.20.1", "group": record.get("group"),
                             "artifact": mod.get("filename"), "stage": stage, "verdict": fallback, "gaps": None})
    return rows


def artifact_bucket(record_by_group, row):
    """四桶：PASS(clean) / REFUSED_OURS / NON_OURS / DID_NOT_RUN，任何一件必须恰好落一个。"""
    verdict = (row.get("verdict") or "").upper()
    if verdict.startswith("GROUP:"):
        group_verdict = verdict.split(":", 1)[1]
        if group_verdict == "RAN_HANDOVER":
            return "PASS(clean)"
        if group_verdict == "UNVERIFIED":
            return "DID_NOT_RUN"
        owner = bucket_of(record_by_group.get(row["group"], {}))
        if owner.startswith("非我方"):
            return "NON_OURS"
        if owner == "未分类":
            return "UNKNOWN_OWNER"
        return "REFUSED_OURS"
    if verdict in ("DID_NOT_RUN", "UNKNOWN", ""):
        return "DID_NOT_RUN"
    # 「缺口是债，不是通过」：只要这一件带 gaps，就不是 clean——**不许按 verdict 字符串判**。
    gaps = row.get("gaps")
    if verdict in ("PASS", "FULLY_EFFECTIVE"):
        return "REFUSED_OURS" if (gaps or 0) > 0 else "PASS(clean)"
    if verdict == "PARTIALLY_EFFECTIVE":
        return "REFUSED_OURS"
    owner = bucket_of(record_by_group.get(row["group"], {}))
    if owner.startswith("非我方"):
        return "NON_OURS"
    if owner == "未分类":
        # 算不清的不许混进「我方债」——那会把「不知道」写成「是我们的错」。
        return "UNKNOWN_OWNER"
    return "REFUSED_OURS"


def bucket_of(record):
    """一条结论归到哪一档：我方债 / 模组缺陷 / 冲突 / 未取到 / 未分类。"""
    verdict = record.get("verdict")
    if verdict == "UNVERIFIED":
        return "未取到"
    if verdict == "RAN_HANDOVER":
        return "进世界"
    if verdict == "CRASHED":
        return "崩溃（试跑期）"
    code = record.get("refusal_code") or record.get("first_frame_code") or ""
    if code in LOADER_DEBT_CODES:
        return "我方债（加载器缺陷/能力缺口）"
    if any(code.startswith(prefix) for prefix in CONFLICT_PREFIXES):
        return "非我方（冲突/依赖）"
    if any(code.startswith(prefix) for prefix in MOD_DEFECT_PREFIXES):
        return "非我方（模组缺陷）"
    return "未分类"


def load(dir_path):
    """收结论：**递归**找 `<组号>.json`。

    递归是为了能在「合并之前」直接对着原始分片目录断言一次（每个 artifact 解成
    `<dir>/mod-matrix-<组>/<组>.json`），而不是只能对着合并后的目录断言。
    """
    records = []
    for path in sorted(glob.glob(os.path.join(dir_path, "**", "*.json"), recursive=True)):
        name = os.path.basename(path)
        # 只认 `<组号>.json`：同目录里还有 `logs/<组号>.fetch.json`（取件报告），
        # 按 `split('.')[0]` 判会把 `0.fetch.json` 当第二条组 0 的结论——
        # 实测这让汇总表出现 10 行「5 组」并有 5 行结局是空的。
        if not re.fullmatch(r"\d+\.json", name):
            continue
        try:
            with open(path, "r", encoding="utf-8") as handle:
                record = json.load(handle)
        except (OSError, json.JSONDecodeError) as error:
            record = {"group": int(name.split(".")[0]), "verdict": "UNVERIFIED",
                      "outcome_detail": f"json-unreadable:{type(error).__name__}", "first_frame_code": None,
                      "culprit": None, "elapsed_seconds": None,
                      "injection": {"applied": None, "located": None, "refused": None, "classes": None},
                      "atlas_cycle_max": 0, "spawn": {"monotonic": False, "last": None}}
        record.setdefault("group", int(name.split(".")[0]))
        records.append(record)
    records.sort(key=lambda r: r.get("group", 0))
    return records


def cell(value):
    if value is None or value == "":
        return "—"
    text = str(value).replace("|", "\\|")
    return text if len(text) <= 120 else text[:117] + "…"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dir", default="matrix")
    parser.add_argument("--out", required=True)
    parser.add_argument("--expect", type=int, default=50)
    parser.add_argument("--head", default=None)
    parser.add_argument("--seed", default=None)
    parser.add_argument("--per-group", type=int, default=20)
    parser.add_argument("--assert-only", action="store_true",
                        help="只跑四桶断言并打一行 `MATRIX_ASSERT <label>=…`，不写报表（合并前后各跑一次用）")
    parser.add_argument("--label", default="merged", help="断言标签：run（合并前）/ merged（合并后）")
    args = parser.parse_args()

    records = load(args.dir)
    if not records:
        print(f"MATRIX_SUMMARY_FAILED kind=no-json dir={args.dir}", file=sys.stderr)
        return 3

    provenance = {}
    provenance_path = os.path.join(args.dir, "provenance.json")
    if os.path.isfile(provenance_path):
        try:
            with open(provenance_path, "r", encoding="utf-8") as handle:
                provenance = json.load(handle)
        except (OSError, json.JSONDecodeError):
            provenance = {}

    counts = Counter(record.get("verdict") for record in records)
    code_counts = Counter()
    for record in records:
        verdict = record.get("verdict")
        code = record.get("refusal_code") if verdict == "REFUSED" else record.get("first_frame_code")
        if verdict in ("REFUSED", "CRASHED") and code:
            code_counts[(verdict, code)] += 1
    culprit_counts = Counter(
        (record.get("culprit") or {}).get("artifact")
        for record in records if (record.get("culprit") or {}).get("artifact")
    )

    # `--assert-only`：合并前后各断言一次用。判据与报表里那一条是同一条，不另写一份。
    if args.assert_only:
        rows = artifact_rows(records, args.per_group)
        by_group = {record.get("group"): record for record in records}
        buckets = Counter(artifact_bucket(by_group, row) for row in rows)
        expected = len(records) * args.per_group
        total = sum(buckets.values())
        ok = 1 if total == expected else 0
        print(f"MATRIX_ASSERT label={args.label} groups={len(records)} buckets-sum={total} "
              f"expected={expected} ok={ok} buckets={dict(buckets)}")
        return 0 if ok else 4

    versions = sorted({record.get("mc_version") or "1.20.1" for record in records})
    seed = args.seed or (records[0].get("seed") if records else None)
    lines = []
    lines.append(f"# 随机模组矩阵：{len(records)} / {args.expect} 组")
    lines.append("")
    lines.append(f"- head：`{args.head or (records[0].get('head') or 'unknown')}`")
    lines.append(f"- seed：`{seed}`　每组：{args.per_group} 件")
    lines.append(f"- 版本轴：{' / '.join(versions)}（**每栏独立计数，不合成总通过率**）")
    if provenance:
        for key in ("ci_run_id", "ci_run_url", "entry_artifact", "entry_jar_sha256",
                    "loader_dist_artifact", "loader_dist_sha256", "corpus_manifest_sha256"):
            if provenance.get(key):
                lines.append(f"- {key}：`{provenance[key]}`")
    missing = args.expect - len(records)
    if missing > 0:
        lines.append(f"- **缺 {missing} 组**：这些组连结论文件都没有，按「未取到」处理，不在下面任何一栏的分子里")
    lines.append("")
    lines.append("判据：`RAN_HANDOVER` = 有 `handover=` + 单轮 atlas ≥ 12 + 出生区单调（或既有世界进档）三件同时成立；"
                 "`REFUSED` 带码；`CRASHED` 带首帧第一行与第一处 `at mod:`；`UNVERIFIED` = 未取到（没跑起来/超时/取件失败）。")
    lines.append("")

    # ---- 聚合一：按结局（逐版本分栏）
    for version in versions:
        scoped = [record for record in records if (record.get("mc_version") or "1.20.1") == version]
        scoped_counts = Counter(record.get("verdict") for record in scoped)
        lines.append(f"## 按结局聚合 — MC {version}（{len(scoped)} 组）")
        lines.append("")
        lines.append("| 结局 | 组数 | 占比 |")
        lines.append("| --- | --- | --- |")
        for verdict in VERDICT_ORDER:
            got = scoped_counts.get(verdict, 0)
            lines.append(f"| {verdict} | {got} | {got * 100.0 / len(scoped):.1f}% |")
        for verdict, got in sorted({k: v for k, v in scoped_counts.items() if k not in VERDICT_ORDER}.items(),
                                   key=lambda item: str(item[0])):
            lines.append(f"| {verdict} | {got} | {got * 100.0 / len(scoped):.1f}% |")
        lines.append("")
    lines.append("## 按结局聚合 — 汇总（仅供参考，**不作通过率**）")
    lines.append("")
    lines.append("| 结局 | 组数 | 占比 |")
    lines.append("| --- | --- | --- |")
    for verdict in VERDICT_ORDER:
        got = counts.get(verdict, 0)
        lines.append(f"| {verdict} | {got} | {got * 100.0 / len(records):.1f}% |")
    others = {k: v for k, v in counts.items() if k not in VERDICT_ORDER}
    for verdict, got in sorted(others.items(), key=lambda item: str(item[0])):
        lines.append(f"| {verdict} | {got} | {got * 100.0 / len(records):.1f}% |")
    lines.append("")

    # ---- 聚合二：按首帧码
    lines.append("## 按首帧码聚合（拒绝码 / 崩溃异常类）")
    lines.append("")
    if code_counts:
        lines.append("| 结局 | 首帧码 | 组数 |")
        lines.append("| --- | --- | --- |")
        for (verdict, code), got in code_counts.most_common():
            lines.append(f"| {verdict} | `{cell(code)}` | {got} |")
    else:
        lines.append("（没有 REFUSED / CRASHED 组：这一栏为空不是缺数据，是这一批没有这两种结局）")
    lines.append("")

    # ---- 归因：先炸的制品
    lines.append("## 哪一件先炸（能归因的组）")
    lines.append("")
    if culprit_counts:
        lines.append("| 制品 | 组数 |")
        lines.append("| --- | --- |")
        for artifact, got in culprit_counts.most_common(15):
            lines.append(f"| `{cell(artifact)}` | {got} |")
    else:
        lines.append("（没有可归因的崩溃组）")
    lines.append("")

    # ---- 明细
    lines.append("## 逐组明细")
    lines.append("")
    lines.append("| 版本 | 组 | 结局 | 细分 | 首帧码 | 先炸制品 | atlas | spawn | 注入 a/l/r/c | 耗时 |")
    lines.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
    for record in records:
        injection = record.get("injection") or {}
        injection_text = "/".join(str(injection.get(key)) if injection.get(key) is not None else "—"
                                  for key in ("applied", "located", "refused", "classes"))
        spawn = record.get("spawn") or {}
        spawn_text = f"{'单调' if spawn.get('monotonic') else '非单调'}:{spawn.get('last')}"
        culprit = (record.get("culprit") or {}).get("artifact")
        lines.append(
            f"| {record.get('mc_version') or '1.20.1'} | {record.get('group')} | {record.get('verdict')} | {cell(record.get('outcome_detail'))} "
            f"| {cell(record.get('first_frame_code'))} | {cell(culprit)} | {record.get('atlas_cycle_max')} "
            f"| {cell(spawn_text)} | {cell(injection_text)} | {record.get('elapsed_seconds')}s |")
    lines.append("")

    # ---- 逐件表（判定面）+ 四桶断言
    rows = artifact_rows(records, args.per_group)
    by_group = {record.get("group"): record for record in records}
    art_buckets = Counter(artifact_bucket(by_group, row) for row in rows)
    expected = len(records) * args.per_group
    fallback_rows = sum(1 for row in rows if str(row.get("verdict") or "").startswith("GROUP:"))
    lines.append("## 逐件（判定面）四桶")
    lines.append("")
    lines.append("| 桶 | 件数 |")
    lines.append("| --- | --- |")
    for name in ("PASS(clean)", "REFUSED_OURS", "NON_OURS", "UNKNOWN_OWNER", "DID_NOT_RUN"):
        lines.append(f"| {name} | {art_buckets.get(name, 0)} |")
    lines.append("")
    total = sum(art_buckets.values())
    if total == expected:
        lines.append(f"判据 `MATRIX_ASSERT {args.label}=1 buckets-sum={total} expected={expected}`（五桶相加 == 组数 × 每组件数）")
        print(f"MATRIX_ASSERT label={args.label} buckets-sum={total} expected={expected} ok=1")
        if fallback_rows:
            lines.append("")
            lines.append(f"其中 **{fallback_rows} 行是组级回退**（这一组在报表写出前就停了，没有逐件判定面）："
                         "它们回答的是「这 20 件一起得到什么结局」，不是「每件各自怎么判」。")
    else:
        lines.append(f"**判据失败** `MATRIX_ASSERT buckets-sum={total} expected={expected} ok=0`——"
                     "有件没落进任何桶，或取件报告缺件；这一栏不许当通过率的分母")
        print(f"MATRIX_ASSERT label={args.label} buckets-sum={total} expected={expected} ok=0")
    lines.append("")

    superseded_path = os.path.join(args.dir, "superseded.json")
    if os.path.isfile(superseded_path):
        try:
            with open(superseded_path, "r", encoding="utf-8") as handle:
                superseded = (json.load(handle) or {}).get("superseded") or []
        except (OSError, json.JSONDecodeError):
            superseded = []
        lines.append("## 补跑覆盖（同一组保留 ci_run 更大的那份）")
        lines.append("")
        if superseded:
            lines.append("| 组 | 保留 run | 被覆盖 run |")
            lines.append("| --- | --- | --- |")
            for item in superseded:
                lines.append(f"| {item.get('group')} | {item.get('kept_run')} | {item.get('superseded_run')} |")
        else:
            lines.append("（无覆盖：本表每组只有一份结论）")
        lines.append("")

    # ---- 聚合三：按「谁的账」分桶（1000 件的第一轮输出靠它一眼看清）
    buckets = Counter(bucket_of(record) for record in records)
    lines.append("## 按归属分桶")
    lines.append("")
    lines.append("| 档 | 组数 |")
    lines.append("| --- | --- |")
    for name, got in buckets.most_common():
        lines.append(f"| {name} | {got} |")
    lines.append("")

    unverified = [record for record in records if record.get("verdict") == "UNVERIFIED"]
    lines.append("## 未取到（UNVERIFIED）单独一栏")
    lines.append("")
    if unverified:
        lines.append("| 组 | 原因 |")
        lines.append("| --- | --- |")
        for record in unverified:
            lines.append(f"| {record.get('group')} | {cell(record.get('outcome_detail'))} |")
    else:
        lines.append("（这一批没有未取到的组）")
    lines.append("")

    text = "\n".join(lines) + "\n"
    os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as handle:
        handle.write(text)
    print(f"MATRIX_SUMMARY ok=1 groups={len(records)} expected={args.expect} out={args.out} "
          f"verdicts={dict(counts)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
