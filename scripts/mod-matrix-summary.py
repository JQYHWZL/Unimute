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

# 拒绝码按「谁的账」分桶。判据**只有一份**：`rules/code-owners.tsv`（声明式数据，每行带 provenance），
# 由 `scripts/lib/attribution.py` 读。此前这里另有一套 `LOADER_DEBT_CODES` + 两套前缀，
# 与 `scripts/lib/judge-classify.sh`、`tools/audit/corpus_analyze.py` 各写一份——
# 三处一旦分叉，同一批日志在两份报表里给出互相矛盾的归属。
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "lib"))
import attribution  # noqa: E402  （共享判据在 scripts/lib，路径要先进 sys.path）


def parse_group_spec(spec):
    """把 `0-4,7` 解析成升序去重列表；语法非法抛 ValueError。"""
    groups = []
    for part in str(spec or "").split(","):
        part = part.strip()
        if not part:
            continue
        if "-" in part:
            low, high = part.split("-", 1)
            groups.extend(range(int(low), int(high) + 1))
        else:
            groups.append(int(part))
    return sorted(set(groups))


def _read_provenance_above(start_path, stop_dir):
    current = os.path.abspath(os.path.dirname(start_path))
    stop = os.path.abspath(stop_dir)
    while True:
        candidate = os.path.join(current, "provenance.json")
        if os.path.isfile(candidate):
            try:
                with open(candidate, "r", encoding="utf-8") as handle:
                    return json.load(handle) or {}
            except (OSError, json.JSONDecodeError):
                return {}
        if current == stop or not current.startswith(stop + os.sep):
            return {}
        current = os.path.dirname(current)


def artifact_rows(records, per_group):
    """按**外层输入文件名**摊成逐件行；组级回退只算 DID_NOT_RUN，绝不算逐件 PASS(clean)。"""
    rows = []
    for record in records:
        stage = record.get("stage") or "UNKNOWN"
        mods = (record.get("mods") or [])[:per_group]
        expected_names = {m.get("filename") for m in mods}
        file_rows = record.get("artifact_files") or []
        matched_files = Counter()
        for art in file_rows:
            if art.get("file") in expected_names:
                matched_files[art.get("file")] += 1
        for mod in mods:
            filename = mod.get("filename")
            matches = [a for a in file_rows if a.get("file") == filename]
            if len(matches) == 1:
                art = matches[0]
                rows.append({"version": record.get("mc_version") or "1.20.1", "group": record.get("group"),
                             "artifact": filename, "stage": stage, "verdict": art.get("verdict"),
                             "gaps": art.get("gaps"), "evidence_kind": "file"})
            else:
                fallback = "GROUP:" + str(record.get("verdict"))
                rows.append({"version": record.get("mc_version") or "1.20.1", "group": record.get("group"),
                             "artifact": filename, "stage": stage, "verdict": fallback, "gaps": None,
                             "evidence_kind": "missing-or-ambiguous-file"})
        # 不属于本组取件清单的文件行也单独占位成非 clean，让桶总和断言当场发现多出/错件。
        for art in file_rows:
            if art.get("file") not in expected_names:
                rows.append({"version": record.get("mc_version") or "1.20.1", "group": record.get("group"),
                             "artifact": "<unexpected:" + str(art.get("file")) + ">", "stage": stage,
                             "verdict": "UNEXPECTED_FILE", "gaps": art.get("gaps"), "evidence_kind": "extra"})
    return rows


def artifact_bucket(record_by_group, row):
    """四桶：PASS(clean) / REFUSED_OURS / NON_OURS / DID_NOT_RUN，组级回退永不进 PASS(clean)。"""
    verdict = (row.get("verdict") or "").upper()
    if verdict.startswith("GROUP:"):
        return "DID_NOT_RUN"
    if row.get("evidence_kind") in ("missing-or-ambiguous-file", "extra"):
        return "DID_NOT_RUN"
    if verdict in ("DID_NOT_RUN", "UNKNOWN", "AMBIGUOUS", "UNEXPECTED_FILE", ""):
        return "DID_NOT_RUN"
    gaps = row.get("gaps")
    if verdict in ("PASS", "FULLY_EFFECTIVE"):
        return "REFUSED_OURS" if (gaps or 0) > 0 else "PASS(clean)"
    if verdict == "PARTIALLY_EFFECTIVE":
        return "REFUSED_OURS"
    owner = bucket_of(record_by_group.get(row["group"], {}))
    if owner.startswith("非我方"):
        return "NON_OURS"
    if owner == "未分类":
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
    owner = attribution.owner_of(code)
    if owner == "OURS":
        return "我方债（加载器缺陷/能力缺口）"
    if owner in ("MOD_CONFLICT", "MOD_DEPENDENCY"):
        return "非我方（冲突/依赖）"
    if owner == "MOD_DEFECT":
        return "非我方（模组缺陷）"
    # 表里没有这个码：**不猜**。折成「我方债」会把「不知道」写成「是我们的错」，折成「模组缺陷」是反向的谎。
    return "未分类"


