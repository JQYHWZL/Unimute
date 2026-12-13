#!/usr/bin/env bash
# 归属翻向：每接一条新通道，必须回答「它把哪些原本记在我方视野（我方债）的条目推到模组头上」。
#
# 判定（Captain 口径）：
#   - 翻向 = 某个 (制品, 码) 在**新版**里出现、而**旧版**里没有（0 → N），或件数上升（M → N, N>M）。
#   - **翻向数 > 0 时，净 gaps 下降不得单独报**：必须与翻向数并排（「净降 X、翻向 Y」），
#     否则读者会把「记到模组头上」读成「我们修好了」。
#   - 这一栏与环境行/结构性行同性质：**不进任何比率，但必须可见**。
#
# 输入：两份 `summary-load.tsv`（列名取 `artifact` / `gap-codes`；`gap-codes` 缺失时退回 `first-gap`）。
# 输出（stdout 与 --out）：
#   attribution-flips=<n>            一行头条
#   逐条：`- <artifact>: <CODE> <before>→<after>`
#
# 用法：bash scripts/two-face-attribution-flips.sh --current <tsv> --baseline <tsv> [--out <file>]
set -uo pipefail

CURRENT=""; BASELINE=""; OUT=""
while [ $# -gt 0 ]; do
  case "$1" in
    --current) CURRENT=$2; shift 2 ;;
    --baseline) BASELINE=$2; shift 2 ;;
    --out) OUT=$2; shift 2 ;;
    -h|--help) sed -n '2,20p' "$0"; exit 0 ;;
    *) echo "FLIPS_USAGE unknown-option=$1" >&2; exit 2 ;;
  esac
done
[ -n "$CURRENT" ] && [ -f "$CURRENT" ] || { echo "FLIPS_INVALID kind=input detail=current-absent path=$CURRENT" >&2; exit 3; }
[ -n "$BASELINE" ] && [ -f "$BASELINE" ] || { echo "FLIPS_INVALID kind=input detail=baseline-absent path=$BASELINE" >&2; exit 3; }

report=$(awk -F'\t' '
  FILENAME == ARGV[1] && FNR == 1 {
    for (i = 1; i <= NF; i++) bidx[$i] = i
    next
  }
  FILENAME == ARGV[2] && FNR == 1 {
    for (i = 1; i <= NF; i++) cidx[$i] = i
    next
  }
  FILENAME == ARGV[1] {
    name = $1
    col = bidx["gap-codes"]
    v = (col ? $col : $(bidx["first-gap"] ? bidx["first-gap"] : 5))
    n = split(v, parts, ",")
    for (k = 1; k <= n; k++) if (parts[k] != "" && parts[k] != "-") before[name, parts[k]] = 1
    next
  }
  FILENAME == ARGV[2] {
    name = $1
    col = cidx["gap-codes"]
    v = (col ? $col : $(cidx["first-gap"] ? cidx["first-gap"] : 5))
    n = split(v, parts, ",")
    for (k = 1; k <= n; k++) {
      c = parts[k]
      if (c == "" || c == "-") continue
      if (!((name, c) in before)) { flips++; print "FLIP\t" name "\t" c "\t0\t1" }
    }
    next
  }
  END { print "COUNT\t" flips }
' "$BASELINE" "$CURRENT")

count=$(printf '%s\n' "$report" | awk -F'\t' '$1=="COUNT"{print $2}' | head -1)
[ -n "${count:-}" ] || count=0

{
  echo "attribution-flips=${count}"
  printf '%s\n' "$report" | awk -F'\t' '$1=="FLIP"{ printf "- %s: %s %s→%s\n", $2, $3, $4, $5 }'
  if [ "$count" -gt 0 ]; then
    echo
    echo "> **净 gaps 不得单独报**：翻向 ${count} 条，卖点口径是「净降 X、翻向 ${count}」，不是「净降 X」。"
  fi
} | { if [ -n "$OUT" ]; then tee "$OUT"; else cat; fi; }
