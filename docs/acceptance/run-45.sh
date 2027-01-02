#!/usr/bin/env bash
# 逐件（带依赖闭包）/ 分组跑 LoaderMain --run（装载面），把每次日志落到 out/logs/。
# 只读驱动：不判、不改产品；判据在 docs/acceptance/check-true-pass.sh。
#
# 用法：
#   bash run-45.sh --dist <dist> --libraries <dir> --host <client.jar> --mappings <tiny>
#                  --version-json <json> --corpus <dir> --out <dir> [--closure closure.tsv]
#                  [--mode single|group] [--group all|overall|maid|create|render]
#                  [--only <artifact.jar>] [--timeout 300] [--heap 3g]
set -uo pipefail

REPO=${REPO:-$(cd "$(dirname "$0")/../.." && pwd)}
DIST=""; LIBRARIES=""; HOST=""; MAPPINGS=""; VERSION_JSON=""; CORPUS=""; OUT=""; CLOSURE=""
MODE=single; GROUP=all; ONLY=""; JARS_ARG=""; NS_FILTER=""; LIMIT=300; HEAP=3g
VERDICT_ONLY=""; VERDICT_ERR=""; VERDICT_RC=1
while [ $# -gt 0 ]; do
  case "$1" in
    --dist) DIST=$2; shift 2;;
    --libraries) LIBRARIES=$2; shift 2;;
    --host) HOST=$2; shift 2;;
    --mappings) MAPPINGS=$2; shift 2;;
    --version-json) VERSION_JSON=$2; shift 2;;
    --corpus) CORPUS=$2; shift 2;;
    --out) OUT=$2; shift 2;;
    --closure) CLOSURE=$2; shift 2;;
    --mode) MODE=$2; shift 2;;
    --group) GROUP=$2; shift 2;;
    --only) ONLY=$2; shift 2;;
    --jars) JARS_ARG=$2; shift 2;;
    --ns) NS_FILTER=$2; shift 2;;
    --timeout) LIMIT=$2; shift 2;;
    --heap) HEAP=$2; shift 2;;
    --verdict-only) VERDICT_ONLY=$2; shift 2;;   # 只对一份已有日志抽判决（不跑 java），用于自证
    --verdict-stderr) VERDICT_ERR=$2; shift 2;;
    --verdict-exit) VERDICT_RC=$2; shift 2;;
    *) echo "usage error: $1" >&2; exit 2;;
  esac
done
# 自证入口：只对一份已有日志抽判决，**不起任何 java**。函数体从本文件里取（唯一实现，不复制一份）。
if [ -n "$VERDICT_ONLY" ]; then
  eval "$(sed -n '/^verdict_of() {/,/^}$/p' "$0")"
  [ -n "$VERDICT_ERR" ] || VERDICT_ERR=/dev/null
  printf 'verdict=%s
' "$(verdict_of "$VERDICT_ONLY" "$VERDICT_ERR" "$VERDICT_RC")"
  exit 0
fi

# OUT 必须绝对化：脚本后面会 `( cd "$rundir" )` 再用 `@$OUT/logs/classpath.args` 起 java，
# 相对路径在 cd 之后指向错误的位置，整件秒败（真机 CI 矩阵 7 件全 refused、seconds=0 的直接原因）。
# mkdir 失败时按原样留着——后面的 mkdir 自己会报，不在这里替它编故事。
if [ ! -d "$OUT" ]; then mkdir -p "$OUT" || true; fi
if [ -d "$OUT" ]; then OUT=$(cd "$OUT" && pwd); fi

