#!/usr/bin/env bash
# 一条命令跑完隐藏错误审计：自证（反证 + 闸门自证）+ 扫描 + 与基线比对。
#
#   bash tools/audit/run.sh                      # 扫当前仓库，报告写到 build/audit/
#   bash tools/audit/run.sh <仓库根>             # 扫别的 worktree（层线程的树）
#   bash tools/audit/run.sh <仓库根> <输出目录>
#   SKIP_SELFCHECK=1 bash tools/audit/run.sh     # 跳过反证（不建议）
#   NO_BASELINE=1   bash tools/audit/run.sh      # 不比对基线
#
# 只读仓库：不写、不改、不生成任何仓库内文件（报告只写到输出目录）。
# 退出码：0 正常 / 1 反证失败 / 3 有文件没解析 / 4 命中指错行 / 6 相对基线新增 HIGH。
set -uo pipefail

# Git-Bash 的 /c/Users/... 交给 Windows 的 python.exe 会被当成相对路径，
# 所以凡是交给 python 的路径都先转成原生形式。
native() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(native "${1:-$here/../..}")"
out="$(native "${2:-$here/../../build/audit}")"
selfcheck="$(native "$here/selfcheck.py")"
analyze_selftest="$(native "$here/corpus_analyze_selftest.py")"
scanner="$(native "$here/hidden_audit.py")"
# 基线：选版本号最大的那一份，且**从不覆盖**——不同口径的数不许并成一个，
# 所以口径变了就新建一个文件，旧文件原样留着。
#
# **什么时候才允许回落到旧基线（v8 及更早）**——只有一种情形：
#   在**同一个提交**上，用**基线文件 meta 里记的那把工具**（`tool_sha`）跑出来的报告，
#   与你手上的报告做比较。也就是「同工具 + 同树 + 同 shapes + 同 shim_prefix_version」四件齐。
# 任何一件不齐就不许回落：v9 之后命中位置与 silent-skip 判据都变过，拿 v8 比会在
# `HE2-*` 与 `silent-skip` 两族上产生纯格式性 churn，而「0 回归」会变成**假绿**。
# 真要跨口径对比，只能像 2026-12-16 那样做：把旧工具单独 checkout 出来在**同一棵树**上重扫，
# 再比集合——那份结论可以引用，`run.sh` 里的自动比较不行。
baseline_file=""
for candidate in "$here/baseline/hidden-audit-baseline-v9.json" \
                 "$here/baseline/hidden-audit-baseline-v8.json" \
                 "$here/baseline/hidden-audit-baseline-v7.json" \
                 "$here/baseline/hidden-audit-baseline-v6.json" \
                 "$here/baseline/hidden-audit-baseline-v5.json" \
                 "$here/baseline/hidden-audit-baseline-v4.json" \
                 "$here/baseline/hidden-audit-baseline-v3.json" \
                 "$here/baseline/hidden-audit-baseline.json"; do
  [ -f "$candidate" ] && { baseline_file="$candidate"; break; }
done
PY="${PYTHON:-python}"

export PYTHONIOENCODING=utf-8
export PYTHONDONTWRITEBYTECODE=1

if [ "${SKIP_SELFCHECK:-0}" != "1" ]; then
  echo "== 反证：已知隐藏错误必须抓到，正确写法必须不报 =="
  if ! "$PY" "$selfcheck"; then
    echo "反证失败：扫描器本身的判据有问题，先修扫描器，不要采信它的报告。" >&2
    exit 1
  fi
  echo "== 反证：语料判决表必须把「我们没读到」与「制品没有 modid」分在两栏 =="
  if ! "$PY" "$analyze_selftest"; then
    echo "反证失败：判决表把「我们没读到 jar」写成了「这个制品没有 modid」——归因会指向制品。" >&2
    exit 1
  fi
  echo
fi

echo "== 扫描：$root =="
args=(--root "$root" --out "$out" --shape 1,2,4,5,8)
# 扫 git archive 导出的目录时没有 .git，用 AUDIT_TREE_SHA 写明被测树的 sha，
# 否则报告与基线都记成 unknown，跨树比对就说不清「比的是哪两棵树」。
[ -n "${AUDIT_TREE_SHA:-}" ] && args+=(--tree-sha "$AUDIT_TREE_SHA")
if [ -f "$baseline_file" ] && [ "${NO_BASELINE:-0}" != "1" ]; then
  args+=(--baseline "$(native "$baseline_file")")
  echo "（与 $(basename "$baseline_file") 比对：新增 HIGH = 回归；口径不同的两份数不许直接相减）"
fi
"$PY" "$scanner" "${args[@]}"
rc=$?
echo
echo "报告：$out\\hidden-audit.md（人类可读）、$out\\hidden-audit.json（机器可读）"
exit $rc
