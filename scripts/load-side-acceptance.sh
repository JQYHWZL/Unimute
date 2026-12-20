#!/usr/bin/env bash
# 断言取用一律 herestring（`grep -q … <<< "$VAR"`），不用 `printf … | grep -q …`：本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 没写完就拿到 EPIPE，管道状态因此非零，一条本该成立的断言会被判成失败（CI 实测 run 50586434505）。
# 装载面验收：制品真的交给宿主装配（`HostLauncher.assemble`，与 `launch` 起游戏之前走的是同一段），
# 判定读它返回的那一份 `LoadReport`：**`gaps==0` 才叫 `PASS(load)`**。
#
# 与 `scripts/judge-corpus.sh` 的关系：那是一面镜子，不是同一件事。
#   judge-corpus  只判不装载（转换 + 预检 + 静态计划），类别是 PLAN_OK / PLAN_PARTIAL
#   本脚本        真装配（宿主类加载、注入绑定、注册扫描），类别是 PASS(load) / PARTIAL_LOAD / REFUSED / NOT_RUN
# 两面**并列输出、不许合成一个通过率**（`--plan-summary` 给了就并排两列）。
#
# 三态分明（最容易写成错数的地方）：
#   PASS(load)    装配成功且 `LoadReport.summary().gaps==0`
#   PARTIAL_LOAD  装配成功但 gaps>0：**这是债，不是通过**
#   REFUSED       加载器带码拒绝（`LOAD_REFUSED code=…`）：按码归因，不是「没跑起来」
#   DID_NOT_RUN   没跑起来（`LOAD_NOT_RUN`，含命令行/依赖缺）：**不是拒绝**；>0 时本批不出通过率
#
# 用法：
#   bash scripts/load-side-acceptance.sh --corpus <dir> --dist <dir> --host <client.jar> \
#        --mappings <tiny> --libraries <dir> [--version-json <json>] [--out <dir>] \
#        [--plan-summary <summary.tsv>] [--timeout 600] [--java <java>]
#
# `--libraries` 必须是**这一版**的库集（单版本），不是整个 meta 树：整个树里同名类有多个版本，
# 判出来是 `HOST_CLASS_CONFLICT`，那读起来像产品缺陷，实际是输入错。给了 `--version-json` 时会
# 从版本 json 解析出该版本声明的库清单并硬链接到 `<out>/libraries/` 再用——这是**输入暂存**，不是产品逻辑。
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/.." && pwd)
# 命名空间判据与计划面共用一份实现：两面各写一份，迟早分叉成「两面数字不同」。
# shellcheck source=lib/artifact-namespace.sh
. "$HERE/lib/artifact-namespace.sh"
# 环境观测码（INSTANCE_*）与缺口口径的分界线，两面共用：不进 first-gap、不计入 gap-lines、0 权重。
# shellcheck source=lib/env-observation.sh
. "$HERE/lib/env-observation.sh"
CORPUS=""; DIST=""; HOST=""; MAPPINGS=""; LIBRARIES=""; VERSION_JSON=""
OUT="build/load-side"; PLAN_SUMMARY=""; LIMIT=600; JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"; SELF_TEST=0; BATCH=0

while [ $# -gt 0 ]; do
  case "$1" in
    --corpus) CORPUS=$2; shift 2 ;;
    --dist) DIST=$2; shift 2 ;;
    --host) HOST=$2; shift 2 ;;
    --mappings) MAPPINGS=$2; shift 2 ;;
    --libraries) LIBRARIES=$2; shift 2 ;;
    --version-json) VERSION_JSON=$2; shift 2 ;;
    --out) OUT=$2; shift 2 ;;
        --batch) BATCH=1; shift ;;
    --plan-summary) PLAN_SUMMARY=$2; shift 2 ;;
    --timeout) LIMIT=$2; shift 2 ;;
    --java) JAVA_BIN=$2; shift 2 ;;
    --self-test) SELF_TEST=1; shift ;;
    -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
    *) echo "LOAD_SIDE_USAGE unknown-option=$1" >&2; exit 2 ;;
  esac
done
# 两面并列的渲染抽成函数：自测与正式输出读的是同一段，不另写一份。
# awk 变量名不许叫 `load`（gawk 内建名），所以用 `lsf`；`-v` 与 `getline < …` 必须是同一个名字——
# 两处不一致时装载面整列打 ABSENT，看上去「两面都印了」，实际只有一面。
render_two_columns() { # $1 plan-summary.tsv $2 load-side.keyed
  awk -F'\t' -v lsf="$2" '
    BEGIN { while ((getline line < lsf) > 0) { split(line, p, "\t"); lc[p[1]] = p[2]; lg[p[1]] = p[3] } }
    NR > 1 { printf "%-52s 计划面=%-14s gaps=%-5s 装载面=%-14s gaps=%s\n", $1, $2, $6, (($1 in lc) ? lc[$1] : "ABSENT"), (($1 in lg) ? lg[$1] : "-") }
  ' "$1"
}

