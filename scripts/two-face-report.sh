#!/usr/bin/env bash
# 读数报表：装载面（逐件一行 + 按码一行）+ 落地面（LoadReport 逐件一行），三栏并排、
# **不合成一个总通过率**。静态计划面（PLAN_OK / PLAN_PARTIAL / REFUSED_MOD_*）由
# `scripts/two-face-table.sh` 从 judge 读数算出，本脚本不生产它：两套词汇不同，不许互换或互顶。
#
# 设计约束（全部来自这一轮的教训，逐条都有对应实现）：
#   1. **数字一律脚本算出**：表头记输入（run id / head sha / 每个输入文件的 sha256）与生成命令；
#      表里没有任何手写栏。
#   2. **确定性**：所有排序都是固定键（制品名、码名），不写时间戳、不写绝对路径；同一份输入跑两次逐字节相同。
#   3. **零要有分母**：没扫过的栏写 `N/A(unscanned)`，不写 0（零的语义取决于分母）。
#   4. **默认值是失败**：读不到 / 解析失败 / 输出为空 → 记 `MISS` 并写明缺哪个输入；
#      缺输入时对应那一栏整栏标 `N/A(unverified)`，**绝不拿另一份顶**。
#      **空落地面不是通过**：解析器 rc≠0、报表没有 `artifacts` 键、有 artifacts 却解析不出行，三者都记
#      `MISS` 并 exit≠0；唯一合法的空落地面是「`artifacts` 键在、值为空」（本发无模组），且必须显式打一行。
#   5. **自洽校验**：`gap-detail-lines` 必须等于逐件明细里 `kind=GAP` 的行数；不等即 `MISMATCH` 且 exit≠0。
#
# 输入（缺一即报「未取到 + 缺哪个」）：
#   --report <unimute-report.json>   LoadReport 的序列化产物（host/** 产出）
#                                   也可给目录：按 `runs/<制品名去 .jar>/unimute-report.json` 逐件读
#                                   （装载面逐件运行的真实产物形态），逐件一行、按制品名归并。
#   --details <dir|file>             gap-detail 文本（每行 `detail artifact=… kind=… code=… …`）
#   --summary <summary-load.tsv>     装载面逐件读数（判决行/计数行的汇总；列按**表头名**取）
#
# 用法：
#   bash scripts/two-face-report.sh --summary <tsv> [--details <dir>] [--report <json|runs 目录>] \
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

# 目录输入的摘要：目录内所有文件的「相对名 + sha256」按名排序后再取一次 sha256。
# 这样「同一个 digest 就一定是同一批文件」，换件、换内容都会变；用相对名，所以换机器也不变。
sha_of_path() {
  if [ -f "$1" ]; then sha_of "$1"; return; fi
  if [ -d "$1" ]; then
    ( cd "$1" && find . -maxdepth 2 -type f | LC_ALL=C sort | while IFS= read -r f; do
        printf '%s  %s\n' "$(sha256sum "$f" | cut -d' ' -f1)" "${f#./}"
      done ) | sha256sum | cut -d' ' -f1
    return
  fi
  printf 'missing'
}

MISSING_INPUTS=""
SUMMARY_OK=no; DETAILS_OK=no; REPORT_OK=no
[ -f "$SUMMARY" ] && SUMMARY_OK=yes || MISSING_INPUTS="$MISSING_INPUTS summary"
if [ -n "$DETAILS" ]; then
  if [ -f "$DETAILS" ] || [ -d "$DETAILS" ]; then DETAILS_OK=yes; else MISSING_INPUTS="$MISSING_INPUTS details"; fi
else
  MISSING_INPUTS="$MISSING_INPUTS details(未传 --details)"
fi
if [ -n "$REPORT" ]; then
  if [ -f "$REPORT" ] || [ -d "$REPORT" ]; then REPORT_OK=yes; else MISSING_INPUTS="$MISSING_INPUTS report"; fi
else
  MISSING_INPUTS="$MISSING_INPUTS report(未传 --report：LoadReport 序列化产物没有落到 artifact)"
fi

emit "# 读数报表（装载面逐件 / 装载面按码 / 落地面）。数字全部由 scripts/two-face-report.sh 从输入算出，无手写栏。"
emit "# run=$RUN_ID head=$HEAD_SHA"
emit "# inputs: summary=$(sha_of_path "$SUMMARY") details=$([ "$DETAILS_OK" = yes ] && sha_of_path "$DETAILS" || printf 'missing') report=$([ "$REPORT_OK" = yes ] && sha_of_path "$REPORT" || printf 'missing')"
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

