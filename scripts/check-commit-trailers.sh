#!/usr/bin/env bash
# 提交正文 trailer 闸门（**服务端**）。只判调用方给的区间，不扫全历史。
#
# 为什么必须有这一道，而不是靠本地钩子（2026-12-04 实测）：
#   1. 这台设备上的 `git commit` **自己会往正文末尾加** `Co-authored-by: capy-ai[bot] <…>`；
#      临时仓里一个钩子都没有，照样被注入。
#   2. `git commit-tree` 不走钩子，`gh pr merge` 的 merge commit 在 GitHub 侧生成。
#   3. 共享仓 `.git/hooks/commit-msg` 做的是**剥离**，只在共享仓里生效。
#   ⇒ 「本地钩子」这道防线在两条路上同时不成立，署名在共享仓之外一定会进历史。
#
# 入口（两个输入面互斥：一个只读 git 对象，一个只读日志文本）：
#   bash scripts/check-commit-trailers.sh <base-sha|ROOT> <head-sha>              # 闸门 = --render
#   bash scripts/check-commit-trailers.sh --render <base-sha|ROOT> <head-sha>     # 只读 git 对象
#   bash scripts/check-commit-trailers.sh --check <日志>                          # 只读日志，不跑 git
#
# git 面（--render / 裸区间）三态退出：
#   0 判过，区间内无该 trailer → TRAILER_CHECK range=… commits=N trailers=0 result=OK
#   1 判过，命中               → 逐条 TRAILER sha=… line=<原文>，末行 … result=FAIL
#   2 没判成                  → TRAILER_CHECK kind=<四种之一> … release=none
#        kind=usage           参数个数/子命令不对
#        kind=rev-unresolved  head 解析不到一个 commit（**浅 clone 里 head 不可见也走到这一档**）
#        kind=range-empty     base 与 head 之间零提交（零提交与「干净」在字节上一样，分不清就不许写绿）
#        kind=rev-list-failed `git rev-list` 自己失败（环境坏，不是判据红）
#        kind=log-failed      某个提交的正文取不出来（环境坏，不是判据红）
#
# `commits=N` 在浅 clone 里是**下界**，不是全量。本 clone 实测（2026-12-04）：
# `git rev-parse --is-shallow-repository` = **true**，graft 点在 `b3f3c451`
# （first-parent 只到 `1f884ea3 Initial commit`，此刻在 main 上量到 789 条）。
# 所以别拿这个数当分母，也别拿它跟另一份清单比总数——换一棵完整的树才谈得上全量。
# 同理，`fetch-depth` 不够时 base 不在对象库里，判区间前会打印
# `TRAILER_CHECK kind=base-unresolved base=<sha> fallback=full-history`，然后对**全部历史**扫一遍
# 并按 0/1 判（2026-12-23 改，ci run 51351901317 的 `before=0a141d648…` 被 filter-branch 改写掉）。
# 区间只是全历史的子集，所以这条退化比区间扫描更严：起点没了不许静默跳过，也不许据此写绿。
#
# 日志面（--check）三态退出：从**日志文本**重新推同一个判决，不碰 git。
#   0/1 与日志里的 TRAILER_CHECK 判决一致；2 = 日志里没有可用判决（没跑起来）或判决自相矛盾。
#   kind=log-unreadable | no-decision | decision-inconsistent
#
# 历史残留：`docs/legacy-trailers.md` 机器可读段里点名的提交，命中时印
# `TRAILER_CHECK kind=legacy-trailer sha=…` 并计入摘要的 `legacy=N`，**不计入 trailers、不导致失败**；
# 其余任何提交命中尾注仍然红（2026-12-23 主导者裁定：先不改写历史，见该文件开头的三条理由）。
#
# 判据只有一处（TRAILER_SUBJECT_RE）。反面对照用例把它改成空串——那等于「任何 co-author」，
# 第 4 条（非 capy-ai 的 co-author 放行）必须因此变红，证明它不是一条恒真断言。
set -uo pipefail

TRAILER_SUBJECT_RE='capy-ai'
TRAILER_KEY_RE='^co-authored-by[[:space:]]*:'

usage() {
    echo "TRAILER_CHECK kind=usage release=none"
    {
        echo "usage:"
        echo "  bash scripts/check-commit-trailers.sh <base-sha|ROOT> <head-sha>"
        echo "  bash scripts/check-commit-trailers.sh --render <base-sha|ROOT> <head-sha>"
        echo "  bash scripts/check-commit-trailers.sh --check <log>"
    } >&2
    exit 2
}

# 没判成：一条带码输出，然后退出 2。detail 允许为空。
fail_kind() {
    local kind=$1
    shift
    local detail=""
    if [ "$#" -gt 0 ]; then
        detail=" $*"
    fi
    echo "TRAILER_CHECK kind=${kind}${detail} release=none"
    exit 2
}

