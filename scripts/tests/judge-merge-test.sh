#!/usr/bin/env bash
# judge 聚合步（`scripts/judge-merge.sh`）的四态自测。
#
# 为什么要这些态，而不是只验「齐备能跑」：聚合步的价值全在**缺东西时会不会喊**。
# 一片产物丢了而聚合照样成功，出来的就是「少了几件但报表看起来完整」——那比整轮红贵得多。
#
# 四态（全部在临时目录里造真的分片产物，跑真的 `judge-merge.sh`，不看返回值猜）：
#   1. 缺片      → 红，且点名缺哪个分片
#   2. batch 重复 → 红（两份 batch 说明 --mode batch 被切开了）
#   3. batch 不在第 1 片 → 红（约定是第 1 片）
#   4. 齐备      → 绿，并给出 rows / single_seconds / batch_seconds / total_seconds
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
MERGE="$HERE/../judge-merge.sh"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

fail() {
    echo "JUDGE_MERGE_SELFTEST FAILED: $1" >&2
    exit 1
}

HEADER='artifact	class	verdict	bucket	first-code	gaps	exit	seconds	env-first	structural'

# 造一份分片产物：每片两件，一件干净、一件带缺口；秒数写死便于核对聚合。
make_shard() {
    local parts="$1" index="$2"
    mkdir -p "$parts/shard-$index"
    printf '%s\n' "$HEADER" > "$parts/shard-$index/summary.tsv"
    printf 'art-%s-a.jar\tPLAN_OK\tPASS\t-\t\t0\t0\t%d\t-\t-\n' "$index" $((10 * index)) >> "$parts/shard-$index/summary.tsv"
    printf 'art-%s-b.jar\tPLAN_PARTIAL\tREFUSED\tDECL\tUNMAPPED_DECLARATIONS\t2\t1\t%d\t-\t-\n' "$index" $((5 * index)) >> "$parts/shard-$index/summary.tsv"
}

make_batch() {
    local parts="$1" index="$2"
    printf '%s\n' "$HEADER" > "$parts/shard-$index/summary-batch.tsv"
    printf 'batch-all.jar\tPLAN_OK\tPASS\t-\t\t0\t0\t120\t-\t-\n' >> "$parts/shard-$index/summary-batch.tsv"
}

build_complete() {
    local parts="$1"
    for index in 1 2 3 4; do
        make_shard "$parts" "$index"
    done
    make_batch "$parts" 1
}

# ---------- 态 1：缺片必须红，且点名 ----------
parts="$WORK/missing"
build_complete "$parts"
rm -rf "$parts/shard-3"
if bash "$MERGE" --parts "$parts" --shards 4 --out "$WORK/out-missing" > "$WORK/missing.out" 2>&1; then
    cat "$WORK/missing.out"
    fail "缺片时应当退出 1，实际退出 0"
fi
grep -q "JUDGE_MERGE FAILED kind=missing" "$WORK/missing.out" || fail "缺片应报 kind=missing，实际：$(cat "$WORK/missing.out")"
grep -q "shard-3/summary.tsv" "$WORK/missing.out" || fail "缺片消息必须点名缺的是哪个分片，实际：$(cat "$WORK/missing.out")"

# ---------- 态 2：batch 重复必须红 ----------
parts="$WORK/dup-batch"
build_complete "$parts"
make_batch "$parts" 2
if bash "$MERGE" --parts "$parts" --shards 4 --out "$WORK/out-dup" > "$WORK/dup.out" 2>&1; then
    cat "$WORK/dup.out"
    fail "batch 重复时应当退出 1，实际退出 0"
fi
grep -q "kind=batch-duplicated" "$WORK/dup.out" || fail "batch 重复应报 kind=batch-duplicated，实际：$(cat "$WORK/dup.out")"

# ---------- 态 3：batch 不在第 1 片必须红 ----------
parts="$WORK/batch-late"
build_complete "$parts"
rm -f "$parts/shard-1/summary-batch.tsv"
make_batch "$parts" 4
if bash "$MERGE" --parts "$parts" --shards 4 --out "$WORK/out-late" > "$WORK/late.out" 2>&1; then
    cat "$WORK/late.out"
    fail "batch 不在第 1 片时应当退出 1，实际退出 0"
fi
grep -q "kind=batch-not-on-shard-1" "$WORK/late.out" || fail "batch 位置错应报 kind=batch-not-on-shard-1，实际：$(cat "$WORK/late.out")"

# ---------- 态 4：齐备必须绿，且读数对得上 ----------
parts="$WORK/complete"
build_complete "$parts"
bash "$MERGE" --parts "$parts" --shards 4 --out "$WORK/out-ok" > "$WORK/ok.out" 2>&1 \
    || { cat "$WORK/ok.out"; fail "齐备时应当退出 0"; }

# 4 片 × 2 件 = 8 行；single 秒数 10+5 + 20+10 + 30+15 + 40+20 = 150；batch 120；合计 270。
grep -q "JUDGE_MERGE shards=4 batch=1 rows=8 single_seconds=150 batch_seconds=120 total_seconds=270" "$WORK/ok.out" \
    || { cat "$WORK/ok.out"; fail "齐备态的读数不对（期望 rows=8 single=150 batch=120 total=270）"; }

# 派生表必须由合并后的 summary 现算：8 行里 4 行带同一个码，计数必须是 4。
test -f "$WORK/out-ok/codes.tsv" || fail "聚合没有产出 codes.tsv"
count=$(awk -F'\t' 'NR>1 && $1=="UNMAPPED_DECLARATIONS" { print $3 }' "$WORK/out-ok/codes.tsv")
[ "$count" = "4" ] || fail "codes.tsv 里 UNMAPPED_DECLARATIONS 计数应为 4（各片各算会得到 1），实际：$count"

echo "JUDGE_MERGE_SELFTEST ok missing=1 duplicate=1 late-batch=1 complete=1 codes-count=4"
