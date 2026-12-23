#!/usr/bin/env bash
# 按钮这条线的可复跑检查：在一个给定的树上跑 LoaderMain --run，把注入台账原样打出来。
#
# 这条路**不开窗**（host/** 里没有任何调用客户端 main 的地方），所以它验的是
# 「注入有没有落到 class_442#method_25426()V 上」，不是画面。画面要等接缝 launch(...) 落地。
#
# 用法：
#   TREE=<worktree 目录> bash scripts/button-verify.sh            # 只打印命令
#   TREE=<worktree 目录> RUN=1 bash scripts/button-verify.sh      # 真跑（仍不开窗）
#   TREE=… MOD=~/.capy/work/probe-mod/jar/unimute-probe-1.0.0.jar RUN=1 bash scripts/button-verify.sh
set -uo pipefail

TREE=${TREE:?用法: TREE=<worktree 目录> [RUN=1] [MOD=<jar>] bash scripts/button-verify.sh}
HERE=$(cd "$(dirname "$0")" && pwd)
. "$HERE/lib/inputs.sh"
. "$HERE/lib/platform.sh"
# 四件外部输入：环境变量 → 仓库内文件 → `INPUT_MISSING` 退出 2。此前它们默认到开发机上的
# `D:/Minecraft/meta/...` 与 `C:/Users/Administrator/.capy/work/...`——那是「只在这台机器上能跑」，
# 而失败点在别的机器上看起来像那份 jar 坏了。
HOST_JAR=$(unimute_input HOST_JAR "build/mojang-inputs/artifacts/1.20.1/client.jar"     "指到 1.20.1 客户端 jar（或跑 scripts/fetch-mojang-inputs.sh 生成仓库内那一份）" file) || exit 2
MAPPINGS=$(unimute_input MAPPINGS "libs/maps/official-mojmap-intermediary-d725f882.tiny"     "指到 official→intermediary 映射表（随仓那份在 libs/maps/）" file) || exit 2
# 默认走 --version-json：加载器自己按版本 json 解析库，不读也不写共享清单文件。
# 共享清单 ~/.capy/work/host-jar/libraries-1.20.1.txt 被并发写坏过（一度只剩一行自引用），
# 而它是加载器的**产物**（只给 L3 的索引构建读），不是我们的输入——所以别拿它当参数。
# 实测：declared=141 resolved=99，injection-class-table 从 7423 涨到 35760。
VERSION_JSON=${VERSION_JSON:-1}
# 后备：--libraries 吃的是**目录或 jar**，不是一行一个路径的清单文件
# （把 .txt 当参数传进去会被当 jar 打开，报 LIBRARY_JAR_UNUSABLE / ZipException）。
# LIBS 只在 VERSION_JSON=0 那条路上用，所以**用到时才解析**（缺它不该让版本 json 那条路失败）。
LIBS=${LIBS:-}
MOD=${MOD:-}
# java 归 `scripts/lib/platform.sh:unimute_java`（JAVA_HOME 优先，其次 PATH），本脚本不再另写一份。
GRADLE_CACHE=${GRADLE_CACHE:-$HOME/.gradle/caches/modules-2/files-2.1}

JAVA=$(unimute_java) || exit 2
CP="$(unimute_native_path "$TREE/build/classes/java/main")"
# 库一律取 Gradle 解析出的版本（scripts/runtime-libs.sh），不在脚本里写死版本号、
# 也不从缓存里随手挑——启动侧拿到 9.7.1 而构建是 9.11.1 时，崩点会落在与模组无关的地方。
while IFS=$'	' read -r coordinate jar; do
    [ -n "${jar:-}" ] && CP="$CP$(unimute_cp_sep)$(unimute_native_path "$jar")"
done < <(bash "$(dirname "$0")/runtime-libs.sh" "$TREE")

if [ "${VERSION_JSON:-1}" = "1" ]; then
    VERSION_JSON_PATH=$(unimute_input VERSION_JSON_PATH "build/mojang-inputs/artifacts/1.20.1/version.json"         "指到 1.20.1 的 version json（或跑 scripts/fetch-mojang-inputs.sh 生成仓库内那一份）" file) || exit 2
    args=(--run --mappings "$(unimute_native_path "$MAPPINGS")" --version-json "$(unimute_native_path "$VERSION_JSON_PATH")" "$(unimute_native_path "$HOST_JAR")")
else
    LIBS=$(unimute_input LIBS "build/mojang-inputs/libraries"         "指到 1.20.1 库树根（或跑 scripts/fetch-mojang-inputs.sh 生成仓库内那一份）" dir) || exit 2
    args=(--run --mappings "$(unimute_native_path "$MAPPINGS")" --libraries "$(unimute_native_path "$LIBS")" "$(unimute_native_path "$HOST_JAR")")
fi
[ -n "$MOD" ] && args+=("$(unimute_native_path "$MOD")")

echo "TREE     : $TREE"
echo "HOST_JAR : $HOST_JAR"
echo "库来源   : $([ "${VERSION_JSON:-1}" = "1" ] && echo "版本 json ${VERSION_JSON_PATH:-}" || echo "目录 $LIBS")"
echo "MOD      : ${MOD:-（零模组；用法判据会拒成 exit=2）}"
echo "COMMAND  : $JAVA -Dunimute.repoRoot=$TREE -cp <classes$(unimute_cp_sep)jackson$(unimute_cp_sep)asm> dev.unimute.host.LoaderMain ${args[*]}"

if [ "${RUN:-0}" != "1" ]; then
    echo "（只打印命令；加 RUN=1 才真跑。这条路不开窗。）"
    exit 0
fi

"$JAVA" -Dstdout.encoding=UTF-8 -Dunimute.repoRoot="$(unimute_native_path "$TREE")" \
    -cp "$CP" dev.unimute.host.LoaderMain "${args[@]}" > /tmp/button-verify.out 2>&1
code=$?

echo "=== 判决行"; head -1 /tmp/button-verify.out
echo "=== injection 全部行"; grep -a "injection" /tmp/button-verify.out || echo "（无 injection 行）"
echo "=== 按钮日志行"; grep -a "unimute ui button" /tmp/button-verify.out || echo "（无）"
echo "=== 拒绝行"; grep -a "^refusal\|^tally" /tmp/button-verify.out | head -4
echo "=== 崩溃"; grep -a -c 'Exception in thread "main"' /tmp/button-verify.out
echo "exit=$code"
[ "$code" -eq 4 ] && exit 4
exit "$code"