# ---- 日志面：只读一份日志文本 ----
run_check() {
    local log=$1
    if [ ! -f "$log" ]; then
        echo "TRAILER_VERIFY kind=log-unreadable source=${log} release=none"
        exit 2
    fi

    local summary="" hits=0 line
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in
            TRAILER_CHECK*) summary=$line ;;
            TRAILER\ *) hits=$((hits + 1)) ;;
        esac
    done < "$log"

    if [ -z "$summary" ]; then
        echo "TRAILER_VERIFY kind=no-decision source=${log} release=none"
        exit 2
    fi

    case "$summary" in
        *"kind="*)
            local kind=${summary#*kind=}
            kind=${kind%% *}
            echo "TRAILER_VERIFY kind=${kind} source=${log} release=none"
            exit 2
            ;;
    esac

    local result=${summary#*result=}
    local commits=${summary#*commits=}
    local declared=${summary#*trailers=}
    if [ "$result" = "$summary" ] || [ "$commits" = "$summary" ] || [ "$declared" = "$summary" ]; then
        echo "TRAILER_VERIFY kind=decision-inconsistent source=${log} release=none"
        exit 2
    fi
    result=${result%% *}
    commits=${commits%% *}
    declared=${declared%% *}
    case "$commits" in ''|*[!0-9]*) commits=invalid ;; esac
    case "$declared" in ''|*[!0-9]*) declared=invalid ;; esac
    if [ "$commits" = invalid ] || [ "$declared" = invalid ]; then
        echo "TRAILER_VERIFY kind=decision-inconsistent source=${log} release=none"
        exit 2
    fi

    case "$result" in
        OK)
            if [ "$declared" -eq 0 ] && [ "$hits" -eq 0 ]; then
                echo "TRAILER_VERIFY result=OK commits=${commits} trailers=0 source=${log}"
                exit 0
            fi
            ;;
        FAIL)
            if [ "$declared" -gt 0 ] && [ "$declared" -eq "$hits" ]; then
                echo "TRAILER_VERIFY result=FAIL commits=${commits} trailers=${declared} source=${log}"
                exit 1
            fi
            ;;
    esac

    echo "TRAILER_VERIFY kind=decision-inconsistent source=${log} release=none"
    exit 2
}

# ---- 历史残留尾注的允许清单 ----
# 为什么要有一份清单：2026-12-23 主导者裁定「先不改写历史」——main 的历史里还留着 7 条
# `Co-authored-by: capy-ai`（那次 filter-branch 没覆盖到），而改写历史每次都要重算冻结链边界。
# 所以闸门对这 7 个 sha **精确匹配**时只点名、不判红（`kind=legacy-trailer`），其余任何提交照旧红。
# 清单的唯一来源是 `docs/legacy-trailers.md` 的机器可读段（`<!-- legacy-trailers:begin -->` 到
# `<!-- legacy-trailers:end -->` 之间，每行第一个 40 位 sha）——不许在这里再写一份字面量列表。
# `TRAILER_LEGACY_FILE` 存在只为让用例能在临时仓里喂一份清单；默认值就是生产路径。
declare -A LEGACY_TRAILERS=()
load_legacy_trailers() {
    local file=${TRAILER_LEGACY_FILE:-docs/legacy-trailers.md} line in_block=0 sha
    if [ ! -f "$file" ]; then
        # 不在场要说出来（临时仓夹具里正常），但不判红：清单缺席不等于「有尾注也放行」。
        echo "LEGACY_TRAILERS absent=1 path=${file}"
        return 0
    fi
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in
            *legacy-trailers:begin*) in_block=1; continue ;;
            *legacy-trailers:end*) in_block=0; continue ;;
        esac
        [ "$in_block" = "1" ] || continue
        sha=$(printf '%s\n' "$line" | grep -oE '^[0-9a-f]{40}' || true)
        [ -n "$sha" ] && LEGACY_TRAILERS[$sha]=1
    done < "$file"
}

