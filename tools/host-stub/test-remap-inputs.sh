#!/usr/bin/env bash
# remap-minecraft.sh 的输入判据：**工具链与输入缺任何一样都必须当场带码失败**，不许去猜
# 某台机器上的 java 路径。
#
# 为什么这条用例能红：修之前三处 java 路径写死 `D:/Minecraft/meta/java_versions/...`，
# 在这台机器上测试会一路跑进 3GB 的重映射；在别的机器上则是 `No such file or directory`。
# 修之后第一件事就是检工具链，所以这条用例**任何机器上都不会真的启动 java**。
#
# 用法：bash tools/host-stub/test-remap-inputs.sh
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
SCRIPT="$HERE/remap-minecraft.sh"
FAILED=0

fail() { echo "REMAP_INPUTS_FAILED $*" >&2; FAILED=1; }

# 1. JAVA_HOME 与三个覆盖变量都不在 → INPUT_MISSING name=JAVA_BIN，退出码 2。
out=$(env -u JAVA_HOME -u JAVA_BIN -u JAVAC_BIN -u JAVAP_BIN bash "$SCRIPT" 2>&1)
code=$?
[ "$code" = "2" ] || fail "没设 JAVA_HOME 时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING name=JAVA_BIN' <<< "$out" || fail "拒绝行没点名 JAVA_BIN：$out"

# 2. JAVA_HOME 指到一个不存在的目录 → 同样是 INPUT_MISSING（不是「跑一半才炸」）。
out=$(env -u JAVA_BIN -u JAVAC_BIN -u JAVAP_BIN JAVA_HOME=/nonexistent-jdk bash "$SCRIPT" 2>&1)
code=$?
[ "$code" = "2" ] || fail "JAVA_HOME 指错时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING name=JAVA_BIN' <<< "$out" || fail "JAVA_HOME 指错时没点名 JAVA_BIN：$out"

# 3. 工具链齐了但输入 jar 不在 → INPUT_MISSING name=INPUT，且**没有**启动任何 java。
tmp=$(mktemp -d "${TMPDIR:-/tmp}/remap-inputs.XXXXXX")
mkdir -p "$tmp/bin"
for tool in java javac javap; do printf '#!/bin/sh\nexit 0\n' > "$tmp/bin/$tool"; chmod +x "$tmp/bin/$tool"; done
out=$(env -u JAVA_BIN -u JAVAC_BIN -u JAVAP_BIN JAVA_HOME="$tmp" bash "$SCRIPT" "$tmp/absent-merged.jar" "$tmp/absent.tiny" 2>&1)
code=$?
[ "$code" = "2" ] || fail "输入缺失时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING name=INPUT' <<< "$out" || fail "输入缺失时没点名 INPUT：$out"
rm -rf "$tmp"

[ "$FAILED" = 0 ] && echo "REMAP_INPUTS ok"
exit "$FAILED"