if [ "$SELF_TEST" = "1" ]; then
  selftest_dir=$(mktemp -d) || { echo "LOAD_SIDE_SELFTEST failed reason=mktemp" >&2; exit 3; }
  printf 'artifact\tclass\tverdict\tbucket\tfirst-code\tgaps\texit\tseconds\n' > "$selftest_dir/plan.tsv"
  printf 'a.jar\tPLAN_OK\tPASS a.jar\t\t\t0\t0\t1\n' >> "$selftest_dir/plan.tsv"
  printf 'a.jar\tPASS\t0\n' > "$selftest_dir/load.keyed"
  rendered=$(render_two_columns "$selftest_dir/plan.tsv" "$selftest_dir/load.keyed")
  rm -rf "$selftest_dir"
  if grep -q 'ABSENT' <<< "$rendered"; then
    echo "LOAD_SIDE_SELFTEST failed detail=两栏并排出现 ABSENT（-v 与 getline 的变量名不一致就会这样）" >&2
    printf '%s\n' "$rendered" >&2
    exit 3
  fi
  if ! grep -q '计划面=PLAN_OK' <<< "$rendered"|| ! grep -q '装载面=PASS' <<< "$rendered"; then
    echo "LOAD_SIDE_SELFTEST failed detail=两栏没有同时出现（计划面=PLAN_OK / 装载面=PASS）" >&2
    printf '%s\n' "$rendered" >&2
    exit 3
  fi
  echo "LOAD_SIDE_SELFTEST ok cases=1"
  exit 0
fi

for required in CORPUS DIST HOST MAPPINGS LIBRARIES; do
  [ -n "${!required}" ] || { echo "LOAD_SIDE_USAGE missing=--$(echo "$required" | tr 'A-Z_' 'a-z-')" >&2; exit 2; }
done

mkdir -p "$OUT/logs" "$OUT/runs"
SUMMARY="$OUT/summary-load.tsv"

# 规则见 handoffs/acceptance-runbook.md §4.9（手册只留一处；这里是实现）。
# `fabric-api` 已不是平台身份（2026-12-13 用户口径）：它由独立模组提供，我们不垫类。
# 装载面与计划面**必须同源**，否则两面又变成不可比。这里只**报**配套状态，不擅自加件：
#   needed=yes 表示本语料里有制品在 fabric.mod.json 的 depends 里声明 fabric-api；
#   present=no  表示语料里没有那份 jar —— 那类制品会被按依赖缺失拒，那是正确行为，不是产品变差。
FABRIC_API_JAR="fabric-api-0.92.12+1.20.1.jar"
fabric_api_present=no
fabric_api_needed=no
if find "$CORPUS" -maxdepth 2 -name "$FABRIC_API_JAR" | grep -q .; then fabric_api_present=yes; fi
while IFS= read -r one_jar; do
  [ -n "$one_jar" ] || continue
  depends=$(unzip -p "$one_jar" 'fabric.mod.json' 2>/dev/null | tr -d '
' | sed -n 's/.*"depends"[[:space:]]*:[[:space:]]*{\([^}]*\)}.*/\1/p')
  [ -n "$depends" ] || continue
  if grep -q '"fabric-api"' <<< "$depends"; then fabric_api_needed=yes; break; fi
done < <(find "$CORPUS" -maxdepth 2 -name '*.jar' | sort)
# 三个字段各答一个问题，名字不许互借（审计 B 的第二处）：装载面**不做** staging，
# 所以这里没有 `fabric-api-staged` 这个量——旧字段把「语料里有没有这件 jar」也印成同名字段，
# 与 acceptance-run.sh 里「需要且已放入」同名字不同义，读的人一定把它们当同一个数。
#   needed=yes|no                 语料里有制品在 depends 里声明 fabric-api 吗
#   present=yes|no                语料**里**有没有 fabric-api 这件 jar（只谈语料，不谈我们放没放）
#   corpus-has-jar=yes|no         与 present 同源，保留一栏好让 grep 旧字段的人不至于静默读不到
# 这一行**必须同时进 artifact**：它只打在 stdout 上时就只活在 CI 步骤日志里，而本仓
# `gh api actions/jobs/<id>/logs` 对慢作业返回 0 字节——「证据只在日志里」等于不存在
# （#591 的假阴性就是这么躲过 CI 与人工眼的）。所以同时写 `$OUT/fabric-api.txt`（随 load-side 目录上传），
# 由 `acceptance-ci-report.sh` 读回来印在 report.md；读不到时它印 ABSENT，不许当成 needed=yes。
echo "LOAD_SIDE_FABRIC_API needed=$fabric_api_needed present=$fabric_api_present corpus-has-jar=$fabric_api_present" \
  | tee "$OUT/fabric-api.txt"

# 列名（2026-12-13 改名，**位置不变**）：第 3 列仍是**件数**（PARTIALLY_EFFECTIVE 的报告件数，含 jarjar 子模组），
# 第 4 列是 `Kind.GAP` 明细行数。读侧一律**按表头名取列**（runbook §「下游读表」），位置只在表头缺名字时兜底
# 并打 `position-fallback`——「加列/改名不破坏位置」是礼貌，不是读侧可以不核名字的理由。
# 第 11 列 `not-effective-lines` 的定义与三条判据见 handoffs/acceptance-runbook.md §4.8（列只许往后加）。
printf 'artifact\tclass\tpartial-report-artifacts\tgap-detail-lines\tfirst-gap\tgap-codes\tnamespace\texit\tseconds\tenv-first\tnot-effective-lines\n' > "$SUMMARY"

