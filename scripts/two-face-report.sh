#!/usr/bin/env bash
# 两面读数报表：计划面（每件一行）+ 装载面（每个码一行），两栏并排、**不合成一个总通过率**。
#
# 设计约束（全部来自这一轮的教训，逐条都有对应实现）：
#   1. **数字一律脚本算出**：表头记输入（run id / head sha / 每个输入文件的 sha256）与生成命令；
#      表里没有任何手写栏。
#   2. **确定性**：所有排序都是固定键（制品名、码名），不写时间戳、不写绝对路径；同一份输入跑两次逐字节相同。
#   3. **零要有分母**：没扫过的栏写 `N/A(unscanned)`，不写 0（零的语义取决于分母）。
#   4. **默认值是失败**：读不到 / 解析失败 / 输出为空 → 记 `MISS` 并写明缺哪个输入；
#      缺输入时对应那一栏整栏标 `N/A(unverified)`，**绝不拿另一份顶**。
#   5. **自洽校验**：`gap-detail-lines` 必须等于逐件明细里 `kind=GAP` 的行数；不等即 `MISMATCH` 且 exit≠0。
#
# 输入（缺一即报「未取到 + 缺哪个」）：
#   --report <unimute-report.json>   LoadReport 的序列化产物（host/** 产出）
#   --details <dir|file>             gap-detail 文本（每行 `detail artifact=… kind=… code=… …`）
#   --summary <summary-load.tsv>     装载面逐件读数（判决行/计数行的汇总；列按**表头名**取）
#
# 用法：
#   bash scripts/two-face-report.sh --summary <tsv> [--details <dir>] [--report <json>] \
#        --run-id <id> --head <40 位 sha> [--out <文件>]
#
# 退出码：0 全部输入齐且自洽；1 自洽校验失败（MISMATCH）；2 参数错；4 有输入未取到。

set -uo pipefail

SUMMARY=""
DETAILS=""
REPORT=""
RUN_ID="unknown"
HEAD_SHA="unknown"
OUT=""

while [ $# -gt 0 ]; do
  case "$1" in
    --summary) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --summary value" >&2; exit 2; }; SUMMARY=$2; shift 2 ;;
    --details) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --details value" >&2; exit 2; }; DETAILS=$2; shift 2 ;;
    --report) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --report value" >&2; exit 2; }; REPORT=$2; shift 2 ;;
    --run-id) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --run-id value" >&2; exit 2; }; RUN_ID=$2; shift 2 ;;
    --head) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --head value" >&2; exit 2; }; HEAD_SHA=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || { echo "TWO_FACE_USAGE missing --out value" >&2; exit 2; }; OUT=$2; shift 2 ;;
    -h|--help) echo "TWO_FACE_USAGE --summary <tsv> [--details <dir>] [--report <json>] --run-id <id> --head <sha> [--out <file>]" >&2; exit 2 ;;
    *) echo "TWO_FACE_USAGE unknown argument $1" >&2; exit 2 ;;
  esac
done
[ -n "$SUMMARY" ] || { echo "TWO_FACE_USAGE missing --summary" >&2; exit 2; }

