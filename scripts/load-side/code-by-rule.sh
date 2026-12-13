#!/usr/bin/env bash
# 装载面缺口按「码 × 规则」聚合：把逐条 detail 变成一行一个 `code<TAB>rule<TAB>count`。
#
# 为什么要这一步：装载面的逐条明细只在逐件日志里（不进 artifact），于是「哪一族最大」只能靠人猜。
# 实测代价：`CLIENT_UNMAPPED` 3790 行 / `EVENT_UNMAPPED` 557 行这两条谁先做，只能靠感觉；
# 按规则拆开之后才能挑「加了就能真落地」的那一块（判据：规则编号 + 该规则不依赖服务端/玩家实例）。
#
# 口径（写死在下面，改口径就是改判据）：
#   * 只数**带码**的明细行：`code=<TOKEN>`（绑定/注册面）与 `[<TOKEN>]`（`LoadReport.abandonedLines()`
#     的渲染）都算；没有码的行不进统计、也不参与自检——它们不是缺口（入口点未派发等）。
#   * 规则编号取该行里第一个形如 `EV001` / `CR001` / `CM001` 的记号（2–3 个大写字母 + 3 位数字）；
#     没有规则编号的行归 `rule=-`，**不丢**。
#   * 只按行计数，不做任何跨行推断：同一行出现两个规则编号时只取第一个，这是有意的（一行一条明细）。
#
# 自检：`code-by-rule.tsv` 的 count 之和 == 带码明细行总数；不等就 exit 3（聚合时漏行是最坏的失败——
# 报表会安静地少一截，而读者只会以为缺口变少了）。
#
# 用法：
#   bash scripts/load-side/code-by-rule.sh [--logs <dir>] [--out <tsv>] [--top <n>]
#   <logs dir> 里放逐件的 *.stdout 与 *.detail.txt（后者是探针 `--out` 落的逐条明细；
#   两种都读，因为「带码明细」只会出现在明细文件里）。
# 产出：<tsv>（code<TAB>rule<TAB>count，按 count 降序、再按 code/rule 升序保证确定性）+ stdout 打前 N 行。
set -uo pipefail

LOGS="build/load-side/logs"
OUT_FILE="build/load-side/code-by-rule.tsv"
TOP=10

fail() { echo "CODE_BY_RULE_FAILED kind=$1 $2" >&2; exit 3; }

while [ $# -gt 0 ]; do
  case "$1" in
    --logs) [ $# -ge 2 ] || fail usage "missing-value-for=--logs"; LOGS=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || fail usage "missing-value-for=--out"; OUT_FILE=$2; shift 2 ;;
    --top) [ $# -ge 2 ] || fail usage "missing-value-for=--top"; TOP=$2; shift 2 ;;
    -h|--help) sed -n '2,/^set -uo/p' "${BASH_SOURCE[0]}" | sed -e 's/^# \{0,1\}//' -e '/^set -uo/d'; exit 2 ;;
    *) fail usage "unknown-argument=$1" ;;
  esac
done

[ -d "$LOGS" ] || fail no-logs "目录不存在：$LOGS（装载面逐件日志没跑出来时就是这个形态，记「没跑起来」而不是「没有缺口」）"

mkdir -p "$(dirname "$OUT_FILE")" || fail out-dir "建不出输出目录：$(dirname "$OUT_FILE")"