# ---- git 面：只读 git 对象 ----
run_render() {
    if [ "$#" -ne 2 ]; then
        usage
    fi
    local base=$1 head=$2

    local head_full
    head_full=$(git rev-parse --verify --quiet "${head}^{commit}" 2>/dev/null) || head_full=""
    if [ -z "$head_full" ]; then
        fail_kind rev-unresolved "rev=${head}"
    fi

    local range_label sha_list
    if [ "$base" = "ROOT" ]; then
        # 只判一条：head 自己。照实写 range=ROOT..<head>。
        range_label="ROOT..${head}"
        sha_list=$head_full
    else
        local base_full
        base_full=$(git rev-parse --verify --quiet "${base}^{commit}" 2>/dev/null) || base_full=""
        if [ -z "$base_full" ]; then
            # 起点解析不到 ≠ 历史干净，也 ≠ 没判成。ci run 51351901317（2026-12-23）就是这一档：
            # main 被 filter-branch 重写（清掉 `Co-authored-by: capy-ai[bot]` 尾注）之后，
            # 事件里的 `before=0a141d648…` 已经不在了。此前这里直接 `fail_kind rev-unresolved`（退出 2），
            # 那个红既不像「有尾注」也不像「干净」，读的人只能去猜它到底判没判。
            # 现在先显式声明一次，再对**全部历史**扫：区间是它的子集，所以这比区间扫描更严，不是放宽。
            echo "TRAILER_CHECK kind=base-unresolved base=${base} fallback=full-history"
            range_label="FULL..${head}"
            sha_list=$(git rev-list --no-merges "${head_full}" | LC_ALL=C sort)
            local full_rc=$?
            if [ "$full_rc" -ne 0 ]; then
                fail_kind rev-list-failed "range=${range_label}"
            fi
            if [ -z "$sha_list" ]; then
                fail_kind range-empty "range=${range_label}"
            fi
        else
            range_label="${base}..${head}"
            # 按 sha 排序：`git rev-list` 对同一秒创建的多条提交的次序不保证跨进程稳定，
            # 而判据要求「两次运行逐行 diff 为空」。排序把次序这件事从 git 手里拿走。
            # **只数本分支独有的非合并提交**：`--no-merges` 把「把批次分支合进来」这种
            # 合并提交本身排除掉——它不是本笔写的；被它带进来的历史由下面的区间负责排除。
            sha_list=$(git rev-list --no-merges "${base_full}..${head_full}" | LC_ALL=C sort)
            local range_rc=$?
            if [ "$range_rc" -ne 0 ]; then
                fail_kind rev-list-failed "range=${range_label}"
            fi
            if [ -z "$sha_list" ]; then
                fail_kind range-empty "range=${range_label}"
            fi
        fi
    fi

    # 判据作用在「行」上，但**取正文不必逐提交起一次 git**：2026-12-23 加了「起点解析不到 → 全历史」
    # 这一档之后，逐条 `git log -1` 在本仓 4833 条非合并历史上要几分钟（这一步在 CI 关键路径上，有超时）。
    # 先用同一个 subject 词 `--grep` 预筛一遍——它是行判据的**子句**，所以候选一定是超集，不是放宽——
    # 再只对候选取正文逐行核。正常仓里候选是 0，整档仍然只用两次 git 调用。
    local -A flagged=()
    local candidates="" pre_rc=0
    if [ -n "$TRAILER_SUBJECT_RE" ]; then
        # 预筛词必须**取自同一条判据**：写成字面量 `capy-ai` 会让反面对照（把 subject 改成空串＝任何
        # co-author 都算）在预筛这一步就被放过——ci run 51364025777 正是这样红的一条（用例 8）。
        candidates=$(printf '%s\n' "$sha_list" | git log --no-walk --stdin -i -E --grep="$TRAILER_SUBJECT_RE" --format='%H' 2>/dev/null) || pre_rc=$?
    else
        # subject 判据是空串时「任何 co-author 都算」，预筛没有可用词——直接全量候选，不许少筛。
        candidates=$sha_list
    fi
    if [ "$pre_rc" -ne 0 ]; then
        # 预筛坏了不等于判不了：退化成「全量候选」再逐条取正文，判据范围只会更大不会更小。
        # 但不许静默——这一行说清「预筛没跑成、按全量走」，否则读日志的人会以为预筛生效过。
        echo "TRAILER_CHECK kind=prefilter-degraded stage=candidates-all range=${range_label}"
        candidates=$sha_list
    fi
    local candidate
    while IFS= read -r candidate; do
        [ -n "$candidate" ] && flagged[$candidate]=1
    done <<< "$candidates"

    load_legacy_trailers
    local commits=0 trailers=0 legacy=0 sha msg tline rc
    while IFS= read -r sha; do
        [ -n "$sha" ] || continue
        commits=$((commits + 1))
        if [ -z "${flagged[$sha]:-}" ]; then
            continue
        fi
        msg=$(git log -1 --format=%B "$sha" 2>/dev/null)
        rc=$?
        if [ "$rc" -ne 0 ]; then
            fail_kind log-failed "sha=${sha}"
        fi
        while IFS= read -r tline; do
            [ -n "$tline" ] || continue
            if [ -n "${LEGACY_TRAILERS[$sha]:-}" ]; then
                # 历史残留：点名看见，但不计入 failures（清单与理由见 docs/legacy-trailers.md）。
                legacy=$((legacy + 1))
                printf 'TRAILER_CHECK kind=legacy-trailer sha=%s line=%s\n' "$sha" "$tline"
                continue
            fi
            trailers=$((trailers + 1))
            printf 'TRAILER sha=%s line=%s\n' "$sha" "$tline"
        done < <(printf '%s\n' "$msg" | grep -Ei "${TRAILER_KEY_RE}.*${TRAILER_SUBJECT_RE}" || true)
    done <<< "$sha_list"

    if [ "$trailers" -eq 0 ]; then
        echo "TRAILER_CHECK range=${range_label} commits=${commits} trailers=0 legacy=${legacy} result=OK"
        exit 0
    fi
    echo "TRAILER_CHECK range=${range_label} commits=${commits} trailers=${trailers} legacy=${legacy} result=FAIL"
    exit 1
}

mode=render
case "${1:-}" in
    --render) mode=render; shift ;;
    --check) mode=check; shift ;;
    --*) usage ;;
esac

if [ "$mode" = check ]; then
    if [ "$#" -ne 1 ]; then
        usage
    fi
    run_check "$1"
fi
run_render "$@"
