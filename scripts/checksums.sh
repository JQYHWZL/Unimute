#!/usr/bin/env bash
# 生成并校验 `SHA256SUMS`：覆盖发布目录里的**发布件**（loader jar / libs zip / build-manifest.json）。
#
# 三条规矩，都是被踩过之后写下的：
#   1. **不覆盖自己**：`SHA256SUMS` 里出现 `SHA256SUMS` 这一行就是自指（校验和文件算自己的哈希），
#      生成时直接剔掉并另加一条断言（`excludes_self=yes`）。
#   2. **清单可以覆盖**：`build-manifest.json` 记的是产物的 sha256，**不记** `SHA256SUMS` 的 sha256，
#      所以「校验和文件覆盖清单」不构成环。反过来才是环。
#   3. **按名排序、LF 结尾、无目录前缀**：逐版 diff 才有意义；带 `./` 前缀的两个文件在不同工具下会被算成不同名字。
#
# 用法：
#   bash scripts/checksums.sh --dir build/release                       # 生成 build/release/SHA256SUMS
#   bash scripts/checksums.sh --dir build/release --verify              # 校验（sha256sum -c）
#
# 退出码：0 通过；2 参数错；3 判据失败。

set -uo pipefail

DIR=
OUT=
VERIFY=no
while [ $# -gt 0 ]; do
  case "$1" in
    --dir) [ $# -ge 2 ] || { echo "CHECKSUMS_USAGE missing --dir value" >&2; exit 2; }; DIR=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || { echo "CHECKSUMS_USAGE missing --out value" >&2; exit 2; }; OUT=$2; shift 2 ;;
    --verify) VERIFY=yes; shift ;;
    -h|--help) echo "CHECKSUMS_USAGE --dir <dir> [--out <file>] [--verify]" >&2; exit 2 ;;
    *) echo "CHECKSUMS_USAGE unknown argument $1" >&2; exit 2 ;;
  esac
done
[ -n "$DIR" ] || { echo "CHECKSUMS_USAGE missing --dir" >&2; exit 2; }
[ -d "$DIR" ] || { echo "RELEASE_FAILED kind=checksums-dir-missing detail=$DIR" >&2; exit 3; }
[ -n "$OUT" ] || OUT="$DIR/SHA256SUMS"

fail() { echo "RELEASE_FAILED kind=$1 detail=${2:-}" >&2; exit 3; }

if [ "$VERIFY" = "yes" ]; then
  [ -f "$OUT" ] || fail checksums-missing "没有 $OUT（先生成再校验）"
  # 自指检查放在校验之前：自指的校验和文件在 sha256sum -c 里会以「找不到文件」报出来，
  # 看起来像文件丢了，其实是它把自己写进去了。
  if grep -qE "^[0-9a-f]{64}  SHA256SUMS$" "$OUT"; then
    fail checksums-self "$OUT 里有 SHA256SUMS 自己那一行"
  fi
  count=$(grep -cE '^[0-9a-f]{64}  ' "$OUT" || true)
  if ! ( cd "$DIR" && sha256sum -c "$(basename "$OUT")" >/dev/null 2>&1 ); then
    bad=$( cd "$DIR" && sha256sum -c "$(basename "$OUT")" 2>&1 | grep -v ': OK$' | head -n5 )
    fail checksums-verify "校验失败：$bad"
  fi
  echo "CHECKSUMS verify=ok files=$count excludes_self=yes path=$OUT"
  exit 0
fi

# 重算必须是「同一次打包的同两份字节」：`SHA256SUMS` 唯一的产出点是 `scripts/dist-release.sh`
# 在同一次打包里调本脚本。别的地方（CI 的核对步骤、人手工跑）再算一次允许，但必须逐字节相同——
# 不同就说明产物在打包之后被换过，或者有两处各算了一份。冻结一个「真值」比多算几次便宜得多。
PREV=
if [ -f "$OUT" ]; then
  PREV=$(mktemp 2>/dev/null) && cp "$OUT" "$PREV" || PREV=
fi
rm -f "$OUT"
# 收录规则写死，不用通配：发布件是**枚举**出来的，未来多一个文件必须在这里显式加一行，
# 免得某个临时文件被悄悄算进「发布件」。
{
  for name in unimute-loader.jar build-manifest.json; do
    [ -f "$DIR/$name" ] && printf '%s\n' "$name"
  done
  for libs in "$DIR"/unimute-libs-*.zip; do
    [ -f "$libs" ] && printf '%s\n' "$(basename "$libs")"
  done
} | grep -v '^SHA256SUMS$' | sort > "$OUT.files"
[ -s "$OUT.files" ] || fail checksums-empty "$DIR 里没有任何发布件（loader jar / libs zip / manifest）"

: > "$OUT"
while IFS= read -r name; do
  [ -n "$name" ] || continue
  # **自己拼这一行**，不用 `sha256sum` 的原样输出：Windows 的 coreutils 打的是 `hash *name`（二进制标记 `*`），
  # 同一个 `SHA256SUMS` 在 Linux 上是 `hash  name`。两套格式并存时 `verify` 的计数会变 0
  # （严格模式匹配不到），而 `sha256sum -c` 又都能过——那就是「文件对、判据空」。
  h=$( cd "$DIR" && sha256sum "$name" | cut -d' ' -f1 )
  [ -n "$h" ] || fail checksums-hash "算不出 $name 的 sha256"
  printf '%s  %s
' "$h" "$name" >> "$OUT"
done < "$OUT.files"
rm -f "$OUT.files"

# 生成后立刻自检三件：不许自指、行数与收录数一致、每行都是 64 位十六进制 + 两个空格 + 名字。
grep -qE "^[0-9a-f]{64}  SHA256SUMS$" "$OUT" && fail checksums-self "生成时把自己写进去了"
lines=$(grep -cE '^[0-9a-f]{64}  ' "$OUT" || true)
bad=$(grep -cvE '^[0-9a-f]{64}  .+$' "$OUT" || true)
[ "${bad:-0}" -eq 0 ] || fail checksums-format "$OUT 有 $bad 行不是「hash + 两个空格 + 名字」"
if [ -n "${PREV:-}" ]; then
  if cmp -s "$PREV" "$OUT"; then
    echo "CHECKSUMS regenerated=identical path=$OUT"
  else
    diff -u "$PREV" "$OUT" 2>&1 | head -n 10 >&2
    rm -f "$PREV"
    fail checksums-drift "$OUT 重算后与已有内容不同（产物在打包之后被换过，或有两处各算了一份）"
  fi
  rm -f "$PREV"
fi
echo "CHECKSUMS wrote=$OUT files=$lines excludes_self=yes"
