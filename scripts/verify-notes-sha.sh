#!/usr/bin/env bash
# 发布说明里的每个 64 位十六进制串，必须能在 `SHA256SUMS` 里 grep 到。
#
# 为什么这是一条独立判据：说明里的产物 sha256 由 `scripts/release-notes.sh` 从 `build-manifest.json` 取，
# 而 `SHA256SUMS` 由发布件的**字节**算出。两份都写着「这个产物的 sha256」，来源却是两条路径——
# 任一边过期、或被改过一个字符，读者拿到的说明与拿到的校验和就对不上，而两边各自都「看着自洽」。
#
# 两个方向都必须会红（夹具 `scripts/tests/release-notes-sums.sh` 各有一条原样断言）：
#   ① 说明里改一个字符 → 那个串在 SHA256SUMS 里 grep 不到 → 红；
#   ② SHA256SUMS 少一行、说明不改 → 说明里引的那一行就没了 → 红。
#      ② 是关键：只校验「SHA256SUMS 自身格式合法」的写法在 ② 上会**过**——剩下的行照样格式合法、
#      `sha256sum -c` 也照样全 OK。「grep 到就算过」挡不住缺行，只有「说明里的每个串都要在其中」才挡得住。
#
# 用法：bash scripts/verify-notes-sha.sh --notes <file> [--sums <file>]
#       `--sums` 默认取说明文件同目录下的 `SHA256SUMS`（发布目录里两者同目录、同一次打包产出）。
# 退出码：0 全部命中；2 参数错；3 判据失败（说明/校验和不缺文件、说明里一个 64 位串都没有、或有串 grep 不到）。

set -uo pipefail

NOTES=
SUMS=
usage() {
  echo "NOTES_SHA_USAGE --notes <file> [--sums <file>]" >&2
  exit 2
}
fail() {
  echo "NOTES_SHA_FAILED kind=$1 detail=${2:-}" >&2
  exit 3
}

while [ $# -gt 0 ]; do
  case "$1" in
    --notes) [ $# -ge 2 ] || usage; NOTES=$2; shift 2 ;;
    --sums) [ $# -ge 2 ] || usage; SUMS=$2; shift 2 ;;
    -h|--help) usage ;;
    *) echo "NOTES_SHA_USAGE unknown argument $1" >&2; usage ;;
  esac
done
[ -n "$NOTES" ] || usage
[ -f "$NOTES" ] || fail notes-missing "说明文件不存在：$NOTES"
[ -n "$SUMS" ] || SUMS="$(dirname "$NOTES")/SHA256SUMS"
[ -f "$SUMS" ] || fail sums-missing "SHA256SUMS 不存在：$SUMS（说明里的 sha 因此无从校验）"

sums_files=$(grep -cE '^[0-9a-f]{64}  ' "$SUMS" || true)
[ "${sums_files:-0}" -gt 0 ] || fail sums-empty "$SUMS 里没有任何「sha256  名字」行（空文件与「没有发布件」长得一样，一律记失败）"

# 逐个串带行号取出来：报 miss 时必须能指到说明的哪一行，否则改的人要自己找。
rows=$(grep -n -oE '\b[0-9a-fA-F]{64}\b' "$NOTES" || true)
notes_count=0
missing=0
if [ -n "$rows" ]; then
  while IFS= read -r row; do
    [ -n "$row" ] || continue
    lineno=${row%%:*}
    hash=$(printf '%s' "${row#*:}" | tr 'A-Z' 'a-z')
    notes_count=$((notes_count + 1))
    if grep -qF -- "$hash" "$SUMS"; then
      printf 'NOTES_SHA hash=%s status=ok notes_line=%s\n' "$hash" "$lineno"
    else
      printf 'NOTES_SHA_MISSING hash=%s notes_line=%s\n' "$hash" "$lineno"
      missing=$((missing + 1))
    fi
  done <<<"$rows"
fi

# 一个串都没有 ≠ 通过：说明里就该有产物的 sha256，没有说明装配坏了或被人删了，
# 而「没有可校验的东西」在这条判据上与「全都校验过」同形——正是这类同形最容易被当成绿。
if [ "$notes_count" -eq 0 ]; then
  fail no-hash-in-notes "$NOTES 里一个 64 位十六进制串都没有：这份说明无法用 SHA256SUMS 校验"
fi
if [ "$missing" -gt 0 ]; then
  fail sha-not-in-sums "说明里 $missing 个串在 $SUMS 里 grep 不到（见上面 NOTES_SHA_MISSING 行），共 $notes_count 个"
fi
echo "NOTES_SHA ok notes=$notes_count sums_files=$sums_files sums=$SUMS notes_file=$NOTES"
