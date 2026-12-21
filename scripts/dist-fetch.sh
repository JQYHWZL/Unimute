#!/usr/bin/env bash
# 取回一份「本机打出来的包」，**先自己重算 sha256 再交出去**。
#
# 这条脚本是整条「本机构建 → 云端沙箱测试」通道的唯一进口，所以它只有一种成功形态：
# 拿到一份字节与调用方声明的 sha256 完全一致、且形态对得上（是 jar、有主类）的文件。
# 其它任何情形都**带码拒**，并且**不留下任何文件**——留下半个包，下游就会拿它当输入静默跑下去，
# 那正是「静默跑旧包」的形态：读数出来了，读的是上一轮的东西。
#
# 三种输入写法（任选）：
#   --url release:<tag>/<asset>                                    CI 专用 pre-release 资产（私有仓也可，走 gh 的令牌）
#   --url https://github.com/<o>/<r>/releases/download/<tag>/<asset>  上面那种的直链写法，自动转成 release: 形态
#   --url https://<其它主机>/<path>                                 普通 HTTP(S)：curl 取，不加任何令牌
#
# 用法：
#   bash scripts/dist-fetch.sh --url <url> --sha256 <64hex> --out <目录> [--name <文件名>] [--repo owner/name]
#
# 退出码：0 成功；2 参数错；3 判据失败。失败行都是 `DIST_FETCH_FAILED kind=…`，其中三种是**专用码**，
# 报表里按码就能分开（不许合成一句「下载失败」）：
#   DIST_ASSET_MISSING      release 在、资产不在（上传那一步没落地）
#   DIST_DIGEST_MISMATCH    文件在、字节不对（传输坏了，或这份不是那次打的那份）
#   DIST_SHAPE_INVALID      字节对不上我们的判据（不是 jar / 没有 LoaderMain / 空文件）
#
# 成功行：`DIST_FETCH_OK path=… sha256=… bytes=… source=…`
set -uo pipefail

REPO_ROOT=$(cd "$(dirname "$0")/.." && pwd)
URL=""; WANT=""; OUT=""; NAME=""; REPO_SLUG=""

usage() { echo "DIST_FETCH_USAGE $*" >&2; exit 2; }
fail() { # $1 kind, $2 detail
  echo "DIST_FETCH_FAILED kind=$1 detail=${2:-}" >&2
  exit 3
}

while [ $# -gt 0 ]; do
  case "$1" in
    --url) [ $# -ge 2 ] || usage "missing --url value"; URL=$2; shift 2 ;;
    --sha256) [ $# -ge 2 ] || usage "missing --sha256 value"; WANT=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || usage "missing --out value"; OUT=$2; shift 2 ;;
    --name) [ $# -ge 2 ] || usage "missing --name value"; NAME=$2; shift 2 ;;
    --repo) [ $# -ge 2 ] || usage "missing --repo value"; REPO_SLUG=$2; shift 2 ;;
    -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
    *) usage "unknown argument $1" ;;
  esac
done

[ -n "$URL" ] || usage "missing --url"
[ -n "$OUT" ] || usage "missing --out"
# 没有声明 sha 就不许取：那是「随便拿一份来跑」，而这份包的全部可信度就来自调用方声明的那串 sha。
[ -n "$WANT" ] || fail digest-missing "--sha256 是空的（没有声明的 sha 就没有可比对的字节：不许这样取包）"
case "$WANT" in
  *[!0-9a-fA-F]*) fail digest-invalid "--sha256 不是十六进制：'$WANT'" ;;
esac
[ "${#WANT}" -eq 64 ] || fail digest-invalid "--sha256 长度是 ${#WANT}，应为 64：'$WANT'"
WANT=$(printf '%s' "$WANT" | tr 'A-F' 'a-f')

mkdir -p "$OUT" || fail out "建不出输出目录 $OUT"

# URL 里最后一段就是资产名；`--name` 可以覆盖它（云端把包改名成固定名字时用）。
if [ -z "$NAME" ]; then
  NAME=$(printf '%s' "$URL" | sed 's#/*$##' | sed 's#.*/##')
