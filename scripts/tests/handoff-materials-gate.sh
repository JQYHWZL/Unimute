#!/usr/bin/env bash
# 交接材料闸（scripts/guards/check-handoff-materials.py）的正反判据。全部用合成树，不碰真仓、不跑 gradle。
#
# 为什么要有这一条：闸本身没有执行者就等于不存在。2026-12-20 这一天里 `handoffs/` 从 87 个文件清到 0，
# 而「清到 0」是一个会被下一次 `git add -A` 推翻的状态——所以判据必须两个方向都钉住：
#   正向（必须放行）：一棵干净的树；名字里带 handoffs 的普通文档；冻结历史记录里的旧路径字符串。
#   反向（必须拦住）：`handoffs/` 下任何文件、`reports/` 下任何文件、工作树里残留的未跟踪文件、
#                    以及任何受跟踪文件里指向 `handoffs/<名字>.<扩展>` 的引用。
set -uo pipefail

# python 与 bash 对路径的写法不一样：本机（Windows + MSYS）`pwd` 给 `/c/...`，python 读成相对路径。
winpath() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi
}

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
GUARD=$(winpath "$REPO/scripts/guards/check-handoff-materials.py")
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0
CASES=0


pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

# 造一棵最小树：$1 = 目录名。树里永远有一份正常的 docs/ 与 src/。
make_tree() {
    local dir="$WORK/$1"
    mkdir -p "$dir/docs" "$dir/src"
    printf '# 文档\n' > "$dir/docs/note.md"
    printf 'class Main {}\n' > "$dir/src/Main.java"
    printf '%s' "$dir"
}

run_tree() {
    python "$GUARD" --root "$(winpath "$1")" 2>&1
}

CASES=$((CASES + 1))
# 1) 正向：干净的树里没有这两个目录，也没有引用
T=$(make_tree clean)
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 0 ] && grep -q 'HANDOFF_MATERIALS ok' <<< "$OUT"; then
    pass "ok-clean-tree：两个目录都不在的树放行"
else
    fail "ok-clean-tree：干净的树被拦（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 2) 反向：往 handoffs/ 里放一份表
T=$(make_tree dump-handoffs)
mkdir -p "$T/handoffs"
printf 'CLASS x\n' > "$T/handoffs/shim-surface-gaps.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=forbidden-dir path=handoffs/shim-surface-gaps.tsv' <<< "$OUT"; then
    pass "block-handoffs-file：handoffs/ 下放一份表 → 拦住并点出路径"
else
    fail "block-handoffs-file：handoffs/ 下的表被放过（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 3) 反向：往 reports/ 里放一份一次性报告
T=$(make_tree dump-reports)
mkdir -p "$T/reports"
printf '# 报告\n' > "$T/reports/UNIM-999.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=forbidden-dir path=reports/UNIM-999.md' <<< "$OUT"; then
    pass "block-reports-file：reports/ 下放一份报告 → 拦住"
else
    fail "block-reports-file：reports/ 下的报告被放过（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 4) 正向反例：文档**名字**里带 handoffs，但不是那个目录 → 必须放行。
#    这条是「禁目录、不是禁名字」的证明：否则下一个 `docs/handoffs-notes.md` 会被误拦，人就学会绕开闸。
T=$(make_tree doc-name-only)
printf '# 交接材料的去向\n' > "$T/docs/handoffs-notes.md"
printf '# 另一份\n' > "$T/docs/reports-notes.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 0 ]; then
    pass "ok-name-only：docs/handoffs-notes.md 这种名字不红（禁的是目录本身）"
else
    fail "ok-name-only：名字里带 handoffs 的正常文档被误拦（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 5) 反向：文件搬走了，引用还指着旧路径
T=$(make_tree stale-ref)
printf '见 `handoffs/shim-surface-gaps.tsv`。\n' > "$T/docs/note.md"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=stale-reference path=docs/note.md:1 token=handoffs/shim-surface-gaps.tsv' <<< "$OUT"; then
    pass "block-stale-reference：指向搬走的文件的引用 → 拦住并点出行号"
else
    fail "block-stale-reference：悬空引用被放过（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 6) 反向：目录还在、文件未跟踪（下一次 git add -A 就会带进来）
T=$(make_tree leftover-dir)
mkdir -p "$T/handoffs"
printf 'x\n' > "$T/handoffs/leftover.tsv"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 1 ] && grep -q 'kind=forbidden-dir path=handoffs/leftover.tsv' <<< "$OUT"; then
    pass "block-leftover：工作树里残留的 handoffs/ 文件 → 拦住"
else
    fail "block-leftover：残留文件被放过（rc=$RC）: $OUT"
fi

CASES=$((CASES + 1))
# 7) 正向：冻结历史记录里的旧路径是「记录历史」，不是「指向今天」
T=$(make_tree frozen-history)
mkdir -p "$T/contracts" "$T/records"
printf '{"reason": "批 334：handoffs/shim-surface-gaps.tsv 删 1 行增 1 行"}\n' > "$T/contracts/frozen-chain.json"
printf '{"evidence": ["handoffs/attribution-gate-20261213.md 三档判据表"]}\n' > "$T/records/decision-1901.json"
OUT=$(run_tree "$T"); RC=$?
if [ "$RC" -eq 0 ]; then
    pass "ok-frozen-history：contracts/** 与 records/** 里的历史路径不红（改它就是改历史）"
else
    fail "ok-frozen-history：冻结历史被拦（rc=$RC）: $OUT"
fi

echo "HANDOFF_MATERIALS_GATE cases=$CASES failed=$FAILED"
[ "$FAILED" -eq 0 ] || exit 1
exit 0
