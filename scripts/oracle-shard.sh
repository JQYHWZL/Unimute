#!/usr/bin/env bash
# 上游对照的一个分片：按 plan 取本片的件，**一件一个进程、串行**跑完，写下 shard.json。
#
# 为什么串行：一件制品一次启动是这个工具的判据本身（见 tools/oracle/run.py 的头注）。分片之间才并行，
# 片内并行会让两件制品争同一块软件渲染上下文，而「谁把谁拖崩了」在日志里是查不出来的。
#
# 为什么一件失败不停整片：跑不通的那一件会自己写下 `excluded/<stem>.json`（带原因），
# 后面的件照跑；只有**连记录都没写出来**这种（进程被 OOM 杀掉之类）才由本脚本补一行 `harness-crashed`。
# 分片整体失败必须在汇总表里留痕——那就靠这份 shard.json 与兜底行。
#
# 用法：
#   bash scripts/oracle-shard.sh --plan oracle/plan.json --shard 0 --shards 4 --out oracle/shard-0 \
#        --meta .oracle/meta --libs .oracle/libs --timeout 240 --run-id 12345
# 退出码：0 产出了本片的结论（含失败件）/ 2 用法错。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
cd "$REPO" || exit 2

PY=${PYTHON:-python3}
command -v "$PY" >/dev/null 2>&1 || PY=python

PLAN=""; SHARD=""; SHARDS=""; OUT=""; META=".oracle/meta"; LIBS=".oracle/libs"
PINS="tools/oracle/pins.json"; TIMEOUT=240; RUN_ID="local"; NO_LAUNCH=0
LOADER="fabric"; NEOFORGE_ENV=""

usage() {
    cat >&2 <<'USAGE'
用法: bash scripts/oracle-shard.sh --plan <plan.json> --shard <i> --shards <N> --out <dir> [选项]
  --plan <json>      plan.py 产出的清单（必填）
  --shard <i>        第几片（0 起，必填）
  --shards <N>       总片数（必填）
  --out <dir>        本片输出目录（records/ excluded/ logs/ shard.json）
  --meta <dir>       原版 meta（fetch-vanilla-profile.sh 落的）
  --libs <dir>       Fabric 一侧的 11 个 jar
  --pins <json>      锚点（默认 tools/oracle/pins.json）
  --timeout <秒>     单件上限（默认 240）
  --run-id <id>      GitHub run id，写进记录
  --loader <name>    fabric（默认）或 neoforge
  --neoforge-env <json>  NeoForge 安装产出的启动参数（--loader neoforge 时必填）
  --no-launch        只取件与读描述符，不启客户端
USAGE
    exit 2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --plan) PLAN=${2:-}; shift 2 ;;
        --shard) SHARD=${2:-}; shift 2 ;;
        --shards) SHARDS=${2:-}; shift 2 ;;
        --out) OUT=${2:-}; shift 2 ;;
        --meta) META=${2:-}; shift 2 ;;
        --libs) LIBS=${2:-}; shift 2 ;;
        --pins) PINS=${2:-}; shift 2 ;;
        --timeout) TIMEOUT=${2:-}; shift 2 ;;
        --run-id) RUN_ID=${2:-}; shift 2 ;;
        --loader) LOADER=${2:-}; shift 2 ;;
        --neoforge-env) NEOFORGE_ENV=${2:-}; shift 2 ;;
        --no-launch) NO_LAUNCH=1; shift ;;
        -h|--help) usage ;;
        *) echo "ORACLE_SHARD_USAGE kind=unknown-option $1" >&2; usage ;;
    esac
done

[ -n "$PLAN" ] && [ -n "$OUT" ] && [ -n "$SHARD" ] && [ -n "$SHARDS" ] || usage
[ -f "$PLAN" ] || { echo "ORACLE_SHARD_USAGE kind=no-plan path=$PLAN" >&2; exit 2; }

mkdir -p "$OUT/records" "$OUT/excluded" "$OUT/logs"
STARTED=$(date +%s)

