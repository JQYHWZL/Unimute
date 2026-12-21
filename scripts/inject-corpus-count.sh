#!/usr/bin/env bash
# 逐件注入台账计数：对语料里每一件走**产品路径**（LoaderMain），把注入面能读到的数逐件落盘。
#
# 口径（写死在抬头，不许混）：
#   * 这是**注入台账**的读数，来源只有一种：`LoaderMain` 的 stdout 里那张逐条台账。
#     台账行形如 `APPLIED <mixin> <annotation> <targetClass>#<member> …`（STATUS 在行首）。
#   * `injection applied=/located=/refused=` 那一行是装配层的自证行；本表逐件抄它，
#     **不改口径、不重算**。
#   * 一件「没跑起来」与一件「跑了但一处没落」在字节上必须分得开：
#       PLAN_LINE_ABSENT   stdout 里连判决行都没有 → 记 NOT_RUN，**不许**记成 0 命中
#       INJECTION_ABSENT   stdout 有判决行、但没有注入自证行 → 记 injection=not_reached
#   * `mixinextras` 一列回答的是「这一件有没有 MixinExtras 的类集合」：有而 APPLIED=0 才值得查，
#     没有则 0 是解释得通的（`absent`）。
#
# 用法：
#   bash scripts/inject-corpus-count.sh --corpus <dir> --dist <dir> --libraries <dir> \
#        --version-json <json> --host <client.jar> [--mappings <tiny>] [--out <dir>] [--timeout 240]
#
# 产物（<out> 下）：per-artifact.tsv（逐件）、family.tsv（按注解族的 APPLIED 合计）、
#   README.txt（口径 + 输入指纹）、logs/<artifact>.stdout
set -uo pipefail

USAGE="用法: inject-corpus-count.sh --corpus <dir> --dist <dir> --libraries <dir> --version-json <json> --host <client.jar> [--mappings <tiny>] [--out <dir>] [--timeout <秒>]"
CORPUS=""; DIST=""; LIBRARIES=""; VERSION_JSON=""; HOST=""; MAPPINGS=""; OUT="build/inject-corpus"; LIMIT=240
MOJMAP_HOST=""; MOJMAP_TEXT=""

while [ $# -gt 0 ]; do
  case "$1" in
    --corpus) CORPUS=$2; shift 2 ;;
    --dist) DIST=$2; shift 2 ;;
    --libraries) LIBRARIES=$2; shift 2 ;;
    --version-json) VERSION_JSON=$2; shift 2 ;;
    --host) HOST=$2; shift 2 ;;
    --mappings) MAPPINGS=$2; shift 2 ;;
    --mojmap-host) MOJMAP_HOST=$2; shift 2 ;;
    --mojmap-text) MOJMAP_TEXT=$2; shift 2 ;;
    --out) OUT=$2; shift 2 ;;
    --timeout) LIMIT=$2; shift 2 ;;
    -h|--help) echo "$USAGE"; exit 0 ;;
    *) echo "INJECT_COUNT_FAILED kind=usage arg=$1"; echo "$USAGE" >&2; exit 2 ;;
  esac
done

for required in "$CORPUS" "$DIST" "$LIBRARIES" "$VERSION_JSON" "$HOST"; do
  if [ -z "$required" ]; then echo "INJECT_COUNT_FAILED kind=usage missing-required" >&2; echo "$USAGE" >&2; exit 2; fi
done
for path in "$CORPUS" "$DIST" "$LIBRARIES" "$VERSION_JSON" "$HOST"; do
  if [ ! -e "$path" ]; then echo "INJECT_COUNT_FAILED kind=input path=$path" >&2; exit 3; fi
done

OUT_ABS=$(cd "$(dirname "$OUT")" 2>/dev/null && pwd)/$(basename "$OUT")
mkdir -p "$OUT_ABS/logs"

{
  echo "# 逐件注入台账计数"
  echo "# 入口: dev.unimute.host.LoaderMain（产品路径；不起 Minecraft）"
  echo "# dist=$DIST"
  echo "# host=$HOST"
  echo "# corpus=$CORPUS"
  echo "# version-json=$VERSION_JSON"
  echo "# mappings=${MAPPINGS:-<none>}"
  for input in "$DIST" "$HOST" "$VERSION_JSON" "$CORPUS"; do
    if [ -f "$input" ]; then
      echo "# sha256 $(basename "$input") = $(sha256sum "$input" | cut -d' ' -f1)"
    fi
  done
  echo "# 判据：APPLIED/LOCATED/REFUSED 逐件抄自 stdout；PLAN_LINE_ABSENT 记 NOT_RUN 而不是 0 命中"
} > "$OUT_ABS/README.txt"

printf 'artifact\tverdict\tapplied\tlocated\trefused\tplan_line\tmixinextras\tannotation_families\tloader\n' \
  > "$OUT_ABS/per-artifact.tsv"

ARTIFACTS=$(find "$CORPUS" -name '*.jar' -type f | sort)
TOTAL=$(printf '%s\n' "$ARTIFACTS" | grep -c . || true)
echo "INJECT_COUNT start total=$TOTAL"