# ---- 输入暂存：按版本 json 解析出这一版的库集（给了才做） ----
LIB_SPEC=$LIBRARIES
if [ -n "$VERSION_JSON" ]; then
  STAGED_LIBS="$OUT/libraries"
  rm -rf "$STAGED_LIBS"; mkdir -p "$STAGED_LIBS"
  python - "$VERSION_JSON" "$(dirname "$(dirname "$(dirname "$(dirname "$(cd "$(dirname "$VERSION_JSON")" && pwd)")")")")" > "$OUT/logs/library-list.txt" <<'PY'
import json, os, sys
version_json = sys.argv[1]
# meta 根：<meta>/versions/<ver>/<ver>.json
meta = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(version_json))))
data = json.load(open(version_json, encoding="utf-8"))
for lib in data.get("libraries", []):
    downloads = lib.get("downloads", {})
    artifact = downloads.get("artifact", {})
    path = artifact.get("path")
    if not path:
        continue
    full = os.path.join(meta, "libraries", path)
    if os.path.isfile(full):
        print(full)
PY
  staged=0
  while IFS= read -r libjar; do
    libjar=${libjar%$'\r'}
    [ -n "$libjar" ] || continue
    ln -f "$(cygpath -m "$libjar")" "$STAGED_LIBS/" 2>/dev/null || cp "$libjar" "$STAGED_LIBS/" || true
    staged=$((staged + 1))
  done < "$OUT/logs/library-list.txt"
  echo "LOAD_SIDE libs.staged=$staged from=$VERSION_JSON"
  LIB_SPEC=$STAGED_LIBS
fi