COMMON_PROVENANCE_KEYS = ("ci_head_sha", "entry_jar_sha256", "manifest_sha256", "seed", "mc_version")


def group_evidence_blockers(record, per_group):
    """一组达到发布底线所需的逐件/注入条件（不含 provenance，provenance 由汇总闸门统一核对）。"""
    blockers = []
    mods = record.get("mods") or []
    expected_files = [m.get("filename") for m in mods]
    if len(mods) != per_group:
        blockers.append(f"FETCH_MOD_COUNT_MISMATCH({len(mods)}!={per_group})")
    bad_fetch = [f for f, m in zip(expected_files, mods) if m.get("state") != "ok"]
    if bad_fetch:
        blockers.append(f"FETCH_MOD_NOT_OK({len(bad_fetch)})")
    if len(set(expected_files)) != len(expected_files) or None in expected_files:
        blockers.append("FETCH_FILENAME_NOT_UNIQUE")
    if record.get("verdict") != "RAN_HANDOVER":
        blockers.append("GROUP_NOT_RAN_HANDOVER")
    injection = record.get("injection") or {}
    if injection.get("refused") != 0:
        blockers.append(f"INJECTION_REFUSED_NOT_ZERO({injection.get('refused')})")
    file_rows = record.get("artifact_files") or []
    counts = Counter(r.get("file") for r in file_rows)
    if len(file_rows) != len(expected_files) or counts != Counter(expected_files):
        blockers.append("PER_FILE_EVIDENCE_SET_MISMATCH")
    for r in file_rows:
        if r.get("file") not in expected_files:
            continue
        if r.get("gaps") != 0 or r.get("verdict") != "FULLY_EFFECTIVE":
            blockers.append(f"FILE_NOT_CLEAN({r.get('file')},gaps={r.get('gaps')},verdict={r.get('verdict')})")
    return blockers


def evaluate_release_gate(records, expect_groups, per_group, provenance,
                          expected_head=None, expected_seed=None):
    """严格发布底线判据：组号集合精确、逐件 FULLY_EFFECTIVE/gaps=0、注入零拒绝、全部同源同构建。"""
    failures = []
    expected_ids = sorted(expect_groups)
    actual_ids = [r.get("group") for r in records]
    if len(actual_ids) != len(expected_ids) or sorted(x for x in actual_ids if isinstance(x, int)) != expected_ids:
        failures.append(f"GROUP_SET_MISMATCH(got={len(actual_ids)},expected={len(expected_ids)})")

    required = COMMON_PROVENANCE_KEYS + ("mods_per_group",)
    for key in required:
        if provenance.get(key) in (None, ""):
            failures.append(f"PROVENANCE_MISSING({key})")
    if provenance.get("manifest_sha256") and not re.fullmatch(r"[0-9a-f]{64}", str(provenance["manifest_sha256"])):
        failures.append("PROVENANCE_MANIFEST_SHA_INVALID")
    if str(provenance.get("mods_per_group", per_group)) != str(per_group):
        failures.append(f"PROVENANCE_PER_GROUP_MISMATCH({provenance.get('mods_per_group')}!={per_group})")
    if expected_head and provenance.get("ci_head_sha") != expected_head:
        failures.append(f"PROVENANCE_HEAD_MISMATCH({provenance.get('ci_head_sha')}!={expected_head})")
    if expected_seed and str(provenance.get("seed")) != str(expected_seed):
        failures.append(f"PROVENANCE_SEED_MISMATCH({provenance.get('seed')}!={expected_seed})")

    merged = bool(provenance.get("merged"))
    clean_files = 0
    for record in records:
        prov = record.get("provenance") or record.get("_provenance") or ({} if merged else provenance)
        if not prov:
            failures.append(f"group={record.get('group')}:PROVENANCE_MISSING_FOR_RECORD")
        else:
            for key in required:
                if prov.get(key) != provenance.get(key):
                    failures.append(f"group={record.get('group')}:PROVENANCE_MISMATCH({key})")
        blockers = group_evidence_blockers(record, per_group)
        failures.extend(f"group={record.get('group')}:{b}" for b in blockers)
        counts = Counter(r.get("file") for r in (record.get("artifact_files") or []))
        for r in (record.get("artifact_files") or []):
            if counts[r.get("file")] == 1 and r.get("gaps") == 0 and r.get("verdict") == "FULLY_EFFECTIVE":
                clean_files += 1
    # 同一码在多组重复有意义（能看出规模），但只保留前 40 条明细打印，计数另行汇总。
    return not failures, failures, clean_files, len(expected_ids) * per_group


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
        record["_provenance"] = _read_provenance_above(path, dir_path)
        records.append(record)
    records.sort(key=lambda r: r.get("group", 0))
    return records


def cell(value):
    if value is None or value == "":
        return "—"
    text = str(value).replace("|", "\\|")
    return text if len(text) <= 120 else text[:117] + "…"


