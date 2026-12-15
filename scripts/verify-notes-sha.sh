#!/usr/bin/env bash
# 发布文档里的每个 64 位十六进制串，必须能在本发的 `SHA256SUMS` 里 grep 到。
#
# 扫描范围**只看打包生成的那份发布说明**（写在下面、并在输出里打印 `scope=`）：
#   build/release/RELEASE-NOTES-*.md      （`scripts/release-notes.sh` 在本发拼装出来的那份）
#   `--notes <file>` 额外点名的文件
#
# **入册文档（`docs/release-notes-*` / `docs/RELEASE-NOTES-*`）不扫**，理由是同源问题而不是懒：
# 发布文档里能出现的 sha **只有「本发产物」的**；入册文档写的是某一次历史 build 的产物 sha256，
# 它和「本发 SHA256SUMS」天然不同源 —— 每次换 head 重新打包，它必然判红，而那个红不代表任何缺陷。
# 历史读数改用 `run id + head + artifact id` 指认（sha 与单次 build 绑定，不能当历史坐标）。
#
# 同理**明确不扫** `handoffs/**`、`docs/round*-delivery.md` 这类证据与裁决记录：那里的 64 位串就是当轮读数，
# 把它们纳入只会逼人截成短前缀——那等于把证据抹掉。
# 范围收窄是这条判据的一部分，所以 scope 必须能在输出里读到，而不是藏在一句注释里。
#
# 为什么需要这条判据：说明里的产物 sha256 由 `scripts/release-notes.sh` 从 `build-manifest.json` 取，
# 而 `SHA256SUMS` 由发布件的**字节**算出。两份都写着「这个产物的 sha256」，来源却是两条路径——
# 任一边过期、或被改过一个字符，读者拿到的说明与拿到的校验和就对不上，而两边各自都「看着自洽」。
#
# 两个方向都必须会红（夹具 `scripts/tests/release-notes-sums.sh` 各一条原样断言）：
#   ① 发布文档里改一个字符 → 那个串在 SHA256SUMS 里 grep 不到 → 红；
#   ② SHA256SUMS 少一行、文档不改 → 文档里引的那一行就没了 → 红。
#      ② 是关键：缺一行的校验和文件在 `sha256sum -c` 下**照样全 OK**（剩下的行照样合法、文件也对），
#      「grep 到就算过」挡不住缺行，只有「文档里的每个串都要在其中」才挡得住。
#
# 用法：bash scripts/verify-notes-sha.sh [--root <dir>] [--sums <file>] [--notes <file> ...]
#       `--sums` 默认取 `<root>/build/release/SHA256SUMS`。
# 退出码：0 全部命中；2 参数错；3 判据失败（没有一份发布文档 / 文档里一个 64 位串都没有 / 有串 grep 不到）。

set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
ROOT=$REPO
SUMS=
NOTES=()

# 扫描范围（只用这三种形状；新增形状必须写进这里，不许用「所有 .md」偷懒扫全仓）。
SCOPE_SPEC='build/release/RELEASE-NOTES-*.md'

usage() {
  echo "NOTES_SHA_USAGE [--root <dir>] [--sums <file>] [--notes <file> ...]" >&2
  exit 2
}
fail() {
  echo "NOTES_SHA_FAILED kind=$1 detail=${2:-}" >&2
  exit 3
}

while [ $# -gt 0 ]; do
  case "$1" in
    --root) [ $# -ge 2 ] || usage; ROOT=$2; shift 2 ;;
    --sums) [ $# -ge 2 ] || usage; SUMS=$2; shift 2 ;;
    --notes) [ $# -ge 2 ] || usage; NOTES+=("$2"); shift 2 ;;
    -h|--help) usage ;;
    *) echo "NOTES_SHA_USAGE unknown argument $1" >&2; usage ;;
  esac