# 输出统一走 stdout：`--out` 只是把整只脚本的 stdout 重定向过去。
# （早先「emit 追加到文件 + awk 直接打 stdout」的写法，会让带 --out 时表格行跑到终端——
#  这就是「带 --out 的样例只有 15 行」的原因。）
if [ -n "$OUT" ]; then : > "$OUT"; exec >> "$OUT"; fi
emit() { printf "%s
" "$1"; }

sha_of() { [ -f "$1" ] && sha256sum "$1" | cut -d' ' -f1 || printf 'missing'; }

MISSING_INPUTS=""
SUMMARY_OK=no; DETAILS_OK=no; REPORT_OK=no
[ -f "$SUMMARY" ] && SUMMARY_OK=yes || MISSING_INPUTS="$MISSING_INPUTS summary"
if [ -n "$DETAILS" ]; then
  if [ -f "$DETAILS" ] || [ -d "$DETAILS" ]; then DETAILS_OK=yes; else MISSING_INPUTS="$MISSING_INPUTS details"; fi
else
  MISSING_INPUTS="$MISSING_INPUTS details(未传 --details)"
fi
if [ -n "$REPORT" ]; then
  if [ -f "$REPORT" ]; then REPORT_OK=yes; else MISSING_INPUTS="$MISSING_INPUTS report"; fi
else
  MISSING_INPUTS="$MISSING_INPUTS report(未传 --report：LoadReport 序列化产物没有落到 artifact)"
fi

emit "# 两面读数报表（计划面 / 装载面）。数字全部由 scripts/two-face-report.sh 从输入算出，无手写栏。"
emit "# run=$RUN_ID head=$HEAD_SHA"
emit "# inputs: summary=$(sha_of "$SUMMARY") details=$([ "$DETAILS_OK" = yes ] && ( [ -f "$DETAILS" ] && sha_of "$DETAILS" || printf 'dir:%s' "$DETAILS" ) || printf 'missing') report=$([ "$REPORT_OK" = yes ] && sha_of "$REPORT" || printf 'missing')"
emit "# generated-by: bash scripts/two-face-report.sh --summary <tsv> [--details <dir>] [--report <json>] --run-id <id> --head <sha>"
if [ -n "$MISSING_INPUTS" ]; then
  emit "# MISS input=$MISSING_INPUTS（未取到的不许用另一份顶；下表对应栏为 N/A(unverified)）"
fi

# ---- 装载面：逐件读数（列按表头名取；名字缺失才按位置兜底并自证） ----
if [ "$SUMMARY_OK" = yes ]; then
  emit ""
  emit "## 装载面逐件（来源 summary-load.tsv，列按表头名取）"
  emit "artifact	class	gap-artifacts	gap-lines	first-gap	gap-codes"
  awk -F'\t' '
    function col(name, fallback) { return (name in idx) ? idx[name] : fallback }
    NR == 1 {
      for (i = 1; i <= NF; i++) { h = $i; gsub(/\r/, "", h); idx[h] = i }
      have_ga = ("partial-report-artifacts" in idx) || ("gap-artifacts" in idx)
      have_gl = ("gap-detail-lines" in idx) || ("gap-lines" in idx)
      if (!have_ga || !have_gl) { print "# COLUMNS-FALLBACK 表头缺 gap-artifacts/gap-lines（或新名），按位置 3/4 兜底" }
      next
    }
    {
      ga_col = ("partial-report-artifacts" in idx) ? idx["partial-report-artifacts"] : ("gap-artifacts" in idx ? idx["gap-artifacts"] : 3)
      gl_col = ("gap-detail-lines" in idx) ? idx["gap-detail-lines"] : ("gap-lines" in idx ? idx["gap-lines"] : 4)
      fg = ("first-gap" in idx) ? $idx["first-gap"] : "-"
      gc = ("gap-codes" in idx) ? $idx["gap-codes"] : "-"
      if ($1 == "") next
      if ($ga_col == "" && $gl_col == "") { ga = "N/A(unscanned)"; gl = "N/A(unscanned)" } else { ga = $ga_col; gl = $gl_col }
      printf "%s\t%s\t%s\t%s\t%s\t%s\n", $1, $col("class", 2), ga, gl, fg, gc
    }' "$SUMMARY" | sort -t$'\t' -k1,1
fi

# ---- 装载面：按码聚合（含分桶）+ 自洽校验 ----
if [ "$DETAILS_OK" = yes ]; then
  DETAIL_FILES=$( [ -d "$DETAILS" ] && find "$DETAILS" -maxdepth 1 -name '*.detail.txt' | sort || printf '%s\n' "$DETAILS" )
  GAP_LINES=$(cat $DETAIL_FILES 2>/dev/null | grep -ac 'kind=GAP' || true)
  emit ""
  emit "## 装载面按码（来源 gap-detail 的 kind=GAP 行）"
  emit "code	lines	bucket"
  # 分桶：CR002/CR003/CR005 这类客户端规则码取自 subject 里的 `CRxxx hook`；取不到写 unclassified（不是 0）
  cat $DETAIL_FILES 2>/dev/null | awk '
    /kind=GAP/ {
      code = "unknown"
      if (match($0, /code=[A-Za-z0-9_]+/)) { code = substr($0, RSTART + 5, RLENGTH - 5) }
      bucket = "unclassified"
      if (match($0, /CR00[0-9]/)) { bucket = substr($0, RSTART, RLENGTH) }
      lines[code]++
      buckets[code "|" bucket]++
    }
    END {
      for (c in lines) {
        split("", seen)
        first = ""
        for (b in buckets) {
          split(b, parts, "|")
          if (parts[1] == c && !(parts[2] in seen)) { seen[parts[2]] = 1; if (first == "") first = parts[2]; else first = first "," parts[2] }
        }
        printf "%s\t%d\t%s\n", c, lines[c], first
      }
    }' | sort -t$'\t' -k2,2nr -k1,1
  emit ""
  emit "# gap-detail-lines(GAP 行数)=$GAP_LINES"
fi

# ---- 计划面 ----
if [ "$REPORT_OK" = yes ]; then
  emit ""
  emit "## 计划面（来源 unimute-report.json）"
  emit "artifact	verdict	gaps"
  # 只做**最小可信解析**：LoadReport JSON 的 artifacts[] 里每件有 name/verdict；解析不出来就 MISMATCH，
  # 不猜。`clientDeclarations` 等新栏由 host/** 落地后再接（本脚本先不假装读它）。
  if command -v python3 >/dev/null 2>&1; then
    python3 - "$REPORT" <<'PY'
import json, sys
try:
    data = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception as failure:
    print("MISMATCH reason=report-json-unparsable detail=%s" % failure)
    raise SystemExit(1)
rows = []
for art in data.get("artifacts", []):
    name = art.get("name") or art.get("modId") or "unnamed"
    verdict = art.get("verdict") or art.get("delivered") or "unknown"
    gaps = art.get("summary", {}).get("gaps", art.get("gaps"))
    rows.append((name, verdict, "-" if gaps is None else str(gaps)))
for name, verdict, gaps in sorted(rows):
    print("%s\t%s\t%s" % (name, verdict, gaps))
PY
  else
    emit "MISS 计划面（python3 不可用：这一栏 N/A(unverified)，不用另一份顶）"
  fi
fi

# ---- 自洽校验 ----
emit ""
if [ "$SUMMARY_OK" = yes ] && [ "$DETAILS_OK" = yes ]; then
  GL_SUM=$(awk -F'\t' 'NR > 1 && $4 ~ /^[0-9]+$/ { s += $4 } END { print s + 0 }' "$SUMMARY")
  if [ "$GL_SUM" -eq "${GAP_LINES:-0}" ]; then
    emit "## 自洽校验 OK gap-lines(summary 第4列之和)=$GL_SUM kind=GAP(detail 行数)=$GAP_LINES"
    RC=0
  else
    emit "## MISMATCH gap-lines(summary 第4列之和)=$GL_SUM kind=GAP(detail 行数)=${GAP_LINES:-0}（有计数没明细=藏账，或有明细没计数=丢账）"
    RC=1
  fi
else
  emit "## MISMATCH 自洽校验未执行：缺输入（$MISSING_INPUTS）——缺输入不是通过"
  RC=1
fi

if [ -n "$MISSING_INPUTS" ]; then
  echo "TWO_FACE_INCOMPLETE missing=$MISSING_INPUTS out=${OUT:-<stdout>}" >&2
  exit 4
fi
exit "$RC"
