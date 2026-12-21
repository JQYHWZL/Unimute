package dev.unimute.failure;

import java.util.List;
import java.util.Set;

/**
 * 「豪放写法」政策矩阵：**哪些形态只是我们不支持，哪些形态才是真的冲突**。
 *
 * <p><b>为什么需要这张表</b>：2026-12-20 的使用者底线只有两句——①任何写法单独加载都必须能跑起来，
 * 我们不支持的能力记加载器自己的问题并让玩家知情；②只有<b>冲突</b>才拒绝，且必须点明两侧、给见证、给一句人话。
 * 把这两句落到代码里就需要一处能回答「这个码属于哪一类」的地方：此前它是散在十几处
 * {@code if} 里的隐式判断（{@code ourDebt}、{@code isConflict}、{@code CapabilityGapCodes.isCapabilityGap}），
 * 于是同一个码在不同阶段可能得到相反处置，而报表上只看得见「这件被拒了」。
 *
 * <p><b>这张表管判决，不管措辞</b>：它只回答「允许继续加载吗」，理由与证据仍由各产出点写。
 *
 * <h2>三分类</h2>
 *
 * <ul>
 *   <li>{@link Kind#CONFLICT}：两个制品/两个声明抢同一个东西。**拒绝**，主流加载器同样拒绝。</li>
 *   <li>{@link Kind#OUR_UNSUPPORTED_SHAPE}：写法合法、上游能装，只是我们这一代认不出/没实现。
 *       **继续加载**，摘掉那一处声明，逐条记待办，玩家可见。</li>
 *   <li>{@link Kind#MOD_BROKEN}：语法就是坏的（描述符不成形、TOML 读不开、版本区间括号不配）。
 *       默认拒绝——但那要有<b>上游同失败</b>的对照证据（{@link UpstreamGate}），否则按加载器缺陷记。</li>
 * </ul>
 *
 * <p>第三类不在这张表里逐码列举：它是**默认**（既不在冲突集、也不在可放行集）。这样新增的码
 * 会落在保守的一侧（拒绝），而不是被悄悄放行。
 */
public final class BoldShapes {

    private BoldShapes() {}

    /** 一个码的处置类别。三个值互斥，{@link #of} 是唯一判法。 */
    public enum Kind {
        /** 真冲突：拒绝，必须带两侧与见证。 */
        CONFLICT,
        /** 我们不支持的写法：继续加载 + 留痕。 */
        OUR_UNSUPPORTED_SHAPE,
        /** 模组写坏了：默认拒绝，归因须过上游对照闸。 */
        MOD_BROKEN
    }

    /**
     * 真冲突的码：**两个来源抢同一个东西**的那几种。
     *
     * <p><b>为什么从 {@link AttributionTable} 派生而不是在这里再列一遍</b>：冲突的判据已经在那里登记过
     * （{@code Debt.MOD_CONFLICT} 这一档就是「两个模组撞车」），再列一份就是两处各说一套——
     * 而本仓为「同一事实两份清单」付过的代价是报表与产品各印一个结论。派生之后这张表只剩一句话：
     * <i>归因是冲突的码，处置就是拒绝</i>。
     *
     * <p>派生同时解决了另一个真实形态：手写清单会把「归因是模组缺陷、但其实只是这一件制品写重了」
     * 的码（{@code REGISTRY_IDENTIFIER_REDECLARED} 这类）误列成冲突，于是「该删哪一个模组」这句人话
     * 就落到了一个根本没有两个模组的形态上。
     */
    public static final Set<String> CONFLICT_CODES = conflictCodes();

    private static Set<String> conflictCodes() {
        Set<String> codes = new java.util.TreeSet<>();
        for (String code : AttributionTable.keys()) {
            if (AttributionTable.tryOf(code).orElse(null) == AttributionTable.Debt.MOD_CONFLICT) {
                codes.add(code);
            }
        }
        return Set.copyOf(codes);
    }

