#!/usr/bin/env bash
# `scripts/**` 外部输入的判据：**本机路径不再是默认值**，缺输入必须带码失败。
#
# 为什么每条单独点名一个脚本：这批脚本此前各自 `VAR=${VAR:-D:/Minecraft/meta/...}`（或直接写死），
# 于是「脚本能跑」与「这台机器上碰巧有那些文件」分不开。缺输入时继续跑，产出的是
# 「这批制品什么都不引用」——那与「我们漏看了」在报表上长得一样。
#
# 这些用例都**不会启动 java**：每个脚本都在解析输入那一步就退出。
#
# 用法：bash scripts/tests/script-inputs-test.sh
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
FAILED=0

fail() { echo "SCRIPT_INPUTS_FAILED $*" >&2; FAILED=1; }

# 这一族外部输入的变量名：一律摘掉，本机导出了的话「缺输入」就测不到。
ABSENT=(-u TREE -u HOST_JAR -u MAPPINGS -u LIBS -u VERSION_JSON_PATH -u GAME -u JAVA
        -u CORPUS_JAVA -u CORPUS_HOST_JAR -u ROB_HOST -u ROB_LIBRARIES -u ROB_META
        -u ROB_BASELINE_JAR -u UNIMUTE_MC_CLIENT_JAR -u UNIMUTE_MC_LIBRARIES -u UNIMUTE_JAVA)

expect_missing() { # $1 用例名 $2 期望点名的变量 $3 期望退出码 ; 其余是命令
    local name=$1 want=$2 code_want=$3
    shift 3
    local out code
    out=$(env "${ABSENT[@]}" "$@" 2>&1)
    code=$?
    if [ "$code" != "$code_want" ]; then
        fail "$name: 缺输入时退出码应为 $code_want，实测 $code；输出 ${out:0:400}"
        return
    fi
    grep -q 'INPUT_MISSING' <<< "$out" || fail "$name: 拒绝行没有 INPUT_MISSING；${out:0:400}"
    grep -q "name=$want" <<< "$out" || fail "$name: 拒绝行没点名 $want；${out:0:400}"
}

tmp=$(mktemp -d "${TMPDIR:-/tmp}/script-inputs.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/tree"

# 1. button-verify.sh：客户端 jar 没有默认值
expect_missing "button-verify/host-jar" HOST_JAR 2 \
    TREE="$tmp/tree" bash "$REPO/scripts/button-verify.sh"

# 2. 健壮性场景组 6：整套 harness 的「跑不起来」是退出 3（与产品拒绝的 1 分开），
#    但缺的那件输入照样必须点名。
expect_missing "robustness/06-boot" ROB_HOST 3 \
    bash "$REPO/scripts/robustness/cases/06-boot.sh"

# 3. 失败页检查：宿主 jar 没有默认值
expect_missing "failure-page-check/game" GAME 2     bash "$REPO/scripts/failure-page-check.sh" "$tmp/sandbox"

# 4. 语料装载：java 与宿主 jar 都没有默认值
expect_missing "corpus-run/java" CORPUS_JAVA 2     bash "$REPO/tools/audit/corpus-run.sh" --dry-run --each

[ "$FAILED" = 0 ] && echo "SCRIPT_INPUTS ok"
exit "$FAILED"
