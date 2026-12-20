#!/usr/bin/env bash
# 把一种来源格式的**适配器单元**从工作树里整体摘掉，并逐条打印「摘掉了什么」。
#
# 用法（仓库根或任何目录）：
#   bash scripts/adapter-removal.sh --unit forge            # 只看会摘掉哪些文件（默认 dry-run）
#   bash scripts/adapter-removal.sh --unit forge --apply    # 真的删（只删工作树，不动 git 历史）
#   bash scripts/adapter-removal.sh --unit neoforge --apply
#
# 退出码：0 = 摘除成功（或 dry-run 列出清单）；2 = 用法错；3 = 单元文件对不上（目录形态变了，
#         清单过期 —— 这种情况必须让人来看，不许「找不到就跳过」）。
#
# 为什么要这个脚本而不是 CI 里手写 rm：单元边界是**可以被审查的一份数据**，不是散落在工作流里的
# 几条 rm。判据（哪种格式由哪些文件实现）在这份清单里写死一次；单元增长而清单没跟上时，
# 这个脚本以退出码 3 说出来，而不是删掉一部分、留一部分，让「能编译」变成一件靠运气的事。
#
# 摘掉的是什么（三条都要打印，缺一条这次证明就不完整）：
#   1. 单元自己的主源文件（EXCLUDE main=…）
#   2. 引用了这些类的测试文件（EXCLUDE test=…，自动按 import/引用面找，找完打印）
#   3. 只有这个单元产出的拒绝码（ADAPTER_ORPHANED_CODE …）——「摘除之后损失了哪些码」要能数出来
#
# 附带排除的表守卫（ADAPTER_TABLE_GUARD_EXCLUDED）：码表整表守卫量的是「登记的每个码都有产出点」，
# 而拒绝码的**登记面**在公共路径（failure/Refusals）。摘掉一个单元之后，它那几个码必然没有产出点，
# 那不是新缺陷，是「登记面与产出面分处两地」这件事的可见代价（耦合清单第 6 条）。这一条必须打印出来，
# 不许静默排除；摘除后仍有一条**带码的拒绝**在跑（FORMAT_ADAPTER_ABSENT），客户端读得到「这一版不带这种格式」。

set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(cd "${here}/.." && pwd)"
unit=""
apply=0

usage() {
    echo "usage: $0 --unit <forge|neoforge|fabric> [--apply] [--root DIR]" >&2
    exit 2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --unit) unit="${2:-}"; shift 2 || usage ;;
        --root) root="$(cd "${2:-}" && pwd)"; shift 2 || usage ;;
        --apply) apply=1; shift ;;
        -h|--help) usage ;;
        *) echo "未知参数：$1" >&2; usage ;;
    esac
done

[ -n "$unit" ] || usage

# ── 单元边界（唯一一处）────────────────────────────────────────────────────────────────────
# 主源文件：这个单元**独占**的实现。摘掉它们，单元就没了。
# 注意 `convert/forge/ModsTomlScan.java` 与 `ModsTomlSections.java` **不在**这里：它们被 NeoForge 转换器
# 与 LoadUnits（公共路径）共用，是「住在 forge 目录里的共享件」，不是本单元的私产（耦合清单第 5 条）。
case "$unit" in
    forge)
        main_files=(
            "src/main/java/dev/unimute/convert/forge/ForgeAdapter.java"
            "src/main/java/dev/unimute/convert/forge/ForgeConverter.java"
            "src/main/java/dev/unimute/convert/forge/ForgeModClass.java"
            "src/main/java/dev/unimute/convert/forge/ForgeRefusalSignal.java"
        )
        markers='dev\.unimute\.convert\.forge\.[A-Z]|\bForgeConverter\b|\bForgeAdapter\b|\bForgeModClass\b|\bForgeRefusalSignal\b'
        ;;
    neoforge)
        main_files=(
            "src/main/java/dev/unimute/convert/neoforge/NeoForgeAdapter.java"
            "src/main/java/dev/unimute/convert/NeoForgeConverter.java"
        )
        markers='dev\.unimute\.convert\.neoforge\.[A-Z]|\bNeoForgeConverter\b|\bNeoForgeAdapter\b'
        ;;
    fabric)
        main_files=(
            "src/main/java/dev/unimute/convert/fabric/FabricAdapter.java"
            "src/main/java/dev/unimute/convert/FabricConverter.java"
        )
        markers='dev\.unimute\.convert\.fabric\.[A-Z]|\bFabricConverter\b|\bFabricAdapter\b'
        ;;
    *)
        echo "ADAPTER_REMOVAL_USAGE unknown-unit=$unit" >&2
        usage
        ;;
esac

