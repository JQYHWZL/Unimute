#!/usr/bin/env bash
# 两面并列表：把**同一批制品**的计划面读数与装载面读数滚成一张表 + 三张汇总 + 四行头条。
#
# 输入（都由 CI 当场产出，不许是本机遗留产物）：
#   --plan <summary.tsv>         scripts/judge-corpus.sh          的逐件读数
#   --load <summary-load.tsv>    scripts/load-side-acceptance.sh 的逐件读数
#   --dist <dir>                 本次两面共用的 loader-dist（用它算 sha256，写进表头做同源凭据）
#   --out <dir>                  产物目录（默认 build/two-face）
#   --corpus <dir>               可选：用来按共用判据复核 namespace 列
#   --load-log <file>            可选：装载面的 tee 日志，用来断言「逐件喂过 target-namespace」
#
# 产物（固定文件名、不带时间戳，便于逐版 diff）：
#   per-artifact.tsv   artifact | plan | load | partial-report-artifacts | gap-detail-lines | first-gap | namespace
#   two-face.md        同一张表 + 计划面分组 + 装载面分组 + 两面分歧清单
#   headline.txt       四行头条，顺序写死：PASS(load) → PLAN_OK → DID_NOT_RUN（分母无效时给具名清单）→ 分歧件数
#
# **「可比」是断言，不是注释**：
#   ①两份读数的制品集合必须相等（不等即 exit 3，缺件名单打出来）；
#   ②给了 `--load-log` 就必须能数到「件数份 `target-namespace=`」——装载面没喂命名空间 = 不可比；
#   ③给了 `--corpus` 就按共用判据（scripts/lib/artifact-namespace.sh）重算每一件的 namespace 并写回该列，
#     装载面若也记了这一列且与重算值不同，即 exit 3（判据分叉比数字分叉更早、更难查）。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
# shellcheck source=lib/artifact-namespace.sh
. "$HERE/lib/artifact-namespace.sh"

PLAN=""; LOAD=""; DIST=""; OUT="build/two-face"; CORPUS=""; LOAD_LOG=""; BASE_LOAD=""; BASE_PLAN=""
while [ $# -gt 0 ]; do
  case "$1" in
    --plan) PLAN=$2; shift 2 ;;
    --load) LOAD=$2; shift 2 ;;
    --dist) DIST=$2; shift 2 ;;
    --out) OUT=$2; shift 2 ;;
    --corpus) CORPUS=$2; shift 2 ;;
    --load-log) LOAD_LOG=$2; shift 2 ;;
    --baseline-load) BASE_LOAD=$2; shift 2 ;;
    --baseline-plan) BASE_PLAN=$2; shift 2 ;;
    -h|--help) sed -n '2,26p' "$0"; exit 0 ;;
    *) echo "TWO_FACE_USAGE unknown-option=$1" >&2; exit 2 ;;
  esac
done
[ -n "$PLAN" ] && [ -f "$PLAN" ] || { echo "TWO_FACE_INVALID kind=input detail=plan-summary-absent path=$PLAN" >&2; exit 3; }
[ -n "$LOAD" ] && [ -f "$LOAD" ] || { echo "TWO_FACE_INVALID kind=input detail=load-summary-absent path=$LOAD" >&2; exit 3; }
[ -n "$DIST" ] && [ -f "$DIST/unimute-loader.jar" ] || { echo "TWO_FACE_INVALID kind=input detail=dist-absent path=$DIST" >&2; exit 3; }
mkdir -p "$OUT"

DIST_SHA=$(sha256sum "$DIST/unimute-loader.jar" | cut -d' ' -f1)

