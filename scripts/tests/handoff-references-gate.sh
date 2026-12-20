#!/usr/bin/env bash
# 交接材料引用闸（scripts/guards/check-handoff-references.py）的正反判据。全部用合成树，不碰真仓。
#
# 为什么要有这一条：清完之后第一次扫，154 个 `handoffs/<名字>.<扩展>` 引用点里 13 个找不到文件。
# 这类错误**不报错**——产品 javadoc 指向一份不存在的证据，读起来和指向一份存在的证据一模一样。
# 闸要成立，必须证明它抓手的两头都对：
#   正向（必须放行）：引用点指向真文件；反引号外的写路径与合成名字；
#   反向（必须拦住）：引用断了、债过期了、债已经还了。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
GATE="$REPO/scripts/guards/check-handoff-references.py"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

# 逐条**真跑**一遍再选：这台设备上 `python3` 解析到 Windows Store 的存根，`command -v` 说有、
# 执行却退 49（夹具第一版就栽在这，七条全红）。判据只能看「它能不能跑」，不能看它在不在 PATH 里。
python_bin() {
    local candidate
    for candidate in python3 python; do
        if "$candidate" -c 'import sys; sys.exit(0)' >/dev/null 2>&1; then
            echo "$candidate"
            return 0
        fi
    done
    echo python
}
PY=$(python_bin)

# run_gate <dir> —— 回显闸的输出；调用方用 `OUT=$(run_gate …); RC=$?` 取退出码。
# 别在函数里赋值 RC：`$( … )` 是子 shell，函数里的赋值到不了调用方。
# Windows 上的 python 是原生的，不认 MSYS 的 `/c/...` 与 `/tmp/...`：两位都得转成原生路径，
# 否则七条用例会一起红在「can't open file C:\c\Users…」上——那是环境，不是判据。
native() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

run_gate() {
    "$PY" "$(native "$GATE")" --root "$(native "$1")" 2>&1
}

new_tree() {
    local dir="$WORK/$1"
    mkdir -p "$dir/handoffs" "$dir/docs" "$dir/scripts/guards"
    printf '%s' "$dir"
}

# 1) 正向：反引号里的引用指向真文件
T=$(new_tree ok-resolved)
printf '# 真文件\n' > "$T/handoffs/real.md"
printf '见 `handoffs/real.md`。\n' > "$T/docs/note.md"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 0 ] && grep -q 'HANDOFF_REFS ok' <<< "$OUT"; then
    pass "ok-resolved：引用指向真文件，放行"
else
    fail "ok-resolved：真引用被判红（rc=$RC）: $OUT"
fi

# 2) 反向：引用断了（就是议题要的那条反例）
T=$(new_tree block-broken)
printf '见 `handoffs/nope.md`。\n' > "$T/docs/note.md"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=missing path=handoffs/nope.md' <<< "$OUT"; then
    pass "block-broken-reference：真引用断了 → 拦住并点出路径与引用方"
else
    fail "block-broken-reference：断引用被放过（rc=$RC）: $OUT"
fi

# 3) 正向：反引号外的写路径与合成名字都不算引用
T=$(new_tree ok-not-a-reference)
printf 'printf handoff > handoffs/l1.md\n' > "$T/scripts/guards/tests-fixture.sh"
printf 'ap.add_argument("--out", default="handoffs/x.tsv")\n' > "$T/scripts/some_tool.py"
printf 'a = "handoffs/whatever.md"\n' > "$T/docs/data.py"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 0 ]; then
    pass "ok-not-a-reference：--out 缺省与夹具合成名字不判红"
else
    fail "ok-not-a-reference：写路径/合成名字被当成引用（rc=$RC）: $OUT"
fi

# 4) 正向：javadoc 的 {@code} 也认，且指向真文件时放行
T=$(new_tree ok-javadoc)
printf '# 契约\n' > "$T/handoffs/contract.md"
mkdir -p "$T/src/main/java/x"
printf ' * 见 {@code handoffs/contract.md}。\n' > "$T/src/main/java/x/Foo.java"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 0 ]; then
    pass "ok-javadoc：{@code handoffs/…} 指向真文件时放行"
else
    fail "ok-javadoc：javadoc 真引用被判红（rc=$RC）: $OUT"
fi

# 5) 反向：债已经还了（文件收回来了）——那一行必须销掉
T=$(new_tree block-debt-resolved)
printf '# 回来了\n' > "$T/handoffs/back.md"
printf '见 `handoffs/back.md`。\n' > "$T/docs/note.md"
printf 'handoffs/back.md\tL5\t夹具：已经收回来的债\n' > "$T/scripts/guards/handoff-reference-debt.tsv"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=debt-resolved path=handoffs/back.md' <<< "$OUT"; then
    pass "block-debt-resolved：债还了却不销账 → 拦住"
else
    fail "block-debt-resolved：已还的债被当成免死金牌（rc=$RC）: $OUT"
fi

# 6) 反向：债没有任何引用（过期账）
T=$(new_tree block-debt-stale)
printf '没有任何引用。\n' > "$T/docs/note.md"
printf 'handoffs/orphan.md\tL5\t夹具：没人引用的债\n' > "$T/scripts/guards/handoff-reference-debt.tsv"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=debt-stale path=handoffs/orphan.md' <<< "$OUT"; then
    pass "block-debt-stale：没有人再引用它 → 拦住"
else
    fail "block-debt-stale：过期债被放过（rc=$RC）: $OUT"
fi

# 7) 债登记且确实还在被引用 → 放行，并打出 DEBT 行（是债，不是通过）
T=$(new_tree ok-debt-live)
printf '见 `handoffs/ghost.md`。\n' > "$T/docs/note.md"
printf 'handoffs/ghost.md\tL5\t夹具：名字处处不存在，引用方属于 L5\n' > "$T/scripts/guards/handoff-reference-debt.tsv"
OUT=$(run_gate "$T"); RC=$?
if [ "$RC" -eq 0 ] && grep -q 'HANDOFF_REFS DEBT name=handoffs/ghost.md owner=L5' <<< "$OUT"; then
    pass "ok-debt-live：登记了的债放行，但打出 DEBT 行（不是静默通过）"
else
    fail "ok-debt-live：登记了的债没被认（rc=$RC）: $OUT"
fi

echo "HANDOFF_REFS_GATE cases=7 failed=$FAILED"
[ "$FAILED" -eq 0 ] || exit 1
exit 0
