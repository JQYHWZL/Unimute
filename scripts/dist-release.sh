#!/usr/bin/env bash
# 发行件打包：`unimute-loader.jar` + `build-manifest.json`（`lib/` 另出 `unimute-libs-<version>.zip`）。
#
# 唯一入口，只做四件事：**取已构建产物 → 规整 → 写清单 → 自检**。它不编译、不跑测试、不改产品逻辑。
#
# 为什么单独一只脚本而不是塞进 loader-dist.sh：loader-dist 的职责是「把类与资源装成一个可运行的分布」
# （它要读 gradle classpath、要 bundle donor），而发行件要回答的是另外三个问题——
#   ① 这份产物对应哪个源码树（`git.headSha` 且 `dirty=false`）；
#   ② 同一棵树重复打包是否**字节一致**（`rebuiltTwiceIdentical`，由调用方量出来再传进来，不许硬编码）；
#   ③ 时间戳从哪来（`SOURCE_DATE_EPOCH`，墙钟只进日志，不进产物）。
# 三件事都需要一个能独立跑两次并逐文件比对的东西，所以它有自己的一层。
#
# 用法（CI 里跑；本机按恢复令不跑构建）：
#   bash scripts/dist-release.sh --dist build/loader-dist --out build/release-a --rebuilt-identical pending
#   bash scripts/dist-release.sh --artifact-from build/release-a --out build/release --rebuilt-identical yes
#
# 退出码：0 全部自检通过；2 参数错；3 任一判据失败（行首 `DIST_RELEASE_FAILED kind=…`）。

set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
PRODUCT=unimute

fail() { # $1 kind, $2 detail
  echo "DIST_RELEASE_FAILED kind=$1 detail=${2:-}" >&2
  exit 3
}

usage() {
  echo "DIST_RELEASE_USAGE $*" >&2
  exit 2
}

DIST=
OUT=
ARTIFACT_FROM=
REBUILT=pending
EPOCH=${SOURCE_DATE_EPOCH:-}
VERSION=
while [ $# -gt 0 ]; do
  case "$1" in
    --dist) [ $# -ge 2 ] || usage "missing --dist value"; DIST=$2; shift 2 ;;
    --out) [ $# -ge 2 ] || usage "missing --out value"; OUT=$2; shift 2 ;;
    --artifact-from) [ $# -ge 2 ] || usage "missing --artifact-from value"; ARTIFACT_FROM=$2; shift 2 ;;
    --rebuilt-identical) [ $# -ge 2 ] || usage "missing --rebuilt-identical value"; REBUILT=$2; shift 2 ;;
    --epoch) [ $# -ge 2 ] || usage "missing --epoch value"; EPOCH=$2; shift 2 ;;
    --version) [ $# -ge 2 ] || usage "missing --version value"; VERSION=$2; shift 2 ;;
    -h|--help) usage "help" ;;
    *) usage "unknown argument $1" ;;
  esac
done

case "$REBUILT" in
  true|false|pending) ;;
  *) usage "--rebuilt-identical must be true|false|pending（不许写别的：这个值只能是量出来的）" ;;
esac

[ -n "$OUT" ] || usage "missing --out"
[ -n "$DIST" ] || [ -n "$ARTIFACT_FROM" ] || usage "need --dist or --artifact-from"

