#!/usr/bin/env bash
# 提交 trailer 闸门的离线用例（放 scripts/tests/**，不进 src/test、不欠重算链）。
#
# 夹具规矩（2026-12-04 实测，写死在这里）：
#   - 提交一律 `git commit-tree <tree> -F <msgfile>` + `git update-ref` 造，**不用 git commit**：
#     这台设备上的 git commit 会自己往正文塞 `Co-authored-by: capy-ai[bot]`，夹具天生带 trailer，
#     「干净提交必须绿」那条会永远红，而红的原因不是被测判据。
#   - 唯一例外是第 9 条：它故意走 `git commit`，因为要覆盖的正是「从未经过共享仓的提交」那条来路。
#   - 路径只在 $HOME 下（/tmp 写入会静默丢），不用 `git -C`，一律 `cd` 子 shell。
#
# 两个输入面互斥由用例钉死：
#   --render 面只喂夹具仓（不读日志）：把一份「本可判 OK」的日志当 rev 喂进去，判决只能来自 git 对象
#            （2026-12-23 起 base 非 sha 会退化成全历史扫描，所以那一档的结局是「按全历史判」，不是 exit 2）。
#   --check  面只喂日志（不造提交、不跑 git）：在 GIT_DIR 指向不存在路径时仍能从日志重推判决。
#
# 用法：bash scripts/tests/check-commit-trailers.sh [--render|--check]
# 输出末尾一行：CT_TEST passed=<N> failed=<M>
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
SCRIPT="$REPO/scripts/check-commit-trailers.sh"
TRAILER_TEXT='Co-authored-by: capy-ai[bot] <230910855+capy-ai[bot]@users.noreply.github.com>'

GROUP=all
case "${1:-}" in
    --render) GROUP=render ;;
    --check) GROUP=check ;;
    "") ;;
    *) echo "usage: bash scripts/tests/check-commit-trailers.sh [--render|--check]" >&2; exit 2 ;;
esac

command -v git >/dev/null 2>&1 || { echo "找不到 git" >&2; exit 2; }
[ -f "$SCRIPT" ] || { echo "找不到 $SCRIPT" >&2; exit 2; }
REAL_GIT=$(type -P git)
[ -n "$REAL_GIT" ] && [ -x "$REAL_GIT" ] || { echo "找不到 git 的可执行文件（type -P git 为空）" >&2; exit 2; }

PASSED=0
FAILED=0
pass() { echo "PASS  $1"; PASSED=$((PASSED + 1)); }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

WORK=$(mktemp -d "$HOME/ct-trailer.XXXXXX") || { echo "无法在 \$HOME 下建临时目录" >&2; exit 2; }
trap 'rm -rf "$WORK"' EXIT

# ---- 夹具 ----
new_repo() {
    mkdir -p "$1"
    ( cd "$1" && git init -q && git config user.name fixture && git config user.email fixture@example.invalid \
        && git config commit.gpgsign false )
}

# make_commit <repo> <msgfile> [parent] → 打印 sha
make_commit() {
    local repo=$1 msgfile=$2 parent=${3:-}
    cp "$msgfile" "$repo/.commit-msg" || return 1
    (
        cd "$repo" || exit 1
        tree=$(git mktree < /dev/null) || exit 1
        if [ -n "$parent" ]; then
            sha=$(git commit-tree "$tree" -p "$parent" -F .commit-msg) || exit 1
        else
            sha=$(git commit-tree "$tree" -F .commit-msg) || exit 1
        fi
        git update-ref refs/heads/fixture "$sha" || exit 1
        printf '%s\n' "$sha"
    )
}

GATE_OUT=""
GATE_RC=0
run_in() { # run_in <dir> <args...>
    local dir=$1
    shift
    ( cd "$dir" && bash "$SCRIPT" "$@" >"$WORK/.out" 2>/dev/null )
    GATE_RC=$?
    GATE_OUT=$(cat "$WORK/.out")
}

run_in_path() { # run_in_path <dir> <shimdir> <args...>
    local dir=$1 shim=$2
    shift 2
    ( cd "$dir" && PATH="$shim:$PATH" bash "$SCRIPT" "$@" >"$WORK/.out" 2>/dev/null )
    GATE_RC=$?
    GATE_OUT=$(cat "$WORK/.out")
}

