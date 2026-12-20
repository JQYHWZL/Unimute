#!/usr/bin/env bash
# 交接材料闸（scripts/guards/check-handoff-materials.sh）的正反判据。全部用合成树，不碰真仓、不跑 gradle。
#
# 为什么要有这一条：闸本身没有执行者就等于不存在。2026-12-20 之前 `handoffs/` 里堆了 87 个文件、
# 没人拦得住下一个 `handoffs/test-<sha>.md`；四次搬运之后必须有一条用例证明「故意放进去会被拦住」。
#
# 九条判据，两个方向都做：
#   正向（必须放行）：登记齐全、消费者点真文件；
#   反向（必须拦住）：未登记的表、未登记的一次性读数、`reports/*.md`、只有说明没有消费者的登记、
#                    登记了但树里没有、同一路径登记两次、登记册整个缺失。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
GUARD="$REPO/scripts/guards/check-handoff-materials.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

# 造一棵最小树：$1 = 目录名，$2.. = 登记行（每条形如 'path|who'）
make_tree() {
    local dir="$WORK/$1"
    shift
    mkdir -p "$dir/handoffs" "$dir/src"
    printf 'class Main {}\n' > "$dir/src/Main.java"
    {
        echo '# 登记册'
        echo
        echo '| 路径 | 谁在用 | 说明 |'
        echo '| --- | --- | --- |'
        local row path who
        for row in "$@"; do
            path="${row%%|*}"
            who="${row#*|}"
            printf '| `%s` | %s | 夹具 |\n' "$path" "$who"
        done
    } > "$dir/handoffs/README.md"
    printf '%s' "$dir"
}

# run_tree <dir> —— 回显闸的输出；调用方用 `OUT=$(run_tree …); RC=$?` 取退出码。
# 别在函数里给 RC 赋值：`$( … )` 是子 shell，函数里的赋值到不了调用方（第一版就是这么写错的）。
run_tree() {
    bash "$GUARD" --root "$1" 2>&1
}

# 1) 正向：一张登记齐全的表
T=$(make_tree clean 'handoffs/shim-surface-gaps.tsv|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 0 ] && grep -q 'HANDOFF_MATERIALS ok' <<< "$OUT"; then
    pass "ok-registered-table：登记齐全的表放行"
else
    fail "ok-registered-table：登记齐全却被拦（rc=$RC）: $OUT"
fi

# 2) 反向：故意放一个 handoffs/test-<sha>.md 进来
T=$(make_tree oneoff-unregistered 'handoffs/shim-surface-gaps.tsv|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
printf '# 读数\n' > "$T/handoffs/test-deadbeef.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=one-off-material path=handoffs/test-deadbeef.md' <<< "$OUT"; then
    pass "block-oneoff-unregistered：未登记的 handoffs/test-<sha>.md 被拦住并点出路径"
else
    fail "block-oneoff-unregistered：故意放进来的 test-<sha>.md 没被拦（rc=$RC）: $OUT"
fi

# 3) 正向：同一条一次性读数登记了、且消费者点的是真文件
T=$(make_tree oneoff-registered 'handoffs/test-deadbeef.md|`src/Main.java`')
printf '# 读数\n' > "$T/handoffs/test-deadbeef.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 0 ]; then
    pass "ok-oneoff-with-consumer：登记了「谁在用」的一次性读数放行"
else
    fail "ok-oneoff-with-consumer：登记齐全却被拦（rc=$RC）: $OUT"
fi

# 4) 反向：登记了，但「谁在用」只有说明、没有仓内文件
T=$(make_tree oneoff-prose 'handoffs/test-deadbeef.md|历史存档，有需要时查阅')
printf '# 读数\n' > "$T/handoffs/test-deadbeef.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=no-machine-consumer path=handoffs/test-deadbeef.md' <<< "$OUT"; then
    pass "block-oneoff-prose-consumer：只写说明不点名文件 → 拦住"
else
    fail "block-oneoff-prose-consumer：只有说明的登记被放过（rc=$RC）: $OUT"
fi

# 5) 反向：reports/*.md 未登记
T=$(make_tree reports-unregistered 'handoffs/shim-surface-gaps.tsv|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
mkdir -p "$T/reports"
printf '# 一次性报告\n' > "$T/reports/UNIM-999.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=one-off-material path=reports/UNIM-999.md' <<< "$OUT"; then
    pass "block-reports-unregistered：reports/*.md 默认不入库"
else
    fail "block-reports-unregistered：reports/ 下的报告被放过（rc=$RC）: $OUT"
fi

# 6) 反向：普通表未登记
T=$(make_tree table-unregistered 'handoffs/shim-surface-gaps.tsv|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
printf 'CLASS y\n' > "$T/handoffs/another-table.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=unregistered path=handoffs/another-table.tsv' <<< "$OUT"; then
    pass "block-table-unregistered：未登记的表同样拦住"
else
    fail "block-table-unregistered：未登记的表被放过（rc=$RC）: $OUT"
fi

# 7) 反向：登记册里有、树里没有（登记册过期）
T=$(make_tree stale 'handoffs/shim-surface-gaps.tsv|`src/Main.java`' 'handoffs/gone.md|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=stale path=handoffs/gone.md' <<< "$OUT"; then
    pass "block-stale-row：登记了不存在的文件 → 拦住"
else
    fail "block-stale-row：过期登记被放过（rc=$RC）: $OUT"
fi

# 8) 反向：同一路径登记两次
T=$(make_tree duplicate 'handoffs/shim-surface-gaps.tsv|`src/Main.java`' 'handoffs/shim-surface-gaps.tsv|`src/Main.java`')
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=duplicate path=handoffs/shim-surface-gaps.tsv' <<< "$OUT"; then
    pass "block-duplicate-row：同一路径两行 → 拦住"
else
    fail "block-duplicate-row：重复登记被放过（rc=$RC）: $OUT"
fi

# 9) 反向：登记册整个缺失
T="$WORK/no-index"
mkdir -p "$T/handoffs"
printf 'CLASS x\n' > "$T/handoffs/whatever.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=no-index' <<< "$OUT"; then
    pass "block-missing-index：没有登记册 → 拦住"
else
    fail "block-missing-index：没有登记册也被放过（rc=$RC）: $OUT"
fi

echo "HANDOFF_MATERIALS_GATE cases=9 failed=$FAILED"
[ "$FAILED" -eq 0 ] || exit 1
exit 0
