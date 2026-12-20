#!/usr/bin/env python3
"""把各分片的记录汇成一张表：分档计数、排除件数及原因、每件耗时、墙钟。

这张表存在的唯一理由，是让「模组缺陷」这句话可以被核对：

  分档                 含义                                      进不进可归因分母
  RUNS                 上游进到主菜单且没崩                       进（上游跑通）
  UPSTREAM_ALSO_FAILS  崩在制品自己的代码/mixin 配置里             进（上游也失败）
  UPSTREAM_ENV_INCOMPLETE 崩在环境/依赖上，指不到制品              **不进**（我们的 harness 没搭好）
  NOT_RUN              取件失败 / harness 崩 / 分片没产出          **不进**
  NOT_APPLICABLE       装载格式不符（如 Forge 制品喂给 Fabric）    **不进**

「无条件分母」是这次派发的全部件数：排除项从分母里去掉，但每一件都要在排除表里占一行、
写明原因——**失败不许消失**（一件跑不通也要有一行原因，而不是让它在总数里凭空少掉）。

用法：
  python tools/oracle/summarize.py --plan oracle/plan.json --dir oracle/merged \\
      --out reports/upstream-oracle.md --json oracle/summary.json \\
      [--compare oracle/prev/summary.json] [--head <sha>] [--run-id <id>]
  python tools/oracle/summarize.py --assert-only --plan ... --dir ...     # 只做一致性断言

退出码：0 成功 / 3 断言失败（记录自相矛盾，例如 outcome=RUNS 但证据档没到主菜单）。
"""
import argparse
import glob
import json
import os
import sys

BUCKET_ORDER = ("RUNS", "UPSTREAM_ALSO_FAILS", "UPSTREAM_ENV_INCOMPLETE", "NOT_RUN", "NOT_APPLICABLE")

EXCLUDED_BUCKETS = ("UPSTREAM_ENV_INCOMPLETE", "NOT_RUN", "NOT_APPLICABLE")


def fail(kind, detail):
    print("ORACLE_SUMMARY_FAILED kind=%s %s" % (kind, detail))
    sys.exit(3)


def read_json(path, default=None):
    try:
        with open(path, encoding="utf-8") as handle:
            return json.load(handle)
    except (OSError, ValueError):
        return default


def reason_class(row):
    reason = (row.get("reason") or "").strip()
    rule = (row.get("rule") or "").strip()
    if row["bucket"] == "NOT_APPLICABLE":
        return "装载格式不符"
    if rule.startswith("env-"):
        return "环境不完整（%s）" % rule[4:]
    if rule == "unattributed":
        return "环境不完整（失败指不到制品）"
    if rule == "fetch-failed" or reason.startswith("fetch-failed"):
        return "取件失败（sha/网络）"
    if rule == "harness-crashed":
        return "harness 崩"
    if rule == "wrong-loader":
        return "装载格式不符"
    if rule == "no-launch":
        return "未启动（只取件）"
    if rule == "classpath":
        return "环境不完整（classpath）"
    if rule in ("shard-failed", "no-record"):
        return "分片未产出记录"
    return rule or "未分类"


def load(dir_path):
    """读合并目录：`shard-*/records/*.json`、`shard-*/excluded/*.json`、`shard-*/shard.json`。"""
    records = []
    excluded = []
    shards = []
    for shard_dir in sorted(glob.glob(os.path.join(dir_path, "shard-*"))):
        for path in sorted(glob.glob(os.path.join(shard_dir, "records", "*.json"))):
            payload = read_json(path, {})
            for record in (payload.get("records") or []):
                if record.get("log"):
                    record["log"] = os.path.relpath(os.path.join(shard_dir, record["log"]), dir_path)
                records.append(record)
        for path in sorted(glob.glob(os.path.join(shard_dir, "excluded", "*.json"))):
            payload = read_json(path, {})
            if payload:
                if payload.get("log"):
                    payload["log"] = os.path.relpath(os.path.join(shard_dir, payload["log"]), dir_path)
                excluded.append(payload)
        status = read_json(os.path.join(shard_dir, "shard.json"))
        if status:
            shards.append(status)
    return records, excluded, shards


