#!/usr/bin/env bash
# 本机出包：**一条命令**产出与 CI `dist-release` 作业同名同形的发行件，并打印它的 sha256。
#
# 为什么要有这一层：分工是「构建在本机（增量构建比云端快），测试在云端沙箱（干净、可重复）」。
# 于是本机包必须能被云端当成**测试输入**，前提是它能自证两件事：
#   1. 它对应哪个源码树 —— `build-manifest.json` 里的 `headSha`，且脏树拒绝打包（由 `dist-release.sh` 保证）；
#   2. 同一棵树在另一台机器上编得出**同样的字节** —— 由 `.github/workflows/dist-remote-test.yml`
#      的 `repro` 闸门逐字节比对，红即「本机包不许用于测试」。
#
# 第 2 条能不能成立，取决于 **JDK 钉死**：曾经实测本机 JDK 25 与云端 Temurin 21 编出的 class 字节不同，
# 同一份源码两台机器 sha256 不一致，云端一比就红。所以这里先核 JDK，再构建；核不过直接拒，不构建。
#
# 三条纪律：
#   1. **不跑测试**。`classes` 只编主源集；测试在云端跑（这是分工，不是省略）。
#   2. **走串行构建锁**（`UNIMUTE_BUILD_LOCK`）。这台设备 16 GB，多条线程同时起 gradle 会 native OOM；
#      绕开锁裸跑 `./gradlew` 会让所有人的构建一起红。
#   3. 产物经 `CanonicalJar` 规范化（排序条目 / UTC 时间戳 / STORED），否则「同内容」不等于「同字节」，
#      云端那一步永远比不平——而比不平的判据会被下一个人当成「这路走不通」而关掉。
#
# 用法：
#   UNIMUTE_DIST_JAVA_HOME=<钉死那一版 JDK 的目录> bash scripts/dist-local.sh \
#       [--out build/release] [--java-home <目录>] [--tasks classes] [--clean] [--skip-build] [--no-canonical]
#
# 环境变量（都可覆盖，脚本里不写死任何机器路径）：
#   UNIMUTE_DIST_JAVA_HOME  钉死的 JDK 目录，默认 `$JAVA_HOME`
#   UNIMUTE_BUILD_LOCK      串行构建锁脚本，默认 `$HOME/.capy/work/unimute-build.sh`
#   UNIMUTE_BUILD_WORKERS   传给锁脚本的 `--max-workers`，默认 2
#
# 退出码：0 出包成功；2 参数错；3 判据失败（行首 `DIST_LOCAL_FAILED kind=…`）。
# 成功行：`DIST_LOCAL_OK head=… javac=… jar_sha256=… jar_bytes=… out=…`
set -uo pipefail

REPO=$(cd "$(dirname "$0")/.." && pwd)
cd "$REPO" || exit 2

PIN_FILE="$REPO/scripts/dist-jdk-pin.txt"
BUILD_LOCK=${UNIMUTE_BUILD_LOCK:-$HOME/.capy/work/unimute-build.sh}
WORKERS=${UNIMUTE_BUILD_WORKERS:-2}

# 日志落在**构建目录之外**：`--clean` 会 `rm -rf build`，日志写在 build/ 里会被那次删除连根拔掉——
# 实测过一次：构建失败时日志已经不存在，只剩一句「完整输出 …log」，而那个文件没了。
LOGDIR=${UNIMUTE_DIST_LOGDIR:-$HOME/.capy/work/dist-local-logs}
mkdir -p "$LOGDIR" || { echo "DIST_LOCAL_USAGE 建不出日志目录 $LOGDIR" >&2; exit 2; }

OUT=build/release
JAVA_HOME_ARG=${UNIMUTE_DIST_JAVA_HOME:-${JAVA_HOME:-}}
TASKS=classes
SKIP_BUILD=0
CANONICAL=1
# `--clean` 交给锁脚本（它 `--clean` 时跑 `clean <tasks>`）。出「进测试的包」时必须加：
# 增量编译在极端情形下与全量编译给出的字节可能不同，而这条流水线的判据就是逐字节。
CLEAN=0

# `java` 是原生程序：Git Bash 把 `/c/…` 交给它，它当成类名去找（报出来是 ClassNotFoundException）。
# 凡是要交给 java/jar 的**绝对**路径都过这一层——本仓因为同一件事已经在四处踩过。
native_path() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -m "$1"
  else
    printf '%s' "$1"
  fi
}