# 证据三件（Captain 口径：可比不是形容词，是必须附证据的断言）：
#   ①同一语料 digest：件数 + 清单 sha（有 --corpus 就算排序后的名字清单，没有就用计划面读数里的件数）
#   ②同一 dist sha256
#   ③同一命名空间标记：给了 --load-log 时按 `target-namespace=` 行数算；名称空间判据只有一处实现
if [ -n "$CORPUS" ] && [ -d "$CORPUS" ]; then
  # 语料目录两种形态都要认（扁平 / 一件一目录）：只看第一层时，CI 的 corpus1201 会算成「0 个 jar」的空清单，
  # digest 于是退化成常数——那是最糟的一种证据：看起来有值，其实什么都没绑。
  CORPUS_DIGEST=$(find "$CORPUS" -maxdepth 2 -name '*.jar' -printf '%f
' | sort | sha256sum | cut -d' ' -f1)
else
  CORPUS_DIGEST="evidence-missing:corpus-digest"
fi
if [ -n "$LOAD_LOG" ] && [ -f "$LOAD_LOG" ]; then
  NS_LINES=$(grep -ac '^target-namespace=' "$LOAD_LOG" || true)
  NS_EVIDENCE="fed=$NS_LINES"
else
  NS_EVIDENCE="evidence-missing:namespace-feed"
fi

# ---- 断言①：两面制品集合相等 ----
awk -F'\t' 'FNR==1{next} {print $1}' "$PLAN" | sort -u > "$OUT/.plan.names"
awk -F'\t' 'FNR==1{next} {print $1}' "$LOAD" | sort -u > "$OUT/.load.names"
if ! cmp -s "$OUT/.plan.names" "$OUT/.load.names"; then
  echo "TWO_FACE_INVALID kind=not-comparable detail=artifact-sets-differ" >&2
  echo "  只在计划面: $(comm -23 "$OUT/.plan.names" "$OUT/.load.names" | paste -sd, -)" >&2
  echo "  只在装载面: $(comm -13 "$OUT/.plan.names" "$OUT/.load.names" | paste -sd, -)" >&2
  exit 3
fi
want_count=$(wc -l < "$OUT/.plan.names" | tr -d ' ')

# ---- 断言②：装载面逐件喂过命名空间 ----
if [ -n "$LOAD_LOG" ]; then
  [ -f "$LOAD_LOG" ] || { echo "TWO_FACE_INVALID kind=input detail=load-log-absent path=$LOAD_LOG" >&2; exit 3; }
  fed=$(grep -ac '^target-namespace=' "$LOAD_LOG" || true)
  if [ "${fed:-0}" -lt "$want_count" ]; then
    echo "TWO_FACE_INVALID kind=not-comparable detail=namespace-not-fed fed=${fed:-0} want=$want_count" >&2
    exit 3
  fi
else
  echo "TWO_FACE note=namespace-feed-unverified（没给 --load-log，无法证明装载面逐件喂过命名空间）" >&2
fi

# ---- 逐件表 + 三张汇总 ----
# 环境/结构性行：不属于「这件制品缺什么」，不进 first-gap（接 UNIM-159 的 INSTANCE_* 与 corpus-structural）。
# 用前缀匹配是因为那一族还会长；追加清单走 TWO_FACE_ENV_CODES（逗号分隔）。
ENV_PREFIXES=${TWO_FACE_ENV_PREFIXES:-INSTANCE_}
ENV_CODES=${TWO_FACE_ENV_CODES:-corpus-structural}

awk -F'\t' -v dist_sha="$DIST_SHA" -v out="$OUT" -v corpus_digest="$CORPUS_DIGEST" -v ns_evidence="$NS_EVIDENCE" \
  -v env_prefixes="$ENV_PREFIXES" -v env_codes="$ENV_CODES" '
  # 表头必须先于「跳过第一行」处理：反过来的话 idx[] 永远空，取列退化成 $0（整行当列值）。
  FILENAME == ARGV[2] && FNR == 1 {
    # 按表头名取列，不按位置：装载面的列还在长（最近加了 gap-codes），写死列号迟早错一位。
    for (i = 1; i <= NF; i++) idx[$i] = i
    next
  }
  FNR == 1 { next }
  FILENAME == ARGV[1] { plan[$1] = $2; seen[$1] = 1; next }
  FILENAME == ARGV[2] {
    load[$1] = $2
    # 2026-12-13 改名过渡：新名优先、旧名回退；位置回退仍是 3（件数），位置约定不变。
    load_ga[$1] = $(idx["partial-report-artifacts"] ? idx["partial-report-artifacts"] : (idx["gap-artifacts"] ? idx["gap-artifacts"] : 3))
    load_gl[$1] = $(idx["gap-detail-lines"] ? idx["gap-detail-lines"] : (idx["gap-lines"] ? idx["gap-lines"] : 4))
    load_fg[$1] = $(idx["first-gap"] ? idx["first-gap"] : 5)
    load_codes[$1] = $(idx["gap-codes"] ? idx["gap-codes"] : 0)
    load_ns[$1] = $(idx["namespace"] ? idx["namespace"] : 6)
    next
  }
  END {
    count = 0
    for (name in seen) all[++count] = name
    for (i = 1; i <= count; i++) for (j = i + 1; j <= count; j++) if (all[i] > all[j]) { t = all[i]; all[i] = all[j]; all[j] = t }

    npref = split(env_prefixes, pref, ",")
    ncode = split(env_codes, known, ",")
    for (i = 1; i <= count; i++) {
      name = all[i]
      codes = load_codes[name]
      if (codes == "" || codes == "-") {
        # 没有码清单时只能看首条码：它若本身是环境行，也不能当「这件制品缺什么」。
        fg0 = (load_fg[name] == "" ? "-" : load_fg[name])
        is_env0 = 0
        for (p = 1; p <= npref; p++) { if (pref[p] != "" && index(fg0, pref[p]) == 1) is_env0 = 1 }
        for (p = 1; p <= ncode; p++) { if (known[p] != "" && fg0 == known[p]) is_env0 = 1 }
        if (is_env0) { env_of[name] = fg0; env_count++; eff_fg[name] = "(only-environment)" }
        else eff_fg[name] = fg0
        continue
      }
      nc = split(codes, cl, ",")
      eff = "-"; envlist = ""; client = "-"
      for (k = 1; k <= nc; k++) {
        c = cl[k]
        is_env = 0
        for (p = 1; p <= npref; p++) { if (pref[p] != "" && index(c, pref[p]) == 1) is_env = 1 }
        for (p = 1; p <= ncode; p++) { if (known[p] != "" && c == known[p]) is_env = 1 }
        if (is_env) { envlist = envlist (envlist == "" ? "" : ",") c }
        else if (c ~ /^CLIENT_/) { if (client == "-") client = c }
        else if (eff == "-") eff = c
      }
      # 首因次序（UNIM-158 口径）：**先模组/我方其它，后客户端映射，最后环境行**。
      # 一件同时带 CLIENT_UNMAPPED 与真正的制品缺陷时，不许让一条客户端缺口把缺陷盖掉。
      if (eff == "-") eff = client
      eff_fg[name] = (eff == "-" ? (envlist == "" ? "-" : "(only-environment)") : eff)
      env_of[name] = envlist
      if (envlist != "") env_count++
    }


    tsv = out "/per-artifact.tsv"
    printf "artifact\tplan\tload\tpartial-report-artifacts\tgap-detail-lines\tfirst-gap\tnamespace\n" > tsv
    for (i = 1; i <= count; i++) {
      name = all[i]
      printf "%s\t%s\t%s\t%s\t%s\t%s\t%s\n", name, plan[name], load[name],
        (load_ga[name] == "" ? "-" : load_ga[name]),
        (load_gl[name] == "" ? "-" : load_gl[name]),
        (eff_fg[name] == "" ? "-" : eff_fg[name]),
        (load_ns[name] == "" ? "-" : load_ns[name]) >> tsv
      pl = plan[name]; lo = load[name]
      if (pl == "NOT_MEASURED") plan_notmeasured++
      else {
        plan_measured++
        if (pl == "PLAN_OK") plan_ok++
        else if (pl == "PLAN_PARTIAL") plan_partial++
        else if (pl == "REFUSED_OURS") plan_ours++
        else if (pl ~ /^REFUSED_MOD_/) plan_mod++
        else if (pl == "NOT_RUN") plan_notrun++
        else plan_other++
      }
      if (lo == "DID_NOT_RUN") { load_notrun++; did_not_run_list = did_not_run_list " " name }
      else {
        load_measured++
        if (lo == "PASS") load_pass++
        else if (lo == "PARTIAL_LOAD") load_partial++
        else if (lo == "REFUSED") load_refused++
        else load_other++
      }
      if (pl == "PLAN_OK" && lo != "PASS") {
        divergences++
        # 分歧分三档（Captain 口径）：环境行 0 权重 / 客户端映射（计划面**结构上永不可见**）/ 其它。
        # 混成一栏会让「结构不可见」与「我们的缺陷」用同一个数往外报。
        fgc = (eff_fg[name] == "" ? "-" : eff_fg[name])
        if (fgc == "(only-environment)") {
          div_env++
          div_env_list = div_env_list sprintf("\n- `%s` 装载面 `%s`，仅环境行（0 权重）", name, lo)
        } else if (fgc ~ /^CLIENT_/) {
          div_client++
          div_client_list = div_client_list sprintf("\n- `%s` 装载面 `%s`，首条 `%s`（计划面结构上不可见）", name, lo, fgc)
        } else {
          div_other++
          div_other_list = div_other_list sprintf("\n- `%s` 装载面 `%s`，首条 `%s`", name, lo, fgc)
        }
      }
      if (pl ~ /^PLAN_/ && (lo == "REFUSED" || lo == "DID_NOT_RUN")) {
        worse++
        worse_list = worse_list sprintf("\n- `%s` `%s` → `%s`", name, pl, lo)
      }
    }
    # 逐个制品：把环境/结构性码挑出去，first-gap 只留真正的制品缺口。
    md = out "/two-face.md"
    printf "## 两面并列\n\n" > md
    printf "- evidence.corpus    = `%s`（artifacts=%d）\n", corpus_digest, count >> md
    printf "- evidence.dist      = `%s`\n", dist_sha >> md
    printf "- evidence.namespace = %s（判据 scripts/lib/artifact-namespace.sh）\n\n", ns_evidence >> md
    if (corpus_digest ~ /evidence-missing/ || ns_evidence ~ /evidence-missing/) {
      printf "> **方向参考**（不是「可比」）：三件证据不全。\n\n" >> md
    } else {
      printf "> **可比**：语料 digest / dist sha256 / 命名空间喂入三件证据齐全，下表可下结论。\n\n" >> md
    }
    printf "| 件 | 计划面 | 装载面 | partial-report-artifacts（件数） | gap-detail-lines（行数） | 首条缺口码 | namespace |\n" >> md
    printf "| --- | --- | --- | --- | --- | --- | --- |\n" >> md
    for (i = 1; i <= count; i++) {
      name = all[i]
      printf "| `%s` | %s | **%s** | %s | %s | %s | %s |\n", name, plan[name], load[name],
        (load_ga[name] == "" ? "-" : load_ga[name]),
        (load_gl[name] == "" ? "-" : load_gl[name]),
        (eff_fg[name] == "" ? "-" : eff_fg[name]),
        (load_ns[name] == "" ? "-" : load_ns[name]) >> md
    }
    printf "\n### 计划面分组（转换 + 预检 + 静态计划，不装载）\n\n" >> md
    printf "measured=%d PLAN_OK=%d PLAN_PARTIAL=%d REFUSED_OURS=%d REFUSED_MOD=%d NOT_RUN=%d NOT_MEASURED=%d\n",
      plan_measured, plan_ok, plan_partial, plan_ours, plan_mod, plan_notrun, plan_notmeasured >> md
    printf "\n### 装载面分组（HostLauncher.assemble，不启动游戏）\n\n" >> md
    printf "measured=%d PASS(load)=%d PARTIAL_LOAD=%d REFUSED=%d DID_NOT_RUN=%d\n",
      load_measured, load_pass, load_partial, load_refused, load_notrun >> md
    if (load_notrun > 0) { printf "\nDID_NOT_RUN 具名清单：%s\n", did_not_run_list >> md; printf "\nDID_NOT_RUN>0：本批**不出 load_rate**（没跑起来既不是通过也不是拒绝）。\n" >> md }
    printf "\n### 环境/结构性行（不计入 first-gap）\n\n" >> md
    if (env_count > 0) {
      printf "含环境/结构性码的制品 %d 件（前缀 %s；清单 %s）：\n\n", env_count, env_prefixes, env_codes >> md
      for (i = 1; i <= count; i++) {
        name = all[i]
        if (env_of[name] != "") printf "- `%s` — %s\n", name, env_of[name] >> md
      }
    } else {
      printf "无：本批没有制品带环境/结构性码。\n" >> md
    }
    printf "\n### 两面分歧清单\n\n" >> md
    printf "分歧件数（计划面 PLAN_OK 而装载面不是 PASS）= %d = 环境行 %d + 客户端映射 %d + 其它 %d\n", divergences, div_env, div_client, div_other >> md
    printf "\n**口径**：`only-environment` 不计权重（不是制品缺口）；`client-mapping` 是**计划面结构上永不可见**的一类，\n" >> md
    printf "与「计划面漏了」分开记——前者要的是装载面这一栏，后者才是缺陷。\n" >> md
    if (div_env_list != "") printf "\n#### only-environment（0 权重）\n%s\n", div_env_list >> md
    if (div_client_list != "") printf "\n#### client-mapping（功能性，计划面永不可见）\n%s\n", div_client_list >> md
    if (div_other_list != "") printf "\n#### 其它\n%s\n", div_other_list >> md
    if (div != "") printf "%s\n", div >> md
    printf "\n装载面比计划面更坏（PLAN_* → REFUSED/DID_NOT_RUN）= %d\n", worse >> md
    if (worse_list != "") printf "%s\n", worse_list >> md

    headline = out "/headline.txt"
    printf "PASS(load)=%d\n", load_pass > headline
    printf "PLAN_OK=%d\n", plan_ok >> headline
    if (load_notrun > 0) {
      printf "DID_NOT_RUN=%d（分母无效）names:%s\n", load_notrun, did_not_run_list >> headline
    } else {
      rate = (load_measured > 0) ? load_pass / load_measured : 0
      printf "DID_NOT_RUN=0（分母成立）load_rate=%.4f\n", rate >> headline
    }
    printf "DIVERGENT=%d\n", divergences >> headline
  }
' "$PLAN" "$LOAD"

# ---- 断言③：namespace 列按共用判据复核（给了 --corpus 才做）----
if [ -n "$CORPUS" ] && [ -d "$CORPUS" ]; then
  tmp="$OUT/.per-artifact.ns"
  {
    head -1 "$OUT/per-artifact.tsv"
    tail -n +2 "$OUT/per-artifact.tsv" | while IFS=$'\t' read -r name plan load ga gl fg ns; do
      # 语料目录两种形态都要认：扁平（jar 直接放里面）与「一件一目录」（CI 的 corpus1201 就是这种）。
      # 只按扁平查会把每一件都判成「没有描述符」，computed 于是恒为 intermediary——那是夹具路径的错，
      # 不是判据分叉（本项目已多次栽在「查不到 = 不存在」上）。
      jar="$CORPUS/$name"
      if [ ! -f "$jar" ]; then
        jar=$(find "$CORPUS" -maxdepth 2 -name "$name" -print -quit 2>/dev/null || true)
      fi
      if [ -z "$jar" ] || [ ! -f "$jar" ]; then
        echo "TWO_FACE_INVALID kind=not-comparable detail=artifact-not-found artifact=$name corpus=$CORPUS" >&2
        exit 3
      fi
      read -r _format computed _reason <<< "$(artifact_namespace "$jar")"
      if [ "$ns" != "-" ] && [ "$ns" != "" ] && [ "$ns" != "$computed" ]; then
        echo "TWO_FACE_INVALID kind=not-comparable detail=namespace-judgement-differs artifact=$name recorded=$ns computed=$computed" >&2
        exit 3
      fi
      printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$name" "$plan" "$load" "$ga" "$gl" "$fg" "$computed"
    done
  } > "$tmp" || { echo "TWO_FACE_INVALID kind=not-comparable detail=namespace-check-failed" >&2; exit 3; }
  mv "$tmp" "$OUT/per-artifact.tsv"
else
  echo "TWO_FACE note=namespace-unchecked（没给 --corpus，namespace 列未复核）" >&2
fi

# 归属翻向（Captain 口径）：每接一条新通道，必须回答「它把哪些原本记在我方债的条目推到模组头上」。
# **两个面都要**：装载面按 gap-codes 逐码比，计划面只能按 first-code 比（计划面不逐码记账，这是它的边界）。
{
  echo
  echo "### 归属翻向（attribution-flips）"
  echo
  if [ -n "$BASE_LOAD" ] && [ -f "$BASE_LOAD" ]; then
    echo "**装载面**"
    echo
    bash "$HERE/two-face-attribution-flips.sh" --current "$LOAD" --baseline "$BASE_LOAD" | sed 's/^/  /'
  else
    echo "**装载面**：未给 \`--baseline-load\`，翻向未测（记「未验证」，不记 0）。"
  fi
  echo
  if [ -n "$BASE_PLAN" ] && [ -f "$BASE_PLAN" ]; then
    echo "**计划面**（只能按 first-code 比：计划面不逐码记账，这是它的边界）"
    echo
    bash "$HERE/two-face-attribution-flips.sh" --current "$PLAN" --baseline "$BASE_PLAN" | sed 's/^/  /'
  else
    echo "**计划面**：未给 \`--baseline-plan\`，翻向未测（记「未验证」，不记 0）。"
  fi
  echo
  echo "> 这一栏与环境行/结构性行同性质：**不进任何比率，但必须可见**；翻向 > 0 时净 gaps 下降不得单独报。"
} >> "$OUT/two-face.md"

cat "$OUT/headline.txt"
echo "TWO_FACE ok artifacts=$want_count dist=$DIST_SHA out=$OUT"