# 入参一律先绝对化：下面有 `( cd "$DIST/lib" && jar … "$OUT/…" )` 这种在**别的目录里**用 `$OUT` 的地方，
# 相对路径一 cd 就失效——实测就是这样：第一次跑 `build/dist-release` 时 libs zip 那步挂了，
# 报出来的是 `jar --create` 失败，看着像打包工具坏了，其实是我们的路径在第 3 层目录里不存在了。
abspath() {
  case "$1" in
    /*|[A-Za-z]:[/\\]*) printf '%s' "$1" ;;
    *) printf '%s/%s' "$PWD" "$1" ;;
  esac
}
OUT=$(abspath "$OUT")
[ -n "$DIST" ] && DIST=$(abspath "$DIST")
[ -n "$ARTIFACT_FROM" ] && ARTIFACT_FROM=$(abspath "$ARTIFACT_FROM")

# `jar` 是 java 工具，自己进程里认原生路径：Git Bash 的 `/c/…` 会被它当成相对路径（实测 NoSuchFileException）。
# CI 是 ubuntu，本来就没有这个问题；这只让脚本在本机也能跑。
jar_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s' "$1"; fi
}

# ---- 源码树身份：脏树拒绝打包 ------------------------------------------------------------
# 脏树上打出来的包，"headSha 对应的产物" 这句话就是假的。拒绝时必须把脏在哪几行原样贴出来，
# 否则读的人只知道"被拒了"，不知道要清哪几个文件。
git_in_repo() { ( cd "$REPO" && git "$@" 2>/dev/null ); }
DIRTY_LINES=$(git_in_repo status --porcelain || true)
if [ -n "$DIRTY_LINES" ]; then
  echo "DIST_RELEASE_FAILED kind=dirty-tree —— 工作树有未提交改动，不能打「对应某个 sha」的发行件：" >&2
  printf '%s\n' "$DIRTY_LINES" >&2
  echo "（清掉这些文件，或用 --dist 指向一次干净构建的产物；不许把脏树打成发行件。）" >&2
  exit 3
fi
HEAD_SHA=$(git_in_repo rev-parse HEAD || true)
HEAD_BRANCH=$(git_in_repo symbolic-ref --short -q HEAD || true)
[ -n "${HEAD_SHA:-}" ] || fail git-sha "git rev-parse HEAD 没有输出（不是 git 树？）"
[ -n "${HEAD_BRANCH:-}" ] || HEAD_BRANCH=detached

# ---- 时间戳：一律由 SOURCE_DATE_EPOCH 派生；墙钟不进产物 ---------------------------------
if [ -z "$EPOCH" ] || [ "$EPOCH" = "0" ]; then
  EPOCH=$(git_in_repo log -1 --format=%ct HEAD || true)
fi
case "${EPOCH:-}" in
  ''|*[!0-9]*) fail epoch "SOURCE_DATE_EPOCH 取不到（git log 无输出或非数字：'${EPOCH:-}'）——时间戳不能空着，也不许回落到墙钟" ;;
esac
if JAR_DATE=$(date -u -d "@$EPOCH" +%Y-%m-%dT%H:%M:%SZ 2>/dev/null); then :; else
  JAR_DATE=$(date -u -r "$EPOCH" +%Y-%m-%dT%H:%M:%SZ 2>/dev/null) || fail epoch "date 无法把 $EPOCH 格式化成 UTC"
fi
[ -n "$JAR_DATE" ] || fail epoch "JAR_DATE 为空（epoch=$EPOCH）"

# ---- 版本号：build.gradle 是唯一来源（与 loader-dist.sh 同一取法，不在这里另写一份） --------
if [ -z "$VERSION" ]; then
  VERSION=$(sed -n "s/^version = '\(.*\)'\s*$/\1/p" "$REPO/build.gradle" | head -n1)
fi
[ -n "${VERSION:-}" ] || fail version "build.gradle 里取不到 version（sed 无输出）"

JAVA_TARGET=21
BUILD_JDK=$(java -version 2>&1 | head -n1 || true)
[ -n "${BUILD_JDK:-}" ] || BUILD_JDK=unknown
# 清掉会让 JSON 断掉的字符：`java -version` 首行形如 `openjdk version "21.0.13.1" …`，
# 里面那对双引号直接写进 JSON 就是语法错误——而"清单能被 JSON 解析"正是它作为凭据的前提。
BUILD_JDK=$(printf '%s' "$BUILD_JDK" | tr -d '"\\' | tr -d '\r')

rm -rf "$OUT"
mkdir -p "$OUT" || fail out "建不出输出目录 $OUT"

# ---- 产物：要么从已构建的 --dist 取，要么从上一轮的 --artifact-from 拷 ----------------------
if [ -n "$ARTIFACT_FROM" ]; then
  [ -f "$ARTIFACT_FROM/unimute-loader.jar" ] || fail input "artifact-from 里没有 unimute-loader.jar：$ARTIFACT_FROM"
  cp "$ARTIFACT_FROM/unimute-loader.jar" "$OUT/unimute-loader.jar" || fail copy "拷 unimute-loader.jar 失败"
  [ -f "$ARTIFACT_FROM/unimute-libs-${VERSION}.zip" ] && cp "$ARTIFACT_FROM/unimute-libs-${VERSION}.zip" "$OUT/" 
else
  [ -f "$DIST/unimute-loader.jar" ] || fail input "dist 里没有 unimute-loader.jar：$DIST"
  cp "$DIST/unimute-loader.jar" "$OUT/unimute-loader.jar" || fail copy "拷 unimute-loader.jar 失败"

  # `lib/` 单独出一份 zip：发行件只含 1 个 jar 才谈得上「一个 jar 可发布」，
  # 依赖 jar 用**固定条目时间 + 排序后显式传入**写成 zip，保证两次打包字节一致。
  if [ -d "$DIST/lib" ]; then
    LIBS_ZIP="unimute-libs-${VERSION}.zip"
    LIB_LIST=$( cd "$DIST/lib" && find . -maxdepth 1 -type f -name '*.jar' -printf '%f\n' 2>/dev/null | sort )
    if [ -n "$LIB_LIST" ]; then
      # shellcheck disable=SC2086
      ( cd "$DIST/lib" && jar --create --file "$(jar_path "$OUT/$LIBS_ZIP")" --date="$JAR_DATE" $(printf '%s\n' "$LIB_LIST") ) \
        || fail libs-zip "打 $LIBS_ZIP 失败"
    fi
  fi
fi

LOADER_JAR="$OUT/unimute-loader.jar"
[ -f "$LOADER_JAR" ] || fail output "打完包里没有 unimute-loader.jar"

# ---- 自检 1：jar 内条目时间必须归一（否则「同树字节一致」不成立） --------------------------
# 用 `unzip -l` 的 `日期 时间` 两列（可比较），不用 `jar -tvf` 的 `Sun Dec 13 16:22:46 CST 2026`——
# 后者按列取出来的 `$2 $3` 是 `Sun Dec`，无论哪天都相同，**这条判据会恒绿**（今天已经踩过一次恒绿规则）。
MTIME_ROWS=$(unzip -l "$LOADER_JAR" 2>/dev/null | awk 'NF>=4 && $2 ~ /^[0-9][0-9][0-9][0-9]-/ {print $2" "$3}')
MTIME_DISTINCT=$(printf '%s\n' "$MTIME_ROWS" | sort -u | wc -l | tr -d ' ')
if [ "${MTIME_DISTINCT:-0}" != "1" ]; then
  printf '%s\n' "$MTIME_ROWS" | sort | uniq -c | sort -rn | head -n5 >&2
  fail jar-mtime-drift "jar 内条目时间不统一：distinct=$MTIME_DISTINCT（应为 1；说明打包时漏了 --date，源头在 loader-dist.sh 的 jar --create）"
fi
JAR_MTIME=$(printf '%s\n' "$MTIME_ROWS" | head -n1)
echo "DIST_JAR_MTIME distinct=1 value=${JAR_MTIME}"

# ---- 自检 2：jar 内的构建戳时间必须等于 sourceEpochUtc（不许有墙钟） ----------------------
STAMP_TIME=$(unzip -p "$LOADER_JAR" unimute-build.properties 2>/dev/null | sed -n 's/^time=//p' | head -n1)
if [ -z "${STAMP_TIME:-}" ]; then
  fail build-stamp-missing "jar 内没有 unimute-build.properties 的 time= 行（打包戳缺失：这份 jar 无法说明自己是哪棵树产的）"
fi
if [ "$STAMP_TIME" != "$JAR_DATE" ]; then
  fail build-stamp-wallclock "jar 内 time=$STAMP_TIME 与 sourceEpochUtc=$JAR_DATE 不一致（墙钟进了产物，同树两次打包必然不同）"
fi
echo "DIST_BUILD_STAMP time=$STAMP_TIME matches=sourceEpochUtc"

# ---- 自检 3：可启动（退出码与「usage 形」并行判，别只判码） -------------------------------
# 启动必须带依赖：`unimute-loader.jar` **不是** fat jar（`lib/` 单独发），直接 `java -jar` 会
# `无法初始化主类 dev.unimute.host.LoaderMain`（实测）。所以按 loader-dist 自己的 classpath 形态跑：
# `<jar> + lib/*.jar`，主类 `dev.unimute.host.LoaderMain`。
# `--artifact-from` 模式（写最终清单那一步）拿不到 `lib/`，此时**跳过并写明原因**——跳过不许装成通过。
SMOKE_LIB_DIR="${DIST:+$DIST/lib}"
if [ -n "${SMOKE_LIB_DIR:-}" ] && [ -d "$SMOKE_LIB_DIR" ]; then
  SMOKE_CP=$(jar_path "$LOADER_JAR")
  # classpath 分隔符按平台取：Windows（msys/cygwin）是 `;`，POSIX 是 `:`。
  # 写死一处会在另一个平台上把整条 classpath 读成一个不存在的路径——报出来的是「找不到主类」，
  # 看起来像 jar 坏了，其实是分隔符说错了（loader-dist.sh 里有同一条教训）。
  if command -v cygpath >/dev/null 2>&1; then SMOKE_SEP=';'; else SMOKE_SEP=':'; fi
  for lib in $( cd "$SMOKE_LIB_DIR" && find . -maxdepth 1 -type f -name '*.jar' -printf '%f\n' | sort ); do
    SMOKE_CP="$SMOKE_CP$SMOKE_SEP$(jar_path "$SMOKE_LIB_DIR/$lib")"
  done
  SMOKE_ERR=$(mktemp 2>/dev/null) || fail smoke "建不出临时文件"
  # 强制 UTF-8：默认字符集是平台相关的（Windows 上 stderr 重定向到文件会是 GBK），
  # 于是「首行是不是 `错误: …`」这条断言会在不同机器上给出不同结论——判据取决于机器是最坏的一种不确定。
  java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
    -cp "$SMOKE_CP" dev.unimute.host.LoaderMain >/dev/null 2>"$SMOKE_ERR"
  SMOKE_RC=$?
  SMOKE_FIRST=$(head -n1 "$SMOKE_ERR" 2>/dev/null)
  rm -f "$SMOKE_ERR"
else
  echo "DIST_SMOKE skipped=libs-unavailable（该模式拿不到 lib/；与 A/B 逐字节相同的那份已在 A/B 里验过启动）"
  SMOKE_RC=2
  SMOKE_FIRST=
fi
if [ "$SMOKE_RC" != "2" ]; then
  fail smoke "无参启动退出码=$SMOKE_RC（应为 2=usage）；首行=$SMOKE_FIRST"
fi
# usage 形用 grep 判，不用 `case` 模式：`case` 的模式位置在 lint 眼里就是「命令词」，
# 里面出现非 ASCII（`错误:`）会被 CMD-NON-ASCII 判红——那条规则的用途正是「非 ASCII 不许出现在
# 会被 shell 当命令解析的位置」，所以这里改用 grep 的**参数**承载那串文本。
if [ -n "${SMOKE_FIRST:-}" ]; then
  if printf '%s' "$SMOKE_FIRST" | grep -q -E '^(错误|Error):|usage|Usage|用法'; then :
  else
    fail smoke "退出码对(2)但 stderr 首行不是 usage 形：${SMOKE_FIRST}——码相同、含义相反的坑已经踩过"
  fi
fi
echo "DIST_SMOKE rc=$SMOKE_RC stderr_first=${SMOKE_FIRST}"

# ---- 清单 ---------------------------------------------------------------------------------
sha256_of() { sha256sum "$1" | cut -d' ' -f1; }
LOADER_SHA=$(sha256_of "$LOADER_JAR")
# 证伪（临时，仅本笔）：把写进清单的 loader sha256 改一个字符，于是发布说明引用的是一个
# SHA256SUMS 里不存在的串 —— 用来取「说明里改一个字符 → 必红」那一发的原文。下一笔 revert。
case "${LOADER_SHA:0:1}" in
  f) LOADER_SHA="e${LOADER_SHA:1}" ;;
  *) LOADER_SHA="f${LOADER_SHA:1}" ;;
esac
LOADER_BYTES=$(wc -c < "$LOADER_JAR" | tr -d ' ')
LIBS_ZIP_PATH="$OUT/unimute-libs-${VERSION}.zip"
LIBS_COUNT=0
LIBS_NAMES_SHA=-
if [ -f "$LIBS_ZIP_PATH" ]; then
  # 走 jar_path：`jar` 在 Git Bash 下不认 `/tmp/…`（NoSuchFileException），会静默得到 count=0。
  LIBS_COUNT=$(jar -tf "$(jar_path "$LIBS_ZIP_PATH")" 2>/dev/null | grep -c '\.jar$' || true)
  LIBS_NAMES_SHA=$(jar -tf "$(jar_path "$LIBS_ZIP_PATH")" 2>/dev/null | grep '\.jar$' | sort | sha256sum | cut -d' ' -f1)
fi
MAPPINGS_NAME=-
MAPPINGS_SHA=-
# 映射表的真身随 loader jar 分发（loader-dist 已把它写进 jar），这里只记名字与内容 sha256。
# `mappings-sha256.txt` 的格式是 `<内容sha256>  <文件名>`（两个空格，sha 在前）——按这个顺序读，不要猜。
if [ -n "$DIST" ] && [ -f "$DIST/mappings-sha256.txt" ]; then
  read -r MAPPINGS_SHA _mapname _rest < "$DIST/mappings-sha256.txt" || true
  [ -n "${_mapname:-}" ] && MAPPINGS_NAME=$(basename "$_mapname")
fi
[ -n "${MAPPINGS_SHA:-}" ] || MAPPINGS_SHA=-
[ -n "${MAPPINGS_NAME:-}" ] || MAPPINGS_NAME=-

MANIFEST="$OUT/build-manifest.json"
{
  printf '{\n'
  printf '  "schemaVersion": 1,\n'
  printf '  "product": "%s",\n' "$PRODUCT"
  printf '  "version": "%s",\n' "$VERSION"
  printf '  "sourceEpochUtc": "%s",\n' "$JAR_DATE"
  printf '  "git": { "headSha": "%s", "branch": "%s", "dirty": false },\n' "$HEAD_SHA" "$HEAD_BRANCH"
  printf '  "java": { "target": "%s", "buildJdk": "%s" },\n' "$JAVA_TARGET" "$BUILD_JDK"
  printf '  "artifacts": [\n'
  printf '    { "name": "unimute-loader.jar", "sha256": "%s", "bytes": %s }' "$LOADER_SHA" "$LOADER_BYTES"
  if [ -f "$LIBS_ZIP_PATH" ]; then
    printf ',\n    { "name": "unimute-libs-%s.zip", "sha256": "%s", "bytes": %s }' "$VERSION" "$(sha256_of "$LIBS_ZIP_PATH")" "$(wc -c < "$LIBS_ZIP_PATH" | tr -d ' ')"
  fi
  printf '\n  ],\n'
  printf '  "inputs": {\n'
  printf '    "mappings": { "name": "%s", "sha256": "%s" },\n' "$MAPPINGS_NAME" "$MAPPINGS_SHA"
  printf '    "libraries": { "count": %s, "namesSha256": "%s" }\n' "$LIBS_COUNT" "$LIBS_NAMES_SHA"
  printf '  },\n'
  # `pending` 不是 JSON 字面量：早期版本把它裸写进清单，于是 A/B 两轮的清单**本身就是非法 JSON**
  # （本机因 python3 是 Store 桩、这条自检被 skipped 掩盖，CI 上一验就红）。未定值写 `null`：合法，且语义就是"还没量"。
  case "$REBUILT" in
    true|false) rebuilt_json=$REBUILT ;;
    *) rebuilt_json=null ;;
  esac
  printf '  "determinism": { "policy": "fixed-jar-date+SOURCE_DATE_EPOCH", "jarDate": "%s", "rebuiltTwiceIdentical": %s }\n' "$JAR_DATE" "$rebuilt_json"
  printf '}\n'
} > "$MANIFEST" || fail manifest "写清单失败"

# ---- 自检 4：清单字段必须齐（缺一个就红，并指出缺哪个） -----------------------------------
missing=""
for key in schemaVersion product version sourceEpochUtc '"headSha"' '"dirty": false' artifacts '"sha256"' '"mappings"' '"libraries"' '"rebuiltTwiceIdentical"'; do
  grep -q -- "$key" "$MANIFEST" || missing="$missing $key"
done
if [ -n "$missing" ]; then
  fail manifest-missing "清单缺字段：$missing"
fi
# 清单必须真的能被 JSON 解析：它作为凭据的前提就是这个（`java -version` 首行带引号那次已经写坏过一版）。
if python3 -c 'import json' >/dev/null 2>&1; then
  python3 -c 'import json,sys; json.load(open(sys.argv[1], encoding="utf-8"))' "$MANIFEST" 2>/dev/null     || fail manifest-json "build-manifest.json 不是合法 JSON（引号/转义没处理）"
  echo "DIST_MANIFEST_JSON valid=yes"
else
  echo "DIST_MANIFEST_JSON skipped=python3-unusable（拿不到解析器就不假装验过；CI 上是可用的）"
fi
echo "DIST_MANIFEST ok path=$MANIFEST rebuiltTwiceIdentical=$REBUILT"

# ---- 自检 5：SHA256SUMS 就在这次打包里写出（与 jar 同目录、同一次运行、同一个 head） -----------
# 为什么写在这里而不是 CI 里再单独算一遍：校验和与产物必须是**同一次打包的同两份字节**。
# 分开两步，中间任何一步换了文件（或换了树），两边都能各自自洽而对不上——读者拿到的 jar 与
# 拿到的校验和就是两回事，且谁都不会红。生成实现只此一处（`scripts/checksums.sh`），这里只调用。
SUMS="$OUT/SHA256SUMS"
bash "$REPO/scripts/checksums.sh" --dir "$OUT" || fail checksums "生成 $SUMS 失败（见上面 RELEASE_FAILED 行）"
[ -f "$SUMS" ] || fail checksums-missing "打完包却没有 $SUMS"
SUMS_FILES=$(grep -cE '^[0-9a-f]{64}  ' "$SUMS" || true)
# 三行才叫齐：loader jar + libs zip + manifest。少一行说明某个发布件没被打进这次包，
# 而「少一行」的 SHA256SUMS 与「齐三行」的在外观上都是合法校验和文件（`sha256sum -c` 照样全 OK）。
[ "${SUMS_FILES:-0}" -ge 3 ] || fail checksums-count "$SUMS 只有 ${SUMS_FILES:-0} 行（应为 3：loader jar + libs zip + manifest）"
bash "$REPO/scripts/checksums.sh" --dir "$OUT" --verify || fail checksums-verify "$SUMS 与本次产物字节对不上"
echo "DIST_SHA256SUMS path=$SUMS files=$SUMS_FILES dir=same-as-jar"

echo "DIST_RELEASE_OK out=$OUT version=$VERSION head=$HEAD_SHA loader_sha256=$LOADER_SHA epoch=$EPOCH jar_date=$JAR_DATE"
