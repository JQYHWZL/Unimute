#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# `scripts/fqn-collision.py` 的胜者判据自测（不需要 gradle、不需要真实库）。
#
# 为什么要有：这道闸门改完之后，「红」与「绿」的区分不再是打包顺序，而是登记表 + 产物字节。
# 一个判据如果只有绿的那一侧被测过，它从没真正判过类——本文件把**六个方向**都钉住：
#   1) 有交集、无产物证据           → 红（UNPROVEN，默认拒绝）
#   2) 暂存树里是我们那份           → 绿
#   3) 暂存树里是上游那份（A3 形态） → 红（winner=MISMATCH）
#   4) 表里少一行                   → 红（unregistered）
#   5) 声明上游赢、产物里也是上游   → 绿；产物里是我们 → 红
#   6) 表里有、世界不存在的行       → 红（stale）；胜者列写错值 → 退出 2（输入不可用，不当成 0）
#
# 用法：bash scripts/tests/fqn-winners.sh
set -uo pipefail

REPO=$(cd "$(dirname "$0")/../.." && pwd)
GATE=$REPO/scripts/fqn-collision.py   # 下面调用前折成原生路径：本机 python 读不了 /c/… 形态
PYTHON=$(command -v python || command -v python3)
[ -n "${PYTHON:-}" ] || { echo "FAIL 找不到 python"; exit 2; }

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
say() { printf '%s\n' "$*"; }
fail=0

native() { if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi; }

# 造输入：ours（我们的类产物）/ upstream（一个运行期库 jar）/ 两种暂存树。
mkdir -p "$WORK/ours/demo" "$WORK/ours-other/demo"
printf 'ours-A' > "$WORK/ours/demo/A.class"
printf 'ours-B' > "$WORK/ours/demo/B.class"
printf 'other-A' > "$WORK/ours-other/demo/A.class"
printf 'ours-C' > "$WORK/ours/demo/C.class"

"$PYTHON" - "$(native "$WORK")" <<'PY'
import os
import sys
import zipfile
work = sys.argv[1]
with zipfile.ZipFile(os.path.join(work, "lib.jar"), "w") as archive:
    archive.writestr("demo/A.class", b"upstream-A")
    archive.writestr("demo/D.class", b"upstream-D")
with open(os.path.join(work, "libs.tsv"), "w", encoding="utf-8") as handle:
    handle.write("demo:lib:1\t" + os.path.join(work, "lib.jar") + "\n")
PY

registry() {  # $1 = winner for demo/A ; writes a registry
    cat > "$WORK/winners.tsv" <<EOF
# fqn	winner	family	basis	evidence
demo/A	$1	annotation-api	prod-import	docs/example.java:1
demo/B	ours	annotation-api	prod-import	docs/example.java:2
EOF
}

stage_of() {  # $1 = source classes dir, $2 = target
    rm -rf "$2"
    mkdir -p "$2"
    cp -r "$1"/. "$2"/
}

run() {  # $1 = expected exit ; rest = args ; echoes output, sets RC
    out=$("$PYTHON" "$(native "$GATE")" --classes "$(native "$WORK/ours")" --libs "$(native "$WORK/libs.tsv")" \
          --winners "$(native "$WORK/winners.tsv")" "$@" 2>&1)
    RC=$?
    printf '%s\n' "$out"
}

expect() {  # $1 = case name, $2 = expected exit, $3 = needle
    local name=$1 want=$2 needle=$3
    if [ "$RC" -eq "$want" ] && grep -q "$needle" <<< "$out"; then
        say "PASS $name"
    else
        say "FAIL $name（exit=$RC，期望 $want；缺 $needle）"
        fail=1
    fi
}

# 1) 有交集但没有产物证据：登记表说 ours，也没人证明它兑现了 → 红
registry ours
stage_of "$WORK/ours" "$WORK/stage-ours"
run
expect "无产物证据=UNPROVEN" 1 "winner=UNPROVEN"

# 2) 暂存树里是我们那份 → 绿
run --stage "$(native "$WORK/stage-ours")"
expect "暂存树=我们那份=绿" 0 "verdict=OK"

# 3) 暂存树里是上游那份（A3 事故形态：先拷我们的类、后解库） → 红
stage_of "$WORK/ours" "$WORK/stage-upstream"
cp "$WORK/ours-other/demo/A.class" "$WORK/stage-upstream/demo/A.class"
run --stage "$(native "$WORK/stage-upstream")"
expect "暂存树=上游那份=红" 1 "winner=MISMATCH"

# 4) 表里少一行 → 红（未登记）
cat > "$WORK/winners.tsv" <<EOF
demo/B	ours	annotation-api	prod-import	docs/example.java:2
EOF
run --stage "$(native "$WORK/stage-ours")"
expect "少登记一行=unregistered" 1 "unregistered"

# 5) 声明上游赢：产物里是上游 → 绿；是我们 → 红
registry upstream
# 「声明上游赢」时产物里必须真的是**上游那份字节**，不是随便一份别的东西：
# 拿 lib.jar 里解出来的条目当上游那一份，与闸门的判据同源。
rm -rf "$WORK/upstream" && mkdir -p "$WORK/upstream"
(cd "$WORK/upstream" && unzip -o -q "$WORK/lib.jar")
stage_of "$WORK/upstream" "$WORK/stage-declared"
cp "$WORK/ours/demo/B.class" "$WORK/stage-declared/demo/B.class"
run --stage "$(native "$WORK/stage-declared")"
expect "声明上游+产物上游=绿" 0 "verdict=OK"
stage_of "$WORK/ours" "$WORK/stage-ours2"
run --stage "$(native "$WORK/stage-ours2")"
expect "声明上游+产物是我们=红" 1 "winner=MISMATCH"

# 6) 表坏了：胜者列写错值（退出 2，不许当成 0 也不许当成空表）
printf 'demo/A\tus\tannotation-api\tprod-import\tx:1\ndemo/B\tours\tannotation-api\tprod-import\tx:2\n' \
    > "$WORK/winners.tsv"
run --stage "$(native "$WORK/stage-ours2")"
expect "胜者列非法=退出 2" 2 "error=registry-winner"

# 7) 表里有、世界里没有的行 → 红（stale）
registry ours
printf 'demo/GONE\tours\tannotation-api\tshim-island\tgone\n' >> "$WORK/winners.tsv"
run --stage "$(native "$WORK/stage-ours2")"
expect "不存在的行=stale" 1 "stale"

if [ "$fail" -ne 0 ]; then
    say "RESULT FAIL"
    exit 1
fi
say "RESULT OK 8/8"