# 本片要跑哪些件：plan 里 shard 字段等于本片号的项，按 index 顺序。
QUEUE="$OUT/queue.txt"
"$PY" - "$PLAN" "$SHARD" <<'PY' > "$QUEUE"
import json, sys
plan = json.load(open(sys.argv[1], encoding="utf-8"))
shard = int(sys.argv[2])
for item in plan["items"]:
    if item["shard"] == shard:
        print("%d\t%s" % (item["index"], item["name"]))
PY
count=$(wc -l < "$QUEUE" | tr -d ' ')
echo "ORACLE_SHARD_BEGIN shard=$SHARD/$SHARDS items=$count plan=$PLAN"

missing="[]"
ran=0
status="ok"
while IFS=$(printf '\t') read -r index name; do
    [ -n "${name:-}" ] || continue
    ran=$((ran + 1))
    stem=$(printf '%02d' "$index")
    item_start=$(date +%s)
    extra=(--loader "$LOADER")
    [ "$NO_LAUNCH" = "1" ] && extra+=(--no-launch)
    [ -n "$NEOFORGE_ENV" ] && extra+=(--neoforge-env "$NEOFORGE_ENV")
    "$PY" tools/oracle/run.py \
        --plan "$PLAN" --name "$name" --index "$index" --out "$OUT" \
        --meta "$META" --libs "$LIBS" --pins "$PINS" \
        --timeout "$TIMEOUT" --shard "$SHARD" --shards "$SHARDS" --run-id "$RUN_ID" "${extra[@]}"
    item_status=$?
    item_seconds=$(( $(date +%s) - item_start ))
    produced=$(ls "$OUT"/records/"$stem"-*.json "$OUT"/excluded/"$stem"-*.json 2>/dev/null | head -n1)
    if [ -z "$produced" ]; then
        # run.py 崩到连记录都没写出来。这一件不许消失：补一行，原因写清楚是哪一步的退出码。
        "$PY" - "$OUT" "$index" "$name" "$item_status" "$SHARD" "$SHARDS" "$RUN_ID" <<'PY'
import json, os, sys
out, index, name, code, shard, shards, run_id = sys.argv[1:8]
stem = "%02d" % int(index)
os.makedirs(os.path.join(out, "excluded"), exist_ok=True)
payload = {
    "index": int(index),
    "artifactFileName": name,
    "bucket": "NOT_RUN",
    "rule": "harness-crashed",
    "reason": "run.py 退出码 %s 且未写出记录（本片继续跑后面的件）" % code,
    "shard": "%s/%s" % (shard, shards),
    "runId": run_id,
    "log": "logs/%s.excerpt.txt" % stem,
}
path = os.path.join(out, "excluded", stem + "-harness.json")
json.dump(payload, open(path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
PY
        status="partial"
    fi
    echo "ORACLE_SHARD_ITEM shard=$SHARD index=$index name=$name exit=$item_status seconds=$item_seconds"
done < "$QUEUE"

FINISHED=$(date +%s)
SECONDS_TOTAL=$((FINISHED - STARTED))
"$PY" - "$OUT" "$SHARD" "$SHARDS" "$STARTED" "$FINISHED" "$status" "$QUEUE" "$PLAN" <<'PY'
import json, os, sys
out, shard, shards, started, finished, status, queue, plan_path = sys.argv[1:9]
plan = json.load(open(plan_path, encoding="utf-8"))
indices = [item["index"] for item in plan["items"] if item["shard"] == int(shard)]
payload = {
    "shard": "%s/%s" % (shard, shards),
    "index": int(shard),
    "status": status,
    "indices": indices,
    "startedEpoch": int(started),
    "finishedEpoch": int(finished),
    "seconds": int(finished) - int(started),
    "records": len([n for n in os.listdir(os.path.join(out, "records")) if n.endswith(".json")]),
    "excluded": len([n for n in os.listdir(os.path.join(out, "excluded")) if n.endswith(".json")]),
}
json.dump(payload, open(os.path.join(out, "shard.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("ORACLE_SHARD_END shard=%s status=%s items=%d seconds=%d records=%d excluded=%d"
      % (payload["shard"], status, len(indices), payload["seconds"], payload["records"], payload["excluded"]))
PY
exit 0