fail() { # $1 kind, $2 detail, $3 可选日志文件
  echo "DIST_LOCAL_FAILED kind=$1 detail=${2:-}" >&2
  # 失败现场一起打出来。「完整输出在某文件」这句话在本仓已经骗过人一次：
  # 那次日志被 `--clean` 连根拔掉，只剩一句「见文件」，而文件不存在。
  if [ -n "${3:-}" ] && [ -f "$3" ]; then
    echo "DIST_LOCAL_FAILED_TAIL log=$3 lines=15" >&2
    tail -n 15 "$3" | tr -d "\r" >&2
  fi
  exit 3
}
usage() { echo "DIST_LOCAL_USAGE $*" >&2; exit 2; }

while [ $# -gt 0 ]; do
  case "$1" in
    --out) [ $# -ge 2 ] || usage "missing --out value"; OUT=$2; shift 2 ;;
    --java-home) [ $# -ge 2 ] || usage "missing --java-home value"; JAVA_HOME_ARG=$2; shift 2 ;;
    --tasks) [ $# -ge 2 ] || usage "missing --tasks value"; TASKS=$2; shift 2 ;;
    --clean) CLEAN=1; shift ;;
    --skip-build) SKIP_BUILD=1; shift ;;
    --no-canonical) CANONICAL=0; shift ;;
    -h|--help) sed -n '2,40p' "$0"; exit 0 ;;
    *) usage "unknown argument $1" ;;
  esac
done

# ---- 1. JDK 钉死：不核过就不构建 ------------------------------------------------------------
# 判据是**版本串一模一样**，不是「大版本是 21」。补丁版本也是变量：同一个大版本不同补丁，
# javac 给出的字节可能不同，而这条流水线的全部证据都建立在「两台机器字节相同」上。
[ -n "$JAVA_HOME_ARG" ] || fail jdk-unset "没有 JDK：给 --java-home 或 UNIMUTE_DIST_JAVA_HOME（钉死那一版，见 scripts/dist-jdk-pin.txt）"
[ -x "$JAVA_HOME_ARG/bin/javac" ] || [ -x "$JAVA_HOME_ARG/bin/javac.exe" ] \
  || fail jdk-absent "$JAVA_HOME_ARG/bin 下没有 javac（不是 JDK 目录？）"
[ -f "$PIN_FILE" ] || fail jdk-pin-absent "没有钉死文件 $PIN_FILE（钉死在哪儿必须唯一，不许在脚本里另写一份）"
WANT=$(tr -d '\r\n' < "$PIN_FILE")
HAVE=$("$JAVA_HOME_ARG/bin/javac" -version 2>&1 | tr -d '\r' | head -n1)
[ "$HAVE" = "$WANT" ] || fail jdk-mismatch "云端/本机必须同版：钉的是 '$WANT'，本机给的是 '$HAVE'（目录 $JAVA_HOME_ARG）"
echo "DIST_JDK pinned=yes home=$JAVA_HOME_ARG javac=$HAVE"

# 一次只允许一个 Java（主导者 2026-12-21 定，因 16 GB 机器上 10+ 个 JVM 一起跑会把整机打到 OOM，
# 用户手动结束进程时「java 被 kill」在日志里表现成一句莫名其妙的产品失败——实测过一次：
# 表格打包那一步的 JVM 被外部杀掉，loader-dist 报 `tables-build` 而没有任何原因行）。
# 数到 >0 就拒；`ps -W` 拿不到进程表时记 0 并继续——把「查不到」当成「忙」会把正常构建一起挡掉。
java_count() {
  if ps -W >/dev/null 2>&1; then ps -W 2>/dev/null | grep -c "java.exe"; else pgrep -c java 2>/dev/null || echo 0; fi
}
BUSY=$(java_count)
[ -n "${BUSY:-}" ] || BUSY=0
if [ "$BUSY" -gt 0 ] && [ "${UNIMUTE_ALLOW_CONCURRENT_JAVA:-0}" != "1" ]; then
  fail java-busy "机器上已有 $BUSY 个 java 进程：一次只许一个 JVM。等它跑完再出包；确实要并行就显式 UNIMUTE_ALLOW_CONCURRENT_JAVA=1（承担 OOM 风险）"