# 逐行抽 code 与 rule。`-a` 是必须的：日志里混着非 UTF-8 的旧行，grep 不加 -a 会把整份当二进制跳过。
# 带码行：两种书写算同一种事实（`code=X` 与 `[X]`）。
CODED_PATTERN='code=[A-Za-z0-9_]+|\[[A-Z][A-Z0-9_]{2,}\]|^host-gap +[A-Z][A-Z0-9_]{2,} '
# 分输入源各数一次：两股输入都要可见（只报总数时，「某源为空」会被读成「没有缺口」）。
stdout_lines=$(grep -ahaE "$CODED_PATTERN" "$LOGS"/*.stdout 2>/dev/null | wc -l | tr -d ' ')
detail_lines=$(grep -ahaE "$CODED_PATTERN" "$LOGS"/*.detail.txt 2>/dev/null | wc -l | tr -d ' ')
stdout_files=$(ls "$LOGS"/*.stdout 2>/dev/null | wc -l | tr -d ' ')
detail_files=$(ls "$LOGS"/*.detail.txt 2>/dev/null | wc -l | tr -d ' ')
coded_lines=$((stdout_lines + detail_lines))

# 聚合：先按 (code, rule) 计数，再排序。awk 只认 `code=` 之后的第一个记号，不猜别的字段位置。
agg=$(grep -ahaE "$CODED_PATTERN" "$LOGS"/*.stdout "$LOGS"/*.detail.txt 2>/dev/null \
  | awk '
      {
        code = "";
        if (match($0, /code=[A-Za-z0-9_]+/)) {
          code = substr($0, RSTART + 5, RLENGTH - 5);
        } else if (match($0, /^host-gap +[A-Z][A-Z0-9_]{2,} /)) {
          code = substr($0, RSTART, RLENGTH);
          sub(/^host-gap +/, "", code);
          sub(/ +$/, "", code);
        } else if (match($0, /\[[A-Z][A-Z0-9_]{2,}\]/)) {
          # `LoadReport.abandonedLines()` 的渲染是 `… [CLIENT_UNMAPPED]：…`，码在方括号里。
          code = substr($0, RSTART + 1, RLENGTH - 2);
        }
        if (code == "") { next }            # 没有码的行不进统计（它们不是缺口）
        rule = "-";
        if (match($0, /[A-Z][A-Z][A-Z]?[0-9][0-9][0-9]/)) {
          rule = substr($0, RSTART, RLENGTH);
        }
        key = code "\t" rule;
        seen[key] = seen[key] + 1;
      }
      END {
        for (k in seen) { printf "%s\t%d\n", k, seen[k] }
      }
    ')

# 排序：count 降序 → code 升序 → rule 升序（确定性：同一输入两次输出同一份）。
{
  printf 'code\trule\tcount\n'
  printf '%s\n' "$agg" | sed '/^$/d' \
    | sort -t "$(printf '\t')" -k1,1 -k2,2 \
    | sort -t "$(printf '\t')" -k3,3nr -s
} > "$OUT_FILE" || fail write "写不出 $OUT_FILE"

lines=$(($(wc -l < "$OUT_FILE" | tr -d ' ') - 1))
counted=$(awk -F'\t' 'NR>1 { s += $3 } END { print s + 0 }' "$OUT_FILE")

echo "CODE_BY_RULE tsv=$OUT_FILE rows=$lines stdout_lines=$stdout_lines detail_lines=$detail_lines total=$coded_lines counted=$counted stdout_files=$stdout_files detail_files=$detail_files logs=$LOGS"

# 自检：聚合总数必须等于带码明细行数。不等 = 有行没被聚合进去（可能是 code 取值形态变了），
# 不许带着它继续——报表少一截比报表红更贵。
# 输入源为空要说出来：有文件却一行都没认出来，等于「读不到」而不是「没有」。
if [ "$stdout_files" -gt 0 ] && [ "$stdout_lines" -eq 0 ]; then
  echo "CODE_BY_RULE_EMPTY_SOURCE source=stdout files=$stdout_files detail_files=$detail_files detail_lines=$detail_lines"
fi
if [ "$detail_files" -gt 0 ] && [ "$detail_lines" -eq 0 ]; then
  echo "CODE_BY_RULE_EMPTY_SOURCE source=detail files=$detail_files stdout_files=$stdout_files stdout_lines=$stdout_lines"
fi
if [ "$coded_lines" != "$counted" ]; then
  fail self-check "coded-lines=$coded_lines counted=$counted（聚合漏行：要么 code= 的形态变了，要么日志被截断）"
fi

echo "code-by-rule（前 $TOP，按 count 降序）："
head -n "$((TOP + 1))" "$OUT_FILE" | tail -n +2 | while IFS="$(printf '\t')" read -r c r n; do
  printf '  %-28s %-8s %s\n' "$c" "$r" "$n"
done