# ---- classpath：loader dist + 依赖 jar 目录 ----
# 一律先绝对化：`--dist build/loader-dist` 这类相对入参一旦在子目录里被引用（例如整批面里 cd 进运行目录），
# JVM 就找不到 `dev.unimute.host`，报出来的却是「探针编译不过」——实测整批面「1 秒 exit=1」就是这个。
abspath() {
  case "$1" in
    /*|[A-Za-z]:[/\]*) printf '%s' "$1" ;;
    *) printf '%s/%s' "$PWD" "$1" ;;
  esac
}
DIST=$(abspath "$DIST")
if [ -n "$LIB_SPEC" ]; then LIB_SPEC=$(abspath "$LIB_SPEC"); fi
CP_FILE="$OUT/logs/classpath.txt"
: > "$CP_FILE"
DIST_NATIVE=$(cygpath -m "$DIST" 2>/dev/null || echo "$DIST")
printf '%s\n' "$DIST_NATIVE/unimute-loader.jar" >> "$CP_FILE"
for jar in "$DIST"/lib/*.jar; do
  [ -f "$jar" ] || continue
  printf '%s\n' "$(cygpath -m "$jar" 2>/dev/null || echo "$jar")" >> "$CP_FILE"
done
# 宿主加载器自己（以及被它引用到的装配代码）由 app 加载器解析，它要看见这一版的游戏库：
# 缺 joptsimple/OptionSpec 这类 MC 依赖时装配会在 System.out 的反射入口上 NoClassDefFoundError。
# 属于**输入**（与 CI 的 mc-inputs 同一角色），不是产品逻辑。
for jar in "$LIB_SPEC"/*.jar; do
  [ -f "$jar" ] || continue
  printf '%s\n' "$(cygpath -m "$jar" 2>/dev/null || echo "$jar")" >> "$CP_FILE"
done
# classpath 分隔符按平台取：Windows（msys/cygwin）是 `;`，POSIX 是 `:`。
# 上一版写死 `;`，在 Linux runner 上整条 classpath 被读成一个不存在的路径 —— 探针连编译都过不去、
# JVM 直接 exit 1，45 件全记成 NOT_MEASURED。这一行以后还会有人碰，所以不写单边硬编码。
if command -v cygpath >/dev/null 2>&1; then SEP=';'; else SEP=':'; fi
CP=$(paste -sd"$SEP" "$CP_FILE")
# 与上一行同一个道理：`cygpath` 只在 msys/cygwin 上有，Linux runner 上没有它。
# 原来这里没有 `|| echo` 兜底 -> `$PROBE` 变成空串 -> java 收到一个空参数、exit 1，
# 报出来的却是「无参数跑探针必须退出 2」，看起来像探针坏了。
PROBE=$(cygpath -m "$REPO/scripts/load-side/HostAssembleProbe.java" 2>/dev/null || printf '%s' "$REPO/scripts/load-side/HostAssembleProbe.java")

"$JAVA_BIN" --class-path "$CP" "$PROBE" >/dev/null 2>&1
usage_code=$?
if [ "$usage_code" -ne 2 ]; then
  echo "LOAD_SIDE_FAILED kind=probe-usage-exit exit=$usage_code（无参数跑探针必须退出 2）" >&2
  exit 3
fi

total=0; pass=0; partial=0; refused=0; notrun=0; batch_refused=0; batch_our_debt=0
# DID_NOT_RUN 的四个来源分开计数：「没跑起来」这一个词下，超时/参数错/我方中止/无判决行是四件事。
notrun_timeout=0; notrun_usage=0; notrun_abort=0; notrun_noverdict=0; notrun_other=0
GROUP=load
: > "$OUT/not-run.txt"

# ---------- 整批模式（--batch）：**一个 JVM、一次 assemble、整批 45 件** ----------
# 与逐件面回答的是两个问题：逐件面问「这一件自己交给宿主行不行」，整批面问「玩家把它们一起装上会怎样」。
# 依赖族只有在整批面上才有意义——逐件面里每一件的装载集合只有它自己，任何跨制品依赖都必然缺席。
if [ "$BATCH" = "1" ]; then
  GROUP=batch
  PROVIDERS="$OUT/logs/providers.tsv"
  bash "$HERE/lib/corpus-modids.sh" "$CORPUS" > "$PROVIDERS" 2>/dev/null || : > "$PROVIDERS"
  providers_total=$(wc -l < "$PROVIDERS" | tr -d ' ')
  providers_ids=$(cut -f1 "$PROVIDERS" 2>/dev/null | sort -u | wc -l | tr -d ' ')
  echo "providers_total=${providers_total:-0} ids=${providers_ids:-0} path=$PROVIDERS"
  mapfile -t ALL_JARS < <(find "$CORPUS" -maxdepth 2 -name '*.jar' | sort)

  # 按来源格式分组跑：玩家真实形态就是「一个实例里同一加载器格式的模组一起装」，
  # 把 fabric 与 forge 混在同一个集合里会被 MOD_ID_DUPLICATE 整批拒（architectury/patchouli/geckolib/create
  # 各有两份），那一拒是对的——错的是把两种格式塞进同一次装配。组内按 modId 去重并写明规则。
  run_batch_group() {
    local fmt=$1 jar name dup id art kind f ns reason
    local -a group_jars=() selected=()
    for jar in "${ALL_JARS[@]}"; do
      read -r f ns reason <<< "$(artifact_namespace "$jar")"
      [ "$f" = "$fmt" ] || continue
      group_jars+=("$jar")
    done
    [ "${#group_jars[@]}" -gt 0 ] || return 0
    local -A SEEN_ID=()
    local dropped=0
    for jar in "${group_jars[@]}"; do
      name=$(basename "$jar"); dup=""
      while IFS=$(printf '\t') read -r id art kind; do
        [ "$art" = "$name" ] || continue
        [ "$kind" = "self" ] || continue
        if [ -n "${SEEN_ID[$id]:-}" ]; then dup=$id; break; fi
      done < "$PROVIDERS"
      if [ -n "$dup" ]; then
        dropped=$((dropped + 1))
        echo "batch.dedupe group=$fmt dropped=$name reason=modid-duplicate id=$dup"
        continue
      fi
      while IFS=$(printf '\t') read -r id art kind; do
        [ "$art" = "$name" ] || continue
        [ "$kind" = "self" ] || continue
        SEEN_ID[$id]=$name
      done < "$PROVIDERS"
      selected+=("$jar")
    done
    echo "batch.dedupe group=$fmt kept=${#selected[@]} dropped=$dropped rule=组内按 jar 文件名排序，同一 modId 只留第一件"

    local gdir="$OUT/runs/batch-$fmt" blog="$OUT/logs/batch-$fmt.stdout" berg="$OUT/logs/batch-$fmt.stderr"
    mkdir -p "$gdir"
    local started brc bsec
    started=$(date +%s)
    local -a args=(--host "$(cygpath -m "$HOST" 2>/dev/null || echo "$HOST")"
                   --mappings "$(cygpath -m "$MAPPINGS" 2>/dev/null || echo "$MAPPINGS")"
                   --libraries "$(cygpath -m "$LIB_SPEC" 2>/dev/null || echo "$LIB_SPEC")"
                   --game-dir "$(cygpath -m "$gdir" 2>/dev/null || echo "$gdir")"
                   --detail-out "$OUT/logs/batch-$fmt.detail.txt")
    for jar in "${selected[@]}"; do
      args+=(--artifact "$(cygpath -m "$jar" 2>/dev/null || echo "$jar")")
    done
    # 不 cd 进 gdir：$CP 里的 --dist 可能是相对路径，进了子目录就解析不到——
    # 上一次整批面「1 秒 exit=1、stderr 说 dev.unimute.host 不存在」就是这个原因，不是产品缺陷。
    timeout "$LIMIT" "$JAVA_BIN" --class-path "$CP" "$PROBE" "${args[@]}" > "$blog" 2> "$berg"
    brc=$?
    bsec=$(( $(date +%s) - started ))
    echo "batch group=$fmt exit=$brc elapsed_s=$bsec jars=${#selected[@]}"

    local g_total=0 g_pass=0 g_part=0 g_ref=0 g_notrun=0 g_batch_refused=0 g_our_debt=0
    g_total=${#selected[@]}
    if [ "$brc" -eq 1 ]; then
      # 整批级拒绝：不是 N 件各自被拒。单列 REFUSED_BATCH 并带码——没有码的拒绝等于没说。
      g_batch_refused=1
      g_notrun=$g_total
      local refusal_line refusal_code
      refusal_line=$(grep -a -m1 -E '^LOAD_REFUSED' "$blog" 2>/dev/null || true)
      refusal_code=$(printf '%s' "$refusal_line" | sed -n 's/.*code=\([A-Za-z0-9_]*\).*/\1/p')
      # 口径分界（2026-12-13 项目经理裁定）：`DEPENDENCY_UNRESOLVABLE` / `ENTRYPOINT_ARGUMENT_UNSUPPORTED`
      # 这类「我们没做到」的码，不许写成 REFUSED_BATCH（那是真冲突/真模组缺陷的名字），
      # 而要写成 BATCH_OUR_DEBT=1 —— 含义是「整批降级为我方债」，玩家侧应当继续加载并在摘要里看到。
      if is_our_debt_refusal_code "$refusal_code"; then
        g_our_debt=1
      fi
      if [ "${g_our_debt:-0}" = "1" ]; then
        echo "LOAD_BATCH_OUR_DEBT group=$fmt code=${refusal_code:-<none>} jars=$g_total line=$(printf '%s' "${refusal_line:-<none>}" | cut -c1-600)"
      else
        echo "LOAD_REFUSED_BATCH group=$fmt code=${refusal_code:-<none>} jars=$g_total line=$(printf '%s' "${refusal_line:-<none>}" | cut -c1-600)"
      fi
      # 拒绝面也要给 unresolved 行：读者要能一眼看出「真被拒（有码）」还是「驱动挂了（无码、stdout 空）」。
      echo "LOAD_UNRESOLVED group=$fmt count=-(batch-refused)"
      echo "batch.stdout(head)=$(head -n 3 "$blog" 2>/dev/null | tr '\n' ' ')"
      echo "batch.stderr(head)=$(head -n 3 "$berg" 2>/dev/null | tr '\n' ' ')"
      for jar in "${selected[@]}"; do
        printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$(basename "$jar")" "DID_NOT_RUN" "-" "-" "-" "-" "-" "$brc" "$bsec" "-" "-" >> "$SUMMARY"
      done
      if [ "${g_our_debt:-0}" = "1" ]; then
        echo "LOAD_SIDE group=batch-$fmt total=$g_total PASS(load)=0 PARTIAL_LOAD=0 BATCH_OUR_DEBT=1 DID_NOT_RUN=$g_notrun load_rate=NOT_APPLICABLE(batch-our-debt-code=${refusal_code:-none})"
      else
        echo "LOAD_SIDE group=batch-$fmt total=$g_total PASS(load)=0 PARTIAL_LOAD=0 REFUSED_BATCH=1 DID_NOT_RUN=$g_notrun load_rate=NOT_APPLICABLE(batch-refused-code=${refusal_code:-none})"
      fi
    elif [ "$brc" -ne 0 ] || ! grep -qa '^LOAD_ARTIFACT ' "$blog"; then
      g_notrun=$g_total
      {
        echo "整批组没跑起来 group=$fmt exit=$brc"
        echo "  verdict=$(grep -a -m1 -E '^LOAD_NOT_RUN|^LOAD_REFUSED|^LOAD_PROBE_THREW' "$blog" 2>/dev/null)"
        echo "  stderr-first=$(head -n 1 "$berg" 2>/dev/null)"
      } >> "$OUT/not-run.txt"
      for jar in "${selected[@]}"; do
        printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$(basename "$jar")" "DID_NOT_RUN" "-" "-" "-" "-" "-" "$brc" "$bsec" "-" "-" >> "$SUMMARY"
      done
      echo "LOAD_SIDE group=batch-$fmt total=$g_total PASS(load)=0 PARTIAL_LOAD=0 REFUSED=0 DID_NOT_RUN=$g_notrun load_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=$g_notrun)"
    else
      # 分母是这批 jar 的件数：探针报的 artifact 行可能多于 jar 数（一件里多份 mod 元数据），
      # 多出来的不能进分母，否则总数与语料对不上（实测 4 件报出 6 行）。
      g_total=${#selected[@]}
      local extra=0
      local row aname averdict agaps aclass
      while IFS= read -r row; do
        case "$row" in
          LOAD_ARTIFACT*)
            aname=$(printf '%s' "$row" | sed -n 's/.*artifact=\([^ ]*\) .*/\1/p')
            averdict=$(printf '%s' "$row" | sed -n 's/.*verdict=\([A-Z_]*\).*/\1/p')
            agaps=$(printf '%s' "$row" | sed -n 's/.* gaps=\([0-9-]*\).*/\1/p')
            case "$averdict" in
              FULLY_EFFECTIVE) aclass="PASS"; g_pass=$((g_pass + 1)) ;;
              PARTIALLY_EFFECTIVE) aclass="PARTIAL_LOAD"; g_part=$((g_part + 1)) ;;
              REFUSED) aclass="REFUSED"; g_ref=$((g_ref + 1)) ;;
              *) aclass="DID_NOT_RUN"; g_notrun=$((g_notrun + 1)) ;;
            esac
            case "$aname" in *.jar) : ;; *) extra=$((extra + 1)) ;; esac
            printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$aname" "$aclass" "${agaps:--}" "-" "-" "-" "-" "$brc" "$bsec" "-" "-" >> "$SUMMARY"
            echo "[batch-$fmt $g_total] artifact=$aname class=$aclass verdict=$averdict gaps=${agaps:--}"
            ;;
        esac
      done < "$blog"
      local unresolved_line
      unresolved_line=$(grep -a -m1 -E '^LOAD_UNRESOLVED ' "$blog" || echo "LOAD_UNRESOLVED count=-(整批组日志里没有这一行)")
      echo "LOAD_UNRESOLVED group=$fmt ${unresolved_line} jars=$g_total extra-artifacts=$extra"
      if [ "$g_notrun" -gt 0 ]; then
        echo "LOAD_SIDE group=batch-$fmt total=$g_total PASS(load)=$g_pass PARTIAL_LOAD=$g_part REFUSED=$g_ref DID_NOT_RUN=$g_notrun load_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=$g_notrun)"
      else
        echo "LOAD_SIDE group=batch-$fmt total=$g_total PASS(load)=$g_pass PARTIAL_LOAD=$g_part REFUSED=$g_ref DID_NOT_RUN=$g_notrun load_rate=$(awk -v p="$g_pass" -v tt="$g_total" 'BEGIN { if (tt > 0) printf "%.4f", p/tt; else print "NA" }')"
      fi
    fi
    total=$((total + g_total)); pass=$((pass + g_pass)); partial=$((partial + g_part))
    refused=$((refused + g_ref)); notrun=$((notrun + g_notrun)); batch_refused=$((batch_refused + g_batch_refused)); batch_our_debt=$((batch_our_debt + g_our_debt))
  }

  for fmt in fabric forge neoforge multi unknown; do
    run_batch_group "$fmt"
  done