fi
echo "DIST_JAVA_SLOT busy=$BUSY policy=one-at-a-time"

export JAVA_HOME="$JAVA_HOME_ARG"
# 让 `javac` / `java` 在本脚本的所有子进程里都是这一版：`loader-dist.sh` 自己会起一次
# `./gradlew printRuntimeClasspath`，那次不吃命令行参数，只认 JAVA_HOME。
export PATH="$JAVA_HOME_ARG/bin:$PATH"

HEAD=$(git rev-parse HEAD 2>/dev/null || true)
[ -n "$HEAD" ] || fail git-head "git rev-parse HEAD 没有输出"
EPOCH=$(git log -1 --format=%ct HEAD 2>/dev/null || true)
case "${EPOCH:-}" in
  ''|*[!0-9]*) fail git-epoch "head 提交时间取不到（'${EPOCH:-}'）——产物时间戳不许回落到墙钟" ;;
esac
echo "DIST_SOURCE head=$HEAD epoch=$EPOCH"

# ---- 2. 构建：只编主源集，走串行锁 -----------------------------------------------------------
if [ "$SKIP_BUILD" = "1" ]; then
  echo "DIST_BUILD skipped=yes reason=--skip-build（复用现有 build/classes/java/main，仅供迭代打包）"
else
  [ -f "$BUILD_LOCK" ] || fail build-lock-absent "串行构建锁脚本不在：$BUILD_LOCK（这台设备 16 GB，不许绕过它裸跑 gradle）"
  # 原生形态的 java home：gradlew 里的 `-Dorg.gradle.java.home=` 是给 JVM 读的，Git Bash 的 `/c/…` 它不认。
  if command -v cygpath >/dev/null 2>&1; then JAVA_HOME_NATIVE=$(cygpath -m "$JAVA_HOME_ARG"); else JAVA_HOME_NATIVE=$JAVA_HOME_ARG; fi
  echo "DIST_BUILD tasks=$TASKS tests=none clean=$CLEAN lock=$BUILD_LOCK workers=$WORKERS"
  CLEAN_ARG=()
  [ "$CLEAN" = "1" ] && CLEAN_ARG=(--clean)
  # `UNIMUTE_TASKS` 是锁脚本读的那个变量：默认它跑 `check`（含全量测试），这里显式收窄成 `classes`。
  UNIMUTE_TASKS="$TASKS" bash "$BUILD_LOCK" "$REPO" ${CLEAN_ARG[@]+"${CLEAN_ARG[@]}"} --max-workers "$WORKERS" \
      "-Dorg.gradle.java.home=$JAVA_HOME_NATIVE" 2>&1 | tee "$LOGDIR/build.log"
  rc=${PIPESTATUS[0]}
  [ "$rc" = "0" ] || fail build "构建失败：rc=$rc（完整输出 $LOGDIR/build.log）" "$LOGDIR/build.log"
fi
[ -d build/classes/java/main/dev/unimute ] || fail build-classes "build/classes/java/main/dev/unimute 不在（先构建，或去掉 --skip-build）"

# ---- 3. 装 dist（类 + 资源 + lib + 映射表 + donor，与 CI 同一条命令） --------------------------
echo "DIST_STAGE loader-dist"
bash scripts/loader-dist.sh --out build/loader-dist 2>&1 | tee "$LOGDIR/loader-dist.log"
rc=${PIPESTATUS[0]}
[ "$rc" = "0" ] || fail loader-dist "loader-dist.sh 失败：rc=$rc（完整输出 $LOGDIR/loader-dist.log）" "$LOGDIR/loader-dist.log"

# ---- 4. 规范化：排序条目 + UTC 时间戳 + STORED（「同内容」必须等于「同字节」） -------------------
if [ "$CANONICAL" = "1" ]; then
  echo "DIST_STAGE canonical"
  # 同一份字节先落到暂存名再换回去：`CanonicalJar pack` 的输入与输出是两只文件，
  # 直接写同名会在读端已打开时把它自己截断。
  canonical_in=$(native_path build/loader-dist/unimute-loader.jar)
  canonical_out=$(native_path build/loader-dist/unimute-loader.jar.canonical)
  java "$(native_path "$REPO/scripts/dist-canonical/CanonicalJar.java")" pack "$canonical_in" \
      "$canonical_out" "$EPOCH" 2>&1 | tee "$LOGDIR/canonical.log"
  rc=${PIPESTATUS[0]}
  [ "$rc" = "0" ] || fail canonical "规范化失败：rc=$rc（完整输出 $LOGDIR/canonical.log）" "$LOGDIR/canonical.log"
  mv build/loader-dist/unimute-loader.jar.canonical build/loader-dist/unimute-loader.jar \
    || fail canonical "换回 unimute-loader.jar 失败"
