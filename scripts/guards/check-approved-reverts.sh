#!/usr/bin/env bash
# 回退检测器：PR 把上游（batch/next）已有的改动**顶回旧版**时，必须逐路径记账。
#
# 为什么删除闸抓不到：`a992c86a3` 没删文件，只是把内容退回旧版，一次 36 个路径从 main 消失。
# 取数必须与**上游两点 diff**（`<上游> HEAD`），不能用 `merge-base..HEAD`——那些路径在后者里
# 根本不出现（内容没变，是上游变了），所以按 merge-base 取的判据一条都命中不了。
#
# 判据：对 `<上游> HEAD` 里 **M** 的每个路径，若 `blob(HEAD,path)` 等于该路径在
# `<merge-base>..<上游>` 里**某个更早提交**上的 blob → 就是「把上游的改动顶回旧版」。
# 纯删除（D）归删除闸，这里不双报。
#
# 白名单：`REVERTS: <路径> — <理由>`，没声明就红、有声明就放，且生效时**逐行列出**。
#
# 退出码：0 无未记账回退；1 有；2 用法错或取不到基准。
set -euo pipefail

UPSTREAM_REF="${UPSTREAM_REF:-origin/batch/next}"
FALLBACK_REF="${FALLBACK_REF:-origin/main}"
HEAD_REF="${HEAD_REF:-HEAD}"
PR_BODY="${PR_BODY:-}"
BODY_FILE=""
MARKER="REVERTS:"
USAGE="用法: check-approved-reverts.sh [--upstream <ref>] [--head <ref>] [--body-file <文件>]"

while [ $# -gt 0 ]; do
    case "$1" in
        --upstream) UPSTREAM_REF=$2; shift 2 ;;
        --head) HEAD_REF=$2; shift 2 ;;
        --body-file) BODY_FILE=$2; shift 2 ;;
        -h|--help) echo "$USAGE"; exit 0 ;;
        *) echo "未知参数: $1" >&2; echo "$USAGE" >&2; exit 2 ;;
    esac
done

if [ -n "$BODY_FILE" ]; then
    [ -f "$BODY_FILE" ] || { echo "PR 正文文件不存在: $BODY_FILE" >&2; exit 2; }
    PR_BODY="$(cat "$BODY_FILE")"
fi

git rev-parse --git-dir >/dev/null 2>&1 || { echo "不在 git 仓库里" >&2; exit 2; }

UPSTREAM=""
for candidate in "$UPSTREAM_REF" "$FALLBACK_REF"; do
    if git rev-parse --verify --quiet "$candidate" >/dev/null 2>&1; then
        UPSTREAM=$candidate
        [ "$candidate" = "$UPSTREAM_REF" ] || echo "REVERT_GATE_NOTE ${UPSTREAM_REF} 取不到，退回 ${candidate}"
        break
    fi
done
[ -n "$UPSTREAM" ] || { echo "REVERT_GATE_FAILED kind=upstream-unresolved tried=${UPSTREAM_REF},${FALLBACK_REF}"; exit 2; }

MERGE_BASE=$(git merge-base "$UPSTREAM" "$HEAD_REF" 2>/dev/null) || {
    echo "REVERT_GATE_FAILED kind=merge-base-unresolved upstream=${UPSTREAM} head=${HEAD_REF}"; exit 2; }

blob_of() { git rev-parse --verify --quiet "$1:$2" 2>/dev/null || true; }

UNACKED=()
ACKED=()
while IFS=$'\t' read -r status path; do
    [ -n "$path" ] || continue
    [ "$status" = "M" ] || continue

    pr_blob=$(blob_of "$HEAD_REF" "$path")
    [ -n "$pr_blob" ] || continue

    mapfile -t upstream_commits < <(git rev-list --reverse "${MERGE_BASE}..${UPSTREAM}" -- "$path" 2>/dev/null || true)
    [ "${#upstream_commits[@]}" -gt 0 ] || continue

    # 分叉点本身也算「上游更早的版本」：分支停在分叉点时，PR 的内容就等于那一版。
    matched_older=""
    if [ "$pr_blob" = "$(blob_of "$MERGE_BASE" "$path")" ]; then
        matched_older=$MERGE_BASE
    fi
    if [ -z "$matched_older" ]; then
        for commit in "${upstream_commits[@]}"; do
            if [ "$(blob_of "$commit" "$path")" = "$pr_blob" ]; then
                matched_older=$commit
                break
            fi
        done
    fi
    [ -n "$matched_older" ] || continue

    culprits=$(git log --oneline "${MERGE_BASE}..${UPSTREAM}" -- "$path" 2>/dev/null | head -n 1 || true)
    entry="${path} | 被顶掉的上游提交: ${culprits:-<查不到>} | 顶回到 ${matched_older:0:8} 的 blob (实际 ${pr_blob:0:8})"

    if grep -Fq "$MARKER" <<<"$PR_BODY" && grep -F "$path" <<<"$PR_BODY"; then
        ACKED+=("$entry")
    else
        UNACKED+=("$entry")
    fi
done < <(git diff --name-status "$UPSTREAM" "$HEAD_REF" -- . 2>/dev/null || true)

if [ ${#ACKED[@]} -gt 0 ]; then
    echo "REVERT_GATE acked=${#ACKED[@]} 以下回退已声明（${MARKER}）："
    for entry in "${ACKED[@]}"; do
        echo "  - ${entry}"
    done
fi

if [ ${#UNACKED[@]} -eq 0 ]; then
    echo "REVERT_GATE ok unacked=0 acked=${#ACKED[@]} 上游=${UPSTREAM} merge-base=${MERGE_BASE:0:8}"
    exit 0
fi

echo "REVERT_GATE FAILED unacked=${#UNACKED[@]} acked=${#ACKED[@]}"
echo "下列路径把 ${UPSTREAM} 上已合入的改动顶回了旧版，PR 正文里没有对应的 \`${MARKER} <路径> — <理由>\`："
for entry in "${UNACKED[@]}"; do
    echo "  - ${entry}"
done
cat <<'HINT'
每条补齐一行即可，例如：
  REVERTS: src/main/java/dev/unimute/x/Foo.java — 该改动被证明是回归，退回上一版等重做
没声明就退回，读的人分不出「有意撤销」和「把分支基于旧树重推」。
HINT
exit 1