else
while IFS= read -r jar; do
  [ -n "$jar" ] || continue
  name=$(basename "$jar")
  total=$((total + 1))
  started=$(date +%s)
  gamedir="$OUT/runs/${name%.jar}"
  mkdir -p "$gamedir"
  # 与计划面同一套规则（lib/artifact-namespace.sh）：forge/neoforge 面写的是 mojmap 名，不喂这个开关
  # 装载面会少一层成员投影，缺口码分布就与计划面不可比。
  read -r art_format art_ns art_reason <<< "$(artifact_namespace "$jar")"
  echo "target-namespace=$art_ns artifact=$name format=$art_format reason=$art_reason"
  timeout "$LIMIT" "$JAVA_BIN" --class-path "$CP" "$PROBE" \
    --host "$(cygpath -m "$HOST" 2>/dev/null || echo "$HOST")" \
    --mappings "$(cygpath -m "$MAPPINGS" 2>/dev/null || echo "$MAPPINGS")" \
    --libraries "$(cygpath -m "$LIB_SPEC" 2>/dev/null || echo "$LIB_SPEC")" \
    --artifact "$(cygpath -m "$jar" 2>/dev/null || echo "$jar")" \
    --game-dir "$(cygpath -m "$gamedir" 2>/dev/null || echo "$gamedir")" \
    --detail-out "$OUT/logs/$name.detail.txt" \
    > "$OUT/logs/$name.stdout" 2> "$OUT/logs/$name.stderr"
  rc=$?
  seconds=$(( $(date +%s) - started ))
  # partial-report-artifacts(旧名 gap-artifacts) = 有缺口的**件数**（产品 Summary.gaps，= PARTIALLY_EFFECTIVE 件数）；
  # gap-detail-lines(旧名 gap-lines) = Kind.GAP 的**明细行数**。过渡期两套列名都认：新名优先、旧名回退。
  # **回读纪律**：这两条 sed 的反引用必须写成字面「反斜杠 + 1」——2026-12-13 同一处被写成控制字符 0x01（三次），
  # 解析结果恒为一个不可见字符，`[ "$gaps" -eq 0 ]` 于是永远判错，而日志照常打印「一切正常」。
  # 改完必须 `grep -n partial-report-artifacts= | od -c` 回读该行，`bash -n` 通过不算数。
  gaps=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*partial-report-artifacts=\([0-9]*\).*/\1/p')
  if [ -z "$gaps" ]; then
    gaps=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*gap-artifacts=\([0-9]*\).*/\1/p')
  fi
  gaplines=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*gap-detail-lines=\([0-9]*\).*/\1/p')
  if [ -z "$gaplines" ]; then
    gaplines=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*gap-lines=\([0-9]*\).*/\1/p')
  fi
  firstgap=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*first-gap=\([A-Za-z0-9_-]*\).*/\1/p')
  gapcodes=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*gap-codes=\([A-Za-z0-9_,-]*\).*/\1/p')
  # 没生效明细条数（探针 not-effective-lines=）。取不到就是取不到：留空，落到行里写 `-`，
  # **不许写 0**——「这件确实一条没生效明细都没有」与「这一栏我们没测到」是两个事实，
  # 折成同一个 0 之后，runbook §4.8 的「藏账」判据就再也没法用了。
  nel=$(grep -a -m1 -o '^LOAD artifact=.*' "$OUT/logs/$name.stdout" | sed -n 's/.*not-effective-lines=\([0-9]*\).*/\1/p')
  # 环境观测码（INSTANCE_*）不是缺口：挪到 env-first，不进 first-gap、不计入 gap-lines。
  envfirst=""
  if is_env_observation_code "$firstgap"; then envfirst="$firstgap"; firstgap=""; fi
  klass=""
  if [ "$rc" -eq 1 ]; then
    klass="REFUSED"
    refused=$((refused + 1))
  elif [ "$rc" -ne 0 ] || [ -z "$gaps" ]; then
    # DID_NOT_RUN 不是一个桶：这一个词里压着四件事，读数完全不同（审计定：按退出码拆开）。
    #   TIMEOUT      rc=124  `timeout` 到点杀掉 —— 慢，不是判不了
    #   USAGE        rc=2    参数错（我们命令行写坏）—— 我方缺陷，不是模组
    #   ABORT        rc=3    加载器自行中止/崩溃（有 `LOAD_NOT_RUN … reason=` 行时是带判定的中止；
    #                        没有 verdict 行时按崩溃记，并在 not-run.txt 里写 `verdict=none`）
    #   NO_VERDICT   rc=0    进程正常退出但**没有任何判决行** —— 真没跑起来，不是被拒绝
    #   OTHER        其它退出码：照样记，不许并进上面任何一个（压成一个词就是今天这一课）
    case "$rc" in
      124) klass="DID_NOT_RUN_TIMEOUT"; notrun_timeout=$((notrun_timeout + 1)) ;;
      2)   klass="DID_NOT_RUN_USAGE";   notrun_usage=$((notrun_usage + 1)) ;;
      3)   klass="DID_NOT_RUN_ABORT";   notrun_abort=$((notrun_abort + 1)) ;;
      0)   klass="DID_NOT_RUN_NO_VERDICT"; notrun_noverdict=$((notrun_noverdict + 1)) ;;
      *)   klass="DID_NOT_RUN_OTHER";   notrun_other=$((notrun_other + 1)) ;;
    esac
    notrun=$((notrun + 1))
    verdict_line=$(grep -a -m1 -E '^LOAD_NOT_RUN|^LOAD_REFUSED' "$OUT/logs/$name.stdout" 2>/dev/null)
    {
      echo "artifact=$name exit=$rc class=$klass"
      echo "  command=$JAVA_BIN --class-path <classpath> $PROBE --host $HOST --mappings $MAPPINGS --libraries $LIB_SPEC --artifact $jar"
      echo "  verdict=${verdict_line:-none（没有判决行：按「没跑起来」处理，不记「被拒绝」）}"
      echo "  stderr-first=$(head -n 1 "$OUT/logs/$name.stderr" 2>/dev/null)"
      echo "  stdout-tail=$(tail -n 1 "$OUT/logs/$name.stdout" 2>/dev/null)"
    } >> "$OUT/not-run.txt"
    gaps="${gaps:--}"
  elif [ "$gaps" -eq 0 ]; then
    klass="PASS"
    pass=$((pass + 1))
  else
    klass="PARTIAL_LOAD"
    partial=$((partial + 1))
  fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$name" "$klass" "$gaps" "${gaplines:--}" "${firstgap:--}" "${gapcodes:--}" "$art_ns" "$rc" "$seconds" "${envfirst:--}" "${nel:--}" >> "$SUMMARY"
  echo "[load $total] artifact=$name class=$klass gap-artifacts=$gaps gap-lines=${gaplines:--} not-effective-lines=${nel:--} rc=$rc"