fi
[ -n "$NAME" ] || fail url "从 --url 里取不到文件名（给 --name）"
case "$NAME" in
  */*|..|.) fail url "文件名不合法：'$NAME'" ;;
esac

TARGET="$OUT/$NAME"

# ---- 先清掉同名的旧文件 ----------------------------------------------------------------------
# 不清的话，「这次没取到」与「上次那份还在」在磁盘上是同一个样子，下游分不出来——
# 而它们唯一的区别是：读数是今天量的，还是上一轮量的。
if [ -e "$TARGET" ]; then
  rm -f "$TARGET" || fail clear "删不掉旧文件 $TARGET（它会被当成这次的结果）"
  echo "DIST_FETCH cleared_previous=yes path=$TARGET"
else
  echo "DIST_FETCH cleared_previous=no path=$TARGET"
fi

# ---- 归一化来源形态 -------------------------------------------------------------------------
# GitHub release 直链一律转成 `release:`：私有仓的资产直链未带令牌是 404，而 404 会伪装成
# 「资产不存在」——同一份证据，两种结论（上传没落地 vs 没带令牌），不带码分开就永远查不清。
GH_TAG=""; GH_ASSET=""
case "$URL" in
  release:*)
    GH_TAG=${URL#release:}
    GH_ASSET=${GH_TAG#*/}
    GH_TAG=${GH_TAG%%/*}
    [ -n "$GH_TAG" ] && [ -n "$GH_ASSET" ] || fail url "release: 形态应为 release:<tag>/<asset>：'$URL'"
    ;;
  https://github.com/*/releases/download/*)
    rest=${URL#https://github.com/}
    owner_repo=${rest%%/releases/download/*}
    tail=${rest#*/releases/download/}
    GH_TAG=${tail%%/*}
    GH_ASSET=${tail#*/}
    [ -n "$REPO_SLUG" ] || REPO_SLUG=$owner_repo
    NAME=$GH_ASSET
    TARGET="$OUT/$NAME"
    ;;
esac

download_gh() { # $1 tag, $2 asset
  local tag=$1 asset=$2
  local have_tag
  have_tag=$(gh release view "$tag" ${REPO_SLUG:+--repo "$REPO_SLUG"} --json tagName --jq '.tagName' 2>/dev/null || true)
  if [ -z "$have_tag" ]; then
    fail asset-missing "release '$tag' 不存在${REPO_SLUG:+ （repo $REPO_SLUG）}——上传那一步没落地，或 tag 写错了"
  fi
  local listing
  listing=$(gh release view "$tag" ${REPO_SLUG:+--repo "$REPO_SLUG"} --json assets --jq '.assets[].name' 2>/dev/null || true)
  if ! grep -qxF -- "$asset" <<< "$listing"; then
    fail asset-missing "release '$tag' 里没有资产 '$asset'（现有：$(printf '%s' "$listing" | paste -sd, -)）"
  fi
  gh release download "$tag" ${REPO_SLUG:+--repo "$REPO_SLUG"} --pattern "$asset" --dir "$OUT" --clobber >/dev/null 2>&1 || return 1
  return 0
}

if [ -n "$GH_ASSET" ]; then
  export GH_TOKEN=${GH_TOKEN:-${GITHUB_TOKEN:-}}
  command -v gh >/dev/null 2>&1 || fail fetch "没有 gh（release 形态的资产只从 gh 取：私有仓直链不带令牌是 404）"
  download_gh "$GH_TAG" "$GH_ASSET" || fail fetch "gh release download 失败 tag=$GH_TAG asset=$GH_ASSET"
  SOURCE="release:$GH_TAG/$GH_ASSET"
else
  # 普通 HTTP(S)：不开令牌。带了令牌的 curl 跟着 302 走到对象存储，反而会被对方当成坏签名。
  curl -fsSL --retry 3 --retry-delay 2 -o "$TARGET" "$URL" >/dev/null 2>&1 || {
    rm -f "$TARGET"
    fail fetch "curl 取不回来：$URL"
  }
  SOURCE="http:$URL"
fi

[ -f "$TARGET" ] || fail fetch "下载命令说自己成功了，但 $TARGET 不在（-Z 回读这道判据不能省）"
BYTES=$(wc -c < "$TARGET" | tr -d ' ')
[ "${BYTES:-0}" -gt 0 ] || { rm -f "$TARGET"; fail shape "取回来的文件是 0 字节：$SOURCE"; }

# ---- 字节判据：自己重算，不信任何随包带来的清单 -----------------------------------------------
GOT=$(sha256sum "$TARGET" | cut -d' ' -f1)
if [ "$GOT" != "$WANT" ]; then
  rm -f "$TARGET"
  fail digest-mismatch "expected=$WANT actual=$GOT bytes=$BYTES source=$SOURCE（文件已删：不许拿它当输入）"
fi

# ---- 形态判据：是 jar，且里面有宿主主类 -------------------------------------------------------
# sha 相等只说「字节是我们声明的那一份」，不说「那一份是能跑的东西」。判一句形态，成本几乎为零，
# 而少了它，「上传了错误文件但 sha 声明得也对」这种事故会一路跑到装配阶段才以别的样子炸。
if ! unzip -Z1 "$TARGET" >/dev/null 2>&1; then
  rm -f "$TARGET"
  fail shape "不是可读的 zip/jar：$TARGET"
fi
if ! unzip -Z1 "$TARGET" 2>/dev/null | grep -qxF 'dev/unimute/host/LoaderMain.class'; then
  rm -f "$TARGET"
  fail shape "jar 里没有 dev/unimute/host/LoaderMain.class：$TARGET（这份不是加载器发行件）"
fi

echo "DIST_FETCH_OK path=$TARGET sha256=$GOT bytes=$BYTES source=$SOURCE"
