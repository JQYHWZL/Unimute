#!/usr/bin/env bash
# 用户视角健壮性检查：一条命令跑完全部场景。
#
#   bash scripts/robustness/run-all.sh --dist <loader-dist> [--work <目录>] [--host <jar>] \
#        --libraries <库根> [--mappings <tiny>] [--version-json <json>] [--only 01,03] [--timeout 秒]
#
# 它**不判分、不算通过率**：每个场景记一行原始事实（退出码 / stdout 判决行原文 / 有没有崩溃），
# 由 docs/robustness-scenarios.md 逐条给期望与结论。这里多出来的判断只有一条：
# 「没判决行」记 NORUN（没跑起来），绝不许记成 REFUSED——真实事故是 classpath 写错，
# 13 件全部 exit=1 零 refusal 行，那份分布与「全部被拒」一模一样。
#
# 无副作用：全部输入与产物落在 --work 下（缺省 mktemp -d），跑完不动用户目录里的任何文件。
# 本机跑，不上云，不跑 gradle。
set -uo pipefail
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
. "$HERE/lib.sh"

ONLY=""
WORK=""
while [ $# -gt 0 ]; do
    case "$1" in
        --dist) ROB_DIST=$2; shift 2 ;;
        --work) WORK=$2; shift 2 ;;
        --host) ROB_HOST=$2; shift 2 ;;
        --libraries) ROB_LIBRARIES=$2; shift 2 ;;
        --mappings) ROB_MAPPINGS=$2; shift 2 ;;
        --version-json) ROB_VERSION_JSON=$2; shift 2 ;;
        --baseline-jar) ROB_BASELINE_JAR=$2; shift 2 ;;
        --corpus) ROB_BATCH_DIR=$2; ROB_BASELINE_JAR=${ROB_BASELINE_JAR:-$2/Jade-1.20.1-Forge-11.13.3.jar}; shift 2 ;;
        --java) ROB_JAVA=$2; shift 2 ;;
        --timeout) ROB_TIMEOUT=$2; shift 2 ;;
        --only) ONLY=$2; shift 2 ;;
        -h|--help) sed -n '2,18p' "${BASH_SOURCE[0]}"; exit 0 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
done

[ -n "$WORK" ] && ROB_WORK=$WORK
ROB_WORK=${ROB_WORK:-$(mktemp -d "${TMPDIR:-/tmp}/unimute-robustness.XXXXXX")}
mkdir -p "$ROB_WORK"
ROB_RESULTS="$ROB_WORK/results.tsv"
: > "$ROB_RESULTS"
export ROB_WORK ROB_RESULTS ROB_DIST ROB_HOST ROB_LIBRARIES ROB_MAPPINGS ROB_VERSION_JSON \
       ROB_JAVA ROB_TIMEOUT ROB_BASELINE_JAR

rob_init   # 输入不全就在跑第一个场景之前停下（否则 25 行 exit=2 会被读成「全部被拒」）

STAGES=()
for script in "$HERE"/cases/*.sh; do
    name=$(basename "$script" .sh)
    if [ -n "$ONLY" ]; then
        case ",$ONLY," in *",${name%%-*},"*) ;; *) continue ;; esac
    fi
    STAGES+=("$script")
done
[ "${#STAGES[@]}" -gt 0 ] || { echo "没有选中任何场景（--only $ONLY）" >&2; exit 2; }

# 抬头逐行 printf：**命令词一律 ASCII，中文只出现在加引号的参数里**。
# tools/lint 的 CMD-NON-ASCII 按「行首命令词位置」判、不看引号：裸字符串放进数组字面量时，
# 每行行首就是那串中文，于是检查脚本自己把产品闸门打红了（2026-12-19 实测 9 条）。
{
    echo "# 用户视角健壮性检查 —— 原始读数（不做汇总，不合成通过率）"
    printf '# 工作目录=%s\n' "$ROB_WORK"
    printf '# 制品来源(dist)=%s\n' "$ROB_DIST"
    printf '# loader jar sha256=%s\n' "$(sha256sum "$ROB_DIST/unimute-loader.jar" | cut -d' ' -f1)"
    # git 是原生程序：`-C /c/...` 它认不出来（报 cannot change to …），要换成平台原生形态。
    printf '# 制品对应提交=%s\n' "$(git -C "$(native_path "$ROB_REPO")" rev-parse HEAD 2>/dev/null || echo 未取到)"
    printf '# 宿主 jar=%s\n' "$ROB_HOST"
    printf '# 库根=%s\n' "$ROB_LIBRARIES"
    printf '# 映射表=%s sha256=%s\n' "$ROB_MAPPINGS" "$(sha256sum "$ROB_MAPPINGS" | cut -d' ' -f1)"
    printf '# 版本 json=%s\n' "$ROB_VERSION_JSON"
    printf '# 基线制品=%s sha256=%s\n' "$ROB_BASELINE_JAR" "$(sha256sum "$ROB_BASELINE_JAR" | cut -d' ' -f1)"
    printf '# 语料根（打断用）=%s\n' "$ROB_BATCH_DIR"
    printf '# java=%s\n' "$("$ROB_JAVA" -version 2>&1 | head -n1)"
    echo '# 列：stage / 场景 / 期望 / 结局 / 退出码 / stdout 判决行原文 / 崩溃 / 秒 / 备注'
    echo '# 结局取值：PASS（判决通过且 gaps=0）/ PASS_GAPS（通过但有缺口）/ REFUSED（带码拒绝）'
    echo '#          USAGE（exit=2 参数错，有明文）/ CRASH（有 Exception in thread "main" 或内部缺陷行）'
    echo '#          NORUN（没有任何判决行 —— 没跑起来，不是被拒绝）/ KILLED（被信号或超时打断）'
} > "$ROB_WORK/results-header.txt"

for script in "${STAGES[@]}"; do
    stage=$(basename "$script" .sh)
    echo
    echo "== $stage"
    ROB_STAGE=$stage bash "$script"
    rc=$?
    [ "$rc" = 0 ] || echo "  （$stage 自身非 0 退出：$rc）"
done

{
    cat "$ROB_WORK/results-header.txt"
    printf 'stage\t场景\t期望\t结局\t退出码\t判决行原文\t崩溃\t秒\t备注\n'
    cat "$ROB_RESULTS"
} > "$ROB_WORK/table.txt"

echo
echo "结果表：$ROB_WORK/table.txt"
awk -F'\t' 'NR>1 { printf "%-10s %-26s %-11s exit=%-4s crash=%-3s %s\n", $1, $2, $4, $5, $7, $6 }' "$ROB_RESULTS"
echo
printf '合计 %s 个场景：\n' "$(wc -l < "$ROB_RESULTS" | tr -d ' ')"
cut -f4 "$ROB_RESULTS" | sort | uniq -c | sort -rn | sed 's/^/  /'
