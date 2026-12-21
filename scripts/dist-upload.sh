#!/usr/bin/env bash
# 把本机打出来的一份包**传上 CI 专用通道**，并把「传上去的那份还在、字节没变」当场核一遍。
#
# 通道是 GitHub 的 pre-release，tag 固定形如 `ci-dist`（可带后缀）。三条硬规矩：
#
#   1. **不许占用户可见的版本号**：tag 必须是 `ci-dist*`。这条不是排版洁癖——`v0.1.0-beta1` 这种
#      tag 一旦被 CI 包占住，玩家看到的「最新版本」就成了我们内部的测试输入。
#   2. **只传这一棵树打出来的包**：清单里的 `headSha` 必须等于当前 HEAD，不等就拒。
#      否则「这份包对应哪份源码」这句话立刻变假，而云端 repro 闸门就是拿这句话当基准的。
#   3. **传完要回读**：`gh release upload` 说自己成功不算数，要把资产重新下载回来逐字节比对。
#      本机网络今天断过多次，「推上去了」与「远端是这份字节」是两件事。
#
# 载荷（一只 tar.gz）里装的是**云端只测不编时要用的全部东西**：
#   release/      unimute-loader.jar + unimute-libs-<ver>.zip + build-manifest.json + SHA256SUMS
#   loader-dist/  unimute-loader.jar + lib/*.jar + classpath.txt + 映射表 + mappings-sha256.txt
# 云端不许为了拿包而编译，所以依赖 jar 与映射表必须随包走，不能指望 runner 上现跑 gradle。
#
# 用法：
#   bash scripts/dist-upload.sh --manifest build/release/build-manifest.json --dir build/release \
#        [--release ci-dist] [--dist-dir build/loader-dist] [--dry-run]
#
# 退出码：0 成功；2 参数错；3 判据失败（行首 `DIST_UPLOAD_FAILED kind=…`）。
# 成功会打印两行给人复制：
#   DIST_UPLOAD_OK tag=… asset=… sha256=… bytes=… url=… jar_sha256=…
#   DIST_UPLOAD_ARGS dist_url=release:<tag>/<asset> dist_sha256=<tarball sha>
set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
cd "$REPO" || exit 2

MANIFEST=""; DIR=""; TAG="ci-dist"; DIST_DIR="build/loader-dist"; DRY=0; REPO_SLUG=""

usage() { echo "DIST_UPLOAD_USAGE $*" >&2; exit 2; }
fail() { echo "DIST_UPLOAD_FAILED kind=$1 detail=${2:-}" >&2; exit 3; }

while [ $# -gt 0 ]; do
  case "$1" in
    --manifest) [ $# -ge 2 ] || usage "missing --manifest value"; MANIFEST=$2; shift 2 ;;
    --dir) [ $# -ge 2 ] || usage "missing --dir value"; DIR=$2; shift 2 ;;
    --dist-dir) [ $# -ge 2 ] || usage "missing --dist-dir value"; DIST_DIR=$2; shift 2 ;;
    --release) [ $# -ge 2 ] || usage "missing --release value"; TAG=$2; shift 2 ;;
    --repo) [ $# -ge 2 ] || usage "missing --repo value"; REPO_SLUG=$2; shift 2 ;;
    --dry-run) DRY=1; shift ;;
    -h|--help) sed -n '2,40p' "$0"; exit 0 ;;
    *) usage "unknown argument $1" ;;
  esac
done

[ -n "$MANIFEST" ] || usage "missing --manifest"
[ -n "$DIR" ] || usage "missing --dir"

# ---- 1. tag 只许是 CI 通道 ---------------------------------------------------------------
case "$TAG" in
  ci-dist|ci-dist-*) : ;;
  *) fail tag-refused "tag='$TAG' 不是 CI 通道（只许 ci-dist 或 ci-dist-<后缀>）：不许占用户可见的版本号" ;;
esac

# ---- 2. 包必须是这一棵树打的 ---------------------------------------------------------------
[ -f "$MANIFEST" ] || fail input-missing "没有 $MANIFEST"
[ -f "$DIR/unimute-loader.jar" ] || fail input-missing "没有 $DIR/unimute-loader.jar"
[ -f "$DIR/SHA256SUMS" ] || fail input-missing "没有 $DIR/SHA256SUMS（发行件必须自带校验和清单）"
[ -f "$DIST_DIR/unimute-loader.jar" ] || fail input-missing "没有 $DIST_DIR/unimute-loader.jar（云端只测不编，dist 必须随包走）"