run_in_legacy() { # run_in_legacy <dir> <legacyfile> <args...>：把允许清单指到临时文件
    local dir=$1 lf=$2
    shift 2
    ( cd "$dir" && TRAILER_LEGACY_FILE="$lf" bash "$SCRIPT" "$@" >"$WORK/.out" 2>/dev/null )
    GATE_RC=$?
    GATE_OUT=$(cat "$WORK/.out")
}

expect_rc() { if [ "$GATE_RC" -eq "$1" ]; then pass "$2"; else fail "$2 (rc=$GATE_RC want=$1)"; fi; }
expect_has() { if printf '%s\n' "$GATE_OUT" | grep -Fq -- "$1"; then pass "$2"; else fail "$2 (缺: $1)"; fi; }
expect_lacks() { if printf '%s\n' "$GATE_OUT" | grep -Fq -- "$1"; then fail "$2 (多余: $1)"; else pass "$2"; fi; }
count_trailer_lines() { printf '%s\n' "$GATE_OUT" | grep -c '^TRAILER sha=' || true; }

# =====================================================================
# --render 面：只喂夹具仓
# =====================================================================
render_cases() {
    local r a b h c n out1 declared count

    # 1) 干净提交叠在带 trailer 的祖先上：判过。证明只判区间、不扫全历史。
    r="$WORK/case1"; new_repo "$r"
    printf 'ancestor\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m1a"
    printf 'clean commit\n' >"$WORK/m1b"
    a=$(make_commit "$r" "$WORK/m1a")
    b=$(make_commit "$r" "$WORK/m1b" "$a")
    run_in "$r" "$a" "$b"
    expect_rc 0 "1 干净提交叠在带 trailer 的祖先上：判过"
    expect_has "range=${a}..${b} commits=1 trailers=0 legacy=0 result=OK" "1 区间只算 1 条（祖先的 trailer 不在区间内）"
    expect_lacks "line=${TRAILER_TEXT}" "1 祖先那行没有被点名"

    # 2) 命中：点名 sha 与原文
    r="$WORK/case2"; new_repo "$r"
    printf 'base\n' >"$WORK/m2a"
    printf 'title\n\nbody line\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m2b"
    a=$(make_commit "$r" "$WORK/m2a")
    h=$(make_commit "$r" "$WORK/m2b" "$a")
    run_in "$r" "$a" "$h"
    expect_rc 1 "2 带 trailer 的提交：命中，退出 1"
    expect_has "TRAILER sha=${h} line=${TRAILER_TEXT}" "2 命中行点名 sha 与原文一字不差"
    expect_has "range=${a}..${h} commits=1 trailers=1 legacy=0 result=FAIL" "2 摘要行条数对得上"

    # 3) Co-Authored-By: 大小写变体也命中
    r="$WORK/case3"; new_repo "$r"
    printf 'base\n' >"$WORK/m3a"
    printf 'title\n\nCo-Authored-By: capy-ai[bot] <230910855+capy-ai[bot]@users.noreply.github.com>\n' >"$WORK/m3b"
    a=$(make_commit "$r" "$WORK/m3a")
    h=$(make_commit "$r" "$WORK/m3b" "$a")
    run_in "$r" "$a" "$h"
    expect_rc 1 "3 Co-Authored-By: 大写变体：命中"
    expect_has "line=Co-Authored-By: capy-ai[bot] <230910855+capy-ai[bot]@users.noreply.github.com>" "3 变体原文照印"

    # 4) 非 capy-ai 的 co-author 放行
    r="$WORK/case4"; new_repo "$r"
    printf 'base\n' >"$WORK/m4a"
    printf 'title\n\nCo-authored-by: Some One <someone@example.invalid>\n' >"$WORK/m4b"
    a=$(make_commit "$r" "$WORK/m4a")
    h=$(make_commit "$r" "$WORK/m4b" "$a")
    run_in "$r" "$a" "$h"
    expect_rc 0 "4 非 capy-ai 的 co-author：放行"
    expect_has "trailers=0 legacy=0 result=OK" "4 摘要记 0 条"

    # 5) 三提交命中两条：条数对得上；且两次运行逐行一致
    #    区间里必须真有 **三条**：base 是 a 的父，a 干净，b/c 各带一条，
    #    所以 a..c 只有两条而 base..c 才是三条——这里判的是 base..c。
    r="$WORK/case5"; new_repo "$r"
    printf 'base\n' >"$WORK/m5base"
    printf 'c0\n' >"$WORK/m5a"
    printf 'c1\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m5b"
    printf 'c2\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m5c"
    base=$(make_commit "$r" "$WORK/m5base")
    a=$(make_commit "$r" "$WORK/m5a" "$base")
    b=$(make_commit "$r" "$WORK/m5b" "$a")
    c=$(make_commit "$r" "$WORK/m5c" "$b")
    run_in "$r" "$base" "$c"
    expect_rc 1 "5 三提交命中两条：退出 1"
    expect_has "commits=3 trailers=2 legacy=0 result=FAIL" "5 摘要记 commits=3 trailers=2"
    expect_has "TRAILER sha=${b} line=${TRAILER_TEXT}" "5 点名第一条命中的 sha"
    expect_has "TRAILER sha=${c} line=${TRAILER_TEXT}" "5 点名第二条命中的 sha"
    n=$(count_trailer_lines)
    if [ "$n" -eq 2 ]; then pass "5 恰好两行 TRAILER（不合并）"; else fail "5 TRAILER 行数=$n want=2"; fi
    out1=$GATE_OUT
    run_in "$r" "$base" "$c"
    if [ "$GATE_OUT" = "$out1" ]; then pass "5 两次运行逐行 diff 为空"; else fail "5 两次运行不一致"; fi

    # 6) ROOT 单提交：命中一条 / 干净一条，range=ROOT..
    r="$WORK/case6"; new_repo "$r"
    printf 'base\n' >"$WORK/m6a"
    printf 'hit\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m6b"
    a=$(make_commit "$r" "$WORK/m6a")
    h=$(make_commit "$r" "$WORK/m6b" "$a")
    run_in "$r" ROOT "$h"
    expect_rc 1 "6 ROOT 单提交命中：退出 1"
    expect_has "range=ROOT..${h} commits=1 trailers=1 legacy=0 result=FAIL" "6 ROOT 命中照实写 range=ROOT.."
    run_in "$r" ROOT "$a"
    expect_rc 0 "6 ROOT 单提交干净：判过"
    expect_has "range=ROOT..${a} commits=1 trailers=0 legacy=0 result=OK" "6 ROOT 干净照实写 range=ROOT.."

    # 7) 五种 kind= 判不了，逐条：exit 2 + kind + release=none
    r="$WORK/case7"; new_repo "$r"
    printf 'base\n' >"$WORK/m7a"
    printf 'clean\n' >"$WORK/m7b"
    a=$(make_commit "$r" "$WORK/m7a")
    b=$(make_commit "$r" "$WORK/m7b" "$a")

    run_in "$r"
    expect_rc 2 "7 usage（0 参数）：没判成"
    expect_has "kind=usage" "7 usage 带码"
    expect_has "release=none" "7 usage 带 release=none"
    run_in "$r" "$a"
    expect_rc 2 "7 usage（1 参数）：没判成"
    run_in "$r" "$a" "$b" extra
    expect_rc 2 "7 usage（3 参数）：没判成"

    # base 全零（新分支 push 的 before）＝「没有前一段」，不是「没判成」：
    # 2026-12-23 起它和「sha 已被重写掉」同档——声明 base-unresolved，然后按**全历史**判。
    zeros="0000000000000000000000000000000000000000"
    run_in "$r" "$zeros" "$b"
    expect_rc 0 "7 base 全零：退化成全历史扫描并判过（历史干净）"
    expect_has "kind=base-unresolved base=${zeros} fallback=full-history" "7 base 全零声明 base-unresolved"
    expect_has "range=FULL..${b} commits=2 trailers=0 legacy=0 result=OK" "7 全历史条数照实写"
    # head 解析不到则真的判不了：没有 head 就没有可扫的对象，这一档仍是 exit 2。
    run_in "$r" "$a" "ffffffffffffffffffffffffffffffffffffffff"
    expect_rc 2 "7 rev-unresolved（head 全 f）：没判成"

    run_in "$r" "$b" "$b"
    expect_rc 2 "7 range-empty（base==head）：没判成，不记 0"
    expect_has "kind=range-empty" "7 range-empty 带码"

    mkdir -p "$WORK/shim-revlist"
    cat >"$WORK/shim-revlist/git" <<SHIM
#!/usr/bin/env bash
[ "\${1:-}" = "rev-list" ] && exit 1
exec "$REAL_GIT" "\$@"
SHIM
    chmod +x "$WORK/shim-revlist/git"
    run_in_path "$r" "$WORK/shim-revlist" "$a" "$b"
    expect_rc 2 "7 rev-list-failed：没判成"
    expect_has "kind=rev-list-failed" "7 rev-list-failed 带码"

    mkdir -p "$WORK/shim-log"
    cat >"$WORK/shim-log/git" <<SHIM
#!/usr/bin/env bash
[ "\${1:-}" = "log" ] && exit 1
exec "$REAL_GIT" "\$@"
SHIM
    chmod +x "$WORK/shim-log/git"
    run_in_path "$r" "$WORK/shim-log" "$a" "$b"
    expect_rc 2 "7 log-failed：没判成"
    expect_has "kind=log-failed" "7 log-failed 带码"

    # 8) 反面对照：判据放宽成「任何 co-author」后，第 4 条必须变红
    r="$WORK/case4"
    h=$( cd "$r" && git rev-parse refs/heads/fixture )
    a=$( cd "$r" && git rev-parse refs/heads/fixture^ )
    local mut="$WORK/mutated.sh"
    sed "s/^TRAILER_SUBJECT_RE=.*/TRAILER_SUBJECT_RE=''/" "$SCRIPT" >"$mut"
    if grep -Fq "TRAILER_SUBJECT_RE=''" "$mut"; then
        pass "8 变异确实落地（判据被改成空串）"
    else
        fail "8 变异没落地，反面对照无效"
    fi
    ( cd "$r" && bash "$mut" "$a" "$h" >"$WORK/.out" 2>/dev/null )
    GATE_RC=$?
    GATE_OUT=$(cat "$WORK/.out")
    expect_rc 1 "8 反面对照：放宽后非 capy-ai 的 co-author 被命中（第 4 条变红）"

    # 9) 从未经过共享仓的提交：新仓里用 git commit 造、带 trailer，喂 base..head 必须命中并点名
    r="$WORK/case9"
    mkdir -p "$r"
    ( cd "$r" && git init -q && git config user.name fixture && git config user.email fixture@example.invalid )
    printf 'one\n' >"$r/file.txt"
    printf 'base commit\n' >"$WORK/m9a"
    cp "$WORK/m9a" "$r/.commit-msg"
    ( cd "$r" && git add file.txt && git commit -q -F .commit-msg )
    a=$( cd "$r" && git rev-parse HEAD )
    printf 'two\n' >"$r/file.txt"
    printf 'head commit\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m9b"
    cp "$WORK/m9b" "$r/.commit-msg"
    ( cd "$r" && git add file.txt && git commit -q -F .commit-msg )
    h=$( cd "$r" && git rev-parse HEAD )
    run_in "$r" "$a" "$h"
    expect_rc 1 "9 新仓里 git commit 造出的带 trailer 提交：命中"
    expect_has "TRAILER sha=${h} line=${TRAILER_TEXT}" "9 点名 sha 与原文"
    expect_has "commits=1" "9 只判区间内那一条"
    declared=$(printf '%s\n' "$GATE_OUT" | sed -n 's/.*trailers=\([0-9]*\).*/\1/p' | tail -1)
    count=$(count_trailer_lines)
    if [ -n "$declared" ] && [ "$declared" -ge 1 ] && [ "$declared" -eq "$count" ]; then
        pass "9 摘要条数等于实际命中行数（declared=$declared）"
    else
        fail "9 摘要条数=$declared 实际=$count（这台设备的 git commit 可能多注入一份，两者仍须相等）"
    fi

    # 10) 起点解析不到（filter-branch 重写后 GitHub 事件的 before 就是这个形态）：
    #     不许判成「没判成」，也不许据此写绿——声明一次，然后对全历史扫，伪造的 trailer 必须被抓到。
    r="$WORK/case10"; new_repo "$r"
    printf 'old ancestor\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m10a"
    printf 'later clean commit\n' >"$WORK/m10b"
    a=$(make_commit "$r" "$WORK/m10a")
    h=$(make_commit "$r" "$WORK/m10b" "$a")
    gone="0a141d648c074f8bcad8eea9f1f7dc8a649759f4"
    run_in "$r" "$gone" "$h"
    expect_rc 1 "10 起点不存在：仍抓到历史里的伪造 trailer（退出 1）"
    expect_has "TRAILER_CHECK kind=base-unresolved base=${gone} fallback=full-history" "10 显式声明退化到全历史"
    expect_has "TRAILER sha=${a} line=${TRAILER_TEXT}" "10 点名祖先那条（区间扫描本来会漏掉它）"
    expect_has "range=FULL..${h} " "10 摘要行写清是全历史，不是伪造成区间"

    # 11) 起点解析不到 + 历史干净：放行，且条数是全量（不是 0 条蒙过去的绿）
    r="$WORK/case11"; new_repo "$r"
    printf 'one\n' >"$WORK/m11a"
    printf 'two\n' >"$WORK/m11b"
    a=$(make_commit "$r" "$WORK/m11a")
    h=$(make_commit "$r" "$WORK/m11b" "$a")
    run_in "$r" "$gone" "$h"
    expect_rc 0 "11 起点不存在但历史干净：放行"
    expect_has "range=FULL..${h} commits=2 trailers=0 legacy=0 result=OK" "11 条数是全量 2 条（干净的绿不是 0 条蒙的）"
    expect_has "kind=base-unresolved" "11 仍然声明了退化（绿也要说清凭哪一段判的）"


    # 12) 历史残留清单（docs/legacy-trailers.md 的机器可读段）：精确匹配的提交只点名、不判红。
    #     2026-12-23 主导者裁定：先不改写历史，那 7 条既成事实不再重复报警，其余照旧红。
    r="$WORK/case12"; new_repo "$r"
    printf 'clean base\n' >"$WORK/m12a"
    a=$(make_commit "$r" "$WORK/m12a")
    printf 'legacy head\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m12b"
    h=$(make_commit "$r" "$WORK/m12b" "$a")
    printf '<!-- legacy-trailers:begin -->\n%s 2026-12-22 fixture\n<!-- legacy-trailers:end -->\n' "$h" >"$WORK/legacy.md"
    run_in_legacy "$r" "$WORK/legacy.md" "$a" "$h"
    expect_rc 0 "12 清单里点名的提交：只点名不判红"
    expect_has "TRAILER_CHECK kind=legacy-trailer sha=${h}" "12 印出 kind=legacy-trailer 与 sha"
    expect_has "trailers=0 legacy=1 result=OK" "12 摘要把 legacy 单独计数（trailers 为 0）"
    expect_lacks "TRAILER sha=${h}" "12 没有把它算成普通命中"

    # 13) 同一份清单下，**别的**提交命中尾注仍然红——清单是精准豁免，不是关掉判据
    r="$WORK/case13"; new_repo "$r"
    printf 'clean base\n' >"$WORK/m13a"
    a=$(make_commit "$r" "$WORK/m13a")
    printf 'unlisted head\n\n%s\n' "$TRAILER_TEXT" >"$WORK/m13b"
    h=$(make_commit "$r" "$WORK/m13b" "$a")
    run_in_legacy "$r" "$WORK/legacy.md" "$a" "$h"
    expect_rc 1 "13 不在清单里的提交仍红（清单不能当万能豁免）"
    expect_has "TRAILER sha=${h}" "13 点名它、不带 legacy 前缀"

    # 14) 清单不在场：说出来，但不改变判据（有尾注照旧红）
    run_in_legacy "$r" "$WORK/no-such-legacy.md" "$a" "$h"
    expect_rc 1 "14 清单缺席时尾注照旧红"
    expect_has "LEGACY_TRAILERS absent=1" "14 清单缺席被说出来（不静默）"

    # 输入面互斥（render 侧）：把一份「本可判 OK」的日志当 rev 喂进 --render。
    # 2026-12-23 起 base 解析不到会退化成「全历史扫描」（见用例 10/11），所以这里的判决不再是 exit 2，
    # 但互斥这件事仍然要钉死：判决必须来自 git 对象，**不是**从那份日志里读出来的。
    # case1 的全历史里恰好有一条带 trailer 的祖先，所以正确结局是「命中祖先那条」，而不是日志里那个 OK。
    printf 'TRAILER_CHECK range=a..b commits=1 trailers=0 result=OK\n' >"$WORK/looks-like-ok.log"
    run_in "$WORK/case1" --render "$WORK/looks-like-ok.log" "$( cd "$WORK/case1" && git rev-parse refs/heads/fixture )"
    expect_rc 1 "R-excl 日志当 rev 喂 --render：判决来自 git 对象（命中 case1 的祖先），不是日志里的 OK"
    expect_has "kind=base-unresolved" "R-excl 把「不是 sha」声明成 base-unresolved"
    expect_lacks "range=a..b" "R-excl 没有把日志里的区间照抄进判决"
}

