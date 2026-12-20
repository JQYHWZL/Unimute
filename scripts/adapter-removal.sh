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
        # 判据两族：① 直接引用单元里的类（import / 全限定名 / 类名）；
        # ② **以 Forge 制品为输入**的用例——它们不 import 转换器，而是造一件 mods.toml 制品交给装配层，
        #    摘掉单元之后它们要的东西（能转换）根本不存在，留着只会红，且红得与本作业无关。
        #    这一族用 `META-INF/mods.toml` 与 `Format.FORGE` 两个标记认。
        ref_markers='dev\.unimute\.convert\.forge\.[A-Z]|\bForgeConverter\b|\bForgeAdapter\b|\bForgeModClass\b|\bForgeRefusalSignal\b'
        input_markers='META-INF/mods\.toml|Format\.FORGE\b'
        ;;
    neoforge)
        main_files=(
            "src/main/java/dev/unimute/convert/neoforge/NeoForgeAdapter.java"
            "src/main/java/dev/unimute/convert/NeoForgeConverter.java"
        )
        # 同 forge：① 直接引用；② 以 NeoForge 制品为输入的用例。
        ref_markers='dev\.unimute\.convert\.neoforge\.[A-Z]|\bNeoForgeConverter\b|\bNeoForgeAdapter\b'
        input_markers='META-INF/neoforge\.mods\.toml|Format\.NEOFORGE\b'
        ;;
    fabric)
        main_files=(
            "src/main/java/dev/unimute/convert/fabric/FabricAdapter.java"
            "src/main/java/dev/unimute/convert/FabricConverter.java"
        )
        ref_markers='dev\.unimute\.convert\.fabric\.[A-Z]|\bFabricConverter\b|\bFabricAdapter\b'
        input_markers=''
        ;;
    *)
        echo "ADAPTER_REMOVAL_USAGE unknown-unit=$unit" >&2
        usage
        ;;
esac

# 单元专属的**额外**用例：它们不以描述符字面量出现（用 `ModJarBuilder` 一类夹具造制品），
# 但同样需要那个单元才能跑。这份清单由「基线差分」逼出来的新增失败逐条核对得来，
# 新增一条必须同时说清「它为什么需要这个单元」——不许因为「红了就加一行」。
case "$unit" in
    forge)
        # `PatchProvenanceTest` 造的是 **1.20.1-47.4.28** 的补丁面包（Forge 版本线），包里有几张表的组成
        # 随「有没有 Forge 适配器」而变：摘掉之后，那张被它写坏的 three-source 表不再被 fromDirectory 认，
        # 于是「坏表必须被拒」这条断言什么都不抛。这**不是**测试写错，是它依赖的包内容变了——
        # 由基线差分的两条新增失败查出来，正是这条作业该产出的东西（见 docs/adapters-removable.md 2.2 末条）。
        extra_tests=(
            "src/test/java/dev/unimute/preflight/host/PatchProvenanceTest.java"
        )
        ;;
    neoforge)
        extra_tests=(
            "src/test/java/dev/unimute/host/JarInJarDependencyTest.java"
            "src/test/java/dev/unimute/host/T1TailsProductionTest.java"
            "src/test/java/dev/unimute/host/cli/CliSurfaceTest.java"
        )
        ;;
    *)
        extra_tests=()
        ;;
esac