def build_rows(plan, records, excluded, shards):
    by_index = {}
    by_index.update({record.get("index"): record for record in records if record.get("index") is not None})
    by_index.update({entry.get("index"): entry for entry in excluded if entry.get("index") is not None})
    by_name = {}
    for record in records:
        by_name.setdefault(record.get("artifactFileName"), record)
    for entry in excluded:
        by_name.setdefault(entry.get("artifactFileName"), entry)

    rows = []
    for item in plan["items"]:
        entry = by_index.get(item["index"]) or by_name.get(item["name"])
        if entry is None:
            # 分片作业整个挂掉时，它的件在磁盘上什么都不留——这一行就是把「什么都没留下」这件事记下来。
            dead = [shard for shard in shards if item["index"] in (shard.get("indices") or [])]
            rows.append({
                "index": item["index"],
                "name": item["name"],
                "group": item.get("group") or "",
                "bucket": "NOT_RUN",
                "tier": "-",
                "reason": "分片未产出记录%s" % (
                    "：" + str(dead[0].get("status") or "") if dead else "（既无记录也无排除行）"),
                "rule": "no-record",
                "modId": "",
                "modVersion": "",
                "seconds": None,
                "atlas": None,
                "mixin": None,
                "evidence": "",
                "log": "",
                "shard": "",
                "runId": "",
            })
            continue
        is_record = "outcome" in entry
        rows.append({
            "index": item["index"],
            "name": item["name"],
            "group": item.get("group") or "",
            "bucket": entry.get("bucket") or ("RUNS" if entry.get("outcome") == "RUNS" else "UPSTREAM_ALSO_FAILS"),
            "tier": entry.get("evidenceTier") or "-",
            "reason": entry.get("reason") or "",
            "rule": entry.get("rule") or "",
            "modId": entry.get("modId") or "",
            "modVersion": entry.get("modVersion") or "",
            "seconds": entry.get("durationSeconds"),
            "atlas": entry.get("atlasLines"),
            "mixin": entry.get("mixinLines"),
            "evidence": (entry.get("firstException") or {}).get("line") if is_record else entry.get("reason") or "",
            "log": entry.get("log") or "",
            "shard": entry.get("shard") or "",
            "runId": entry.get("runId") or "",
            "sha256": entry.get("artifactSha256") or "",
            "repeatOf": item.get("repeatOf"),
        })
    return rows


def counts(rows):
    counter = {bucket: 0 for bucket in BUCKET_ORDER}
    for row in rows:
        counter[row["bucket"]] = counter.get(row["bucket"], 0) + 1
    total = len(rows)
    excluded = sum(counter[bucket] for bucket in EXCLUDED_BUCKETS)
    return {
        "total": total,
        "byBucket": counter,
        "excluded": excluded,
        "attributable": total - excluded,
    }


def timing(rows, shards):
    measured = [row["seconds"] for row in rows if isinstance(row["seconds"], (int, float)) and row["seconds"] > 0]
    wall = None
    if shards:
        starts = [shard.get("startedEpoch") for shard in shards if shard.get("startedEpoch")]
        ends = [shard.get("finishedEpoch") for shard in shards if shard.get("finishedEpoch")]
        if starts and ends:
            wall = round(max(ends) - min(starts), 1)
    return {
        "measured": len(measured),
        "averageSeconds": round(sum(measured) / len(measured), 1) if measured else None,
        "minSeconds": round(min(measured), 1) if measured else None,
        "maxSeconds": round(max(measured), 1) if measured else None,
        "shardSeconds": [{"shard": shard.get("shard"), "seconds": shard.get("seconds"),
                          "items": len(shard.get("indices") or [])} for shard in shards],
        "wallSeconds": wall,
    }


def consistency(rows):
    """同一件制品在多次运行/多个分片里的结论是否一致。不一致必须显式列出来，不许取平均。"""
    grouped = {}
    for row in rows:
        key = row.get("sha256") or row["name"]
        grouped.setdefault(key, []).append(row)
    repeats = []
    for key, group in grouped.items():
        if len(group) < 2:
            continue
        verdicts = sorted({row["bucket"] for row in group})
        repeats.append({
            "artifact": group[0]["name"],
            "runs": [{"index": row["index"], "shard": row["shard"], "bucket": row["bucket"],
                      "tier": row["tier"], "log": row["log"]} for row in group],
            "agree": len(verdicts) == 1,
        })
    return repeats


