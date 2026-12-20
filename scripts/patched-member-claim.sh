#!/usr/bin/env bash
# 装配通道（L4，197）对「补丁后字节才能提供」目标的认领台账，与 183 那一侧（scripts/at-patched-ledger.sh）
# 的条数**逐条对齐**。
#
# 为什么要有它：Forge 的二进制补丁给原版类加类、加成员，AT 只能在 define 前改 access 位，打不到这些目标。
# 一侧出「AT 打不到」的账，另一侧出「装配通道认领」的账；**两边条数不等就是判据分叉**——那批目标会在
# 报表里既不算缺口也不算被认领，凭空消失。
#
# 用法（CI）：
#   UNIMUTE_CLASSES=build/classes/java/main bash scripts/patched-member-claim.sh \
#       --surface build/at-patched-ledger/surface.tsv \
#       --expect build/at-patched-ledger/patched-ledger.count \
#       --out build/at-patched-ledger
#
# 产物：<out>/claim.tsv（kind / subject / intermediary / channel / code / why）、<out>/claim.count
# 退出码：0 出数且与期望相等；3 生成失败；4 条数与 183 那一侧不等（明确报「判据分叉」，不自行调数）。
set -uo pipefail

SURFACE=""; LEDGER=""; EXPECT=""; OUT=""
usage() {
  echo "用法: patched-member-claim.sh --surface <surface.tsv> --expect <count-file> --out <dir>" >&2
  exit 2
}
while [ $# -gt 0 ]; do
  case "$1" in
    --surface) SURFACE=${2:-}; shift 2 ;;
    --ledger) LEDGER=${2:-}; shift 2 ;;
    --expect) EXPECT=${2:-}; shift 2 ;;
    --out) OUT=${2:-}; shift 2 ;;
    -h|--help) usage ;;
    *) echo "不认识的参数: $1" >&2; usage ;;
  esac
done
[ -n "$EXPECT" ] && [ -n "$OUT" ] || usage
[ -n "$SURFACE" ] || [ -n "$LEDGER" ] || usage
for f in "${SURFACE:-$LEDGER}" "$EXPECT"; do
  [ -f "$f" ] || { echo "AT_PATCHED_CLAIM_FAILED kind=input-absent file=$f" >&2; exit 3; }
done
CLASSES=${UNIMUTE_CLASSES:-build/classes/java/main}
DEPS=${UNIMUTE_DEPS:-}
# 分隔符按平台选（与 at-patched-ledger.sh 同一条理由）：硬编码 `;` 在 Linux runner 上是找错路径。
case "$(uname -s 2>/dev/null || echo unknown)" in
  MINGW*|MSYS*|CYGWIN*) SEP=';' ;;
  *) SEP=':' ;;
esac

# `java` 是原生进程，`/c/...` 会被读成相对路径：classpath 与三个入参都先换成原生形态。
# 一份 classpath 是多条路径用 `$SEP` 连起来的，逐条换再拼回去（整串交给 cygpath 会得到一个不存在的目录）。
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
OUT_NATIVE=$(native "$OUT")
CLAIM_ARGS=()
[ -n "${SURFACE:-}" ] && CLAIM_ARGS+=(--surface "$(native "$SURFACE")")
[ -n "${LEDGER:-}" ] && CLAIM_ARGS+=(--ledger "$(native "$LEDGER")")
CLAIM_ARGS+=(--out "$OUT_NATIVE")

java -Dstdout.encoding=UTF-8 -cp "$CP_NATIVE" \
  dev.unimute.host.patch.PatchedMemberClaimLedger "${CLAIM_ARGS[@]}"
status=$?
if [ $status -ne 0 ]; then
  echo "AT_PATCHED_CLAIM_FAILED kind=producer-refused exit=$status" >&2
  exit 3
fi

mine=$(tr -d ' \r\n' < "$OUT/claim.count")
theirs=$(tr -d ' \r\n' < "$EXPECT")
echo "AT_PATCHED_CLAIM mine=$mine theirs=$theirs"
if [ "$mine" != "$theirs" ]; then
  echo "AT_PATCHED_CLAIM_FAILED kind=count-diverged mine=$mine theirs=$theirs" >&2
  echo "两侧条数不等就是判据分叉：不许自行调数，先查是哪一类目标只有一侧认得。" >&2
  exit 4
fi
echo "AT_PATCHED_CLAIM aligned=yes"