done
[ -d "$ROOT" ] || fail root-missing "根目录不存在：$ROOT"
[ -n "$SUMS" ] || SUMS="$ROOT/build/release/SHA256SUMS"
[ -f "$SUMS" ] || fail sums-missing "SHA256SUMS 不存在：$SUMS（发布文档里的 sha 因此无从校验）"

sums_files=$(grep -cE '^[0-9a-f]{64}  ' "$SUMS" || true)
[ "${sums_files:-0}" -gt 0 ] || fail sums-empty "$SUMS 里没有任何「sha256  名字」行（空文件与「没有发布件」长得一样，一律记失败）"

# 收集要扫的文件：范围内实际存在的 + 显式点名的。去重后逐份判。
# 去重必须按**物理路径**：`release-notes.sh` 给的那一份走 `--notes`（相对路径），范围 glob 给的是绝对路径，
# 同一个文件会被数成两份（12-15 那发就是 `files=2` 而实际只有 1 份，`notes=` 也跟着翻倍）。先归一成绝对路径再 sort -u。
abspath() {
  case "$1" in
    /*|[A-Za-z]:[/\\]*) printf '%s' "$1" ;;
    *) printf '%s/%s' "$PWD" "$1" ;;
  esac
}
SCAN_LIST=$(mktemp) || fail tmp "mktemp 失败"
trap 'rm -f "$SCAN_LIST"' EXIT
{
  for p in "$ROOT"/build/release/RELEASE-NOTES-*.md; do
    [ -f "$p" ] && abspath "$p" && printf '\n'
  done
  for p in ${NOTES[@]+"${NOTES[@]}"}; do
    [ -f "$p" ] || fail notes-missing "点名的发布文档不存在：$p"
    abspath "$p" && printf '\n'
  done
} | sort -u >"$SCAN_LIST"
scan_count=$(wc -l <"$SCAN_LIST" | tr -d ' ')
echo "NOTES_SHA scope=$SCOPE_SPEC files=$scan_count"
if [ "${scan_count:-0}" -eq 0 ]; then
  fail no-scope-file "在 $ROOT 下没有找到本发生成的发布说明（scope=$SCOPE_SPEC）
—— 「没有可校验的东西」不许与「全都校验过」同形"
fi

notes_count=0
missing=0
while IFS= read -r f; do
  [ -n "$f" ] || continue
  # 逐个串带行号取出来：报 miss 时必须能指到哪一份文档的哪一行，否则改的人要自己找。
  rows=$(grep -n -oE '\b[0-9a-fA-F]{64}\b' "$f" || true)
  if [ -n "$rows" ]; then
    while IFS= read -r row; do
      [ -n "$row" ] || continue
      lineno=${row%%:*}
      hash=$(printf '%s' "${row#*:}" | tr 'A-Z' 'a-z')
      notes_count=$((notes_count + 1))
      if grep -qF -- "$hash" "$SUMS"; then
        printf 'NOTES_SHA hash=%s status=ok file=%s line=%s\n' "$hash" "$f" "$lineno"
      else
        printf 'NOTES_SHA_MISSING hash=%s file=%s line=%s\n' "$hash" "$f" "$lineno"
        missing=$((missing + 1))
      fi
    done <<<"$rows"
  fi
done <"$SCAN_LIST"

# 一个串都没有 ≠ 通过：发布文档里本来就该有产物的 sha256，没有说明装配坏了或被人删了，
# 而「没有可校验的东西」在这条判据上与「全都校验过」同形——正是这类同形最容易被当成绿。
if [ "$notes_count" -eq 0 ]; then
  fail no-hash-in-notes "扫描范围内一个 64 位十六进制串都没有（scope=$SCOPE_SPEC）：这份发布文档无法用 SHA256SUMS 校验"
fi
if [ "$missing" -gt 0 ]; then
  fail sha-not-in-sums "发布文档里 $missing 个串在 $SUMS 里 grep 不到（见上面 NOTES_SHA_MISSING 行），共 $notes_count 个"
fi
echo "NOTES_SHA ok notes=$notes_count sums_files=$sums_files scope_files=$scan_count sums=$SUMS"