HEAD=$(git rev-parse HEAD 2>/dev/null || true)
MANIFEST_HEAD=$(sed -n 's/.*"headSha": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1)
[ "$MANIFEST_HEAD" = "$HEAD" ] || fail head-mismatch "清单 headSha=$MANIFEST_HEAD 与 HEAD=$HEAD 不一致（这份包不是当前树打的）"

# 校验和清单先核一遍：传上去一份与自己的清单都对不上的包，等于给云端埋一颗必红的雷。
bash scripts/checksums.sh --dir "$DIR" --verify >/dev/null 2>&1 || fail checksums "$DIR/SHA256SUMS 与目录里的字节对不上（先在本地重打包）"

JAR_SHA=$(sha256sum "$DIR/unimute-loader.jar" | cut -d' ' -f1)
COMMIT12=$(printf '%s' "$HEAD" | cut -c1-12)
JAR12=$(printf '%s' "$JAR_SHA" | cut -c1-12)

# ---- 3. 打载荷 tar.gz --------------------------------------------------------------------
STAGE=build/dist-upload-stage
rm -rf "$STAGE" || fail tarball "清不掉 $STAGE"
mkdir -p "$STAGE/release" "$STAGE/loader-dist" || fail tarball "建不出 $STAGE"

cp "$DIR"/*.jar "$DIR"/*.zip "$MANIFEST" "$DIR/SHA256SUMS" "$STAGE/release/" 2>/dev/null || true
[ -f "$STAGE/release/unimute-loader.jar" ] || fail tarball "载荷里没拷进 unimute-loader.jar"
cp "$DIST_DIR/unimute-loader.jar" "$STAGE/loader-dist/" || fail tarball "拷 dist jar 失败"
mkdir -p "$STAGE/loader-dist/lib"
cp "$DIST_DIR"/lib/*.jar "$STAGE/loader-dist/lib/" 2>/dev/null || true
cp "$DIST_DIR"/classpath.txt "$DIST_DIR"/README.txt "$DIST_DIR"/mappings-sha256.txt "$STAGE/loader-dist/" 2>/dev/null || true
cp "$DIST_DIR"/*.tiny "$STAGE/loader-dist/" 2>/dev/null || true
[ -d "$STAGE/loader-dist/lib" ] && [ -n "$(ls -A "$STAGE/loader-dist/lib" 2>/dev/null)" ] \
  || fail tarball "载荷里没有依赖 jar（云端只测不编，缺 lib 就没法装配）"
[ -n "$(ls "$STAGE/loader-dist"/*.tiny 2>/dev/null)" ] \
  || fail tarball "载荷里没有映射表（装配要用 --mappings，云端不许现取）"

ASSET="unimute-dist-${COMMIT12}-${JAR12}.tar.gz"
TARBALL="build/$ASSET"
tar -czf "$TARBALL" -C "$STAGE" . || fail tarball "tar 打包失败"
TAR_SHA=$(sha256sum "$TARBALL" | cut -d' ' -f1)
TAR_BYTES=$(wc -c < "$TARBALL" | tr -d ' ')
echo "DIST_UPLOAD_PAYLOAD asset=$ASSET sha256=$TAR_SHA bytes=$TAR_BYTES entries=$(tar -tzf "$TARBALL" | wc -l | tr -d ' ')"

JAR_ASSET="unimute-loader-${COMMIT12}-${JAR12}.jar"
cp "$DIR/unimute-loader.jar" "build/$JAR_ASSET" || fail tarball "拷 jar 资产失败"

if [ "$DRY" = "1" ]; then
  echo "DIST_UPLOAD_DRY tag=$TAG asset=$ASSET sha256=$TAR_SHA jar_sha256=$JAR_SHA"
  exit 0
fi

command -v gh >/dev/null 2>&1 || fail upload "没有 gh"
export GH_TOKEN=${GH_TOKEN:-${GITHUB_TOKEN:-}}

# ---- 4. release 在不在；不在就建（pre-release，永不进入「最新版本」） --------------------------
EXISTS=$(gh release view "$TAG" ${REPO_SLUG:+--repo "$REPO_SLUG"} --json tagName --jq '.tagName' 2>/dev/null || true)
if [ -z "$EXISTS" ]; then
  NOTES="CI 专用发行通道：这里只有本机打出来、供云端沙箱测试的包，**不是给玩家下载的版本**。真正的发行件走 v<version> tag。"
  gh release create "$TAG" ${REPO_SLUG:+--repo "$REPO_SLUG"} --prerelease --target "$HEAD" \
     --title "ci-dist (CI-only build channel)" --notes "$NOTES" >/dev/null 2>&1 \
    || fail upload "建不出 pre-release '$TAG'（网络/权限？没有它就没有通道）"
  echo "DIST_UPLOAD_RELEASE created=yes tag=$TAG"
else
  echo "DIST_UPLOAD_RELEASE created=no tag=$TAG（复用现有 pre-release）"
fi

# ---- 5. 上传 ----------------------------------------------------------------------------
gh release upload "$TAG" ${REPO_SLUG:+--repo "$REPO_SLUG"} \
   "$TARBALL#$ASSET" "build/$JAR_ASSET#$JAR_ASSET" \
   "$MANIFEST#build-manifest-${COMMIT12}.json" "$DIR/SHA256SUMS#SHA256SUMS-${COMMIT12}.txt" \
   --clobber >/dev/null 2>&1 || fail upload "gh release upload 失败 tag=$TAG asset=$ASSET"

# ---- 6. 回读：资产在、且字节是这一份 ----------------------------------------------------------
READBACK=build/dist-upload-readback
rm -rf "$READBACK"; mkdir -p "$READBACK" || fail readback "建不出回读目录"
gh release download "$TAG" ${REPO_SLUG:+--repo "$REPO_SLUG"} --pattern "$ASSET" --dir "$READBACK" --clobber >/dev/null 2>&1 \
  || fail readback "传上去之后下载不回来 tag=$TAG asset=$ASSET"
BACK_SHA=$(sha256sum "$READBACK/$ASSET" | cut -d' ' -f1)
[ "$BACK_SHA" = "$TAR_SHA" ] || fail readback "回读字节不同 expected=$TAR_SHA actual=$BACK_SHA"

HOST_REPO=$REPO_SLUG
if [ -z "$HOST_REPO" ]; then
  HOST_REPO=$(git config --get remote.origin.url 2>/dev/null | sed -e 's#^git@github.com:##' -e 's#^https://github.com/##' -e 's#\.git$##')
fi
URL="https://github.com/${HOST_REPO}/releases/download/${TAG}/${ASSET}"

echo "DIST_UPLOAD_OK tag=$TAG asset=$ASSET sha256=$TAR_SHA bytes=$TAR_BYTES jar_sha256=$JAR_SHA url=$URL"
echo "DIST_UPLOAD_ARGS dist_url=release:${TAG}/${ASSET} dist_sha256=${TAR_SHA}"