# =====================================================================
# --check 面：只喂日志，不造提交、不跑 git
# =====================================================================
check_cases() {
    local log

    log="$WORK/log-ok.txt"
    printf 'TRAILER_CHECK range=a..b commits=3 trailers=0 result=OK\n' >"$log"
    run_in "$WORK" --check "$log"
    expect_rc 0 "C1 干净日志：--check 判过"
    expect_has "TRAILER_VERIFY result=OK" "C1 从日志重推 OK"

    log="$WORK/log-fail.txt"
    {
        printf 'TRAILER sha=1111111111111111111111111111111111111111 line=%s\n' "$TRAILER_TEXT"
        printf 'TRAILER sha=2222222222222222222222222222222222222222 line=%s\n' "$TRAILER_TEXT"
        printf 'TRAILER_CHECK range=a..c commits=3 trailers=2 result=FAIL\n'
    } >"$log"
    run_in "$WORK" --check "$log"
    expect_rc 1 "C2 命中日志：--check 判红"
    expect_has "TRAILER_VERIFY result=FAIL commits=3 trailers=2" "C2 从日志重推 FAIL 且条数一致"

    log="$WORK/log-kinds.txt"
    printf 'TRAILER_CHECK kind=range-empty range=a..a release=none\n' >"$log"
    run_in "$WORK" --check "$log"
    expect_rc 2 "C3 没判成日志：--check 记没判成"
    expect_has "kind=range-empty" "C3 透出原来的 kind"

    log="$WORK/log-nothing.txt"
    printf 'some unrelated output\n' >"$log"
    run_in "$WORK" --check "$log"
    expect_rc 2 "C4 无判决行：记没跑起来"
    expect_has "kind=no-decision" "C4 明说没有判决行"

    log="$WORK/log-inconsistent.txt"
    {
        printf 'TRAILER sha=1111111111111111111111111111111111111111 line=%s\n' "$TRAILER_TEXT"
        printf 'TRAILER_CHECK range=a..b commits=1 trailers=0 result=OK\n'
    } >"$log"
    run_in "$WORK" --check "$log"
    expect_rc 2 "C5 判决自相矛盾（OK 却有命中行）：记没判成"
    expect_has "kind=decision-inconsistent" "C5 带码"

    run_in "$WORK" --check "$WORK/does-not-exist.log"
    expect_rc 2 "C6 日志不存在：记没判成"
    expect_has "kind=log-unreadable" "C6 带码"

    # 输入面互斥（check 侧）：GIT_DIR 指向不存在的路径、cwd 不是仓，仍能从日志重推
    log="$WORK/log-ok2.txt"
    printf 'TRAILER_CHECK range=a..b commits=1 trailers=0 result=OK\n' >"$log"
    ( cd "$WORK" && GIT_DIR="$WORK/no-such-git-dir" bash "$SCRIPT" --check "$log" >"$WORK/.out" 2>/dev/null )
    GATE_RC=$?
    GATE_OUT=$(cat "$WORK/.out")
    expect_rc 0 "K-excl GIT_DIR 坏掉时 --check 仍判过（不跑 git）"
    expect_has "TRAILER_VERIFY result=OK" "K-excl --check 只认日志"
}

if [ "$GROUP" = all ] || [ "$GROUP" = render ]; then
    render_cases
fi
if [ "$GROUP" = all ] || [ "$GROUP" = check ]; then
    check_cases
fi

echo "CT_TEST passed=${PASSED} failed=${FAILED}"
[ "$FAILED" -eq 0 ]