done < <(find "$CORPUS" -maxdepth 2 -name '*.jar' | sort)
fi

# 首条码自检（两条，都是「读数形态」而不是业务判断）：
#   A. `first-gap` 只许装**码**：任何一件的首条码落在环境观测标签集合里 = 环境噪声混进了缺口栏（判失败）。
#   B. `gap-lines > 0` 而首条码为空 = **丢账形态**（有明细却没算出码）：逐件打一行诊断，不许当「无缺口」。
# 这两条以前靠人眼看表，结果 9 件 `INSTANCE_NONE` 被读成「9 件各有缺口」，Patchouli 的 14 行明细被读成「无缺口」。
firstgap_values=$(awk -F'\t' 'NR>1 && $5 != "" && $5 != "-" {print $5}' "$SUMMARY" | sort -u)
bad_env=""
while IFS= read -r code; do
  [ -n "$code" ] || continue
  if is_env_observation_code "$code"; then bad_env="$bad_env $code"; fi
done <<< "$firstgap_values"
if [ -n "$bad_env" ]; then
  echo "LOAD_SIDE_FAILED kind=first-gap-has-observation codes=$bad_env（环境观测标签不许进 first-gap；见 scripts/lib/env-observation.sh）" >&2
  exit 3
fi
echo "LOAD_SIDE_CHECK first_gap_env_labels=0 first_gap_codes=$(printf '%s' "$firstgap_values" | tr '\n' ',' | sed 's/,$//')"
awk -F'\t' 'NR>1 && $4 != "" && $4 != "-" && ($5 == "" || $5 == "-") { printf "LOAD_SIDE_ROW_CHECK artifact=%s gap-lines=%s first-gap=-（有明细却没算出首条码：明细的 code 不是码形，或该件缺 code）\n", $1, $4 }' "$SUMMARY"

