package dev.unimute.failure;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 一条拒绝的<b>归因</b>：这码的责任在谁身上。与「是不是能力缺口」是两件事。
 *
 * <p>为什么要两张表：{@link CapabilityGapCodes} 回答「这是不是我们没做到」，供审计与启动摘要用；
 * 而报表分桶要回答的是「这一条算谁的债」。此前分桶直接读 {@code isCapabilityGap}，于是
 * 同一份拒绝链上同一个码能得出两个答案——{@code JarInjectionTargetRegistry} 产 {@code MALFORMED} 时走
 * {@link Refusals#capabilityGap}（写死「我方缺陷」），而分桶又按「缺口码」把它记成缺口。
 * <b>一个码两个答案比答错更糟</b>：报表与日志互相指认对方在撒谎。
 *
 * <p>三档：{@link Debt#OUR_DEBT}（我们没做到）、{@link Debt#MOD_DEFECT}（模组自己写坏了）、
 * {@link Debt#MOD_CONFLICT}（两个模组撞车）。
 *
 * <p>未登记的码不返回默认值，直接抛：默认值会把新码静默归错桶，而那正是这张表存在的理由。
 * 判定「能不能判归模组」需要正面证据（视野完整），见 {@link #of(String, boolean)}。
 */
public final class AttributionTable {

    /** 归因值。名字刻意不叫 {@code Attribution}：那已经是失败分类器的证据类型。 */
    public enum Debt {
        /** 我们的债：我们没实现/没看清，记加载器缺陷，绝不进通过率分子。 */
        OUR_DEBT,
        /** 模组自己的事：文本不成形、声明了不兼容的版本、同一制品重复注册。 */
        MOD_DEFECT,
        /** 两个模组撞车：注册项重名、模组 id 重名（不同制品）。 */
        MOD_CONFLICT,
        /**
         * 加载器自身没算出 / 撑不住，且这不是「欠着的功能」（{@link #OUR_DEBT}）而是「这一步我们做不出来」。
         *
         * <p>与 {@link #OUR_DEBT} 的区别在桶：那一档进 {@code LOADER_SELF_DEFECT}（功能做了但做错了，是 bug），
         * 这一档进 {@code LOADER_DEFECT}（这一步的前提不成立，本次加载停下）。两者对玩家说的话不同，
         * 所以在表里就分开，不靠 {@code kind()} 的默认分支兜。
         *
         * <p>只登记「计划期自身判据」这一类码（计划期唯一性、计划期比较器）。制品展开限额那五条
         * 仍然按原样不进表——它们是策略上限，不是做不出来。
         */
        LOADER_DEFECT,
        /**
         * 环境不满足：这次装载集合里缺了制品合法声明的必需件。
         *
         * <p>与 {@link FailureKind#ENVIRONMENT} 同一条理由：既不是我们没做到，也不是模组写错。
         * 仪表那一侧按既有口径折进「加载器自己的问题」（宁可高估我们的债），但在<b>通过率</b>里它不进分子。
         */
        ENVIRONMENT
    }

    /**
     * 覆盖相关的那一档：只有这两条。
     *
     * <p>它们的归因**取决于我们有没有正面证据说明视野完整**：覆盖完整时「这个成员不存在」是可复查的
     * 否定（记模组），覆盖不全时那只是「我们没看清」（记我们）。把它们写成常量，就等于把
     * 「判不了」悄悄折成「模组坏了」——那是本仓库最贵的一类误判。
     */
    private static final Set<String> COVERAGE_DEPENDENT = Set.of(
            CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code());

    private static final Map<String, Debt> TABLE;

    static {
        Map<String, Debt> table = new LinkedHashMap<>();
        // 全部能力缺口码默认是我们这一栏的债；下面三条例外（模组的事）单独覆盖。
        for (String code : CapabilityGapCodes.all()) {
            table.put(code, Debt.OUR_DEBT);
        }
        for (String code : CapabilityGapCodes.notCapabilityGaps()) {
            table.put(code, Debt.MOD_DEFECT);
        }
        // 模组侧：文本不成形、元数据缺失/歧义、同一制品重复注册。
        table.put(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_MALFORMED.code(), Debt.MOD_DEFECT);
        table.put(Refusals.MOD_METADATA_MISSING, Debt.MOD_DEFECT);
        table.put(Refusals.MOD_METADATA_UNREADABLE, Debt.MOD_DEFECT);
        table.put(Refusals.MOD_METADATA_MISSING_FIELD, Debt.MOD_DEFECT);
        table.put(Refusals.MOD_METADATA_ROOT_NOT_OBJECT, Debt.MOD_DEFECT);
        table.put(Refusals.NOT_A_FORGE_MOD_ARTIFACT, Debt.MOD_DEFECT);
        table.put(Refusals.NOT_A_NEOFORGE_MOD_ARTIFACT, Debt.MOD_DEFECT);
        table.put(Refusals.STAGE_OUTCOME_UNKNOWN, Debt.OUR_DEBT);
        table.put(Refusals.MOD_METADATA_AMBIGUOUS, Debt.MOD_DEFECT);
        table.put(Refusals.MOD_ARCHIVE_UNREADABLE, Debt.MOD_DEFECT);
        // 这一版没带这种格式的适配器：制品可以完全正确，缺的是本次构建的能力，所以不是模组的债。
        // 归 LOADER_DEFECT（「这一步做不出来，本次停止」）而不是 OUR_DEBT：它不是「欠着的功能」，
        // 而是一次明确的、有码的拒绝——那一件制品没有被交给宿主。
        table.put(Refusals.FORMAT_ADAPTER_ABSENT, Debt.LOADER_DEFECT);
        // 路径穿越：恶意/畸形输入，模组的事，且必须拒绝（不是缺口、不进缺口桶）。
        table.put(Refusals.MOD_ARCHIVE_PATH_TRAVERSAL, Debt.MOD_DEFECT);
        // 声明了注入配置却一个注入类都没接到：声明面与承载面核对不上，是制品的问题。
        // 监听器抛异常：模组写的代码炸了。
        table.put(Refusals.EVENT_DISPATCH_FAILED, Debt.MOD_DEFECT);
        // 撞车三兄弟 + 占保留命名空间：撞车双方都在制品一侧，不是我们没实现。
        table.put(Refusals.REGISTRY_DUPLICATE, Debt.MOD_CONFLICT);
        table.put(Refusals.EVENT_DUPLICATE_SUBSCRIPTION, Debt.MOD_CONFLICT);
        table.put(Refusals.CLIENT_DUPLICATE_HOOK, Debt.MOD_CONFLICT);
        table.put(Refusals.REGISTRY_NAMESPACE_RESERVED, Debt.MOD_CONFLICT);
        table.put(Refusals.DEPENDENCY_CYCLE, Debt.MOD_DEFECT);
        // @At(id=X) 指向不存在的 slice：模组写了一个不存在的名字，与我们的视野无关。
        table.put(Refusals.AT_SLICE_ID_UNKNOWN, Debt.MOD_DEFECT);
        // @At 的字面量与 At.Shift 的取值不在上游词表里：作者打错了字，不是我们没实现（那一侧是缺口码表）。
        // require=N 已支持但实测匹配数不等于 N：声明是模组写的，数也从它的目标方法里数出来。
        table.put(Refusals.MIXIN_REQUIRE_COUNT_UNMET, Debt.MOD_DEFECT);
        // 落点代码比不出来：判据在我们这边（归一化拿不到载荷），按不确定默认拒绝。
        table.put(Refusals.INJECT_LANDING_COMPARISON_FAILED, Debt.OUR_DEBT);
        // 选择文件读不出来：文件与格式都是我们的，归加载器自己的问题。
        table.put(Refusals.LAUNCH_CHOICES_UNREADABLE, Debt.OUR_DEBT);
        table.put(Refusals.REGISTRY_IDENTIFIER_REDECLARED, Debt.MOD_DEFECT);
        // 冲突侧：撞车只在「来源不同」时成立，所以与同制品重定义分属两栏。
        table.put(Refusals.MOD_ID_DUPLICATE, Debt.MOD_CONFLICT);
        // 同一个制品自己把同一个 id 声明两遍：模组写重，不是两个模组打架（判据是来源是否同一制品）。
        table.put(Refusals.MOD_ID_DECLARED_TWICE, Debt.MOD_DEFECT);
        // 同一个宿主插槽被两件制品以排他策略占用：撞车在来源之间，与同制品重定义分属两栏。
        table.put(Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT, Debt.MOD_CONFLICT);
        // 两件制品的 AT 对同一个成员要求相反的 final：冲突在两边之间，不是谁写错了。
        table.put(Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT, Debt.MOD_CONFLICT);
        // 两个模组改另一个模组的同一个落点：撞车在来源之间，最小冲突集（各自单独存在时都通过）。
        table.put(Refusals.CROSS_MOD_PATCH_COLLISION, Debt.MOD_CONFLICT);
        table.put(Refusals.PROVIDES_IMPERSONATES, Debt.MOD_CONFLICT);
        // 跨平台双开与关键依赖冲突：都是「两个东西撞车」，归冲突档；取证要求见各自 javadoc 的命中判据。
        table.put(Refusals.CROSS_PLATFORM_API_CONFLICT, Debt.MOD_CONFLICT);
        table.put(Refusals.CRITICAL_DEPENDENCY_CONFLICT, Debt.MOD_CONFLICT);
        // 我们自己记的东西出错：注入记录表记重这类，是加载器缺陷。
        // 「有声明我们没承载」是我们没接住合法声明，不是模组写错。
        table.put(Refusals.UNMAPPED_DECLARATIONS, Debt.OUR_DEBT);
        // 依赖与入口点/注入类的声明缺失：声明是制品写的，归模组（冲突那条按见证归冲突档）。
        table.put(Refusals.DEPENDENCY_CONFLICT, Debt.MOD_CONFLICT);
        table.put(Refusals.ENTRYPOINT_CONSTRUCTOR_ABSENT, Debt.MOD_DEFECT);
        // 不可访问是我们没做 setAccessible：记加载器自己的问题，不记模组。
        table.put(Refusals.ENTRYPOINT_INACCESSIBLE, Debt.OUR_DEBT);
        // 声明必需依赖是合法写法，缺的是「这次装了哪些件」：环境不满足，不是模组写错（2026-12-20 裁定）。
        table.put(Refusals.DEPENDENCY_MISSING, Debt.ENVIRONMENT);
        table.put(Refusals.ENTRYPOINT_CLASS_ABSENT, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CLASS_ABSENT, Debt.MOD_DEFECT);
        // 我们自己写坏了字节：加载器缺陷，进 LOADER_SELF_DEFECT（与「我们设的限额」不同桶）。
        table.put(Refusals.WRITTEN_BYTECODE_INVALID, Debt.OUR_DEBT);
        // 通配送进单值入口：已有入口却走错，是我方接线错，归加载器缺陷（与「还没做多值入口」不是同一件事）。
        // 入口点声明了却没跑到：可能是我们的调度，也可能是制品自身链接失败，先记加载器自己的问题，具体原因由更细的明细说。
        table.put(Refusals.ENTRYPOINT_NOT_REACHED, Debt.OUR_DEBT);
        // 计划期自身判据出错：我们没在计划期算出唯一性 / 算不出两条注入是否等价。
        // 明确登记为 LOADER_DEFECT，不落默认桶——落默认桶意味着「换个 kind 推导就换一个桶」，
        // 而这两条的归因本身就是它们存在的理由。
        table.put(Refusals.PLAN_REGISTRATION_ID_TWICE, Debt.LOADER_DEFECT);
        table.put(Refusals.PLAN_INJECTION_INCOMPARABLE, Debt.LOADER_DEFECT);
        // 制品展开限额（ARTIFACT_* 五条）**故意不登记在这张表里**：它们是我们的策略上限，不是「我们做错了」。
        // 不进表时 {@link RefusalTally#bucketOf} 按拒绝 kind 落 LOADER_DEFECT；登记成 OUR_DEBT 会落
        // LOADER_SELF_DEFECT，而那一栏的语义是「功能做了但做错了」（bug）。这一条与 T1 的桶断言一致：
        // 配额拒绝进 LOADER_DEFECT、不进 LOADER_SELF_DEFECT。
        // 元数据 / 注入配置 / 入口点的形态错误：声明是模组写的，归模组。
        table.put(Refusals.MOD_METADATA_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CONFIG_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CONFIG_UNREADABLE, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CONFIG_MISSING_FIELD, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CONFIG_ABSENT, Debt.MOD_DEFECT);
        table.put(Refusals.MIXIN_CONFIG_ROOT_NOT_OBJECT, Debt.MOD_DEFECT);
        table.put(Refusals.ACCESS_WIDENER_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MOD_METADATA_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MOD_METADATA_MISSING_FIELD, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MOD_CLASS_UNREADABLE, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MANIFEST_MALFORMED, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_MANIFEST_MIXIN_CONFIGS_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_ENTRYPOINT_AMBIGUOUS, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_ENTRYPOINT_MOD_ID_MISMATCH, Debt.MOD_DEFECT);
        table.put(Refusals.FORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_MOD_METADATA_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_MOD_METADATA_MISSING_FIELD, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_MANIFEST_INVALID, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_ENTRYPOINT_AMBIGUOUS, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_ENTRYPOINT_MOD_ID_MISMATCH, Debt.MOD_DEFECT);
        table.put(Refusals.NEOFORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE, Debt.MOD_DEFECT);
        // 归因表的每一个键都必须有「声明处」：拒绝码在 Refusals 里声明，缺口码在 CapabilityGapCodes 里声明。
        // 这条校验原先只由用例比对一份手抄清单，于是产品里没人读 — 一个拼错的码串会安静地留在表里，
        // 而报表按码聚合时它既不算拒绝也不算缺口。写在静态初始化里：错了当场炸，且是生产路径上炸。
        java.util.Set<String> declared = new java.util.LinkedHashSet<>(Refusals.declaredCodes());
        declared.addAll(CapabilityGapCodes.all());
        declared.addAll(CapabilityGapCodes.notCapabilityGaps());
        for (String code : table.keySet()) {
            if (!declared.contains(code)) {
                throw new IllegalStateException("归因表里的码没有声明处（既不在 Refusals.declaredCodes，"
                        + "也不在 CapabilityGapCodes）：" + code + "——报表会把它算成未登记码");
            }
        }
        // 制品声明的目标版本与我们加载的版本不符：三个转换器共用这一枚，拒绝记录带 `SingleModArtifact` 归因，
        // 文案表登记成 `Owner.MOD_DEFECT`——**只有这张表漏了条目**，于是报表印 `attribution=none`
        // 而 tally 记模组缺陷（同一码两处相反）。
        table.put(Refusals.TARGET_VERSION_MISMATCH, Debt.MOD_DEFECT);

        // ── 双向闸门补齐（文案表有 owner、归因表缺条目的 41 枚）────────────────
        // 值一律取自 `CodeLabels` 的 owner（唯一真源），这里不重新裁定归属；制品展开限额那五条
        // （`ARTIFACT_*`）不在此列，理由见 `quotaCodes()`。
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_KEYMAPPING_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_LAYER_DEFINITION_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_OVERLAY_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_PARTICLE_PROVIDER_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_RENDERER_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CLIENT_TOOLTIP_FACTORY_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.LOADER_DEFECT（CLS-028）。
        table.put(Refusals.COMPAT_MANIFEST_ABSENT, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.CONFIG_FILE_CONFLICT, Debt.MOD_CONFLICT);
        // 文案表：Owner.LOADER_DEFECT（CLS-006）。
        table.put(Refusals.DECLARE_SCHEMA_UNSUPPORTED, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.ENTRYPOINT_ARGUMENT_SOURCE_MISSING, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-022）。
        table.put(Refusals.ENTRYPOINT_DESCRIPTOR_MALFORMED, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-022）。
        table.put(Refusals.ENTRYPOINT_INVOCATION_FAILED, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-022）。
        table.put(Refusals.ENTRYPOINT_METHOD_ABSENT, Debt.MOD_DEFECT);
        // 文案表：Owner.LOADER_DEBT（CLS-004）。
        table.put(Refusals.ENTRYPOINT_METHOD_REFERENCE_UNSUPPORTED, Debt.OUR_DEBT);
        // 文案表：Owner.LOADER_DEFECT（CLS-022）。
        table.put(Refusals.ENTRYPOINT_UNEXPECTED_FAILURE, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.FORGE_COMMAND_ALREADY_REGISTERED, Debt.MOD_CONFLICT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.HOOK_MEMBER_NOT_PUBLIC, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-006）。
        table.put(Refusals.LOADER_OUT_OF_MEMORY, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-028）。
        table.put(Refusals.MAPPING_PROFILE_ABSENT, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.MAPPING_TABLE_ABSENT, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-004）。
        table.put(Refusals.MAPPING_TABLE_SHA_MISMATCH, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-004）。
        table.put(Refusals.MAPPING_TABLE_UNPINNED, Debt.MOD_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.MEMBER_NAMESPACE_DECLARATION_ABSENT, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.MEMBER_NAMESPACE_REFERENCE_STALE, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-005）。
        table.put(Refusals.MIXIN_SLICE_MALFORMED, Debt.MOD_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-004）。
        table.put(Refusals.MOD_CLASS_BYTES_UNREADABLE, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-022）。
        table.put(Refusals.MOD_CLASS_INIT_FAILED, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-022）。
        table.put(Refusals.MOD_CLASS_LINK_FAILED, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-004）。
        table.put(Refusals.MOD_CONFIG_LOAD_FAILED, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-004）。
        table.put(Refusals.MOD_CONFIG_PARSE_BROKEN, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-001）。
        table.put(Refusals.NETWORK_BUILDER_INCOMPLETE, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.NETWORK_CHANNEL_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.NETWORK_MESSAGE_INDEX_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_DEFECT（CLS-001）。
        table.put(Refusals.NETWORK_MESSAGE_INDEX_INVALID, Debt.MOD_DEFECT);
        // 文案表：Owner.MOD_CONFLICT（CLS-022）。
        table.put(Refusals.NETWORK_MESSAGE_TYPE_DUPLICATE, Debt.MOD_CONFLICT);
        // 文案表：Owner.MOD_DEFECT（CLS-006）。
        table.put(Refusals.PACKAGE_LOCK_MISMATCH, Debt.MOD_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-022）。
        table.put(Refusals.REGISTRY_NOT_BOOTSTRAPPED, Debt.LOADER_DEFECT);
        // 文案表：Owner.MOD_DEFECT（CLS-001）。
        table.put(Refusals.SPAWN_EGG_TYPE_UNAVAILABLE, Debt.MOD_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-028）。
        table.put(Refusals.TARGET_VERSION_UNKNOWN_LINE, Debt.LOADER_DEFECT);
        // 文案表：Owner.LOADER_DEFECT（CLS-028）。
        table.put(Refusals.VERSION_IDENTITY_ABSENT, Debt.LOADER_DEFECT);
        // boot / UI / host 码：归属取 CodeLabels 的 owner（boot 与 UI 家族）
        table.put(HostCodes.MEMBER_OWNER_RELOCATION_ABSTAINED, Debt.OUR_DEBT);
        table.put(HostCodes.HOST_REBUILD_FAILED, Debt.LOADER_DEFECT);
        table.put(HostCodes.GAME_MAIN_THREW, Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.MAPPINGS_UNREADABLE.name(), Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.VERSION_JSON_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.VERSION_JSON_INVALID.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.VERSION_JAR_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.LIBRARY_JAR_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.NATIVES_DIRECTORY_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.JAVA_RUNTIME_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.PLACEHOLDER_UNBOUND.name(), Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.ENTRYPOINT_UNREACHABLE.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.ENTRYPOINT_RESOLUTION_SHAPE_UNSUPPORTED.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.GAME_DIRECTORY_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.ASSETS_DIRECTORY_MISSING.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.BOOT_LOADER_PROFILE_REFUSED.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.BOOT_LOADER_LIBRARY_REFUSED.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.LAUNCHER_ALIAS_INCOMPLETE.name(), Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.HOST_JAR_UNRESOLVED.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.PINNED_LIBRARY_INVALID.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.LIBRARY_JAR_UNUSABLE.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.MODS_DIRECTORY_UNREADABLE.name(), Debt.ENVIRONMENT);
        table.put(dev.unimute.boot.BootCode.HEADLESS_VERSION_GATE_CLASS_MISSING.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.HEADLESS_VERSION_GATE_CLASS_AMBIGUOUS.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.HEADLESS_VERSION_DETECTOR_MISSING.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.HEADLESS_VERSION_GATE_STILL_THROWS.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.HEADLESS_VERSION_DETECTION_INCOMPLETE.name(), Debt.OUR_DEBT);
        table.put(dev.unimute.boot.BootCode.CHILD_STREAM_UNREADABLE.name(), Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.EXIT_GUARD_INTERRUPTED.name(), Debt.LOADER_DEFECT);
        table.put(dev.unimute.boot.BootCode.USAGE.name(), Debt.ENVIRONMENT);
        table.put(HostCodes.UI_BUTTON_BUILD_FAILED, Debt.OUR_DEBT);
        table.put(HostCodes.UI_BUTTON_DIMENSIONS_UNRESOLVED, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_SCREEN_UNRESOLVED, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_FIELD_UNKNOWN, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_SEARCH_UNSUPPORTED, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_DETAIL_OVERFLOW, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_LIST_OVERFLOW, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_OPEN_FOLDER_UNAVAILABLE, Debt.OUR_DEBT);
        table.put(HostCodes.UI_MODS_CONFIG_UNAVAILABLE, Debt.OUR_DEBT);
        table.put(HostCodes.UI_ARBITRATION_SUMMARY_UNREADABLE, Debt.OUR_DEBT);
        table.put(HostCodes.UI_ARBITRATION_SUMMARY_EMPTY, Debt.OUR_DEBT);
        table.put(HostCodes.UI_LOAD_REPORT_UNAVAILABLE, Debt.OUR_DEBT);
        table.put(HostCodes.UI_LOAD_REPORT_UNREADABLE, Debt.OUR_DEBT);
        table.put(HostCodes.UI_BRAND_PACK_UNWRITABLE, Debt.ENVIRONMENT);
        table.put(HostCodes.UI_EARLY_TEXT_NOT_ASCII, Debt.OUR_DEBT);
        table.put(HostCodes.UI_SPLASH_STATUS_FAILED, Debt.OUR_DEBT);
        table.put(HostCodes.UI_SPLASH_VERSION_UNKNOWN, Debt.OUR_DEBT);
        table.put(HostCodes.UI_LAUNCH_CHOICE_UNAVAILABLE, Debt.OUR_DEBT);
        table.put(HostCodes.HOST_LOADER_UNRESOLVED, Debt.LOADER_DEFECT);
        table.put(HostCodes.SHIM_INSTALL_UNRESOLVED, Debt.LOADER_DEFECT);
        table.put(HostCodes.MOD_LOADER_UNRESOLVED, Debt.LOADER_DEFECT);
        table.put(HostCodes.GAME_BINDING_UNRESOLVED, Debt.LOADER_DEFECT);
        table.put(HostCodes.GAME_MAIN_NOT_INVOCABLE, Debt.LOADER_DEFECT);
        table.put(HostCodes.GAME_MAIN_ABSENT, Debt.ENVIRONMENT);
        table.put(HostCodes.INTERFACE_INJECTION_ABSENT, Debt.LOADER_DEFECT);
        table.put(HostCodes.ENTRYPOINT_PENDING_MISMATCH, Debt.LOADER_DEFECT);
        table.put(HostCodes.BOOTSTRAP_FALLBACK_UNRESOLVED, Debt.LOADER_DEFECT);
        table.put(HostCodes.BOOTSTRAP_FALLBACK_THREW, Debt.LOADER_DEFECT);
        table.put(CrashDiagnostic.CODE, Debt.LOADER_DEFECT);
        TABLE = Collections.unmodifiableMap(table);
    }

    /**
     * 「制品展开限额」五条：**故意不进归因表**。
     *
     * <p>它们是我们的策略上限（压缩比、条目数、嵌套深度…），不是「我们做错了」。不登记时
     * {@link RefusalTally#bucketOf} 按拒绝 kind 落 {@code LOADER_DEFECT}；登记成 {@code OUR_DEBT}
     * 会落到 {@code LOADER_SELF_DEFECT}，而那一栏的语义是「功能做了但做错了」。
     * 双向闸门（`CodeOwnershipAgreementTest`）对它们显式放行，且**不许**把它们改成登记。
     */
    public static Set<String> quotaCodes() {
        return java.util.Set.of(
                Refusals.ARTIFACT_ENTRY_COUNT_EXCEEDED,
                Refusals.ARTIFACT_ENTRY_TOO_LARGE,
                Refusals.ARTIFACT_ARCHIVE_LIMIT_EXCEEDED,
                Refusals.ARTIFACT_COMPRESSION_RATIO_EXCEEDED,
                Refusals.ARTIFACT_NESTED_TOO_DEEP);
    }

    private AttributionTable() {}

    /** 表里现有的全部码（供自检核对「与码表键集合一致」）。 */
    public static Set<String> keys() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(TABLE.keySet()));
    }

    /**
     * 不看覆盖证据的归因。
     *
     * <p>覆盖相关的那两条在这里按 {@link Debt#OUR_DEBT} 回答——「判不了」必须落到我们这边，
     * 需要判模组的地方要用 {@link #of(String, boolean)} 并把正面证据带进来。
     *
     * @throws IllegalArgumentException 码不在表里（不返回默认值）
     */
    public static Debt of(String code) {
        return of(code, false);
    }

    /**
     * 看覆盖证据的归因。
     *
     * @param coverageComplete 我们是否有正面证据说明视野完整（索引覆盖了这个命名空间）
     */
    public static Debt of(String code, boolean coverageComplete) {
        Debt debt = TABLE.get(code);
        if (debt == null) {
            throw new IllegalArgumentException(
                    "码 " + code + " 没有登记归因：新码必须同时进 AttributionTable，否则它会被静默归进错误的桶");
        }
        if (COVERAGE_DEPENDENT.contains(code)) {
            return coverageComplete ? Debt.MOD_DEFECT : Debt.OUR_DEBT;
        }
        return debt;
    }

    /**
     * 「断言宿主里不存在某物」的码 → 视野不全时该用的加载器自己的问题码。
     *
     * <p>为什么是**换一个码**而不是「同一个码改归因」：{@link RefusalTally#bucketOf} 对已登记的码只读本表
     * （按码定桶），同一个码改单条归因会得到 {@code kind()=OUR_DEBT} 而打印桶是 {@code MOD_DEFECT} 的半状态——
     * 半状态比不改更坏。换成对方码之后，桶自然落在债那一栏，按码聚合也能逐条对回来。
     *
     * <p>只收「否定宿主内容」的码：元数据类（{@code MOD_METADATA_*}）、冲突类、同一制品重名**不在此表**——
     * 那些判定的凭据不是我们对宿主的视野，降级它们等于替模组开脱。
     */
    private static final Map<String, String> MOD_BLAME_COUNTERPART = Map.of(
            CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_SIGNATURE_MISMATCH.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_SIGNATURE_NOT_PROVEN.code(),
            CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_UNRESOLVED.code(),
            CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code());

    /** 这个码在视野不全时该换成哪个码；不在表里的码（其判定不依赖视野）返回空。 */
    public static Optional<String> counterpartOf(String code) {
        return Optional.ofNullable(MOD_BLAME_COUNTERPART.get(code));
    }

    /** 只给「码可能来自合并前的旧记录」这类读取侧用：判不出来不猜。 */
    public static Optional<Debt> tryOf(String code) {
        Debt debt = TABLE.get(code);
        return debt == null ? Optional.empty() : Optional.of(debt);
    }

    /**
     * **只凭码**回答「这一条算谁的债」——给报表、模组屏这类手上只有码的读取侧用。
     *
     * <p>与 {@link #of(String)} 的唯一差别：覆盖相关的那两条（{@code COVERAGE_DEPENDENT}）在这里
     * **恒答 {@link Debt#OUR_DEBT}**。
     *
     * <p><b>为什么凭码答不了「归模组」</b>（逻辑审计 D-09）：这里曾假设「{@code …_UNRESOLVED} 这一类原码
     * 只可能在视野完整时产出」，于是凭码答 {@code MOD_DEFECT}。那条假设不成立：{@code MixinPreflight}
     * 有一支在**视野不全**时也产出原码，并按「我们没做到」记 {@code LoaderInternal}——同一条拒绝，
     * 报表印 {@code mod_defect}、tally 记我方债，两份产物互相指认对方在撒谎。手上只有码时，
     * **没有证据就该记我们**；要判模组必须走 {@link #of(String, boolean)} 并把覆盖证据带进来。
     *
     * @return 空表示这个码没有登记归因（记录表/事件码），不猜一档
     */
    public static Optional<Debt> debtOfCode(String code) {
        return tryOf(code).map(debt -> COVERAGE_DEPENDENT.contains(code) ? Debt.OUR_DEBT : debt);
    }
}
