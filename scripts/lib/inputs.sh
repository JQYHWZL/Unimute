#!/usr/bin/env bash
# 外部输入的**唯一**定位点（shell 侧）：环境变量 → 仓库内生成物 → 带码失败。
#
# 为什么只能有一处
# ----------------
# `scripts/**` 里曾有九处把「语料 / 库树 / 原版 jar / version json」写成 `${VAR:-D:/Minecraft/meta/...}`
# 或直接写死 `D:/Minecraft/meta`。它们长得像配置，行为却是「命令行没给就用这一台机器上的那份」：
# 本机一切正常，别的机器上失败点落在「文件不存在」——读起来像输入坏了，不像默认值里藏了台机器。
# 而缺输入时的正确行为是**当场失败并说清怎么给**：拿一个空目录继续跑，产出的是「这批制品什么都不引用」，
# 那与「我们漏看了」在报表上长得一样。
#
# 三档（缺一档往下走，最后一档是失败）
# ----------------------------------
#   1. 环境变量给了就是它，**指错也报它**（不回落——回落会让「指错了」看起来像「没指」）；
#   2. 仓库内生成物的相对路径（`build/mojang-inputs/libraries` 这类，由脚本按版本产出）；
#   3. `INPUT_MISSING name=<变量> detail=<怎么给>` 打进 stderr，调用方 `exit 2`。
#
# 用法：
#   . "$HERE/lib/inputs.sh"
#   HOST_JAR=$(unimute_input HOST_JAR "" "指到 1.20.1 客户端 jar；或用 scripts/fetch-mojang-inputs.sh 生成 build/mojang-inputs/artifacts/1.20.1/client.jar" file) || exit 2
#   LIBS=$(unimute_input LIBS "build/mojang-inputs/libraries" "指到 1.20.1 库树根" dir) || exit 2
#
# 注意 java 可执行文件**不在这里**：那是平台差异，归 `scripts/lib/platform.sh:unimute_java`。
set -uo pipefail

UNIMUTE_INPUTS_REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)

# unimute_input <变量名> <仓库相对默认（可为空）> <怎么给> [dir|file]
# 成功：把路径打到 stdout，返回 0。失败：把拒绝行打到 stderr，返回 2。
unimute_input() {
    local name=$1 rel=${2:-} how=$3 kind=${4:-dir}
    # `local a=$1 b=${!a}` 里那个 `a` 指的是**外层**的 a（同一条 local 内的赋值全部求值完才生效），
    # `set -u` 下会报 "invalid indirect expansion"。所以先声明、再取间接值。
    local value=""
    value=${!name:-}

    if [ -n "${value:-}" ]; then
        # 显式给了就不是它：指错了要报「指错了」，不许静默回落下一档。
        if [ "$kind" = "file" ] && [ ! -f "$value" ]; then
            printf 'INPUT_MISSING name=%s detail=%s 指到 %s，但那里不是文件\n' "$name" "$how" "$value" >&2
            return 2
        fi
        if [ "$kind" = "dir" ] && [ ! -d "$value" ]; then
            printf 'INPUT_MISSING name=%s detail=%s 指到 %s，但那里不是目录\n' "$name" "$how" "$value" >&2
            return 2
        fi
        printf '%s' "$value"
        return 0
    fi

    if [ -n "$rel" ]; then
        local generated="$UNIMUTE_INPUTS_REPO/$rel"
        if { [ "$kind" = "file" ] && [ -f "$generated" ]; } || { [ "$kind" = "dir" ] && [ -d "$generated" ]; }; then
            printf '%s' "$generated"
            return 0
        fi
    fi

    printf 'INPUT_MISSING name=%s detail=%s（环境变量没设%s）\n' "$name" "$how" \
        "$([ -n "$rel" ] && printf '，仓库内 %s 也不存在' "$rel")" >&2
    return 2
}

# unimute_require_var <变量名> <怎么给>：只要一个变量的值（不是路径）。
unimute_require_var() {
    local name=$1 how=$2 value=""
    value=${!name:-}
    if [ -z "${value:-}" ]; then
        printf 'INPUT_MISSING name=%s detail=%s（环境变量没设）\n' "$name" "$how" >&2
        return 2
    fi
    printf '%s' "$value"
}