def structural_evidence_problems(records, expected_ids, per_group):
    problems = []
    ids = [r.get("group") for r in records]
    expected_sorted = sorted(expected_ids)
    if len(ids) != len(set(ids)):
        problems.append("DUPLICATE_GROUP_RECORD")
    ints = sorted(x for x in ids if isinstance(x, int))
    if len(ints) != len(ids) or ints != expected_sorted:
        problems.append(f"GROUP_SET_MISMATCH(got={ints},expected={expected_sorted})")
    for record in records:
        names = [m.get("filename") for m in (record.get("mods") or [])[:per_group]]
        file_rows = record.get("artifact_files") or []
        if len(record.get("mods") or []) != per_group or len(file_rows) != per_group \
                or Counter(r.get("file") for r in file_rows) != Counter(names):
            problems.append(f"group={record.get('group')}:PER_FILE_EVIDENCE_NOT_EXACTLY_ONE_PER_EXPECTED_JAR")
    return problems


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
    parser.add_argument("--expect-groups", default=None,
                        help="期望组号规格，如 0-49 或 0-4,9；缺省为 0..expect-1")
    parser.add_argument("--gate", action="store_true",
                        help="严格发布闸门：50×20 逐件 FULLY_EFFECTIVE/gaps=0、注入零拒绝、同构建 provenance 齐全")
    args = parser.parse_args()

    try:
        expected_ids = parse_group_spec(args.expect_groups) if args.expect_groups is not None \
            else list(range(args.expect))
    except ValueError as exc:
        print(f"MATRIX_EXPECT_GROUPS_INVALID error={exc}", file=sys.stderr)
        return 2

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

    if args.gate:
        ok, failures, clean_files, total_expected = evaluate_release_gate(
            records, expected_ids, args.per_group, provenance,
            expected_head=args.head, expected_seed=args.seed)
        print(f"MATRIX_RELEASE_GATE groups={len(records)}/{len(expected_ids)} "
              f"clean_files={clean_files}/{total_expected} failures={len(failures)} ok={1 if ok else 0}")
        for item in failures[:40]:
            print("  BLOCKER " + item)
        if len(failures) > 40:
            print(f"  … 另有 {len(failures) - 40} 条 blocker 未逐条展开")
        return 0 if ok else 6

    # `--assert-only`：合并前后各断言一次用；组集合精确唯一 + 每期望 jar 恰一条逐文件行 + 桶和相等。
    if args.assert_only:
        rows = artifact_rows(records, args.per_group)
        by_group = {record.get("group"): record for record in records}
        buckets = Counter(artifact_bucket(by_group, row) for row in rows)
        expected = len(expected_ids) * args.per_group
        total = sum(buckets.values())
        structure = structural_evidence_problems(records, expected_ids, args.per_group)
        ok = 1 if total == expected and not structure else 0
        print(f"MATRIX_ASSERT label={args.label} groups={len(records)} expected_groups={len(expected_ids)} "
              f"buckets-sum={total} expected={expected} structure_problems={len(structure)} ok={ok} buckets={dict(buckets)}")
        for problem in structure[:10]:
            print("  STRUCTURE_PROBLEM " + problem, file=sys.stderr)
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
        for key in ("ci_head_sha", "ci_run_id", "ci_run_url", "entry_artifact", "entry_jar_sha256",
                    "loader_dist_artifact", "loader_dist_sha256", "manifest_sha256",
                    "corpus_manifest_sha256", "mods_per_group", "matrix_run_id"):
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
    expected = len(expected_ids) * args.per_group
    structure = structural_evidence_problems(records, expected_ids, args.per_group)
    fallback_rows = sum(1 for row in rows if str(row.get("verdict") or "").startswith("GROUP:"))
    lines.append("## 逐件（判定面）四桶")
    lines.append("")
    lines.append("| 桶 | 件数 |")
    lines.append("| --- | --- |")
    for name in ("PASS(clean)", "REFUSED_OURS", "NON_OURS", "UNKNOWN_OWNER", "DID_NOT_RUN"):
        lines.append(f"| {name} | {art_buckets.get(name, 0)} |")
    lines.append("")
    total = sum(art_buckets.values())
    if total == expected and not structure:
        lines.append(f"判据 `MATRIX_ASSERT {args.label}=1 buckets-sum={total} expected={expected} structure_problems=0`（逐件桶和 == 期望席位且逐文件证据完整）")
        print(f"MATRIX_ASSERT label={args.label} buckets-sum={total} expected={expected} structure_problems=0 ok=1")
        if fallback_rows:
            lines.append("")
            lines.append(f"其中 **{fallback_rows} 行是组级回退**：只算 DID_NOT_RUN，不算逐件 PASS。")
    else:
        lines.append(f"**判据失败** `MATRIX_ASSERT buckets-sum={total} expected={expected} structure_problems={len(structure)} ok=0`——"
                     "组集合、每 jar 一条证据或桶和不符；这一栏不许当通过率的分母")
        print(f"MATRIX_ASSERT label={args.label} buckets-sum={total} expected={expected} structure_problems={len(structure)} ok=0")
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