# 列数自检：表头几个字段，每一行就必须几个字段。
# 冲掉过一次：加了 gap-codes 列却只补了表头、没补行格式的第 9 个 %s，printf 把最后一个实参按格式重放，
# 于是每一件写成「一行 8 字段 + 一行只有秒数」；下游按制品取名时读到的是 12、13 这类秒数。
# 「表头对、行错位」在报表里最难看出来——每个数看上去都还是数字。
expected=$(head -1 "$SUMMARY" | awk -F'\t' '{print NF}')
bad_rows=$(awk -F'\t' -v want="$expected" 'NF != want { printf "%d(%d) ", NR, NF }' "$SUMMARY")
if [ -n "$bad_rows" ]; then
  echo "LOAD_SIDE_FAILED kind=column-count detail=表头 $expected 列，行不符的行号(实际列数): $bad_rows" >&2
  exit 3
fi

{
  echo "装载面读数：制品交给 HostLauncher.assemble（与 launch 起游戏之前同一段装配），判定读 LoadReport.gaps。"
  echo "口径：PASS(load) = 装配成功且 gaps==0；PARTIAL_LOAD（gaps>0）= 债，不是通过；"
  echo "      REFUSED = 加载器带码拒绝；DID_NOT_RUN = 没跑起来（命令行/依赖缺），不是拒绝。"
  echo "      三列不同源、单位不同：gap-artifacts=件数（判 PASS(load) 只认它）、gap-lines=GAP 明细行数、"
  echo "      not-effective-lines=全部没生效明细行数（含事件/入口点/注入 LOCATED）；后者是 '-' 表示没测到，不是 0。"
  echo "      本表与计划面（judge-corpus 的 PLAN_OK）是两面，不许合成一个通过率。"
  echo "corpus=$CORPUS"
  echo "loader.jar=$(sha256sum "$DIST/unimute-loader.jar" | cut -d' ' -f1)"
  echo "host.jar=$(sha256sum "$HOST" | cut -d' ' -f1)"
  echo "mappings=$(sha256sum "$MAPPINGS" | cut -d' ' -f1)"
  echo "libraries=$LIB_SPEC"
  echo "total=$total PASS(load)=$pass PARTIAL_LOAD=$partial REFUSED=$refused DID_NOT_RUN=$notrun"
} > "$OUT/README.txt"

