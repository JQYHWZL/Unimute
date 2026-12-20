#!/usr/bin/env bash
# 交接材料闸：`handoffs/` 与 `reports/` 不许再当工作目录用。
#
# 背景（2026-12-20，UNIM-285）：`handoffs/` 里积了 87 个文件、`reports/` 5 个，全是一次性读表、
# 日志摘要、按提交的读数（`two-face-reading-<sha>.md`）、临时清单。读者打开仓库看到的是内部工作区，
# 而且里面带**过期结论**（旧 dist 的分布、旧 head 的通过率）——留在源码树里比没有更糟。
#
# 判据（两个方向都做，不留「从未触发过」的那一条）：
#   1. `handoffs/`（除本册 `handoffs/README.md`）与 `reports/` 下的每个受跟踪文件，都必须在登记册里有一行；
#   2. 登记册的每一行都必须指向一个**存在**的受跟踪文件（登记册过期同样是误导）；
#   3. 同一路径登记两次 → 红；
#   4. `handoffs/*-<sha>.md` 与 `reports/*.md` 这类一次性材料，登记行的「谁在用」栏必须点名一个
#      **仓内存在的文件**（CI 读、测试断言、脚本读、发布说明引用都算）——只写「历史存档」不算。
#      这就是「确实需要入库的例子必须登记一行谁在用」的机器判据。
#
# 用法：
#   bash scripts/guards/check-handoff-materials.sh            # 判当前树
#   bash scripts/guards/check-handoff-materials.sh --root DIR # 判别的树（夹具用）
#   bash scripts/guards/check-handoff-materials.sh --index P  # 指定登记册
#
# 退出码：0 全过；1 有未登记/过期/无消费者的条目；2 用法错或环境不对。
set -uo pipefail

ROOT=""
INDEX=""

usage() { sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'; }

while [ $# -gt 0 ]; do
    case "$1" in
        --root) ROOT="${2:-}"; shift 2 ;;
        --index) INDEX="${2:-}"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "未知参数: $1" >&2; exit 2 ;;
    esac
done

if [ -z "$ROOT" ]; then
    ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
fi
if [ ! -d "$ROOT" ]; then
    echo "根目录不存在: $ROOT" >&2
    exit 2
fi
ROOT="$(cd "$ROOT" && pwd)"
if [ -z "$INDEX" ]; then
    INDEX="$ROOT/handoffs/README.md"
fi

if [ ! -f "$INDEX" ]; then
    echo "HANDOFF_MATERIALS FAIL kind=no-index path=handoffs/README.md"
    echo "HANDOFF_MATERIALS 登记册缺失：handoffs/ 与 reports/ 的入库材料必须逐条登记（谁在用）" >&2
    exit 1
fi

# 受跟踪文件清单：在 git 仓里按索引取，否则退回 find（夹具会造一个纯目录）。
list_files() {
    local top
    if top="$(git -C "$ROOT" rev-parse --show-toplevel 2>/dev/null)"; then
        if [ "$(cd "$top" && pwd)" = "$ROOT" ]; then
            git -C "$ROOT" ls-files -- "$@"
            return 0
        fi
    fi
    ( cd "$ROOT" && find "$@" -type f 2>/dev/null | sort )
}

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

list_files handoffs reports > "$work/files"

# 登记册行：`| \`path\` | 谁在用 | 说明 |`，只认第一个单元格以反引号开头且含斜杠的行。
# 正文里其它表格不是登记行（第一格不以反引号路径开头的都不算）。
awk -F'|' '
    /^\| *`/ {
        path = $2; who = $3;
        gsub(/`/, "", path);
        gsub(/^[ \t]+|[ \t]+$/, "", path);
        gsub(/^[ \t]+|[ \t]+$/, "", who);
        if (path ~ /\//) { printf "%s\t%s\n", path, who }
    }' "$INDEX" > "$work/rows"

cut -f1 "$work/rows" > "$work/paths"

file_count="$(grep -c . "$work/files" || true)"
row_count="$(grep -c . "$work/rows" || true)"

if [ "$row_count" -eq 0 ]; then
    echo "HANDOFF_MATERIALS FAIL kind=empty-index path=handoffs/README.md"
    echo "HANDOFF_MATERIALS 登记册里没有一行可解析的条目（期望 | \`路径\` | 谁在用 | 说明 |）" >&2
    exit 1
fi

# 纯 bash 判定：这台设备上每次 fork 要 ~0.5–1 秒，闸不该把时间花在起进程上。
is_one_off() {
    case "$1" in
        reports/*.md) return 0 ;;
    esac
    [[ "$1" =~ ^handoffs/[^/]+-[0-9a-f]{7,40}\.md$ ]]
}

# 「谁在用」栏里有没有一个真实存在的仓内文件。取形如 xxx.ext 的候选，逐个看它在不在。
cell_names_existing_file() {
    local cell="$1" cand
    for cand in $(printf '%s' "$cell" \
        | grep -oE '[A-Za-z0-9_][A-Za-z0-9_./-]*\.(java|sh|py|yml|yaml|md|json|tsv|txt|properties|gradle|xml|toml)' \
        | sort -u); do
        if [ -f "$ROOT/$cand" ]; then
            return 0
        fi
    done
    return 1
}

declare -A tracked=()
while IFS= read -r line; do
    [ -n "$line" ] && tracked["$line"]=1
done < "$work/files"

failed=0
fail() {
    echo "HANDOFF_MATERIALS FAIL kind=$1 path=$2 ${3:-}"
    failed=$((failed + 1))
}

# 判据 1：受跟踪但没登记（本册自身除外）
while IFS= read -r file; do
    [ -n "$file" ] || continue
    [ "$file" = "handoffs/README.md" ] && continue
    if is_one_off "$file"; then
        fail "one-off-material" "$file" "detail=按提交读数/reports 默认不入库；要留就在 handoffs/README.md 登记一行谁在用，否则移到 handoffs-archive"
    else
        fail "unregistered" "$file" "detail=未登记；在 handoffs/README.md 加一行（路径 + 谁在用）或移到 handoffs-archive"
    fi
done <<EOF
$(grep -vxF -f "$work/paths" "$work/files" || true)
EOF

# 判据 3：同一路径登记两次
while IFS= read -r path; do
    [ -n "$path" ] || continue
    fail "duplicate" "$path"
done <<EOF
$(sort "$work/paths" | grep . | uniq -d || true)
EOF

# 判据 2：登记了但树里没有
while IFS= read -r path; do
    [ -n "$path" ] || continue
    fail "stale" "$path" "detail=登记册里有、树里没有；删掉那行或补回文件"
done <<EOF
$(grep -vxF -f "$work/files" "$work/paths" || true)
EOF

# 判据 4：一次性材料的消费者必须是仓内存在的文件
while IFS=$'\t' read -r path who; do
    [ -n "$path" ] || continue
    [ -n "${tracked[$path]:-}" ] || continue
    is_one_off "$path" || continue
    if ! cell_names_existing_file "$who"; then
        fail "no-machine-consumer" "$path" "detail=一次性材料的「谁在用」必须点名仓内存在的文件；只写说明不算"
    fi
done < "$work/rows"

if [ "$failed" -ne 0 ]; then
    echo "HANDOFF_MATERIALS failed=$failed files=$file_count rows=$row_count"
    exit 1
fi

echo "HANDOFF_MATERIALS ok files=$file_count rows=$row_count archive=~/.capy/drive/project-unimute/handoffs-archive"
exit 0
