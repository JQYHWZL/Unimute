#!/usr/bin/env bash
# 归属翻向（attribution-flips）：接一条新通道后，**它把哪些原本算我方债的条目推到了模组头上**。
#
# 为什么要单列（2026-12-13 项目经理定）：净 gaps 下降本身不是卖点——下降可以来自「我们修好了」，
# 也可以来自「我们把归因挪到了模组那一边」。所以**翻向数 > 0 时，净降不得单独报**，
# 口径必须是「净降 X、翻向 Y」。这一栏与环境行/结构性行同族：不进任何比率，但必须可见。
#
# 判据只用判据面 `summary.tsv` 已有的两列（不新增语义）：
#   `bucket`（归因大类：CAPABILITY_GAP / LOADER_DEFECT = 我方；MOD_DEFECT / MOD_CONFLICT = 模组侧）
#   `gaps`（该件缺口条数）
# 翻向 = ①上一发 bucket 属我方、这一发落到模组侧；②上一发 gaps==0、这一发 >0（新长出缺口）。
#
# 用法：
#   bash scripts/attribution-flips.sh --current <summary.tsv> [--baseline <summary.tsv>]
# 输出（markdown 片段，可直接进报告；末尾一行稳定可解析）：
#   attribution-flips=<n>  （无 --baseline 时为 attribution-flips=UNKNOWN(no-baseline)）
set -uo pipefail

CURRENT=""
BASELINE=""
while [ $# -gt 0 ]; do
    case "$1" in
        --current) [ $# -ge 2 ] || { echo "usage: attribution-flips.sh --current <tsv> [--baseline <tsv>]" >&2; exit 2; }; CURRENT=$2; shift 2 ;;
        --baseline) [ $# -ge 2 ] || { echo "usage: attribution-flips.sh --current <tsv> [--baseline <tsv>]" >&2; exit 2; }; BASELINE=$2; shift 2 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
done
[ -n "$CURRENT" ] || { echo "usage: attribution-flips.sh --current <tsv> [--baseline <tsv>]" >&2; exit 2; }
[ -f "$CURRENT" ] || { echo "ATTRIBUTION_FLIPS_FAILED kind=input detail=current-absent path=$CURRENT" >&2; exit 3; }

echo "#### 归属翻向（attribution-flips，0 权重但必须可见）"
echo

if [ -z "$BASELINE" ] || [ ! -f "$BASELINE" ]; then
    echo "| 项 | 值 |"
    echo "| --- | --- |"
    echo "| attribution-flips | UNKNOWN(no-baseline：未给可比基线，本发只能作单向读数) |"
    echo
    echo "attribution-flips=UNKNOWN(no-baseline)"
    exit 0
fi

# 列序（judge/summary.tsv）：artifact class verdict bucket first-code gaps exit seconds [env-first] [structural]
flips=$(awk -F'\t' '
  FNR==1 { file++ ; next }
  file==1 { base_bucket[$1]=$4; base_gaps[$1]=$6; base_seen[$1]=1; next }
  { cur_bucket[$1]=$4; cur_gaps[$1]=$6; cur_seen[$1]=1 }
  END {
    n=0
    for (a in base_seen) {
      pb=base_bucket[a]; pg=base_gaps[a]
      cb=(a in cur_seen)?cur_bucket[a]:"(absent)"; cg=(a in cur_seen)?cur_gaps[a]:"-"
      our=(pb=="CAPABILITY_GAP"||pb=="LOADER_DEFECT")
      mod=(cb=="MOD_DEFECT"||cb=="MOD_CONFLICT")
      grew=(pg=="0" && cg!="-" && cg!="0")
      if ((our&&mod)||grew) { n++; printf "| %s | %s→%s | %s→%s |\n", a, pb, cb, pg, cg }
    }
    printf "COUNT\t%d\n", n
  }' "$BASELINE" "$CURRENT")

count=$(printf '%s\n' "$flips" | sed -n 's/^COUNT\t//p')
printf '| artifact | 翻向（bucket 前→后） | gaps 前→后 |\n| --- | --- | --- |\n'
printf '%s\n' "$flips" | grep -v '^COUNT' | grep . || true
if [ "${count:-0}" = "0" ]; then
    echo "| （无） | - | - |"
fi
echo
echo "**净 gaps 的任何下降都必须与本数并排报**：只报净降会被读成「能力变好」，而它可能是「把债推给了模组」。"
echo
echo "attribution-flips=${count:-0}"