index=0
for jar in $ARTIFACTS; do
  index=$((index + 1))
  name=$(basename "$jar")
  stdout="$OUT_ABS/logs/$name.stdout"
  stderr="$OUT_ABS/logs/$name.stderr"
  # 分派：Fabric 的目标名写在 intermediary，Forge / NeoForge 写在 mojmap。
  # 判据是制品里的描述符文件名，不是文件名猜测（语料里有两件名字带 forge 其实是 Fabric 制品）。
  loader="unknown"
  if unzip -l "$jar" 2>/dev/null | grep -q 'fabric.mod.json'; then
    loader="fabric"
  elif unzip -l "$jar" 2>/dev/null | grep -qE 'META-INF/(neoforge\.)?mods\.toml'; then
    loader="forge"
  fi
  args=(--version-json "$VERSION_JSON" "$HOST" "$jar" --libraries "$LIBRARIES")
  if [ -n "$MAPPINGS" ]; then
    args=(--mappings "$MAPPINGS" "${args[@]}")
  fi
  if [ "$loader" = "forge" ] && [ -n "$MOJMAP_HOST" ]; then
    args=(--version-json "$VERSION_JSON" "$MOJMAP_HOST" "$jar" --libraries "$LIBRARIES" --target-namespace mojmap)
    if [ -n "$MOJMAP_TEXT" ]; then
      args=(--mojmap "$MOJMAP_TEXT" "${args[@]}")
    fi
  fi
  # `--run` 是唯一会走到注入装配的入口；超时单独记，不并进「拒绝」。
  timeout "$LIMIT" java -Xmx1200m -cp "$DIST/unimute-loader.jar:$DIST/lib/*" \
    dev.unimute.host.LoaderMain --run "${args[@]}" > "$stdout" 2> "$stderr"
  code=$?

  # 终态词三值：PASS / LOADED_WITH_GAPS / REFUSED（见 docs/verdict-words.md）。
  verdict=$(grep -a -m1 -E '^(LOADED_WITH_GAPS|PASS|REFUSED)$' "$stdout" | cut -d' ' -f1)
  if [ -z "$verdict" ]; then
    plan_line="ABSENT"
    verdict="NOT_RUN"
    if [ "$code" -eq 124 ]; then verdict="NOT_RUN"; plan_line="TIMEOUT"; fi
  else
    plan_line="PRESENT"
  fi

  tally=$(grep -a -m1 -oE 'injection applied=[0-9]+ located=[0-9]+ refused=[0-9]+' "$stdout" || true)
  if [ -n "$tally" ]; then
    applied=$(printf '%s' "$tally" | sed -E 's/.*applied=([0-9]+).*/\1/')
    located=$(printf '%s' "$tally" | sed -E 's/.*located=([0-9]+).*/\1/')
    refused=$(printf '%s' "$tally" | sed -E 's/.*refused=([0-9]+).*/\1/')
    injection="present"
  else
    applied="-"; located="-"; refused="-"; injection="not_reached"
  fi

  # 按注解族：台账行第 2 列是注解名（`APPLIED <mixin> <annotation> …`）。
  families=$(grep -a -E '^APPLIED ' "$stdout" | awk '{print $3}' | sort | uniq -c \
    | awk '{printf "%s%s=%s", (n++ ? "," : ""), $2, $1}')
  if [ -z "$families" ]; then families="${injection}"; fi

  # 这一件有没有 MixinExtras 的类集合（嵌套 jar 里也算）。
  mixinextras=$(python3 - "$jar" <<'PY'
import sys, zipfile, io
target = "com/llamalad7/mixinextras/injector/wrapoperation/Operation.class"
def walk(blob, depth):
    if depth > 4:
        return False
    try:
        with zipfile.ZipFile(io.BytesIO(blob)) as z:
            names = z.namelist()
            if target in names:
                return True
            for name in names:
                if name.endswith('.jar'):
                    if walk(z.read(name), depth + 1):
                        return True
    except Exception:
        return False
    return False
try:
    print('present' if walk(open(sys.argv[1], 'rb').read(), 0) else 'absent')
except Exception:
    print('unknown')
PY
)

  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$name" "$verdict" "$applied" "$located" "$refused" "$plan_line" "$mixinextras" "$families" "$loader" \
    >> "$OUT_ABS/per-artifact.tsv"
  echo "INJECT_COUNT item=$index/$TOTAL artifact=$name loader=$loader verdict=$verdict applied=$applied injection=$injection mixinextras=$mixinextras"
done

# 按注解族合计（只合计真的读到的件）。
{
  printf 'annotation\tapplied\n'
  awk -F'\t' 'NR>1 {n=split($8, parts, ","); for (i=1;i<=n;i++) {split(parts[i], kv, "="); if (kv[1] != "present" && kv[1] != "not_reached") sum[kv[1]] += kv[2]}} END {for (k in sum) print k "\t" sum[k]}' \
    "$OUT_ABS/per-artifact.tsv" | sort
} > "$OUT_ABS/family.tsv"

echo "INJECT_COUNT done total=$TOTAL out=$OUT_ABS"
