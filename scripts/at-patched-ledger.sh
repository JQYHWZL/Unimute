#!/usr/bin/env bash
# 1.21.1 的「补丁后字节才能提供」台账：AT 通道打不到、必须由装配通道认领的目标清单。
#
# 为什么需要它：Forge 的二进制补丁会给原版类加成员、给 jar 加类。AT 只能在 define 前改 access 位，
# 打不到这些目标——它们不是「我们表里没有」，也不是模组写错，而是**另一条通道的活**。
# 两侧必须能对上：本脚本出的条数 = 装配通道（L4，197）认领的条数；不等就是又一处判据分叉。
#
# 输入（都可复算，sha256 写在输出抬头上）：
#   --vanilla  mojmap 命名的原版客户端 jar（1.21.1：client-1.21.1-official.jar，8269 类）
#   --patched  Forge 打过补丁的客户端 jar（1.21.1：forge-1.21.1-52.1.20-client.jar，8278 类 = +11）
#   --cfg      accesstransformer.cfg（1.21.1 在 forge-…-universal.jar!/META-INF/ 下）
#   --table    锚表（mojmap → intermediary）；配套的 srg→intermediary 必须在同目录
#
# 用法（CI）：
#   UNIMUTE_CLASSES=build/classes/java/main UNIMUTE_DEPS=<gson:asm:jackson…> \
#   bash scripts/at-patched-ledger.sh --version 1.21.1 --vanilla <jar> --patched <jar> --cfg <cfg> \
#        --table libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny --out build/at-patched-ledger
#
# 产物：
#   <out>/surface.tsv            承载面原始表（9 列，见 AccessTransformerSurfaceMain.COLUMNS）
#   <out>/patched-ledger.tsv     本台账：kind / subject / intermediary / channel / code / why，一行一条
#   <out>/patched-ledger.count   条数（CI 直接读这个数与 197 的台账比）
# 退出码：0 出数（条数可以是 0）；2 用法/输入缺失；3 生成失败。
set -uo pipefail

VERSION=""; VANILLA=""; PATCHED=""; CFG=""; TABLE=""; OUT=""
usage() {
  echo "用法: at-patched-ledger.sh --version <v> --vanilla <jar> --patched <jar> --cfg <cfg> --table <tiny> --out <dir>" >&2
  exit 2
}
while [ $# -gt 0 ]; do
  case "$1" in
    --version) VERSION=${2:-}; shift 2 ;;
    --vanilla) VANILLA=${2:-}; shift 2 ;;
    --patched) PATCHED=${2:-}; shift 2 ;;
    --cfg) CFG=${2:-}; shift 2 ;;
    --table) TABLE=${2:-}; shift 2 ;;
    --out) OUT=${2:-}; shift 2 ;;
    -h|--help) usage ;;
    *) echo "不认识的参数: $1" >&2; usage ;;
  esac
done
[ -n "$VERSION" ] && [ -n "$VANILLA" ] && [ -n "$PATCHED" ] && [ -n "$CFG" ] && [ -n "$TABLE" ] && [ -n "$OUT" ] || usage
for f in "$VANILLA" "$PATCHED" "$CFG" "$TABLE"; do
  [ -f "$f" ] || { echo "AT_PATCHED_LEDGER_FAILED kind=input-absent file=$f" >&2; exit 2; }
done
CLASSES=${UNIMUTE_CLASSES:-build/classes/java/main}
DEPS=${UNIMUTE_DEPS:-}
# classpath 分隔符按平台选：Windows 是 `;`，Linux/macOS 是 `:`。此前这里硬编码 `;`，
# 于是 CI（Linux）一旦真的把 DEPS 传进来就必然 ClassNotFoundException——而它现在必须传
# （`AccessTransformerSurfaceMain` 要 ASM）。这是本项目里「本地跑得通、CI 红」最常见的那一格。
case "$(uname -s 2>/dev/null || echo unknown)" in
  MINGW*|MSYS*|CYGWIN*) SEP=';' ;;
  *) SEP=':' ;;
esac

mkdir -p "$OUT"
sha() { sha256sum "$1" | cut -d' ' -f1; }