if [ "$GROUP" = "batch" ] && { [ "$batch_refused" -gt 0 ] || [ "$batch_our_debt" -gt 0 ]; }; then
  # 有任何一组是整批级拒绝：聚合面不给比率，也不把这些件写成 REFUSED（那是判决语义的错用）。
  echo "LOAD_SIDE group=batch-all total=$total PASS(load)=$pass PARTIAL_LOAD=$partial REFUSED=$refused REFUSED_BATCH=$batch_refused BATCH_OUR_DEBT=$batch_our_debt DID_NOT_RUN=$notrun load_rate=NOT_APPLICABLE(batch-refused-or-our-debt)"
elif [ "$GROUP" = "batch" ]; then
  echo "LOAD_SIDE group=batch-all total=$total PASS(load)=$pass PARTIAL_LOAD=$partial REFUSED=$refused DID_NOT_RUN=$notrun load_rate=$(awk -v p="$pass" -v t="$total" 'BEGIN { if (t>0) printf "%.4f", p/t; else print "NA" }')"
elif [ "$notrun" -gt 0 ]; then
  echo "LOAD_SIDE group=$GROUP total=$total PASS(load)=$pass PARTIAL_LOAD=$partial REFUSED=$refused DID_NOT_RUN=$notrun load_rate=NOT_APPLICABLE(denominator-invalid: DID_NOT_RUN=$notrun)"
else
  echo "LOAD_SIDE group=$GROUP total=$total PASS(load)=$pass PARTIAL_LOAD=$partial REFUSED=$refused DID_NOT_RUN=$notrun load_rate=$(awk -v p="$pass" -v t="$total" 'BEGIN { if (t>0) printf "%.4f", p/t; else print "NA" }')"
fi

if [ "$notrun" -gt 0 ]; then
  echo "--- 没跑起来的清单（按退出码分档，命令行与判决行原文，$notrun 件）："
  echo "LOAD_SIDE not_run_breakdown total=$notrun timeout=$notrun_timeout usage=$notrun_usage abort=$notrun_abort no-verdict=$notrun_noverdict other=$notrun_other"
  cat "$OUT/not-run.txt"
fi

if [ -n "$PLAN_SUMMARY" ] && [ -f "$PLAN_SUMMARY" ]; then
  echo "--- 两面并列（计划面 = judge-corpus；装载面 = 本脚本；任一栏 ABSENT 表示该栏没有这件）"
  awk -F'\t' 'NR>1 { class[$1]=$2; gaps[$1]=$3 } END { for (a in class) printf "%s\t%s\t%s\n", a, class[a], gaps[a] }' \
    "$SUMMARY" | sort > "$OUT/logs/load-side.keyed"
  render_two_columns "$PLAN_SUMMARY" "$OUT/logs/load-side.keyed"
fi