# 码表整表守卫：登记面在公共路径、产出面在单元里，摘除后必然多出几条 REGISTERED_ONLY。
table_guards=("src/test/java/dev/unimute/failure/RefusalTableAlignmentGuardTest.java")

# ── 1. 主源文件必须逐个存在（清单过期就停，不许部分摘）────────────────────────────────────
missing=0
for file in "${main_files[@]}"; do
    if [ ! -f "${root}/${file}" ]; then
        echo "ADAPTER_REMOVAL_DRIFT unit=${unit} missing=${file}" >&2
        missing=1
    fi
done
if [ "$missing" -ne 0 ]; then
    echo "ADAPTER_REMOVAL_ABORT unit=${unit} reason=清单与工作树对不上（单元可能改名或拆分，先更新 scripts/adapter-removal.sh）" >&2
    exit 3
fi

# ── 2. 引用这些类的测试文件（自动找，找完打印）────────────────────────────────────────────
# 注册点自己的用例（convert/adapter/**）**永不摘**：它们就是证明本身——摘掉单元之后，
# 同一组用例要在「登记表真的报缺席」那一条上通过。它们不 import 任何格式的实现类
# （只按类名问「在不在」），所以摘除后仍然编译；哪天真 import 了，编译会立刻红。
mapfile -t test_files < <(
    grep -rlE "$markers" "${root}/src/test/java" 2>/dev/null | sed "s|^${root}/||" | LC_ALL=C sort
)
kept=()
for file in "${test_files[@]:-}"; do
    case "$file" in
        src/test/java/dev/unimute/convert/adapter/*) kept+=("$file") ;;
    esac
done
if [ "${#kept[@]}" -gt 0 ]; then
    filtered=()
    for file in "${test_files[@]:-}"; do
        skip=0
        for keep in "${kept[@]}"; do
            [ "$file" = "$keep" ] && skip=1
        done
        [ "$skip" -eq 0 ] && filtered+=("$file")
    done
    test_files=(${filtered[@]+"${filtered[@]}"})
fi

for file in "${main_files[@]}"; do
    echo "EXCLUDE main=${file}"
done
for file in "${test_files[@]:-}"; do
    [ -n "$file" ] && echo "EXCLUDE test=${file}"
done
for file in "${kept[@]:-}"; do
    [ -n "$file" ] && echo "KEEP test=${file} reason=注册点的证明，必须留在每一腿里"
done

# ── 3. 只有这个单元产出的拒绝码：损失要能数出来 ───────────────────────────────────────────
orphaned=0
removed_list="$(mktemp)"
printf '%s\n' "${main_files[@]}" > "$removed_list"
for code in $(grep -ohE 'Refusals\.[A-Z][A-Z0-9_]*' "${main_files[@]/#/${root}/}" 2>/dev/null \
        | sed 's/Refusals\.//' | LC_ALL=C sort -u); do
    outside=$(grep -rlE "Refusals\.${code}\b" "${root}/src/main/java" 2>/dev/null \
        | sed "s|^${root}/||" \
        | grep -vxF -f "$removed_list" \
        | grep -vxE 'src/main/java/dev/unimute/failure/(Refusals|CodeLabels|AttributionTable)\.java' \
        | wc -l)
    if [ "$outside" -eq 0 ]; then
        echo "ADAPTER_ORPHANED_CODE unit=${unit} code=${code}"
        orphaned=$((orphaned + 1))
    fi
done
rm -f "$removed_list"

for guard in "${table_guards[@]}"; do
    if [ -f "${root}/${guard}" ]; then
        echo "ADAPTER_TABLE_GUARD_EXCLUDED unit=${unit} path=${guard} reason=量的是整张码表的两向对齐；摘除后该单元的码没有产出点，是登记的可见代价而不是新缺陷"
    fi
done

echo "ADAPTER_UNIT unit=${unit} main=${#main_files[@]} tests=${#test_files[@]} orphaned-codes=${orphaned} apply=${apply}"

if [ "$apply" -ne 1 ]; then
    echo "ADAPTER_REMOVAL_DRY_RUN unit=${unit}（未删除任何文件；加 --apply 才真删）"
    exit 0
fi

for file in "${main_files[@]}" "${test_files[@]:-}"; do
    [ -n "$file" ] && rm -f "${root}/${file}"
done
for guard in "${table_guards[@]}"; do
    rm -f "${root}/${guard}"
done

remaining=0
for file in "${main_files[@]}"; do
    [ -f "${root}/${file}" ] && remaining=$((remaining + 1))
done
if [ "$remaining" -ne 0 ]; then
    echo "ADAPTER_REMOVAL_FAILED unit=${unit} remaining=${remaining}" >&2
    exit 1
fi
echo "ADAPTER_REMOVAL_APPLIED unit=${unit} removed-main=${#main_files[@]} removed-tests=${#test_files[@]}"
