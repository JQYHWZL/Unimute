#!/usr/bin/env bash
# 删除闸的两条自测：一条证明「无 ack 必红」，一条证明「有 ack 全绿」。
#
# 为什么必须成对：只验一个方向等于从没验过另一个方向（也许这条闸对任何输入都红，
# 也许对任何输入都绿）。这里两条都在临时仓库里跑真的 check-approved-deletes.sh，不是打桩。
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
GUARD="$HERE/../check-approved-deletes.sh"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

fail() {
    echo "GUARD_SELFTEST FAILED: $1" >&2
    exit 1
}

prepare() {
    local repo="$1"
    mkdir -p "$repo/src/main/java/dev/unimute/x" "$repo/libs" "$repo/handoffs"
    cd "$repo"
    git init -q .
    git config user.email "guard@example.invalid"
    git config user.name "guard selftest"
    printf 'class Foo {}\n' > src/main/java/dev/unimute/x/Foo.java
    printf 'class Keeper {}\n' > src/main/java/dev/unimute/x/Keeper.java
    printf 'table\n' > libs/table.tiny
    printf 'handoff\n' > handoffs/l1.md
    printf 'scratch\n' > build-scratch.txt
    git add -A
    git commit -qm base
    git branch -M main
    git checkout -q -b delete-branch
}

# 受管路径删除 + 无记账 → 必须红，且把缺的路径列出来。
repo="$WORK/case-red"
prepare "$repo"
rm src/main/java/dev/unimute/x/Foo.java libs/table.tiny handoffs/l1.md build-scratch.txt
git add -A
git commit -qm delete

printf '只是正文，没有任何记账\n' > "$WORK/body-empty.md"
if bash "$GUARD" --base main --head delete-branch --body-file "$WORK/body-empty.md" > "$WORK/red.out" 2>&1; then
    cat "$WORK/red.out"
    fail "无 ack 时应当退出 1，实际退出 0"
fi
grep -q "DELETE_GATE FAILED unacked=3" "$WORK/red.out" \
    || fail "应当报出 3 条未记账（src .java / libs / handoffs），实际：$(cat "$WORK/red.out")"
grep -q "src/main/java/dev/unimute/x/Foo.java" "$WORK/red.out" || fail "未点名被删的 .java"
grep -q "libs/table.tiny" "$WORK/red.out" || fail "未点名被删的 libs 资产"
grep -q "handoffs/l1.md" "$WORK/red.out" || fail "未点名被删的 handoff"
if grep -q "build-scratch.txt" "$WORK/red.out"; then
    fail "受管路径之外的删除不该被拦"
fi

# 同一批删除 + 逐路径记账 → 必须绿。
cat > "$WORK/body-acked.md" <<'BODY'
## 这批删了什么
DELETES-APPROVED: src/main/java/dev/unimute/x/Foo.java — 合并进 Keeper，调用点已迁完
DELETES-APPROVED: libs/table.tiny — 换成就地生成，registry 里有登记
DELETES-APPROVED: handoffs/l1.md — 交接内容并入 handoffs/l2.md
BODY
bash "$GUARD" --base main --head delete-branch --body-file "$WORK/body-acked.md" > "$WORK/green.out" 2>&1 \
    || { cat "$WORK/green.out"; fail "有完整记账时应当退出 0"; }
grep -q "DELETE_GATE ok deleted=3" "$WORK/green.out" \
    || fail "记账齐全时应当报 ok deleted=3，实际：$(cat "$WORK/green.out")"

: > "$WORK/body-empty-plain.md"

# 改名不该被拦：git mv 之后旧路径不进 --diff-filter=D。
repo="$WORK/case-rename"
prepare "$repo"
git mv src/main/java/dev/unimute/x/Keeper.java src/main/java/dev/unimute/x/Renamed.java
git commit -qm rename
bash "$GUARD" --base main --head delete-branch --body-file "$WORK/body-empty-plain.md" > "$WORK/rename.out" 2>&1 \
    || { cat "$WORK/rename.out"; fail "纯改名应当退出 0"; }
grep -q "DELETE_GATE ok deleted=0" "$WORK/rename.out" \
    || fail "纯改名应当报 deleted=0，实际：$(cat "$WORK/rename.out")"

# 没有删除时不该被拦（空改动分支）。
if bash "$GUARD" --base main --head main --body-file "$WORK/body-empty-plain.md" > "$WORK/none.out" 2>&1; then
    grep -q "DELETE_GATE ok deleted=0" "$WORK/none.out" || fail "无删除时应报 deleted=0"
else
    cat "$WORK/none.out"
    fail "无删除时应当退出 0"
fi

echo "GUARD_SELFTEST ok red=1 green=1 rename=1 empty=1"