else
  echo "DIST_CANONICAL skipped=yes reason=--no-canonical（云端逐字节比对会红：`jar` 的条目顺序/时区不定）"
fi

# ---- 5. 打包：A/B 两轮量「同树同字节」，再出最终清单 -----------------------------------------
# A/B 存在的意义不是「多打一次」，而是让 `rebuiltTwiceIdentical` 这个字段是**量出来的**，
# 不是硬编码的 true。它是本机包能不能当测试输入的第一道自证。
echo "DIST_STAGE package-a"
SOURCE_DATE_EPOCH=$EPOCH bash scripts/dist-release.sh --dist build/loader-dist --out build/release-a \
    --rebuilt-identical pending 2>&1 | tee "$LOGDIR/release-a.log"
rc=${PIPESTATUS[0]}
[ "$rc" = "0" ] || fail packaging "打包 A 失败：rc=$rc（完整输出 $LOGDIR/release-a.log）" "$LOGDIR/release-a.log"

echo "DIST_STAGE package-b"
SOURCE_DATE_EPOCH=$EPOCH bash scripts/dist-release.sh --dist build/loader-dist --out build/release-b \
    --rebuilt-identical pending 2>&1 | tee "$LOGDIR/release-b.log"
rc=${PIPESTATUS[0]}
[ "$rc" = "0" ] || fail packaging "打包 B 失败：rc=$rc（完整输出 $LOGDIR/release-b.log）" "$LOGDIR/release-b.log"

A_SHA=$(cd build/release-a && sha256sum unimute-loader.jar | cut -d' ' -f1)
B_SHA=$(cd build/release-b && sha256sum unimute-loader.jar | cut -d' ' -f1)
IDENTICAL=no
[ "$A_SHA" = "$B_SHA" ] && IDENTICAL=yes
echo "DIST_LOCAL_AB identical=$IDENTICAL a=$A_SHA b=$B_SHA"
[ "$IDENTICAL" = "yes" ] || fail packaging-ab "同一棵树两次打包字节不同（a=$A_SHA b=$B_SHA）——时间戳/顺序还有一处没归一，先修再打包"

echo "DIST_STAGE package-final"
SOURCE_DATE_EPOCH=$EPOCH bash scripts/dist-release.sh --artifact-from build/release-a \
    --dist build/loader-dist --out "$OUT" --rebuilt-identical true 2>&1 | tee "$LOGDIR/release.log"
rc=${PIPESTATUS[0]}
[ "$rc" = "0" ] || fail packaging "最终打包失败：rc=$rc（完整输出 $LOGDIR/release.log）" "$LOGDIR/release.log"

# ---- 6. 自证：清单里的 headSha 必须是这一棵树的 head -----------------------------------------
MANIFEST="$OUT/build-manifest.json"
[ -f "$MANIFEST" ] || fail manifest "没有 $MANIFEST"
MANIFEST_HEAD=$(sed -n 's/.*"headSha": "\([^"]*\)".*/\1/p' "$MANIFEST" | head -n1)
[ "$MANIFEST_HEAD" = "$HEAD" ] || fail manifest-head "清单 headSha=$MANIFEST_HEAD 与 head=$HEAD 不一致（包不是这棵树打出来的）"

JAR_SHA=$(sha256sum "$OUT/unimute-loader.jar" | cut -d' ' -f1)
JAR_BYTES=$(wc -c < "$OUT/unimute-loader.jar" | tr -d ' ')
[ "$JAR_SHA" = "$A_SHA" ] || fail manifest "最终包 sha=$JAR_SHA 与 A/B 量出来的 $A_SHA 不一致"

echo "DIST_LOCAL_OK head=$HEAD javac=$HAVE jar_sha256=$JAR_SHA jar_bytes=$JAR_BYTES out=$OUT"
echo "DIST_LOCAL_NEXT 上传：bash scripts/dist-upload.sh --manifest $MANIFEST --dir $OUT"
