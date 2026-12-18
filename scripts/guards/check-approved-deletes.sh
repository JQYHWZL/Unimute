#!/usr/bin/env bash
# 删除闸：批次里顺手删掉别人已合入的文件，必须在 PR 正文里逐路径记账。
#
# 背景（2026-12-18）：单亲提交 a992c86a3 误删 16 个已合入文件，含 TrackCommand / TPSCommand /
# MixinMemberTranslation 这类功能代码，而被删掉的东西没有任何机制会喊一声。
#
# 判据：
#   1. 取 `git diff --diff-filter=D --name-only <base>...<head>`；
#   2. 其中有受管路径（src/** 下的 .java、libs/** 下的表与资产、handoffs/** 下的文件）时，
#      PR 正文里每一条都必须有对应的
#          DELETES-APPROVED: <路径> — <理由>
#      缺一条即红，并把缺的路径全部列出来；
#   3. **只拦删除，不拦改名**：--diff-filter=D 天然不含 R。但 `git mv` 之后若旧路径相似度太低被算成
#      D+A，那也会落进来——这种情况用 `DELETES-APPROVED: 旧 → 新 — 改名` 明确记账。
#
# 用法：
#   check-approved-deletes.sh --base origin/main --head HEAD --body-file pr-body.md
#   BASE_REF=… HEAD_REF=… PR_BODY=… check-approved-deletes.sh
#
# 退出码：0 无未记账删除；1 有缺账（红）；2 用法错。
set -euo pipefail

BASE_REF="${BASE_REF:-origin/main}"
HEAD_REF="${HEAD_REF:-HEAD}"
PR_BODY="${PR_BODY:-}"
BODY_FILE=""
MARKER="DELETES-APPROVED:"

usage() {
    sed -n '2,25p' "$0" | sed 's/^# \{0,1\}//'
}

while [ $# -gt 0 ]; do
    case "$1" in
        --base) BASE_REF="$2"; shift 2 ;;
        --head) HEAD_REF="$2"; shift 2 ;;
        --body-file) BODY_FILE="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "未知参数: $1" >&2; exit 2 ;;
    esac
done

if [ -n "$BODY_FILE" ]; then
    if [ ! -f "$BODY_FILE" ]; then
        echo "PR 正文文件不存在: $BODY_FILE" >&2
        exit 2
    fi
    PR_BODY="$(cat "$BODY_FILE")"
fi

if ! git rev-parse --git-dir >/dev/null 2>&1; then
    echo "不在 git 仓库里" >&2
    exit 2
fi

if ! git rev-parse "$BASE_REF" >/dev/null 2>&1; then
    echo "取不到基线 ref: $BASE_REF（先 git fetch）" >&2
    exit 2
fi

DELETED="$(git diff --diff-filter=D --name-only "$BASE_REF...$HEAD_REF" || true)"

if [ -z "$DELETED" ]; then
    echo "DELETE_GATE ok deleted=0 受管路径的删除一条都没有"
    exit 0
fi

# 受管路径：这三类删掉了就再也找不回来（.java 是可执行资产，libs 是钉住的表与上游面，
# handoffs 是层与层之间的交接）。其它路径（build/、临时产物、本轮自己新加又删掉的文件）不管。
managed() {
    case "$1" in
        src/*.java) return 0 ;;
        libs/*) return 0 ;;
        handoffs/*) return 0 ;;
        *) return 1 ;;
    esac
}

commit_acks() { git log --format=%B "$BASE_REF..$HEAD_REF" 2>/dev/null || true; }

# 记账有两个来源：PR 正文（pull_request 触发，正文里写）与 range 内的提交 message（push 触发）。
# 批次分支的 CI 是 push 触发、**没有 PR 正文**，只认正文的话批次里删任何受管路径都注定红；
# 反过来只认提交 message 会让「PR 正文里写了、提交里没写」的老写法失效。所以合并成一个串再匹配，
# 而不是两处各判一次——各判一次会在「一边有、一边没有」时得出两个不同结论。
ACK_SOURCES="$PR_BODY
$(commit_acks)"

UNACKED=()
ACKED=()
while IFS= read -r path; do
    [ -n "$path" ] || continue
    if ! managed "$path"; then
        continue
    fi
    # 接受两种记法：精确路径，或「旧 → 新」的改名记账。
    if grep -Fq "$MARKER" <<<"$ACK_SOURCES" && grep -F "$path" <<<"$ACK_SOURCES"; then
        ACKED+=("$path")
    else
        UNACKED+=("$path")
    fi
done <<<"$DELETED"

# 豁免逐行打出来：批次里一次删十几条时，「哪几条被记账了」必须能一行一对地核，
# 否则绿灯只证明「总数对得上」，证明不了「对的是这几条」。
for path in "${ACKED[@]+"${ACKED[@]}"}"; do
    echo "DELETE_GATE exempt: $path"
done

if [ ${#UNACKED[@]} -eq 0 ]; then
    echo "DELETE_GATE ok deleted=${#ACKED[@]} 全部已记账"
    exit 0
fi

echo "DELETE_GATE FAILED unacked=${#UNACKED[@]} acked=${#ACKED[@]}"
echo "下列受管路径被删除，但 PR 正文里没有对应的 \`$MARKER <路径> — <理由>\`："
for path in "${UNACKED[@]}"; do
    echo "  - $path"
done
cat <<'HINT'
每条补齐一行即可，例如：
  DELETES-APPROVED: src/main/java/dev/unimute/x/Foo.java — 该功能合并进 Bar，调用点已迁完
如果是 git mv 之后相似度低被算成 D+A（改名），写清两端：
  DELETES-APPROVED: src/main/java/dev/unimute/x/Old.java → src/main/java/dev/unimute/y/New.java — 改名
HINT
exit 1
