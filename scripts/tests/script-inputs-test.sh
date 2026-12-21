#!/usr/bin/env bash
# `scripts/**` 外部输入的判据：**本机路径不再是默认值**，缺输入必须带码失败。
#
# 为什么每条单独点名一个脚本：这批脚本此前各自 `VAR=${VAR:-D:/Minecraft/meta/...}`（或直接写死），
# 于是「脚本能跑」与「这台机器上碰巧有那些文件」分不开。缺输入时继续跑，产出的是
# 「这批制品什么都不引用」——那与「我们漏看了」在报表上长得一样。
#
# 这些用例都**不会启动 java**：每个脚本都在解析输入那一步就退出 2。
#
# 用法：bash scripts/tests/script-inputs-test.sh
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
FAILED=0

fail() { echo "SCRIPT_INPUTS_FAILED $*" >&2; FAILED=1; }

# 把这一族环境变量全摘掉：本机导出了的话，「缺输入」就测不到。
clean() { env -u TREE -u HOST_JAR -u MAPPINGS -u LIBS -u VERSION_JSON_PATH -u GAME -u JAVA \
    -u CORPUS_JAVA -u CORPUS_HOST_JAR -u ROB_HOST -u ROB_LIBRARIES -u ROB_META \
    -u UNIMUTE_MC_CLIENT_JAR -u UNIMUTE_MC_LIBRARIES -u UNIMUTE_JAVA "$@"; }

expect_missing() { # $1 名字 $2 期望的变量名 $3.. 命令
    local name=$1 want=$2
    shift 2
    local out code
    out=$("$@" 2>&1)
    code=$?
    if [ "$code" != "2" ]; then
        fail "$name: 缺输入时退出码应为 2，实测 $code；输出 ${out:0:400}"
        return
    fi
    grep -q 'INPUT_MISSING' <<< "$out" || fail "$name: 拒绝行没有 INPUT_MISSING；${out:0:400}"
    grep -q "name=$want" <<< "$out" || fail "$name: 拒绝行没点名 $want；${out:0:400}"
}

tmp=$(mktemp -d "${TMPDIR:-/tmp}/script-inputs.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/tree"

# 1. button-verify.sh：客户端 jar 没有默认值
expect_missing "button-verify/host-jar" HOST_JAR \
    clean TREE="$tmp/tree" bash "$REPO/scripts/button-verify.sh"

[ "$FAILED" = 0 ] && echo "SCRIPT_INPUTS ok"
exit "$FAILED"
