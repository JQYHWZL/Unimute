#!/usr/bin/env bash
# 「拒绝码 → 谁的账」只有一份判据：`rules/code-owners.tsv`。这条用例验三件事：
#   1. 表能读、每行四列、owner/verdict 在封闭集里、provenance 非空（python 侧自测）；
#   2. bash 侧（`scripts/lib/judge-classify.sh:code_owner`）与 python 侧（`scripts/lib/attribution.py`）
#      对同一批码给出**同一个**答案——两处各写一份是本条要防的形态；
#   3. 两个消费脚本里不再有第二份判据（码名清单/前缀元组）。
#
# 用法：bash scripts/tests/attribution-single-source.sh
set -uo pipefail

HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
FAILED=0
fail() { echo "ATTRIBUTION_FAILED $*" >&2; FAILED=1; }

# 解释器：CI 是 python3，有的机器上 `python3` 只是 Microsoft Store 的占位符（跑起来返回非零、无输出）。
PY=""
for candidate in python3 python; do
    if command -v "$candidate" >/dev/null 2>&1 && "$candidate" -c 'import sys' >/dev/null 2>&1; then
        PY=$candidate; break
    fi
done
[ -n "$PY" ] || { echo "ATTRIBUTION_FAILED 找不到可用的 python（试过 python3 / python）" >&2; exit 2; }

# 原生 python 认不出 MSYS 的 `/c/...`：统一在仓库根里用相对路径跑（与各脚本同一口径）。
run_attribution() { ( cd "$REPO" && "$PY" scripts/lib/attribution.py "$@" ); }

# 1. 表本身
run_attribution --self-test || fail "表自测未通过"

# 2. 两个读者一致（样本覆盖：精确 OURS / 家族 MOD_ / 依赖 / 冲突 / 未知）
SAMPLES=(INTERNAL_DEFECT SHIM_MEMBER_UNIMPLEMENTED DEPENDENCY_CYCLE DEPENDENCY_MISSING
         MOD_VERSION_UNSATISFIED MOD_ID_DUPLICATE TARGET_VERSION_MISMATCH NO_SUCH_CODE)
# shellcheck disable=SC1091
. "$REPO/scripts/lib/judge-classify.sh"
for code in "${SAMPLES[@]}"; do
    by_bash=$(code_owner "$code")
    by_python=$(run_attribution "$code" | cut -f2)
    [ "$by_python" = "None" ] && by_python=""
    [ "$by_bash" = "$by_python" ] || fail "两处判据不一致 code=$code bash=${by_bash:-<空>} python=${by_python:-<空>}"
done

# 3. 消费脚本里没有第二份判据（码名清单或前缀元组）
if grep -v '^#' "$REPO/scripts/mod-matrix-summary.py" | grep -q "LOADER_DEBT_CODES\|CONFLICT_PREFIXES\|MOD_DEFECT_PREFIXES"; then
    fail "scripts/mod-matrix-summary.py 里还留着第二份归属判据"
fi
if grep -v '^#' "$REPO/scripts/lib/judge-classify.sh" | grep -q "DEPENDENCY_RANGE_BAD"; then
    fail "scripts/lib/judge-classify.sh 里还留着硬编码的依赖码清单"
fi

[ "$FAILED" = 0 ] && echo "ATTRIBUTION ok samples=${#SAMPLES[@]}"
exit "$FAILED"