    /**
     * 「写法合法、上游装得上、我们这一代没做到」的码：**一律继续加载**。
     *
     * <p>三条判据，缺一不进这张表：
     *
     * <ol>
     *   <li>上游有对应的合法语义（不是语法错误）：{@code @Unique} 与 {@code @Shadow} 同用、{@code @Dynamic}、
     *       通配/正则选择器、以官方名或模组自有名写选择器，都属于这一类；</li>
     *   <li>摘掉那一处声明之后制品其余部分仍然可跑（入口点、注册、别的注入都不受影响）；</li>
     *   <li>我们能写出一句玩家读得懂的话说明「哪一块没生效」。没有这句话的码不许进这张表。</li>
     * </ol>
     *
     * <p><b>为什么不把 {@code MOD_METADATA_*} 那一族放进来</b>：描述符本身读不开时我们不知道这件制品
     * 声明了什么，摘无可摘——那不是「某一处声明没落地」，是「整件没读懂」。它们留在 {@link Kind#MOD_BROKEN}。
     *
     * <p><b>{@code MIXIN_TARGET_MEMBER_MALFORMED} 有意不在这里</b>：它的定义是「成员声明不是合法的
     * name+descriptor」，那种写法上游同样会硬失败，放行它等于替模组认错。它的「同一件制品上我们已经认过债」
     * 那一半由调用方按<b>证据</b>处置（{@code LoaderPipeline#admitsAsGap} 里那条
     * 「本件已有我方缺口」的分支），不是靠把码改登记——一处登记会同时改写另一类形态的处置。
     */
    public static final Set<String> ADMISSIBLE_CODES = Set.of(
            // 选择器写了非混淆名（yarn / 模组自有名 / 上游追加名）：认不出命名空间是我们的视野，不是模组写错。
            CapabilityGapCodes.Code.MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_NAME_NOT_PROJECTED.code(),
            // 选择器语法合法但我们只实现了单值入口。
            CapabilityGapCodes.Code.MIXIN_TARGET_WILDCARD_UNSUPPORTED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_SELECTOR_REGEX_UNSUPPORTED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_AMBIGUOUS.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_DESCRIPTOR_UNTRANSLATED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_TYPE_REFERENCE_UNSUPPORTED.code(),
            // @At / @Slice 的形态我们不解释：那一处注入点不落地，制品其余部分照跑。
            CapabilityGapCodes.Code.MIXIN_SLICE_UNSUPPORTED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_INHERITED_UNSUPPORTED.code());

    /**
     * 一件制品里某一处声明我们不支持时的处置类别。
     *
     * <p>判法固定在两跳：冲突集优先（冲突永远赢），然后可放行集，其余落 {@link Kind#MOD_BROKEN}。
     * 顺序不能反：一个码若同时登在两处，说明它既冲突又「可以放行」，那种登记本身是错的，
     * {@code BoldShapesTest} 会让它红。
     */
    public static Kind of(String code) {
        if (code == null || code.isBlank()) {
            return Kind.MOD_BROKEN;
        }
        if (CONFLICT_CODES.contains(code)) {
            return Kind.CONFLICT;
        }
        if (ADMISSIBLE_CODES.contains(code)) {
            return Kind.OUR_UNSUPPORTED_SHAPE;
        }
        return Kind.MOD_BROKEN;
    }

    /**
     * 这个码能否降级成「继续加载 + 记待办」。
     *
     * <p>唯一入口：调用点不许自己再写一份判断。判据只有 {@link #of}——一处实现，一处漂移。
     */
    public static boolean admitsAsGap(String code) {
        return of(code) == Kind.OUR_UNSUPPORTED_SHAPE;
    }

    /** 这个码是不是真冲突（拒绝的唯一正当理由）。 */
    public static boolean isConflict(String code) {
        return of(code) == Kind.CONFLICT;
    }

    /**
     * 「豪放写法」的正矩阵：每一族单独加载都必须能跑起来。
     *
     * <p>族名写死在这里而不是散在测试方法名里，是为了让报表能报**无条件分母**（族数）：
     * 「覆盖了 3 / 9 族」这种事必须是数出来的，不是凭印象说的。
     */
    public enum Family {
        /** 选择器写非混淆名：yarn 名、模组自有名、上游追加名、SRG 与官方名混写。 */
        SELECTOR_NON_OBFUSCATED("选择器写非混淆名", Expectation.LOADS_WITH_TRACE),
        /** 混用另一加载器的 API（Fabric 制品里调 Forge 的入口/事件/注册）。 */
        CROSS_LOADER_API("混用另一加载器的 API", Expectation.LOADS_CLEAN),
        /** 依赖上游加载器的内部实现（{@code net.fabricmc.loader.impl.*} 之类）。 */
        UPSTREAM_INTERNALS("依赖上游内部实现", Expectation.LOADS_CLEAN),
        /** 非标准描述符：泛型权宜写法、原始类型混写、缺省字段。 */
        NONSTANDARD_DESCRIPTOR("非标准描述符", Expectation.LOADS_WITH_TRACE),
        /** 奇怪但合法的依赖区间：{@code [1,)}、并列多区间、缺上界。 */
        ODD_VERSION_RANGE("奇怪依赖区间", Expectation.LOADS_CLEAN),
        /** 同一制品带多份描述符（fabric.mod.json + neoforge.mods.toml 这类）。 */
        MULTI_DESCRIPTOR("同一制品多份描述符", Expectation.LOADS_CLEAN),
        /** 内嵌多份同 id 的库（jarjar 里同一件库打了两份）。 */
        NESTED_DUPLICATE_LIBRARY("内嵌多份同 id 库", Expectation.LOADS_WITH_TRACE),
        /** 同一个 mixin 里 {@code @Unique} 与 {@code @Shadow} 混用。 */
        UNIQUE_WITH_SHADOW("@Unique 与 @Shadow 混用", Expectation.LOADS_WITH_TRACE),
        /** 成员上标 {@code @Dynamic}。 */
        DYNAMIC_MEMBER("@Dynamic 成员", Expectation.LOADS_WITH_TRACE);