# `java` 是原生进程：`/c/...` 会被读成相对路径（`-cp` 上是 ClassNotFoundException，入参上是「文件不存在」）。
# 下面这次调用把 classpath 与五个入参全交给它，所以逐个换；`cygpath` 不在的主机（CI 的 Linux）原样用。
# 一份 classpath 是「多条路径用平台分隔符连起来」，所以逐条换再拼回去：整串交给 cygpath 会被当成
# 一个路径，换来的是不存在的目录，而那种错在 java 那边只表现为「类找不到」。
native() {
  local rest=$1 out="" element
  while [ -n "$rest" ]; do
    case "$rest" in
      *"$SEP"*) element=${rest%%"$SEP"*}; rest=${rest#*"$SEP"} ;;
      *) element=$rest; rest="" ;;
    esac
    case "$element" in
      /*) if command -v cygpath >/dev/null 2>&1; then element=$(cygpath -w "$element"); fi ;;
    esac
    out="$out${out:+$SEP}$element"
  done
  printf '%s' "$out"
}
CP_NATIVE=$(native "$CLASSES${DEPS:+$SEP$DEPS}")
VANILLA_NATIVE=$(native "$VANILLA")
PATCHED_NATIVE=$(native "$PATCHED")
CFG_NATIVE=$(native "$CFG")
TABLE_NATIVE=$(native "$TABLE")
OUT_NATIVE=$(native "$OUT")

java -Dstdout.encoding=UTF-8 -cp "$CP_NATIVE" \
  dev.unimute.preflight.host.AccessTransformerSurfaceMain \
  --version "$VERSION" --client "$VANILLA_NATIVE" --patched "$PATCHED_NATIVE" \
  --at "$CFG_NATIVE" --table "$TABLE_NATIVE" \
  --out "$OUT_NATIVE" > "$OUT/surface.log" 2>&1
status=$?
if [ $status -ne 0 ]; then
  echo "AT_PATCHED_LEDGER_FAILED kind=surface-refused exit=$status" >&2
  tail -20 "$OUT/surface.log" >&2
  exit 3
fi

surface=$(ls -t "$OUT"/at-surface-"$VERSION"-*.tsv 2>/dev/null | head -1)
[ -n "$surface" ] || { echo "AT_PATCHED_LEDGER_FAILED kind=no-surface" >&2; exit 3; }

{
  printf 'kind\tsubject\tintermediary\tchannel\tcode\twhy\n'
  awk -F'\t' 'NR>1 && $2=="NOT_CARRIED" && ($4=="PATCHED_ONLY_CLASS" || $4=="PATCHED_ONLY_MEMBER") {
      channel = ($4=="PATCHED_ONLY_CLASS") ? "assembly-patched-class" : "assembly-patched-member"
      printf "%s\t%s\t%s\t%s\t%s\t%s\n", $4, $5, $6, channel, $3, $9
    }' "$surface"
} > "$OUT/patched-ledger.tsv"

count=$(( $(wc -l < "$OUT/patched-ledger.tsv") - 1 ))
printf '%s\n' "$count" > "$OUT/patched-ledger.count"

# 命名空间覆盖率放 stdout：它是这一整张表的**前提**（不是装饰）。只在 surface.log 里时，
# 读 CI 日志的人看不到这个数，于是「这张表为什么全是 NOT_CARRIED」永远只能靠猜。
# 混淆 jar 与 mojmap jar 之间没有第三种形态（实测同命名空间 1.0000、混淆 0.0013），一个数就够。
grep -h '^namespace.coverage ' "$OUT/surface.log" 2>/dev/null || echo "AT_PATCHED_LEDGER namespace.coverage=<absent>（生成器没印这一行：先查它是不是被换过）"

echo "AT_PATCHED_LEDGER version=$VERSION count=$count"
echo "AT_PATCHED_LEDGER surface=$(basename "$surface") sha256=$(sha "$surface")"
echo "AT_PATCHED_LEDGER vanilla=$(basename "$VANILLA") sha256=$(sha "$VANILLA")"
echo "AT_PATCHED_LEDGER patched=$(basename "$PATCHED") sha256=$(sha "$PATCHED")"
echo "AT_PATCHED_LEDGER cfg=$(basename "$CFG") sha256=$(sha "$CFG")"
echo "AT_PATCHED_LEDGER table=$(basename "$TABLE") sha256=$(sha "$TABLE")"
awk -F'\t' 'NR>1 {counts[$1]++} END {for (kind in counts) printf "AT_PATCHED_LEDGER kind %s=%d\n", kind, counts[kind]}' \
  "$OUT/patched-ledger.tsv" | sort