# 输入路径同样必须绝对化：脚本自检在仓库根跑（相对路径碰巧能解析），而每件的真启动
# 是 `( cd "$rundir" )` 之后再起 java——DIST 的相对 classpath 条目（按 `$DIST/$entry` 拼接）、
# HOST/MAPPINGS/VERSION_JSON 的直接 argv、CORPUS 的制品查找，在 cd 之后全部指向错误位置
# （真机 CI 矩阵：自检 exit=2 正常、真跑秒出 ClassNotFoundException: LoaderMain）。
# 已是绝对路径（`/…` 或 Windows 盘符）的原样保留；不存在的交给各自的报错点点名，不编故事。
run45_abspath() {
  case "$1" in
    /*|[A-Za-z]:*) printf '%s' "$1" ;;
    *)
      if [ -d "$1" ]; then
        ( cd "$1" && pwd )
      elif [ -e "$1" ]; then
        printf '%s/%s' "$( cd "$( dirname "$1" )" && pwd )" "$( basename "$1" )"
      else
        printf '%s' "$1"
      fi
      ;;
  esac
}
for _path_var in DIST LIBRARIES HOST MAPPINGS VERSION_JSON CORPUS; do
  eval "_val=\${$_path_var}"
  eval "$_path_var=\$(run45_abspath \"\$_val\")"
done

for v in DIST LIBRARIES HOST MAPPINGS VERSION_JSON CORPUS OUT; do
  [ -n "${!v}" ] || { echo "missing required option" >&2; exit 2; }
done
mkdir -p "$OUT/logs"

# MSYS 路径 → Windows 形态（`C:/…`）。**两种入参都吃**：`/c/...` 与 `C:/...`。
# 空结果是必须失败的状态：`cygpath` 失败时 `$( )` 给出空串，而空串交给 java 的表现是
# 「缺少宿主 jar」或「找不到或无法加载主类」——那是**我们自己丢了一个参数**，不是模组的问题，
# 而这两种症状在日志里与「模组被拒」「没跑起来」长得一模一样。
NT() {
  local raw=$1 converted
  if command -v cygpath >/dev/null 2>&1; then
    converted=$(cygpath -m "$raw" 2>/dev/null) || converted=""
    if [ -z "$converted" ]; then
      case "$raw" in
        [A-Za-z]:[\\/]*) converted=$raw ;;          # 已经是 Windows 形态：原样用，不去猜
        *) echo "NT_FAILED path=$raw（cygpath -m 给不出结果）" >&2; return 1 ;;
      esac
    fi
  else
    converted=$raw
  fi
  printf '%s' "$converted"
}

# 转完必须核一次存在性：换形态丢字节的形态（`/c/…` 被吞成 `\c\…`）在 `-f` 之前是看不出来的。
NT_FILE() {
  local raw=$1 converted
  converted=$(NT "$raw") || return 1
  [ -f "$converted" ] || { echo "NT_FILE_MISSING raw=$raw converted=$converted" >&2; return 1; }
  printf '%s' "$converted"
}

NT_DIR() {
  local raw=$1 converted
  converted=$(NT "$raw") || return 1
  [ -d "$converted" ] || { echo "NT_DIR_MISSING raw=$raw converted=$converted" >&2; return 1; }
  printf '%s' "$converted"
}

. "$REPO/scripts/lib/artifact-namespace.sh"

CP_SEP=':'
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) CP_SEP=';' ;; esac
# classpath 里的每一项都要换成 Windows 形态再写进 argfile：MSYS 形态（`/c/…`）交给 Windows JDK
# 会直接变成「找不到或无法加载主类」，而那句话看起来像「发行件里没有主类」。
CP=""
while IFS= read -r entry; do
  [ -n "$entry" ] || continue
  case "$entry" in /*|[A-Za-z]:*) resolved=$entry ;; *) resolved="$DIST/$entry" ;; esac
  converted=$(NT "$resolved") || exit 4
  [ -e "$converted" ] || { echo "CP_MISSING entry=$resolved converted=$converted（classpath.txt 里的这一行找不到）" >&2; exit 4; }
  CP=${CP:+$CP$CP_SEP}$converted
done < "$DIST/classpath.txt"
# 运行库 classpath 只按 version.json 的 libraries 清单取**单一版本**：整目录 glob 会把
# meta/libraries 下多份 Guava（25.1/31.1/32.1/33.6）全塞进来，`find | sort` 让旧版先命中，
# 于是 25 件在 bootstrapRegistries 处报 NoSuchMethodError: ImmutableMap$Builder.buildOrThrow
# 被误归成 REGISTRY_NOT_BOOTSTRAPPED（run45-r8）。解析与 OS rules 过滤在 version-libraries.py。
LIB_LIST="$OUT/logs/libraries.txt"
if [ -z "$VERSION_JSON" ] || [ ! -f "$VERSION_JSON" ]; then
  echo "VERSION_JSON_MISSING path=$VERSION_JSON（无法按清单解析运行库）" >&2; exit 4
fi
VJ_NT=$(NT_FILE "$VERSION_JSON") || exit 4
LIB_NT_RESOLVE=$(NT_DIR "$LIBRARIES") || exit 4
LIB_PY=$(NT "$REPO/docs/acceptance/version-libraries.py") || exit 4
python "$LIB_PY" "$VJ_NT" "$LIB_NT_RESOLVE" > "$LIB_LIST" || {
  echo "LIBRARY_RESOLVE_FAILED version-json=$VERSION_JSON libraries=$LIBRARIES" >&2; exit 4; }
while IFS= read -r lib; do
  lib=${lib%$'\r'}
  [ -n "$lib" ] || continue
  converted=$(NT "$lib") || exit 4
  [ -e "$converted" ] || { echo "CP_MISSING entry=$lib（version.json 解析出的库找不到）" >&2; exit 4; }
  CP=${CP:+$CP$CP_SEP}$converted
done < "$LIB_LIST"
ARG_FILE="$OUT/logs/classpath.args"
{ printf -- '-cp\n'; printf '"%s"\n' "$CP"; } > "$ARG_FILE"
ARG_FILE_NT=$(NT_FILE "$ARG_FILE") || exit 4

HOST_NT=$(NT_FILE "$HOST") || exit 4
MAP_NT=$(NT_FILE "$MAPPINGS") || exit 4
VJ_NT=$(NT_FILE "$VERSION_JSON") || exit 4
LIB_NT=$(NT_DIR "$LIBRARIES") || exit 4
TSV="$REPO/scripts/corpus-1201.tsv"

# 最终形态落一份盘：跑不起来时先看这里，而不是去猜「是参数丢了还是模组被拒」。
{
  echo "# 一次调用的最终形态（本文件由 run-45.sh 生成，值就是递给 java 的那几个）"
  echo "CP_SEP=$CP_SEP"
  echo "ARG_FILE=$ARG_FILE"
  echo "ARG_FILE_NT=$ARG_FILE_NT"
  echo "HOST_NT=$HOST_NT"
  echo "MAP_NT=$MAP_NT"
  echo "LIB_NT=$LIB_NT"
  echo "VJ_NT=$VJ_NT"
  echo "classpath.entries=$(printf '%s' "$CP" | tr "$CP_SEP" '\n' | grep -c . || true)"
  echo "cp.head=$(printf '%s' "$CP" | cut -c1-200)"
} > "$OUT/logs/invocation.txt"

java "@$ARG_FILE_NT" dev.unimute.host.LoaderMain > "$OUT/logs/selfcheck.stdout" 2> "$OUT/logs/selfcheck.stderr"
SC=$?
echo "classpath-selfcheck exit=$SC (expect 2)"
# 自检失败时把 stderr 首行贴出来：这一档几乎总是「classpath 那一串不对」，而不是加载器拒绝。
[ "$SC" = 2 ] || { echo "SELFCHECK_FAILED exit=$SC stderr.tail=$(tail -3 "$OUT/logs/selfcheck.stderr" | tr '\n' ' ')"; exit 3; }

# 组内命名空间：只要集合里有 Forge/NeoForge 面制品就走 mojmap（与 judge-corpus batch 同一条取舍）
group_ns() { # $1 dir
  local jar f ns r
  for jar in "$1"/*.jar; do
    read -r f ns r <<< "$(artifact_namespace "$jar")"
    [ "$ns" = mojmap ] && { printf 'mojmap'; return; }
  done
  printf 'intermediary'
}

# 判决行的判据（与 docs/loader-cli-contract.md §3.1 同一套行首 token）：只认这几种。
# **没有判决行 = 没跑起来**，不进拒绝、也不进通过——真实教训是验收脚本 classpath 写错时，
# 13 件全部 exit=1 且零 refusal 行，那个分布与「全部被拒」一模一样。
# $1 stdout 文件，$2 stderr 文件，$3 退出码 -> pass|refused|crashed|none
#
# **崩溃先判，且要看 stderr**：加载器的崩溃行（`ERROR 加载器自身崩溃 …`，带 `[INTERNAL_DEFECT]`、
# 制品名与首三帧）是打给 stderr 的，只看 stdout 会把 rc=3 的一件读成「没跑起来」——实测在
# architectury-9.2.14-fabric 上就是这样：rc=3、stderr 有 INTERNAL_DEFECT、runs.tsv 却写 did_not_run。
# 「没跑起来」（什么都没发生）与「崩了」（有异常首帧）必须分开：前者不进任何统计，后者是一条崩溃。
# 判决抽取只留**一处实现**：`verdict-of.py`（同时认 A 代 `PASS <jar> …` 与 B 代
# `verdict artifact=<jar> … state=PASS|LOADED_WITH_GAPS`）。上一版只看 `^PASS ` / `^REFUSED` 两个行首，
# 而 B 代打的是裸 `PASS` 与 `verdict artifact=… state=…`，于是 6 件明明有判决却落进 did_not_run
# （2026-12-23 实测：2 件 state=PASS、4 件 state=LOADED_WITH_GAPS）。两份实现迟早分叉，所以这里只转调。
verdict_of() {
  local out=$1 err=$2 rc=$3 v script
  if [ "$rc" = 3 ] \
      || grep -aqE 'Exception in thread "main"' "$out" "$err" \
      || grep -aq '加载器自身崩溃' "$err"; then
    printf 'crashed'; return
  fi
  # python 是原生程序：`/c/…` 它打不开（症状是 run 直接没有输出，看起来像「没判决行」）。
  # 脚本路径与日志路径**都要**换成 Windows 形态：只转脚本时 r8 有 20 件判决行明明在，
  # runs.tsv 却全落进 did_not_run（实测 verdict-of.py 对 /c/… 抛 FileNotFoundError）。
  script="$REPO/docs/acceptance/verdict-of.py"
  command -v cygpath >/dev/null 2>&1 && script=$(cygpath -m "$script")
  local log_arg="$out"
  command -v cygpath >/dev/null 2>&1 && log_arg=$(cygpath -m "$out")
  v=$(python "$script" "$log_arg" 2>/dev/null | sed -n 's/^verdict=\([A-Z_]*\).*/\1/p')
  case "$v" in
    PASS) printf 'pass' ;;
    LOADED_WITH_GAPS) printf 'gaps' ;;
    REFUSED) printf 'refused' ;;
    "")
      if grep -aqE '^REFUSED|^refusal |UNIMUTE_LAUNCH_REFUSED code=|^gap ' "$out"; then printf 'refused'; else printf 'none'; fi ;;
    *) printf 'refused' ;;
  esac
}