# 码表整表守卫：登记面在公共路径、产出面在单元里，摘除后必然多出几条 REGISTERED_ONLY。
#
# 量**登记树本身**的守卫：它们断言「工作树与冻结清单/分区表一致」，而这一腿的工作树是**故意删过文件**的。
# 这类红与本作业要证的事无关，但必须逐条打印（不许悄悄跳过），否则读的人会以为整套用例都跑过了。
table_guards=(
    "src/test/java/dev/unimute/failure/RefusalTableAlignmentGuardTest.java"
    "src/test/java/dev/unimute/contract/ContractIntegrityTest.java"
    "src/test/java/dev/unimute/contract/ChainRewriteBoundaryTest.java"
    "src/test/java/dev/unimute/contract/TestSurfacePartitionTest.java"
    "src/test/java/dev/unimute/contract/CompatContractTest.java"
    # 条款登记表挂的「执行器」是**具体测试方法**；摘掉用例之后条款就解析不到执行器了。
    # 这不是条款失效，是这一腿没有那些用例——与「登记树与冻结清单一致」同族。
    "src/test/java/dev/unimute/contract/ClauseCoverageTest.java"
    # 决策记录校验：记录正文按测试名/码引用产出物，同一个道理。
    "src/test/java/dev/unimute/decision/DecisionRecordSchemaTest.java"
    "src/test/java/dev/unimute/decision/RealRecordsTest.java"
    # 决策记录的语义检查会去仓库里**找记录正文引用的那些文件与方法**（证据清单、carryOver、
    # 方法引用可加载）。删过文件的临时树上，这些引用按定义解析不到——记录没坏，树少了一角。
    "src/test/java/dev/unimute/decision/RecordSemanticChecksTest.java"
)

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
# 两族标记分开扫，因为它们的**作用面不同**：
#   · `ref_markers`（直接引用单元里的类）——**任何位置**命中都算，包括 `*Fixtures.java`：那种文件
#     引用 `ForgeModClass.MOD_ANNOTATION`，留着就编不过（本笔实测，`ForgeTomlFixtures:170`）。
#   · `input_markers`（以该格式制品为输入）——只在**用例**上算；`testsupport/**`、`*Fixtures.java`、
#     `com/example/**` 是构造制品的工具，内嵌描述符名不构成「需要那个单元才能跑」。
mapfile -t ref_hits < <(
    grep -rlE "$ref_markers" "${root}/src/test/java" 2>/dev/null | sed "s|^${root}/||" | LC_ALL=C sort
)
input_hits=""
if [ -n "$input_markers" ]; then
    input_hits="$(grep -rlE "$input_markers" "${root}/src/test/java" 2>/dev/null | sed "s|^${root}/||" | LC_ALL=C sort)"
fi
test_files=(${ref_hits[@]+"${ref_hits[@]}"})
for rel in ${extra_tests[@]+"${extra_tests[@]}"}; do
    [ -f "${root}/${rel}" ] || { echo "ADAPTER_REMOVAL_DRIFT unit=${unit} missing=${rel}" >&2; exit 3; }
    echo "UNIT_EXTRA_TEST unit=${unit} test=${rel}"
