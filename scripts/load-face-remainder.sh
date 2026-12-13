#!/usr/bin/env bash
# 装载面「余量三族」固定一栏（2026-12-13 项目经理定）：
#   CLIENT_UNMAPPED / EVENT_UNMAPPED / CLIENT_GUI_CUSTOMIZE_UNDISPATCHED
#
# 只做**聚合**，不新造判定：每件的首条码与该件的缺口码表都由 `summary-load.tsv` 的
# `first-gap` / `gap-codes` 两列给出（`gap-codes` 是「这一件出现过的全部缺口码」，逗号分隔），
# 归因沿用现有归因表（这三族都出自 `adapt/**`，即适配面/事件面还没实现的部分 = 我方债）。
#
# **不打印逐族行数**：`summary-load.tsv` 里没有逐族的行数，`gap-lines` 是该件**全部**缺口明细的合计。
# 要逐族行数必须让产品按族分桶——没那数据就写 `-`，不许拿总数冒充。
#
# 用法：bash scripts/load-face-remainder.sh --summary <summary-load.tsv> [--title "…"]
# 输出：markdown 表 + 末行 `load_face_remainder=<首条码属三族的件数>/<含三族的件数>`
set -uo pipefail

SUMMARY=""
TITLE="装载面余量三族（CLIENT_UNMAPPED / EVENT_UNMAPPED / CLIENT_GUI_CUSTOMIZE）"
while [ $# -gt 0 ]; do
    case "$1" in
        --summary) [ $# -ge 2 ] || { echo "usage: load-face-remainder.sh --summary <summary-load.tsv> [--title <t>]" >&2; exit 2; }; SUMMARY=$2; shift 2 ;;
        --title) [ $# -ge 2 ] || { echo "usage: … [--title <t>]" >&2; exit 2; }; TITLE=$2; shift 2 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
done
[ -n "$SUMMARY" ] || { echo "usage: load-face-remainder.sh --summary <summary-load.tsv>" >&2; exit 2; }
[ -f "$SUMMARY" ] || { echo "LOAD_FACE_REMAINDER_FAILED kind=input detail=summary-absent path=$SUMMARY" >&2; exit 3; }

awk -F'\t' -v title="$TITLE" '
  function ours(code) {
    return (code == "CLIENT_UNMAPPED" || code == "EVENT_UNMAPPED" || code ~ /^CLIENT_GUI_CUSTOMIZE_/)
  }
  BEGIN {
    print "#### " title
    print ""
    print "| artifact | first-gap | CLIENT_UNMAPPED | EVENT_UNMAPPED | CLIENT_GUI_CUSTOMIZE | gap-lines（全族合计） | 归因 |"
    print "| --- | --- | --- | --- | --- | --- | --- |"
  }
  NR == 1 { next }
  {
    artifact = $1; lines = $4; first = $5; codes = $6
    hit_client = (codes == "CLIENT_UNMAPPED" || codes ~ /(^|,)CLIENT_UNMAPPED(,|$)/)
    hit_event  = (codes == "EVENT_UNMAPPED" || codes ~ /(^|,)EVENT_UNMAPPED(,|$)/)
    hit_gui    = (codes ~ /(^|,)CLIENT_GUI_CUSTOMIZE_[A-Z_]*(,|$)/)
    if (!(hit_client || hit_event || hit_gui)) next
    total++
    if (ours(first)) our_first++
    printf "| %s | %s | %s | %s | %s | %s | %s |\n",
      artifact, (first == "" ? "-" : first),
      (hit_client ? "有" : "-"), (hit_event ? "有" : "-"), (hit_gui ? "有" : "-"),
      (lines == "" ? "-" : lines),
      (ours(first) ? "我方债（适配面未实现）" : "首条码不属这三族，见 gap-codes")
  }
  END {
    if (total == 0) { print "| （无） | - | - | - | - | - | - |" }
    printf "\n含三族的件数=%d（其中首条码属这三族=%d）。列里的「有」= 该件 gap-codes 含该族，不是行数。\n", total, our_first
    printf "逐族行数 summary-load.tsv 里没有，故不打印；gap-lines 是该件全部缺口明细的合计。\n\n"
    printf "load_face_remainder=%d/%d\n", our_first, total
  }
' "$SUMMARY"
