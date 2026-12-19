#!/usr/bin/env bash
# 回退检测器四态自测：①旧树重推必红并点名上游提交 ②有 REVERTS: 声明放行并列出
# ③正常前进的改动不误伤 ④纯删除不双报。
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
GUARD="$HERE/../check-approved-reverts.sh"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

fail() { echo "REVERT_GATE_SELFTEST FAILED: $1" >&2; exit 1; }

# 局面：upstream 在分叉之后把 Upstream.java 改到 v2；feature 从分叉点出发。
# feature 若把该文件写回 v1（= 分叉点版本 = 上游更早的版本），就是「顶回旧版」。
setup() {
    local repo="$1"
    mkdir -p "$repo/src"
    cd "$repo"
    git init -q .
    git config user.email "guard@example.invalid"
    git config user.name "guard selftest"
    printf 'v1\n' > src/Upstream.java
    printf 'v1\n' > src/Normal.java
    git add -A && git commit -qm "base: v1"
    git branch -M upstream
    git checkout -q -b feature
    git checkout -q upstream
    printf 'v2-upstream\n' > src/Upstream.java
    printf 'v2-upstream\n' > src/Normal.java
    git commit -qam "upstream: v1 -> v2（两件）"
    git checkout -q feature
    # 分叉点（merge-base）是「base: v1」那笔
}

# ---------- ① 旧树重推：把上游的两处改动都顶回 v1 → 必红 ----------
setup "$WORK/red"
# 分支停在分叉点、上游已走到 v2：**不需要任何提交**，`<上游> HEAD` 的两点 diff 里
# 这两件就已经是「分支内容 = 上游更早的版本」。这就是「基于旧树重推」的形状。
printf '正文无记账\n' > "$WORK/empty.md"
if bash "$GUARD" --upstream upstream --head HEAD --body-file "$WORK/empty.md" > "$WORK/red.out" 2>&1; then
    cat "$WORK/red.out"; fail "旧树重推应当退出 1，实际 0"
fi
grep -q "REVERT_GATE FAILED unacked=2" "$WORK/red.out" || fail "应报 unacked=2，实际：$(cat "$WORK/red.out")"
grep -q "src/Upstream.java" "$WORK/red.out" || fail "必须点名被顶回的路径"
grep -q "upstream: v1 -> v2（两件）" "$WORK/red.out" || fail "必须点名被顶掉的上游提交"

# ---------- ② 同一局面 + REVERTS: 声明 → 放行并逐行列出 ----------
cat > "$WORK/acked.md" <<'BODY'
REVERTS: src/Upstream.java — 该改动被证明是回归，退回上一版等重做
REVERTS: src/Normal.java — 同上，两件一起退
BODY
bash "$GUARD" --upstream upstream --head HEAD --body-file "$WORK/acked.md" > "$WORK/acked.out" 2>&1 \
    || { cat "$WORK/acked.out"; fail "有声明时应当退出 0"; }
grep -q "REVERT_GATE ok unacked=0 acked=2" "$WORK/acked.out" || fail "有声明应报 acked=2，实际：$(cat "$WORK/acked.out")"
grep -q "被顶掉的上游提交:" "$WORK/acked.out" || fail "白名单生效必须逐行列出谁撤了什么"

# ---------- ③ 正常前进（内容既非分叉点、也非上游旧版）→ 不误伤 ----------
setup "$WORK/normal"
# 正常前进的分支：上游那两处改动都在（所以它们不该被当回退），只多一处自己的新改动。
printf 'v2-upstream\n' > src/Upstream.java
printf 'v3-feature\n' > src/Normal.java
git commit -qam "feature: 跟上上游 + 自己再改一版"
bash "$GUARD" --upstream upstream --head HEAD --body-file "$WORK/empty.md" > "$WORK/normal.out" 2>&1 \
    || { cat "$WORK/normal.out"; fail "正常改动不应当被拦"; }
grep -q "REVERT_GATE ok unacked=0" "$WORK/normal.out" || fail "正常改动应 unacked=0，实际：$(cat "$WORK/normal.out")"

# ---------- ④ 纯删除不双报（归删除闸） ----------
setup "$WORK/del"
# 先跟上上游（否则未跟上的那一件会被正确地判成回退），再删掉一件：
# 这样唯一与上游不同的就是一次纯删除，归删除闸，回退闸不该双报。
printf 'v2-upstream\n' > src/Upstream.java
git rm -q src/Normal.java
git commit -qam "feature: 跟上上游 + 删掉 Normal.java"
bash "$GUARD" --upstream upstream --head HEAD --body-file "$WORK/empty.md" > "$WORK/del.out" 2>&1 \
    || { cat "$WORK/del.out"; fail "纯删除不应当被回退闸拦"; }
grep -q "REVERT_GATE ok unacked=0" "$WORK/del.out" || fail "纯删除应 unacked=0，实际：$(cat "$WORK/del.out")"

echo "REVERT_GATE_SELFTEST ok unacked=2 acked=2 normal=1 delete-no-double=1"