done
while IFS= read -r rel; do
    [ -n "$rel" ] || continue
    case "$rel" in
        src/test/java/dev/unimute/testsupport/*|src/test/java/com/example/*|*Fixtures.java) continue ;;
    esac
    test_files+=("$rel")
done <<< "$input_hits"
# 夹具与注册点用例**不进初始命中面**：
#   · `testsupport/**` 与 `*Fixtures.java` 是**构造制品的工具**，不是用例。它们几乎逐个都内嵌三种描述符名，
#     按标记会让它们进命中面，而它们又被大半套用例引用——闭包于是把整套用例拖走（本笔实测 neo 腿 131 个）。
#     它们本身不 import 转换器（已逐条核过；`testsupport/Pipeline` 只碰 Fabric，摘 forge/neoforge 不受影响），
#     所以留着它们不影响的正是要证的事。
#   · `com/example/**` 是制品里的探针类字节，同理。
#   · `convert/adapter/**` 是注册点自己的证明，必须留下。
kept=()
filtered=()
for file in "${test_files[@]:-}"; do
    [ -n "$file" ] || continue
    case "$file" in
        src/test/java/dev/unimute/convert/adapter/*) kept+=("$file") ;;
        *) filtered+=("$file") ;;
    esac
done
for rel in ${extra_tests[@]+"${extra_tests[@]}"}; do
    skip=0
    for file in "${filtered[@]:-}"; do [ "$file" = "$rel" ] && skip=1; done
    [ "$skip" -eq 1 ] || filtered+=("$rel")
done
test_files=(${filtered[@]+"${filtered[@]}"})

# 被摘掉的测试文件可能同时是**别人用的夹具提供方**（实例：ManifestMixinConfigsTest 除了自己那一族断言，
# 还提供 static jarBytes()，被 NestedJarTest / SourceJarNestedEntryLookupTest 调用）。
# 不处理这件事，摘除后编译就红在「找不到符号」，而那不是单元耦合，是一个测试文件干了两种活。
#
# 同一套闭包也算**被排除的守卫**：实例 FreezerRootsCoverageTest 与 GateSelfProofTest 直接引用
# `ContractIntegrityTest.COVERAGE_ROOTS`，ArbitrationRefusalsTest 引用码表守卫的常量——守卫被排除之后，
# 引用它的用例编译就会红在「找不到符号」。所以 provider 集合 = 被摘用例 ∪ 被排除的守卫。
#
# 判据要**窄**：只认「被摘文件里的类名后接 `.`」这种**限定引用**（`ManifestMixinConfigsTest.jarBytes`），
# 不认裸词。裸词会把注释、文档字符串、同名变量全部算进来，闭包一路滚到 ModJarBuilder，
# 最后整套用例都被摘光——那样这一腿的绿就没有信息量了（本笔实测过一轮，闭包滚掉了八个文件）。
# 另外，`com/example/**` 与 `testsupport/**` 是夹具而不是用例，不参与闭包。
# 只做**一轮**，provider 集合固定为「按标记命中的用例 ∪ 被排除的守卫」，不传递。
#
# 为什么不做传递闭包（本笔实测过）：传递会让「被连带摘掉的文件」也变成 provider，而其中常常是
# 被大家共用的夹具（例：FabricFixtures），于是闭包一路滚到 105 个文件（占全部用例的 11%），
# 这一腿的绿就没有信息量了。一轮的语义是「谁直接用了被摘单元的类/守卫，谁就走」——边界可数、可读。
# 若仍出现编译错（某一层间接依赖），它会红在编译上，人看得见，再加一条标记——不靠猜。
provider_re=""
for file in "${test_files[@]:-}" "${table_guards[@]:-}"; do
    [ -n "$file" ] || continue
    name="$(basename "$file" .java)"
    provider_re="${provider_re:+$provider_re|}\b${name}\."
done
if [ -n "$provider_re" ]; then
    while IFS= read -r rel; do
        [ -n "$rel" ] || continue
        case "$rel" in
            src/test/java/com/example/*|src/test/java/dev/unimute/testsupport/*) continue ;;
            src/test/java/dev/unimute/convert/adapter/*) continue ;;
        esac
        skip=0
        for file in "${test_files[@]:-}"; do [ "$file" = "$rel" ] && skip=1; done
        [ "$skip" -eq 1 ] && continue
        echo "DEP_CLOSURE test=${rel} reason=引用了被摘测试文件或守卫提供的夹具成员"
        test_files+=("$rel")
    done <<< "$(grep -rlE "$provider_re" "${root}/src/test/java" 2>/dev/null | sed "s|^${root}/||" | LC_ALL=C sort)"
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
    [ -f "${root}/${guard}" ] || continue
    case "$guard" in
        */failure/RefusalTableAlignmentGuardTest.java)
            reason='量的是整张码表的两向对齐；摘除后该单元的码没有产出点，是「登记面在公共路径」的可见代价，不是新缺陷' ;;
        *)
            reason='量的是工作树与冻结清单/分区表的一致性；这一腿的工作树是故意删过文件的，这类断言按定义不成立' ;;
    esac
    echo "ADAPTER_TABLE_GUARD_EXCLUDED unit=${unit} path=${guard} reason=${reason}"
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
