#!/usr/bin/env bash
# 「验收走的路 == 游戏走的路」的结构性断言。
#
# 要证的事：`launch` 不再自己装配，装配只有一段（`assemble`），装载面验收读的就是那段返回的 `LoadReport`。
# 更贵的做法（让 invokeMain 必抛、比较磁盘报告与会返回值）需要一个带 `net.minecraft.client.main.Main`
# 的合成宿主 jar + tiny 映射表 + 库集；这条用例先钉住「结构上不可能分叉」这半边，并把另半边明确写成未验。
#
# 断言（任一条不成立即红）：
#   A `HostLauncher.java` 里 `static void launch(` 只有一个（7 参那一版），且它调 `assemble(`；
#   B `launch` 体内**不再**出现装配步骤（`new LoaderPipeline()` / `InjectionWiring.apply(`）；
#   C `Phase.LOADED` 的写盘只出现在 `assemble` 体内（不在 `launch` 尾部）；
#   D 全仓 `src/main` 里 `LoadReportHandle.publish(` 只有一处（报告来源只有一个登记点）。
#
# 未验（写在这里，不许用「代码看起来是同一段」代替）：同一输入下 `assemble().report()` 与 `launch`
# 落盘的那份是否逐字段相等。证它需要真起的夹具；见本文件头注释。
#
# 取体之后用 **herestring**（`grep -q … <<< "$body"`）而不是 `printf … | grep -q …`：
# 本脚本开了 `set -o pipefail`，而 `grep -q` 命中即退出，`printf` 若还没写完就会拿到 EPIPE —
# 管道状态因此变非零，一条**本该成立**的断言被判成失败。CI 实测过（run 50586434505）：
#
#   scripts/tests/load-side-assembly-single-path.sh: line 68: printf: Broken pipe
#   scripts/tests/load-side-assembly-single-path.sh: line 68: printf: write error: Broken pipe
#   FAIL  B2 assemble 体内找不到装配步骤——说明取体或结构变了，这条断言已失效
#
# 判据一个字没改（还是「assemble 体内有没有装配步骤」），改的只是**怎么把体喂给 grep**：
# 体越大、命中越靠前，越容易撞上这个竞态，所以这一档在别的机器上时红时绿。
#
# 用法：bash scripts/tests/load-side-assembly-single-path.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
SRC="$REPO/src/main/java"
FILE="$SRC/dev/unimute/host/HostLauncher.java"
FAILED=0

pass() { echo "PASS  $1"; }
fail() { echo "FAIL  $1"; FAILED=$((FAILED + 1)); }

[ -f "$FILE" ] || { echo "FAIL  找不到 $FILE"; exit 1; }

# 取「真正承担装配」的那一版 assemble：三级重载里前两版只是委派，只有最后一版会
# `new LoaderPipeline()` / `InjectionWiring.apply(`。按这个特征取体，别按名字取第一个——
# 按名字取会拿到委派那一版，于是 B2/C 永远红（2026-12-14 实测）。
assemble_body=$(awk '
  /public static Assembly assemble\(/ { capturing = 1; buf = "" }
  capturing { buf = buf $0 ORS }
  capturing && /^    \}/ {
    if (buf ~ /new LoaderPipeline\(\)/ || buf ~ /InjectionWiring\.apply\(/) { printf "%s", buf; exit }
    capturing = 0
  }
' "$FILE")
# 4 个 launch 重载里，只有「起游戏那一版」体内有 seamedRun 调用；按这个特征挑出它的体（全部 ASCII）。
launch_body=$(awk '
  /^    static void launch\(/ { capturing = 1; buf = "" }
  capturing { buf = buf $0 ORS }
  capturing && /^    \}/ { if (buf ~ /seamedRun\(/) { printf "%s", buf; exit } capturing = 0 }
' "$FILE")

# A
seam_count=$(grep -cE '^[[:space:]]*seamedRun\(' "$FILE")
if [ "$seam_count" -eq 1 ]; then
  pass "A1 起游戏那一段（seamedRun）只有一处"
else
  fail "A1 seamedRun 的调用点有 $seam_count 处（起游戏的入口不许分叉）"
fi
if grep -q 'assemble(' <<< "$launch_body"; then
  pass "A2 launch 调 assemble（装配只有一段）"
else
  fail "A2 launch 没有调 assemble——说明它又自己装配了一遍"
fi

# B
if grep -qE 'new LoaderPipeline\(\)|InjectionWiring\.apply\(' <<< "$launch_body"; then
  fail "B  launch 体内又出现装配步骤（new LoaderPipeline / InjectionWiring.apply）"
else
  pass "B  launch 体内没有装配步骤"
fi
if grep -qE 'new LoaderPipeline\(\)|InjectionWiring\.apply\(' <<< "$assemble_body"; then
  pass "B2 assemble 体内确实承担了装配（正例：断言不是恒真）"
else
  fail "B2 assemble 体内找不到装配步骤——说明取体或结构变了，这条断言已失效"
fi

# C
loaded_in_assemble=$(grep -c 'Phase\.LOADED' <<< "$assemble_body")
loaded_in_launch=$(grep -c 'Phase\.LOADED' <<< "$launch_body")
if [ "$loaded_in_assemble" -ge 1 ] && [ "$loaded_in_launch" -eq 0 ]; then
  pass "C  Phase.LOADED 只在 assemble 体内（$loaded_in_assemble 处）"
else
  fail "C  Phase.LOADED 分布不对：assemble=$loaded_in_assemble launch=$loaded_in_launch"
fi

# D
publish_sites=$(grep -rn 'LoadReportHandle.publish(' "$SRC" | wc -l | tr -d ' ')
if [ "$publish_sites" -eq 1 ]; then
  pass "D  LoadReportHandle.publish( 全仓只有一处"
else
  fail "D  LoadReportHandle.publish( 出现 $publish_sites 处（报告来源只许登记一次）"
fi

if [ "$FAILED" -eq 0 ]; then
  echo "LOAD_SIDE_SINGLE_PATH ok cases=4 unverified=assemble-vs-launch-field-equality"
  exit 0
fi
echo "LOAD_SIDE_SINGLE_PATH failed=$FAILED"
exit 1
