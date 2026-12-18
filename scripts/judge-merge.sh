#!/usr/bin/env bash
# judge 分片的聚合步：把 N 份分片产物合并成一份，**只从合并后的 summary 重算**派生表。
#
# 为什么必须单独一步：分片后每片各写自己的 summary.tsv；若各片各算 codes.tsv / table.txt 再拼，
# 同一个码会在几片里各计一次，计数翻倍而报表完全看不出来。这里先把行合并、排序，再用
# `scripts/lib/judge-aggregate.sh` —— 与 `judge-corpus.sh` **同一份**聚合逻辑 —— 重算一次。
#
# 缺件即红：N 份 single 分片 + 1 份 batch 产物，缺任一份点名退出 1。
# 并且断言「batch 只在第 1 片上跑」：那是 `judge-corpus.sh` 的约定，聚合步自己核，不靠上游守约。
#
# 用法：
#   judge-merge.sh --parts build/judge-parts --shards 4 --out build/judge-reports
#
# 输出（可 grep）：
#   JUDGE_MERGE shards=<N> batch=1 rows=<n> single_seconds=<s> batch_seconds=<s> total_seconds=<s> out=<dir>
#   JUDGE_MERGE FAILED kind=<…> …
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=scripts/lib/judge-aggregate.sh
. "$HERE/lib/judge-aggregate.sh"

PARTS=""
SHARDS=1
OUT="build/judge-reports"
USAGE="用法: judge-merge.sh --parts <目录> [--shards N] [--out <目录>]"

while [ $# -gt 0 ]; do
  case "$1" in
    --parts) [ $# -ge 2 ] || { echo "$USAGE" >&2; exit 2; }; PARTS=$2; shift 2 ;;
    --shards) [ $# -ge 2 ] || { echo "$USAGE" >&2; exit 2; }; SHARDS=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || { echo "$USAGE" >&2; exit 2; }; OUT=$2; shift 2 ;;
    -h|--help) echo "$USAGE"; exit 0 ;;
    *) echo "未知参数: $1" >&2; echo "$USAGE" >&2; exit 2 ;;
  esac
done

fail() {
  echo "JUDGE_MERGE FAILED kind=$1 $2"
  exit 1
}

case "$SHARDS" in ''|*[!0-9]*) fail usage "shards 必须是正整数，实际：$SHARDS" ;; esac
[ "$SHARDS" -ge 1 ] || fail usage "shards 至少是 1"
[ -n "$PARTS" ] || fail usage "必须给 --parts（各分片产物所在目录）"
[ -d "$PARTS" ] || fail parts-absent "分片目录不存在：$PARTS"

# ---------- 1. 缺件检查：N 份 summary + 恰好 1 份 batch，全部点名 ----------
MISSING=()
for index in $(seq 1 "$SHARDS"); do
  part="$PARTS/shard-$index"
  [ -d "$part" ] || MISSING+=("$part/（整个分片产物目录缺）")
  [ -f "$part/summary.tsv" ] || MISSING+=("$part/summary.tsv")
done

if [ ${#MISSING[@]} -gt 0 ]; then
  fail missing "缺 ${#MISSING[@]} 份分片产物（shards=$SHARDS）:"$'\n'"$(printf '  - %s\n' "${MISSING[@]}")"
fi

BATCH_PARTS=()
for index in $(seq 1 "$SHARDS"); do
  if [ -f "$PARTS/shard-$index/summary-batch.tsv" ]; then
    BATCH_PARTS+=("$index")
  fi
done

if [ ${#BATCH_PARTS[@]} -eq 0 ]; then
  fail missing-batch "没有任何分片产出 summary-batch.tsv；整批装载那一条必须有产物（约定在第 1 片上跑）"
fi
if [ ${#BATCH_PARTS[@]} -gt 1 ]; then
  fail batch-duplicated "有 ${#BATCH_PARTS[@]} 份 batch 产物（分片 ${BATCH_PARTS[*]}）：整批装载只许跑一次，多于一份说明 --mode batch 被分片切开了"
fi
if [ "${BATCH_PARTS[0]}" != "1" ]; then
  fail batch-not-on-shard-1 "batch 产物出现在第 ${BATCH_PARTS[0]} 片；约定是第 1 片（其余片应打印 JUDGE_SHARD_BATCH skipped）"
fi

# ---------- 2. 合并：表头取第一份，行全部收齐后按制品名排序 ----------
mkdir -p "$OUT"
MERGED="$OUT/summary.tsv"
head -n 1 "$PARTS/shard-1/summary.tsv" > "$MERGED"

expected_rows=0
for index in $(seq 1 "$SHARDS"); do
  part_rows=$(tail -n +2 "$PARTS/shard-$index/summary.tsv" | grep -c . || true)
  expected_rows=$((expected_rows + part_rows))
done
for index in $(seq 1 "$SHARDS"); do
  tail -n +2 "$PARTS/shard-$index/summary.tsv" | grep . || true
done | LC_ALL=C sort -t$'\t' -k1,1 >> "$MERGED"

actual_rows=$(tail -n +2 "$MERGED" | grep -c . || true)
if [ "$actual_rows" -ne "$expected_rows" ]; then
  fail row-mismatch "合并后期望 $expected_rows 行，实际 $actual_rows 行（有分片行在合并中丢了）"
fi

# ---------- 3. 派生表：同一份聚合逻辑重算，不在本脚本里另写一遍 ----------
summarize "$MERGED" "判定面读数（single：逐件独立进程；分片跑后合并，N=$SHARDS）" > "$OUT/table.txt"
awk -F'\t' 'NR>1 { printf "%-58s %-24s %-34s gaps=%s exit=%s\n", $1, $2, $5, $6, $7 }' "$MERGED" >> "$OUT/table.txt"
aggregate_codes "$MERGED" "$OUT/codes.tsv"
plan_ok_names "$MERGED" single >> "$OUT/table.txt"

# ---------- 4. batch 产物随聚合一起就位 ----------
cp -f "$PARTS/shard-1/summary-batch.tsv" "$OUT/summary-batch.tsv"
if [ -d "$PARTS/shard-1/runs/batch" ]; then
  mkdir -p "$OUT/runs/batch"
  cp -Rf "$PARTS/shard-1/runs/batch/." "$OUT/runs/batch/" 2>/dev/null || true
fi

# ---------- 5. 读数：秒数一律从合并后的 summary 现算，不从各片抄 ----------
single_seconds=$(awk -F'\t' 'NR>1 { total += $8 } END { printf "%d", total + 0 }' "$MERGED")
batch_seconds=$(awk -F'\t' 'NR>1 { total += $8 } END { printf "%d", total + 0 }' "$OUT/summary-batch.tsv")
total_seconds=$((single_seconds + batch_seconds))

echo "JUDGE_MERGE shards=$SHARDS batch=1 rows=$actual_rows single_seconds=$single_seconds batch_seconds=$batch_seconds total_seconds=$total_seconds out=$OUT"