# ---- 落地面（LoadReport 逐件）----
# 名字必须诚实：LoadReport 的 verdict 讲的是**落地程度**（FULLY_EFFECTIVE / PARTIALLY_EFFECTIVE /
# REFUSED / UNKNOWN），不是静态计划面（PLAN_OK / PLAN_PARTIAL / REFUSED_MOD_*）。后者由
# scripts/two-face-table.sh 从 judge 读数算出，本脚本不生产它——两套词汇不同，不许互换或互顶。
LAND_OK=no
if [ "$REPORT_OK" = yes ]; then
  emit ""
  emit "## 落地面（来源 unimute-report.json；讲落地程度，不是静态计划面）"
  emit "artifact	verdicts	report-artifacts	code-counts"
  # 最小可信解析：一份报表的 artifacts[] 里每件有 name/verdict；读不懂就 MISS。
  # **空结果不许当通过**：解析器没跑成（rc!=0）或报表连 artifacts 键都没有，都记 MISS 并让 exit!=0。
  # 「本发确实没有模组」（artifacts 键在、值为空）是唯一合法的空落地面，且必须显式打一行。
  # `--report` 给目录时按 `runs/<制品名去 .jar>/unimute-report.json` 逐件读（装载面逐件运行的真实产物形态）。
  # 一个 jar 的报表里可以有多条 artifacts[]（随包库、次要制品）：逐件按制品名归并，verdicts 去重排序、
  # 件数单列，保证「一个 jar 一行」且不丢多出来的那几条。
  # `clientDeclarations` 等新栏由 host/** 落地后再接（本脚本先不假装读它）。
  if command -v python3 >/dev/null 2>&1; then
    LAND_RAW=$(mktemp)
    python3 - "$REPORT" >"$LAND_RAW" 2>/dev/null <<'PY'
import json, os, sys
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(newline="\n")
path = sys.argv[1]
files = []
if os.path.isdir(path):
    for name in sorted(os.listdir(path)):
        candidate = os.path.join(path, name, "unimute-report.json")
        if os.path.isfile(candidate):
            files.append((name + ".jar", candidate))
    sys.stdout.write("#REPORTINFO report-files=%d\n" % len(files))
else:
    files.append((None, path))
per_jar = {}
total = 0
for label, source in files:
    try:
        data = json.load(open(source, encoding="utf-8"))
    except Exception as failure:
        sys.stderr.write("REPORT_UNREADABLE %s %s\n" % (source, failure))
        raise SystemExit(1)
    if "artifacts" not in data:
        sys.stderr.write("REPORT_MALFORMED %s has-no-artifacts-key\n" % source)
        raise SystemExit(1)
    codes = data.get("codeCounts") or {}
    for art in data.get("artifacts", []):
        total += 1
        name = label or art.get("name") or art.get("modId") or "unnamed"
        verdict = art.get("verdict") or art.get("delivered") or "unknown"
        slot = per_jar.setdefault(name, {"verdicts": set(), "count": 0, "codes": {}})
        slot["verdicts"].add(verdict)
        slot["count"] += 1
        for key in codes:
            slot["codes"][key] = slot["codes"].get(key, 0) + codes[key]
sys.stdout.write("#REPORTINFO report-artifacts=%d\n" % total)
sys.stdout.write("#REPORTINFO report-jars=%d\n" % len(per_jar))
for name in sorted(per_jar):
    slot = per_jar[name]
    codes = slot["codes"]
    code_text = ",".join("%s=%s" % (key, codes[key]) for key in sorted(codes)) if codes else "-"
    sys.stdout.write("%s\t%s\t%d\t%s\n" % (name, "|".join(sorted(slot["verdicts"])), slot["count"], code_text))
PY
    LAND_RC=$?
    LAND_ROWS=$(grep -av '^#' "$LAND_RAW" 2>/dev/null | grep -av '^[[:space:]]*$' | wc -l | tr -d ' ')
    grep -a '^#REPORTINFO' "$LAND_RAW" 2>/dev/null | tr -d '\r' | sed 's/^#REPORTINFO/#/' || true
    if [ "$LAND_RC" -ne 0 ]; then
      emit "MISS 落地面 evaluator-failed rc=$LAND_RC（解析器没跑成或报表读不懂：这一栏 N/A(unverified)，不用另一份顶）"
    elif [ "${LAND_ROWS:-0}" -eq 0 ]; then
      emit "# 落地面无行（本发 artifacts 为空 = 无模组；空的落地面不是通过，装载面读数另看）"
      LAND_OK=yes
    else
      grep -av '^#' "$LAND_RAW" | grep -av '^[[:space:]]*$' | tr -d '\r' | sort
      LAND_OK=yes
    fi
    rm -f "$LAND_RAW"
  else
    emit "MISS 落地面（python3 不可用：这一栏 N/A(unverified)，不用另一份顶）"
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
[ "$LAND_OK" = yes ] || RC=1
exit "$RC"