def markdown(summary, rows, repeats, compare):
    lines = []
    environment = summary.get("environment")
    if environment:
        minecraft = environment.get("minecraft") or {}
        client = minecraft.get("clientJar") or {}
        index = minecraft.get("assetIndex") or {}
        lines.append("## 环境（这次用的东西，逐个带 sha）")
        lines.append("")
        lines.append("| 项 | 值 |")
        lines.append("| --- | --- |")
        lines.append("| 客户端版本 | %s |" % minecraft.get("minecraftVersion", "-"))
        lines.append("| 客户端 jar sha1 / sha256 / 字节 | `%s` / `%s` / %s |"
                     % (client.get("sha1", "-"), client.get("sha256", "-"), client.get("bytes", "-")))
        lines.append("| assets 索引 | id=%s sha1=`%s` |" % (index.get("id", "-"), index.get("sha1", "-")))
        libraries = (environment.get("libraries") or {}).get("libraries") or []
        lines.append("| Fabric loader | %s，一侧 %d 个 jar（逐个 sha256 见下） |"
                     % ((environment.get("libraries") or {}).get("loaderVersion", "-"), len(libraries)))
        lines.append("")
        if libraries:
            lines.append("| Fabric 一侧 jar | 来源 | sha256 |")
            lines.append("| --- | --- | --- |")
            for library in libraries:
                lines.append("| %s | %s | `%s` |"
                             % (library.get("name"), library.get("url") or "-", library.get("sha256")))
            lines.append("")

    lines.append("## 分档计数")
    lines.append("")
    lines.append("| 分档 | 件数 | 说明 |")
    lines.append("| --- | --- | --- |")
    notes = {
        "RUNS": "上游把这一件跑到了主菜单且没崩",
        "UPSTREAM_ALSO_FAILS": "上游也失败，且失败落在制品自己的包/mixin 配置里（可以拿来说模组缺陷）",
        "UPSTREAM_ENV_INCOMPLETE": "**排除**：崩在环境/依赖上，指不到制品（我们的 harness 没搭好）",
        "NOT_RUN": "**排除**：取件失败 / harness 崩 / 分片未产出",
        "NOT_APPLICABLE": "**排除**：装载格式不符（不是 Fabric 制品）",
    }
    for bucket in BUCKET_ORDER:
        lines.append("| %s | %d | %s |" % (bucket, summary["counts"]["byBucket"].get(bucket, 0), notes[bucket]))
    lines.append("")
    lines.append("| 口径 | 件数 |")
    lines.append("| --- | --- |")
    lines.append("| 无条件分母（本次派发的全部件数） | %d |" % summary["counts"]["total"])
    lines.append("| 被排除 | %d |" % summary["counts"]["excluded"])
    lines.append("| 可归因分母（无条件分母 - 被排除） | %d |" % summary["counts"]["attributable"])
    lines.append("")

    if summary["excludedRows"]:
        lines.append("### 被排除的每一件（原因不许省略）")
        lines.append("")
        lines.append("| # | 制品 | 原因类 | 原因原文 | 日志片段 |")
        lines.append("| --- | --- | --- | --- | --- |")
        for row in summary["excludedRows"]:
            lines.append("| %d | %s | %s | %s | %s |" % (
                row["index"], row["name"], reason_class(row),
                (row["reason"] or "").replace("|", "\\|")[:160] or "-",
                row["log"] or "-"))
        lines.append("")

    lines.append("## 逐件结果")
    lines.append("")
    lines.append("| # | 制品 | modid / 版本 | 分档 | 证据档 | 耗时(s) | atlas | mixin | 证据 | 日志 |")
    lines.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
    for row in rows:
        identity = ("%s %s" % (row["modId"], row["modVersion"])).strip() or "-"
        evidence = (row["evidence"] or row["reason"] or "").replace("|", "\\|")[:160] or "-"
        lines.append("| %d | %s | %s | %s | %s | %s | %s | %s | %s | %s |" % (
            row["index"], row["name"], identity, row["bucket"], row["tier"],
            row["seconds"] if row["seconds"] is not None else "-",
            row["atlas"] if row["atlas"] is not None else "-",
            row["mixin"] if row["mixin"] is not None else "-",
            evidence, row["log"] or "-"))
    lines.append("")

    lines.append("## 耗时")
    lines.append("")
    timing_info = summary["timing"]
    lines.append("| 口径 | 值 |")
    lines.append("| --- | --- |")
    lines.append("| 每件平均耗时（实测 %d 件） | %s s |"
                 % (timing_info["measured"], timing_info["averageSeconds"]))
    lines.append("| 单件最快 / 最慢 | %s / %s s |" % (timing_info["minSeconds"], timing_info["maxSeconds"]))
    lines.append("| 分片墙钟（最早开始 → 最晚结束） | %s s |" % timing_info["wallSeconds"])
    lines.append("| 并行度 | %s |" % summary["parallel"])
    lines.append("")
    if timing_info["shardSeconds"]:
        lines.append("| 分片 | 件数 | 片内串行总耗时(s) |")
        lines.append("| --- | --- | --- |")
        for item in timing_info["shardSeconds"]:
            lines.append("| %s | %s | %s |" % (item["shard"], item["items"], item["seconds"]))
        lines.append("")

    if repeats:
        lines.append("## 同一件重复跑（一致性）")
        lines.append("")
        lines.append("| 制品 | 次数 | 各次结论 | 一致 |")
        lines.append("| --- | --- | --- | --- |")
        for entry in repeats:
            detail = "；".join("%s@分片%s → %s（%s）" % (run["index"], run["shard"], run["bucket"], run["tier"])
                              for run in entry["runs"])
            lines.append("| %s | %d | %s | %s |" % (entry["artifact"], len(entry["runs"]), detail,
                                                    "是" if entry["agree"] else "**否**"))
        lines.append("")

    if compare:
        lines.append("## 并行度对比（本次 vs %s）" % compare.get("runId", "上一次"))
        lines.append("")
        lines.append("| 口径 | 本次（并行度 %s） | 对照（并行度 %s） |" % (
            summary["parallel"], compare.get("parallel")))
        lines.append("| --- | --- | --- |")
        lines.append("| 件数 | %d | %d |" % (summary["counts"]["total"], compare["counts"]["total"]))
        lines.append("| 分片墙钟 (s) | %s | %s |" % (
            summary["timing"]["wallSeconds"], compare["timing"]["wallSeconds"]))
        lines.append("| 每件平均耗时 (s) | %s | %s |" % (
            summary["timing"]["averageSeconds"], compare["timing"]["averageSeconds"]))
        lines.append("| RUNS | %d | %d |" % (summary["counts"]["byBucket"].get("RUNS", 0),
                                             compare["counts"]["byBucket"].get("RUNS", 0)))
        mine = {row["name"]: row["bucket"] for row in summary["rows"]}
        theirs = {row["name"]: row["bucket"] for row in compare.get("rows", [])}
        shared = sorted(set(mine) & set(theirs))
        conflicts = [name for name in shared if mine[name] != theirs[name]]
        lines.append("| 同名件结论冲突 | %d / %d | — |" % (len(conflicts), len(shared)))
        lines.append("")
        if conflicts:
            for name in conflicts:
                lines.append("- **冲突** %s：本次 %s，对照 %s" % (name, mine[name], theirs[name]))
            lines.append("")
    return "\n".join(lines)


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--plan", required=True)
    parser.add_argument("--dir", required=True)
    parser.add_argument("--out")
    parser.add_argument("--json")
    parser.add_argument("--records-out", help="把全部有效记录并成一份产品可直接读的 oracle-records.json")
    parser.add_argument("--compare")
    parser.add_argument("--loader", default="fabric")
    parser.add_argument("--env-json", help="prepare 作业产出的环境自证（客户端 jar / assets 索引 / loader 库的 sha）")
    parser.add_argument("--head", default="")
    parser.add_argument("--run-id", default="")
    parser.add_argument("--run-url", default="")
    parser.add_argument("--assert-only", action="store_true")
    args = parser.parse_args(argv)

    plan = read_json(args.plan)
    if not plan:
        fail("plan", args.plan)
    records, excluded, shards = load(args.dir)
    rows = build_rows(plan, records, excluded, shards)

    # 自相矛盾直接失败：outcome 说 RUNS 而证据档没到主菜单，说明判定与证据不是同一次运行产生的。
    for row in rows:
        if row["bucket"] == "RUNS" and row["tier"] not in ("E4-main-menu", "-"):
            fail("inconsistent-row", "%s outcome=RUNS 但证据档=%s" % (row["name"], row["tier"]))

    environment = read_json(args.env_json) if args.env_json else None
    summary = {
        "environment": environment,
        "planVersion": plan.get("planVersion"),
        "runId": args.run_id,
        "runUrl": args.run_url,
        "head": args.head,
        "manifest": plan.get("manifest"),
        "manifestSha256": plan.get("manifestSha256"),
        "shards": plan.get("shards"),
        "parallel": plan.get("parallel"),
        "loader": args.loader,
        "counts": counts(rows),
        "timing": timing(rows, shards),
        "repeats": consistency(rows),
        "rows": rows,
        "excludedRows": [row for row in rows if row["bucket"] in EXCLUDED_BUCKETS],
    }
    compare = read_json(args.compare) if args.compare else None
    summary["compare"] = {"runId": compare.get("runId"), "parallel": compare.get("parallel"),
                          "wallSeconds": ((compare.get("timing") or {}).get("wallSeconds")),
                          "averageSeconds": ((compare.get("timing") or {}).get("averageSeconds"))} if compare else None

    body = markdown(summary, rows, summary["repeats"], compare)
    if args.assert_only:
        print("ORACLE_SUMMARY_ASSERT_OK rows=%d buckets=%s"
              % (len(rows), json.dumps(summary["counts"]["byBucket"], ensure_ascii=False)))
        return 0

    header = [
        "# 上游对照（CI）：%d 件真实制品" % summary["counts"]["total"],
        "",
        "- 上游：**%s**（记录里每条都带 `loaderName`/`loaderVersion`，两者不许混用）" % args.loader,
        "- run：`%s`（并行度 %s，分片 %s）" % (args.run_id or "local", plan.get("parallel"), plan.get("shards")),
        "- 清单：`%s`（sha256 `%s`）" % (plan.get("manifest"), (plan.get("manifestSha256") or "")[:16]),
        "- 树：`%s`" % (args.head or "unknown"),
        "- 记录目录：`%s`" % args.dir,
        "",
    ]
    report = "\n".join(header) + body + "\n"
    if args.out:
        os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
        with open(args.out, "w", encoding="utf-8") as handle:
            handle.write(report)
    if args.json:
        os.makedirs(os.path.dirname(os.path.abspath(args.json)), exist_ok=True)
        with open(args.json, "w", encoding="utf-8") as handle:
            json.dump(summary, handle, ensure_ascii=False, indent=1)
    if args.records_out:
        # 只并**可归因**的那几张记录：环境不完整的失败若混进来，产品的 UpstreamGate 会把它当成
        # 「模组缺陷」的证据——用我们自己 harness 的缺陷给模组定罪。
        merged = {"schema": "unimute-upstream-oracle/1", "records": []}
        for path in sorted(glob.glob(os.path.join(args.dir, "shard-*", "records", "*.json"))):
            payload = read_json(path, {})
            merged["records"].extend(payload.get("records") or [])
        os.makedirs(os.path.dirname(os.path.abspath(args.records_out)), exist_ok=True)
        with open(args.records_out, "w", encoding="utf-8") as handle:
            json.dump(merged, handle, ensure_ascii=False, indent=1)
        print("ORACLE_RECORDS_MERGED count=%d path=%s" % (len(merged["records"]), args.records_out))
    print(report)
    print("ORACLE_SUMMARY rows=%d runs=%d also_fails=%d env_incomplete=%d not_run=%d not_applicable=%d "
          "excluded=%d attributable=%d avg=%s wall=%s"
          % (len(rows), summary["counts"]["byBucket"].get("RUNS", 0),
             summary["counts"]["byBucket"].get("UPSTREAM_ALSO_FAILS", 0),
             summary["counts"]["byBucket"].get("UPSTREAM_ENV_INCOMPLETE", 0),
             summary["counts"]["byBucket"].get("NOT_RUN", 0),
             summary["counts"]["byBucket"].get("NOT_APPLICABLE", 0),
             summary["counts"]["excluded"], summary["counts"]["attributable"],
             summary["timing"]["averageSeconds"], summary["timing"]["wallSeconds"]))
    return 0


if __name__ == "__main__":
    try:
        sys.stdout.reconfigure(errors="replace")
    except (AttributeError, ValueError):
        pass
    sys.exit(main(sys.argv[1:]))
