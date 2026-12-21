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
    *) echo "usage error: $1" >&2; exit 2;;
  esac
done
for v in DIST LIBRARIES HOST MAPPINGS VERSION_JSON CORPUS OUT; do
  [ -n "${!v}" ] || { echo "missing required option" >&2; exit 2; }
done
mkdir -p "$OUT/logs"

NT() { if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
. "$REPO/scripts/lib/artifact-namespace.sh"

CP_SEP=':'
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) CP_SEP=';' ;; esac
CP=""
while IFS= read -r entry; do
  [ -n "$entry" ] || continue
  case "$entry" in /*|[A-Za-z]:*) resolved=$entry ;; *) resolved="$DIST/$entry" ;; esac
  CP=${CP:+$CP$CP_SEP}$resolved
done < "$DIST/classpath.txt"
CP="$CP$CP_SEP$(find "$LIBRARIES" -name '*.jar' | sort | paste -sd"$CP_SEP" -)"
ARG_FILE="$OUT/logs/classpath.args"
{ printf -- '-cp\n'; printf '"%s"\n' "$CP"; } > "$ARG_FILE"
ARG_FILE_NT=$(NT "$ARG_FILE")

HOST_NT=$(NT "$HOST"); MAP_NT=$(NT "$MAPPINGS"); LIB_NT=$(NT "$LIBRARIES"); VJ_NT=$(NT "$VERSION_JSON")
TSV="$REPO/scripts/corpus-1201.tsv"

java "@$ARG_FILE_NT" dev.unimute.host.LoaderMain > "$OUT/logs/selfcheck.stdout" 2> "$OUT/logs/selfcheck.stderr"
SC=$?
echo "classpath-selfcheck exit=$SC (expect 2)"
[ "$SC" = 2 ] || { echo "SELFCHECK_FAILED exit=$SC"; exit 3; }

# 组内命名空间：只要集合里有 Forge/NeoForge 面制品就走 mojmap（与 judge-corpus batch 同一条取舍）
group_ns() { # $1 dir
  local jar f ns r
  for jar in "$1"/*.jar; do
    read -r f ns r <<< "$(artifact_namespace "$jar")"
    [ "$ns" = mojmap ] && { printf 'mojmap'; return; }
  done
  printf 'intermediary'
}

run_set() { # $1 label, $2 stage dir, $3 ns
  local label=$1 stage=$2 ns=$3 rundir started seconds rc
  mapfile -t JARS < <(find "$stage" -maxdepth 1 -name '*.jar' | sort)
  rundir="$OUT/runs/$label"; mkdir -p "$rundir"
  { echo "# label=$label ns=$ns jars=${#JARS[@]}"; printf '# jar %s\n' "${JARS[@]##*/}"; } > "$OUT/logs/$label.what"
  started=$(date +%s)
  local args=()
  local j
  for j in "${JARS[@]}"; do args+=("$(NT "$j")"); done
  ( cd "$rundir" || exit 3; timeout "$LIMIT" java -Xmx"$HEAP" "@$ARG_FILE_NT" dev.unimute.host.LoaderMain \
      --run --target-namespace "$ns" --mappings "$MAP_NT" --libraries "$LIB_NT" --version-json "$VJ_NT" \
      "$HOST_NT" "${args[@]}" ) > "$OUT/logs/$label.stdout" 2> "$OUT/logs/$label.stderr"
  rc=$?
  seconds=$(( $(date +%s) - started ))
  printf '%s\t%s\t%s\t%s\t%s\n' "$label" "$ns" "$rc" "$seconds" "${#JARS[@]}" >> "$OUT/runs.tsv"
  echo "[run] $label ns=$ns jars=${#JARS[@]} rc=$rc ${seconds}s"
}

printf 'label\ttarget-ns\texit\tseconds\tjars\n' > "$OUT/runs.tsv"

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
  [ -f "$STAGE/$row_file" ] || ln "$target" "$STAGE/$row_file" 2>/dev/null || cp "$target" "$STAGE/$row_file"
  read -r _f ns _r <<< "$(artifact_namespace "$target")"
  run_set "${row_file%.jar}" "$STAGE" "$ns"
done < "$TSV"