        /** 这一族单独加载的期望结局。 */
        public enum Expectation {
            /** 加载成功且**零缺口**：我们确实支持这种写法，给它记一条缺口等于撒谎。 */
            LOADS_CLEAN,
            /** 加载成功**且**记录表里有该族的缺口行：整件没被拒，但那一块确实没落地。 */
            LOADS_WITH_TRACE
        }

        private final String what;
        private final Expectation expectation;

        Family(String what, Expectation expectation) {
            this.what = what;
            this.expectation = expectation;
        }

        /** 人话族名（报告与断言消息共用同一句）。 */
        public String what() {
            return what;
        }

        /** 这一族的期望结局；{@link Expectation#LOADS_CLEAN} 与 {@link Expectation#LOADS_WITH_TRACE} 都必须「加载成功」。 */
        public Expectation expectation() {
            return expectation;
        }
    }

    /**
     * 反矩阵：**必须拒绝**的形态，以及各自该出哪个码。
     *
     * <p>与环境相关的几条对应用使用者底线第 2 条：点明两侧、可重算见证、玩家能读懂的一句、
     * 以及「不许先到者胜」。其中真正属于 {@link Kind#CONFLICT} 的只有前三条——<b>两件制品/两个声明抢同一个东西</b>；
     * 第四条（依赖版本确实不满足）拒绝同样正当，但那不是冲突：模组要 1.21、我们给 1.20.1，
     * 上游装上去也一样跑不起来，所以它归 {@link Kind#MOD_BROKEN}（归因是模组声明的版本与目标版本不符）。
     * 两类混在一栏，报表读的人就分不清「该删哪一个模组」与「该换哪个版本」。
     */
    public enum Refusal {
        /** 跨制品同 id：两件制品声明了同一个模组 id。 */
        SAME_ID_ACROSS_ARTIFACTS(Refusals.MOD_ID_DUPLICATE, Kind.CONFLICT),
        /** 同一制品里两份描述符声明了同一个 id（同 id 同容器两份原件）。 */
        SAME_ID_SAME_CONTAINER(Refusals.MOD_ID_DECLARED_TWICE, Kind.MOD_BROKEN),
        /** 两个模组改同一个模组类的同一个成员。 */
        SAME_MEMBER_PATCHED_TWICE(Refusals.CROSS_MOD_PATCH_COLLISION, Kind.CONFLICT),
        /** 依赖的版本区间解析成功、而我们确实不满足：拒绝，但归因是模组声明的版本与目标版本不符。 */
        DEPENDENCY_VERSION_UNSATISFIED(Refusals.TARGET_VERSION_MISMATCH, Kind.MOD_BROKEN);

        private final String code;
        private final Kind kind;

        Refusal(String code, Kind kind) {
            this.code = code;
            this.kind = kind;
        }

        /** 这一族必须产出的码：拒绝码是契约，不许在产出点换一个同义词。 */
        public String code() {
            return code;
        }

        /** 这一族按 {@link BoldShapes#of} 该被判成哪一类。 */
        public Kind kind() {
            return kind;
        }
    }

    /** 正矩阵的族数：报表里的**无条件分母**。 */
    public static int familyCount() {
        return Family.values().length;
    }

    /** 反矩阵的条数：同上。 */
    public static int refusalCount() {
        return Refusal.values().length;
    }

    /** 可放行集的只读视图（报表与审计按它列举，不许复制一份）。 */
    public static List<String> admissibleCodes() {
        return List.copyOf(new java.util.TreeSet<>(ADMISSIBLE_CODES));
    }
}