run_set() { # $1 label, $2 stage dir, $3 ns
  local label=$1 stage=$2 ns=$3 rundir started seconds rc verdict
  mapfile -t JARS < <(find "$stage" -maxdepth 1 -name '*.jar' | sort)
  rundir="$OUT/runs/$label"; mkdir -p "$rundir"
  { echo "# label=$label ns=$ns jars=${#JARS[@]}"; printf '# jar %s\n' "${JARS[@]##*/}"; } > "$OUT/logs/$label.what"
  started=$(date +%s)
  local args=()
  local j converted
  for j in "${JARS[@]}"; do
    converted=$(NT "$j") || exit 4
    [ -f "$converted" ] || { echo "JAR_MISSING raw=$j converted=$converted" >&2; exit 4; }
    args+=("$converted")
  done
  # 每次调用的 argv 追加到同一份 invocation.txt：事后只看这一个文件就能分辨
  # 「参数丢了」（这一行里某项是空）与「模组被拒」（这一行完整、判决行是 REFUSED）。
  {
    printf 'argv label=%s :: java -Xmx%s @%s --run --target-namespace %s --mappings %s --libraries %s --version-json %s %s' \
      "$label" "$HEAP" "$ARG_FILE_NT" "$ns" "$MAP_NT" "$LIB_NT" "$VJ_NT" "$HOST_NT"
    printf ' %s' "${args[@]}"
    printf '\n'
  } >> "$OUT/logs/invocation.txt"
  ( cd "$rundir" || exit 3; timeout "$LIMIT" java -Xmx"$HEAP" "@$ARG_FILE_NT" dev.unimute.host.LoaderMain \
      --run --target-namespace "$ns" --mappings "$MAP_NT" --libraries "$LIB_NT" --version-json "$VJ_NT" \
      "$HOST_NT" "${args[@]}" ) > "$OUT/logs/$label.stdout" 2> "$OUT/logs/$label.stderr"
  rc=$?
  seconds=$(( $(date +%s) - started ))
  verdict=$(verdict_of "$OUT/logs/$label.stdout" "$OUT/logs/$label.stderr" "$rc")
  if [ "$verdict" = none ]; then
    # 有 stderr 就说清楚它说了什么；没有就说没有——两种都只说明「没跑起来」。
    echo "NO_VERDICT_LINE label=$label rc=$rc（stdout 里没有 PASS/REFUSED/refusal 判决行 = 没跑起来，不进拒绝也不进通过）" \
      "stderr.head=$(head -2 "$OUT/logs/$label.stderr" | tr '\n' ' ')"
    verdict=did_not_run
  fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$label" "$ns" "$rc" "$seconds" "${#JARS[@]}" "$verdict" >> "$OUT/runs.tsv"
  echo "[run] $label ns=$ns jars=${#JARS[@]} rc=$rc ${seconds}s verdict=$verdict"
}

printf 'label\ttarget-ns\texit\tseconds\tjars\tverdict\n' > "$OUT/runs.tsv"

if [ "$MODE" = group ]; then
  STAGE="$OUT/stage-$GROUP"; rm -rf "$STAGE"; mkdir -p "$STAGE"
  if [ -n "$JARS_ARG" ]; then
    # 显式打组（逗号分隔）：用于把同一 modId 的两条加载器线拆开量
    IFS=',' read -r -a _want <<< "$JARS_ARG"
    for row_file in "${_want[@]}"; do
      [ -n "$row_file" ] || continue
      jar="$CORPUS/$row_file"
      [ -f "$jar" ] && { ln "$jar" "$STAGE/$row_file" 2>/dev/null || cp "$jar" "$STAGE/$row_file"; } || echo "[run] MISSING $row_file"
    done
    run_set "group-$GROUP" "$STAGE" "$(group_ns "$STAGE")"
    exit 0
  fi
  while IFS=$'\t' read -r row_group row_file _rest; do
    [ "$row_group" = group ] && continue
    [ -n "${row_file:-}" ] || continue
    if [ -z "$NS_FILTER" ]; then
      [ "$GROUP" != all ] && [ "$row_group" != "$GROUP" ] && continue
    fi
    jar="$CORPUS/$row_file"
    if [ -n "$NS_FILTER" ]; then
      read -r _f _ns _r <<< "$(artifact_namespace "$jar")"
      [ "$_ns" = "$NS_FILTER" ] || continue
    fi
    [ -f "$jar" ] && { ln "$jar" "$STAGE/$row_file" 2>/dev/null || cp "$jar" "$STAGE/$row_file"; } || echo "[run] MISSING $row_file"
  done < "$TSV"
  run_set "group-$GROUP" "$STAGE" "$(group_ns "$STAGE")"
  exit 0
fi

while IFS=$'\t' read -r row_group row_file _rest; do
  [ "$row_group" = group ] && continue
  [ -n "${row_file:-}" ] || continue
  [ -n "$ONLY" ] && [ "$row_file" != "$ONLY" ] && continue
  [ "$GROUP" != all ] && [ "$row_group" != "$GROUP" ] && continue
  target="$CORPUS/$row_file"
  [ -f "$target" ] || { echo "[run] MISSING $row_file"; continue; }
  STAGE="$OUT/stage/${row_file%.jar}"; rm -rf "$STAGE"; mkdir -p "$STAGE"
  if [ -n "$CLOSURE" ] && [ -f "$CLOSURE" ]; then
    line=$(awk -F'\t' -v want="$row_file" '$1==want {print; exit}' "$CLOSURE")
    if [ -n "$line" ]; then
      printf '%s' "$line" | cut -f2- | tr '\t' '\n' | while IFS= read -r companion; do
        [ -n "$companion" ] || continue
        src="$CORPUS/$companion"
        [ -f "$src" ] && { ln "$src" "$STAGE/$companion" 2>/dev/null || cp "$src" "$STAGE/$companion"; }
      done
    fi
  fi
  # 伴随件只随组跑、不单独跑：清单里 group=companion 的行是随包库（mezz_config/moonlight/
  # sbr_core 族），不在验收目标里——单独跑只会得到 DEPENDENCY_MISSING 假象。用分组列判定，
  # 不扫闭包列：一个 jar 既是某组的同伴又是独立目标（Patchouli-FABRIC）时，两条读数都保留。
  [ "$row_group" = companion ] && continue
  [ -f "$STAGE/$row_file" ] || ln "$target" "$STAGE/$row_file" 2>/dev/null || cp "$target" "$STAGE/$row_file"
  read -r _f ns _r <<< "$(artifact_namespace "$target")"
  run_set "${row_file%.jar}" "$STAGE" "$ns"
done < "$TSV"
