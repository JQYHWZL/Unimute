#!/usr/bin/env bash
# `scripts/lib/inputs.sh` 的判据：三档解析的四种结局，逐条验。
#
# 为什么这条用例必须存在：这批脚本此前各自把「本机目录」写成默认值，缺输入时**不失败**——
# 于是「脚本能跑」和「这台机器上碰巧有那些文件」分不开。这条用例把「缺 → 带码失败」钉住，
# 任何人日后加回一个默认路径，都会在下面这 4 条里红一条。
#
# 用法：bash scripts/tests/inputs-lib-test.sh
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
FAILED=0

fail() { echo "INPUTS_LIB_FAILED $*" >&2; FAILED=1; }

tmp=$(mktemp -d "${TMPDIR:-/tmp}/inputs-lib.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/tree"
: > "$tmp/jar.jar"

# 1. 环境变量给了就返回它（目录形态）
got=$(. "$REPO/scripts/lib/inputs.sh"; UNIMUTE_TEST_DIR="$tmp/tree" unimute_input UNIMUTE_TEST_DIR "" "示例" dir) \
    || fail "环境变量给了却被判失败"
[ "$got" = "$tmp/tree" ] || fail "环境变量没被原样返回：$got"

# 2. 环境变量指到不存在的地方 → 带码失败，且**不回落**仓库内默认
out=$(. "$REPO/scripts/lib/inputs.sh"; UNIMUTE_TEST_DIR="$tmp/absent" unimute_input UNIMUTE_TEST_DIR "libs" "示例" dir 2>&1)
code=$?
[ "$code" = "2" ] || fail "指错时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING name=UNIMUTE_TEST_DIR' <<< "$out" || fail "指错时拒绝行没点名变量：$out"

# 3. 环境变量未设 + 仓库相对路径存在 → 用仓库里那份
got=$(. "$REPO/scripts/lib/inputs.sh"; unset UNIMUTE_TEST_DIR; unimute_input UNIMUTE_TEST_DIR "libs" "示例" dir) \
    || fail "仓库内生成物那一档没生效"
[ "$got" = "$REPO/libs" ] || fail "仓库内路径拼错：$got"

# 4. 两档都不在 → 带码失败，且 detail 里给出取法
out=$(. "$REPO/scripts/lib/inputs.sh"; unset UNIMUTE_TEST_DIR; unimute_input UNIMUTE_TEST_DIR "" "去 scripts/fetch-mojang-inputs.sh 取" dir 2>&1)
code=$?
[ "$code" = "2" ] || fail "两档都没有时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING name=UNIMUTE_TEST_DIR' <<< "$out" || fail "两档都没有时没点名变量：$out"
grep -q 'fetch-mojang-inputs.sh' <<< "$out" || fail "拒绝行没给取法：$out"

# 5. file 形态：给目录不算给了
out=$(. "$REPO/scripts/lib/inputs.sh"; UNIMUTE_TEST_DIR="$tmp/tree" unimute_input UNIMUTE_TEST_DIR "" "示例" file 2>&1)
code=$?
[ "$code" = "2" ] || fail "file 形态给目录时退出码应为 2，实测 $code"
grep -q 'INPUT_MISSING' <<< "$out" || fail "file 形态给目录时没有码：$out"

# 6. require_var：未设即失败
out=$(. "$REPO/scripts/lib/inputs.sh"; unset UNIMUTE_TEST_REQ; unimute_require_var UNIMUTE_TEST_REQ "示例" 2>&1)
code=$?
[ "$code" = "2" ] || fail "require_var 未设时退出码应为 2，实测 $code"

[ "$FAILED" = 0 ] && echo "INPUTS_LIB ok"
exit "$FAILED"
