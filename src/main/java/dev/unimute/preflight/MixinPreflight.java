package dev.unimute.preflight;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.failure.SoftProbe;
import dev.unimute.failure.SoftProbeShapes;
import dev.unimute.inject.PluginMixinGate;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.ir.UmIr;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Mixin 预检：把已转换的中间表示逐个注入点对着宿主的插槽注册表解析，并在多个模组间做冲突判定。
 *
 * <p>三条可判定规则：
 * <ol>
 *   <li><b>侧别先判</b>：模组声明的 {@link UmIr.Side} 与宿主侧别（{@link InjectionTargetRegistry#hostSide()}）
 *       不兼容时，该模组的注入不进入静态计划，记入 {@link Plan#sideInapplicable()}。这不是拒绝——客户端模组
 *       出现在纯服务端宿主上属于“不该生效”，而不是“制品有问题”；声明与宿主兼容的模组则必须完整加载。
 *       模组侧别之外还有类级侧别（{@link UmIr.MixinClass#side()}，来自 Mixin 配置的 {@code client}/{@code server}
 *       清单）：模组本身兼容时，单侧 Mixin 类仍按同一判据逐类裁剪，客户端 mixin 不会被应用到服务端宿主上。</li>
 *   <li><b>目标缺失 ⇒ LOADER_DEFECT</b>（CLS-005）。插槽由我们定义；解析不到说明我们的插槽代数不完备，
 *       责任在加载器，绝不“跳过这个注入点继续跑”。拒绝记录直接消费注册表给出的具体失败码与证据
 *       （类缺失 / 成员缺失 / 描述符不一致 / 范围限制 / 继承能力缺口），再补上模组标识与声明位置，
 *       不再用笼统码把原因压平。</li>
 *   <li><b>冲突 ⇒ 必须给出见证</b>：同一 (targetClass, member) 被 ≥2 个模组以排他策略
 *       （{@link UmIr.InjectionStrategy#OVERWRITE}）占用，且每个模组单独存在时预检通过。
 *       见证由本类实际重算得到，不允许调用方声称。</li>
 * </ol>
 */
public final class MixinPreflight {

    private static final Set<UmIr.InjectionStrategy> EXCLUSIVE_STRATEGIES = Set.of(UmIr.InjectionStrategy.OVERWRITE);

    /**
     * 「这个类在不在，我们判不了」的两种写法：直接说类解析不到，或者说我们的视野没覆盖到那个命名空间。
     *
     * <p>两者是同一个事实，归因都必须由 {@link InjectionTargetRegistry.ClassCoverage} 决定：
     * 完整 ⇒ 本版本确实没有这个类（模组声明落空）；不完整 ⇒ 我们没看清（债在我们这边）。
     */
    private static final Set<String> CLASS_ABSENCE_CODES = Set.of(
            CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code(),
            CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code());

    /**
     * 目标名的翻译入口（成员名与描述符里的类型 → 宿主命名空间），由装配方注入。
     *
     * <p><b>为什么预检也要翻</b>：plan 路的 selector 是模组原文（{@code class_1309#die} 这种 mojmap 成员名），
     * 而宿主成员表按 intermediary 建。不翻的话，一条本来能落地的声明会在预检就被判成
     * {@code MIXIN_TARGET_MEMBER_UNRESOLVED}——一条把我们的视野写成「模组目标不存在」的假缺口，
     * 而且它发生在注入之前，注入侧翻不翻都救不回来。产品路实测：成员级拒绝里 208 条在这一路。
     *
     * <p>默认 {@link TargetNameTranslation#IDENTITY}：没有装配翻译时行为与引入这一维之前逐字相同。
     */
    private final TargetNameTranslation translation;

    /**
     * 插件对每条 mixin 的答案（放行／否决／判不了），由 {@link PluginMixinGate} 在<b>字节被改写之前</b>问出来。
     *
     * <p><b>为什么判据的入口在这里</b>：插件闸门此前判的是「配置里写没写 {@code plugin}」——那是对
     * {@code shouldApplyMixin} 答案的猜测。同一份配置在装配期其实已经被问过了，两处判据一个猜、一个问，
     * 于是「插件放行」的那些 mixin 进了注入却不进静态计划，trace 与注册表比实际注入少几条，
     * 而摘要里那条「按条件适用跳过」又与它对不上。
     *
     * <p>默认 {@link PluginMixinGate.Verdicts#none()}：这条路上拿不到制品路径时，我们不猜——
     * 那些 mixin 照旧记成 {@code UNKNOWN reason=plugin-gated}（视野债），行为与引入这一维之前逐字相同。
     */
    private final PluginMixinGate.Verdicts pluginVerdicts;

    /** 不接翻译、也没有插件答案：成员名按字面量核对，插件配置记 UNKNOWN。 */
    public MixinPreflight() {
        this(TargetNameTranslation.IDENTITY, PluginMixinGate.Verdicts.none());
    }

    public MixinPreflight(TargetNameTranslation translation) {
        this(translation, PluginMixinGate.Verdicts.none());
    }

    /**
     * 带上插件的答案。
     *
     * @param translation   目标名翻译
     * @param pluginVerdicts 插件对每条 mixin 的答案（见 {@link PluginMixinGate#evaluate}）
     */
    public MixinPreflight(TargetNameTranslation translation, PluginMixinGate.Verdicts pluginVerdicts) {
        this.translation = java.util.Objects.requireNonNull(translation, "mixinPreflight.translation");
        this.pluginVerdicts = java.util.Objects.requireNonNull(pluginVerdicts, "mixinPreflight.pluginVerdicts");
    }

    /**
     * 一条目标在宿主命名空间里的写法。
     *
     * @param hostClass  宿主类内部名（翻译不出时就是制品原文）
     * @param hostMember 宿主成员 {@code name+descriptor}（翻译不出时就是制品原文）
     */
    private record HostTarget(String hostClass, String hostMember) {}

    /**
     * 一次解析认为这个目标该落到哪几档插槽上：{@code Resolved} 一档，{@code Multiple} <b>每条命中一档</b>。
     *
     * <p>为什么按命中身份记而不是按声明原文记：裸名选择器（{@code method = "tick"}）在上游是「所有同名成员
     * 全部注入」，而原文只有一个字符串——拿它当插槽键，命中几条、落在哪些成员上，全都不见了。多命中在报表上
     * 会缩成一档，玩家少了几处注入而日志里没有任何一行说明。这里是那条语义唯一的落点。
     */
    private record SlotIdentity(String hostClass, String hostMember) {}

    /**
     * 一条注入目标在「被跳过」与「解析结果」两张表里共用的身份：同一个公式只写一次。
     *
     * <p>取 {@code className + target + origin} 三元组而不是只取目标：同一个目标可以有两条来源
     * （两个 Mixin 类各打一次），只按目标记会把其中一条的解析结果覆盖掉。
     */
    private static String targetKey(String mixinClass, String target, UmIr.Origin origin) {
        return mixinClass + "|" + target + "|" + origin.path() + "|" + origin.pointer();
    }

    /**
     * 一条**声明**的身份：同一个处理方法上的同一条注解（{@code origin} 的 path + pointer）。
     *
     * <p>同一注解的多个方法选择器（{@code method = {"a","b"}}）共享它——上游 Mixin 的 require 计数
     * 按整条注入点算，所以「其中一条命中没有」要按这一格来判，不按单个选择器判。
     */
    private static String mixinDeclarationKey(UmIr.Origin origin, String targetClass) {
        return origin.path() + "|" + origin.pointer() + "|" + targetClass;
    }

    /**
     * 一次解析命中的插槽身份：{@code Resolved} 一档，{@code Multiple} 每条命中一档。
     *
     * <p>裸名多命中在上游是「全部注入」，所以这里必须展开——把命中数压成一档，玩家少几处注入而日志里
     * 只有一行「已承载」。命中身份用 {@code name+descriptor}：只留名字的话，同名的两个重载又会并回一档。
     */
    private static List<SlotIdentity> slotIdentities(
            HostTarget host, InjectionTargetRegistry.Resolution resolution) {
        if (resolution instanceof InjectionTargetRegistry.Resolution.Multiple multiple) {
            List<SlotIdentity> identities = new ArrayList<>(multiple.count());
            for (InjectionTargetRegistry.Resolution.Member member : multiple.matches()) {
                identities.add(new SlotIdentity(host.hostClass(), member.name() + member.descriptor()));
            }
            return List.copyOf(identities);
        }
        return List.of(new SlotIdentity(host.hostClass(), host.hostMember()));
    }

    /**
     * 把一条注入目标翻到宿主命名空间。<b>类与成员都翻</b>，且两处落点（解析与插槽键）共用这一份，
     * 不各写一份：两份翻译一旦分叉，预检说「成员存在」而静态计划按另一个名字记插槽，冲突判定就会漏。
     */
    private HostTarget translated(UmIr.MixinClass mixinClass, UmIr.InjectionTarget target) {
        String mixinInternal = mixinClass.className().replace('.', '/');
        // 翻译入口按内部名（`net/minecraft/class_433`）认名字，而 UMIR 里的目标类写成点分（`net.minecraft.class_433`）。
        // 两种写法都要能进来：只认一种的话，另一个形态会一路「翻译不出」而不报错——判据从上线起不生效的那种形状。
        String requestedInternal = target.targetClass().replace('.', '/');
        String translatedInternal = switch (translation.translate(requestedInternal)) {
            case TargetNameTranslation.Outcome.Translated translated -> translated.internalName();
            // 制品自有类按原名找；「索引没覆盖」与「本版本确实没有」都不是这里能判的，原样交给下游带码拒绝。
            case TargetNameTranslation.Outcome.ModOwnClass own -> own.internalName();
            case TargetNameTranslation.Outcome.NotInVersion absent -> requestedInternal;
            case TargetNameTranslation.Outcome.NotIndexed absent -> requestedInternal;
        };
        String hostMember = translation.translateMember(mixinInternal, translatedInternal, target.member())
                .orElse(target.member());
        return new HostTarget(translatedInternal.replace('/', '.'), hostMember);
    }

    /**
     * 这条注解只可能落在哪个命名空间：{@code @Inject} 一族换的是方法体、{@code @Modify*} 换的是方法里的
     * 一处调用/一个局部变量，{@code @Invoker} 调的是方法——它们的目标**只能是方法**。
     *
     * <p>{@code @Accessor} 不在其中：它既能是 getter/setter（方法）也能是直取字段，形态由选择器自己说，
     * 所以交 {@code ANY}，由注册表按 {@code name(desc)} / {@code name:desc} 收窄。
     *
     * <p>不收窄的代价是「同名成员跨方法/字段」一律判成歧义：{@code @Inject(method = "innerTexture")}
     * 与某个同名字段撞上时，模组被告知自己的目标不明确——那不是模组写错，是我们把注解本来就说了的信息丢了。
     *
     * <p>用穷尽 switch 而不是查表：新增一种策略时这里**编译不过**，于是不会有第三种策略悄悄落进 {@code ANY}。
     */
    static InjectionTargetRegistry.Namespace namespaceOf(UmIr.InjectionStrategy strategy) {
        return switch (strategy) {
            case INJECT, REDIRECT, MODIFY_ARG, MODIFY_VARIABLE, MODIFY_CONSTANT,
                    MODIFY_EXPRESSION_VALUE, MODIFY_RETURN_VALUE, OVERWRITE, INVOKER ->
                    InjectionTargetRegistry.Namespace.METHOD;
            case ACCESSOR -> InjectionTargetRegistry.Namespace.ANY;
        };
    }

    /**
     * 这个目标是不是「Forge 追加在原版类上的成员」——是则返回补丁表里那一行（归因要写清哪一版 Forge 补在哪）。
     *
     * <p>取成员名、丢掉描述符：模组写在描述符里的类型是它自己的命名空间（fabric 制品 intermediary、
     * forge 制品 mojmap），与补丁表那一行的描述符不一定逐字相同；按描述符判会把真实命中漏成
     * 「不是追加成员」，而那正好把我们的债记回模组头上。
     */
    private static java.util.Optional<dev.unimute.inject.patch.ForgeVanillaPatchTable.Entry> forgeAddedMember(
            UmIr.InjectionTarget target) {
        String member = target.member();
        int parenthesis = member.indexOf('(');
        String name = parenthesis < 0 ? member : member.substring(0, parenthesis);
        if (name.isBlank()) {
            return java.util.Optional.empty();
        }
        return dev.unimute.inject.patch.ForgeVanillaPatchTable.patchedMember(target.targetClass(), name);
    }

    /**
     * 两条「成员只存在于补丁后的宿主」证据里，能说明它是宿主形状差异的那一句（否则为空）。
     *
     * <p>两条证据路是逐行核过的 {@code ForgeVanillaPatchTable}（更强，带上游补丁与原版依据两份原文）与
     * 三来源 surface 表的「补丁追加、来源未标出」那一档。**任一命中就是宿主形状差异，两条都命中更是**——
     * 这里把「表命中 + surface 也命中」也判成宿主形状，而不是因为 surface 非空就把它推给「成员未解析」。
     * 返回空表示这一档没有证据，调用方不得据此下任何结论。
     *
     * @param hostShape   逐行表命中（{@code ForgeVanillaPatchTable}）
     * @param surfaceOnly 三来源 surface 表命中（{@code PatchProvenance#unlabeledEvidence}）
     */
    static java.util.Optional<String> hostShapeAbsentEvidence(
            java.util.Optional<dev.unimute.inject.patch.ForgeVanillaPatchTable.Entry> hostShape,
            java.util.Optional<String> surfaceOnly) {
        if (hostShape.isPresent()) {
            dev.unimute.inject.patch.ForgeVanillaPatchTable.Entry shape = hostShape.get();
            return java.util.Optional.of("但这个成员不在原版宿主里——它是 Forge 打在 "
                    + shape.officialName() + " 上的追加成员（上游补丁：" + shape.upstreamEvidence()
                    + "；原版依据：" + shape.vanillaEvidence()
                    + "），加载器的宿主是原版加垫片。这是宿主形状差异，不是模组写错");
        }
        return surfaceOnly.map(text -> "但这个成员不在原版宿主里——" + text
                + "。它只存在于**补丁后的宿主**（Forge 追加在原版类上的那一层），"
                + "加载器的宿主是原版加垫片。这是宿主形状差异，不是模组写错");
    }

    /**
     * 一个模组对一个插槽的占用声明，用于后续静态计划。
     *
     * @param side 声明该注入的模组侧别：计划里留下它，才能在审计时区分“注入生效”与“因侧别不生效”
     */
    /**
     * 一条注入对某个插槽的主张。
     *
     * <p>{@code declaredBy} 是<b>声明这条注入的 Mixin 类名</b>，不是模组 id：同一个模组里两个不同的 Mixin 类
     * 注入同一个成员是合法且常见的写法（appleskin 就有一个成员被两条 Mixin 各注入一次）。
     * 判重键里少了它，这两条主张在 {@code slot|modId} 下四项全同，会被判成「重复条目」把整个制品拒掉——
     * 那是误杀，不是冲突。所以这一列不能是空串：空串会让键退化回原样，误杀照旧，而报表上看不出差别。
     */
    public record SlotClaim(
            String modId,
            String targetClass,
            String member,
            UmIr.InjectionStrategy strategy,
            UmIr.Side side,
            UmIr.Origin origin,
            String declaredBy,
            int priority) {

        public SlotClaim {
            if (declaredBy == null || declaredBy.isBlank()) {
                throw new IllegalArgumentException(
                        "slotClaim.declaredBy 不得为空：判重键要靠它区分「同一模组的不同 Mixin 注入同一成员」");
            }
        }

        /**
         * 不带生效优先级的构造：取上游缺省优先级（{@link UmIr.MixinConfig#DEFAULT_PRIORITY}）。
         *
         * <p>只为既有调用点（测试夹具等）保留；生产路径从 IR 的
         * {@link UmIr.MixinClass#effectivePriority(UmIr.MixinConfig, String)} 取真值传进来——
         * 两个 {@code @Overwrite} 只在不同优先级上并列时高者生效、低者被顶掉，不再算冲突。
         */
        public SlotClaim(
                String modId,
                String targetClass,
                String member,
                UmIr.InjectionStrategy strategy,
                UmIr.Side side,
                UmIr.Origin origin,
                String declaredBy) {
            this(modId, targetClass, member, strategy, side, origin, declaredBy,
                    UmIr.MixinConfig.DEFAULT_PRIORITY);
        }
    }

    /**
     * CLS-001 的冲突码：同一个插槽被多个模组以排他策略占用。
     *
     * <p>此前它在产出点是一枚裸串——报表按码聚合时那一条会被算成「未登记码」，一条真实冲突就这么消失了。
     * 登记点同样在 L1 的码表里，落地后本常量换成那张表的引用。
     */
    public static final String MIXIN_SLOT_EXCLUSIVE_CONFLICT = Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT;

    /**
     * 跳过发生在哪一段：预检期整条配置不生效（配置级），还是注入期单条计划没落地（计划级）。
     *
     * <p>两个阶段共用一个码，差别必须写进理由——否则读台账的人分不清「这份配置整体没加载」与
     * 「这份配置里有一条没落地」，而前者意味着这个模组的一大块功能整个不存在。
     */
    public static final String OPTIONAL_SKIP_STAGE_CONFIG = "阶段=配置级";

    /**
     * required=false 的配置在目标无法从宿主解析时不拒绝加载，而是记入静态计划，指明哪一份注入被跳过。
     *
     * <p>{@link #reason()} 是给人看的那一行：为什么跳过（目标类不在／成员不在）、我们查到哪一层、
     * 以及它属于「本次放弃了什么」而不是「模组写错了」。只记「跳过了一条」等于把结论和证据分开，
     * 读的人无从复核。
     *
     * @param mixinClass 声明注入的 Mixin 类全限定名
     * @param target     无法解析的目标（{@code 类#成员}）
     * @param declaredBy 声明该 Mixin 的模组标识
     * @param origin     声明位置
     * @param reason     跳过理由：具体解析码、覆盖度证据、上游语义与人话解释
     */
    public record OptionalMixinInapplicable(
            String mixinClass, String target, String declaredBy, UmIr.Origin origin, String reason) {

        public OptionalMixinInapplicable {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException(
                        "optionalMixinInapplicable.reason 不得为空：跳过必须写清为什么，否则就是静默少做");
            }
        }

        /**
         * 记录码：这一条属于「本次放弃了什么」，不进任何拒绝桶。
         *
         * <p>与注入阶段那条「可选目标缺席」共用同一枚码（{@code SKIPPED_OPTIONAL_TARGET}）：同一件事分成两个码，
         * 报表按码聚合时会被读成两种缺陷。两个阶段靠 {@link #STAGE} 那一栏区分，不靠码名。
         */
        public String code() {
            return dev.unimute.failure.LedgerCodes.SKIPPED_OPTIONAL_TARGET;
        }
    }

    /**
     * 声明的侧别与宿主侧别不兼容、因此不进入静态计划的注入。
     *
     * @param modId    声明该注入的模组
     * @param target   不生效的目标（{@code 类#成员}）
     * @param modSide  声明该注入的侧别：模组级声明，或单侧 Mixin 类清单带来的类级声明
     * @param hostSide 宿主自身的侧别
     * @param origin   声明位置
     */
    public record SideInapplicable(
            String modId, String target, UmIr.Side modSide, UmIr.Side hostSide, UmIr.Origin origin) {}

    /**
     * 带 {@code MixinConfigPlugin} 的配置里，**我们没能拿到插件答案**的那些 mixin：它们的注入计划记
     * {@code UNKNOWN}（{@code reason=plugin-gated}）。记 {@code APPLIED} 是「判不了当成做了」，
     * 记 {@code GAP} 是「判不了当成没做」，两种都是编造。
     *
     * <h2>它现在只装「判不了」，不装「配置里有 plugin」</h2>
     *
     * <p>此前这一档的判据是「配置里写了 {@code plugin}」——那是猜测，而且猜错的方向很贵：插件说放行的
     * mixin 进了注入却不进静态计划。现在这条记录只在**真的判不了**时出现：插件类取不到／建不起来／
     * {@code onLoad} 或 {@code shouldApplyMixin} 抛出（{@code detail} 带插件宿主给出的码与证据），
     * 或者这条路上根本拿不到制品路径（{@code detail} 写「未求值」）。插件给出了答案的那些 mixin
     * 由 {@link Plan#pluginDecisions()} 逐条承载。
     *
     * @param mixins 这份配置里判不了的 mixin 条数
     * @param detail 为什么判不了：插件宿主给的码与首句证据；没有时写「未求值」的理由
     */
    public record PluginGatedMixin(String modId, String configId, String pluginClass, int mixins, String detail) {
        public PluginGatedMixin {
            if (modId == null || modId.isBlank()) {
                throw new IllegalArgumentException("pluginGated.modId 不得为空：摘要要能点名是哪个模组");
            }
            if (configId == null || configId.isBlank()) {
                throw new IllegalArgumentException("pluginGated.configId 不得为空：台账要能回到源条目");
            }
        }

        /** 没有更具体证据时的那一档（这条路上没求值）。 */
        public PluginGatedMixin(String modId, String configId, String pluginClass, int mixins) {
            this(modId, configId, pluginClass, mixins, UNEVALUATED);
        }

        /** 这一档唯一的理由名，写在记录行与摘要行里。 */
        public static final String REASON = "plugin-gated";

        /**
         * 这条路上没有制品路径，插件根本没被问过。
         *
         * <p>与「问了、但插件抛出」分开写：前者是我们没问，后者是问了没答上来。合成一句，报表上就分不出
         * 「判据没接上」与「模组的插件坏了」。
         */
        public static final String UNEVALUATED = "未求值：这条路上拿不到制品路径，插件没被问过";
    }

    /**
     * 确定性静态计划：插槽键 → 按 modId 排序的占用声明，外加三类「不进计划」的留痕。
     *
     * <p>不变式（用例 {@code PluginGateAlignmentTest} 逐条比集合，不靠文档保证）：
     * <b>{@link #bySlot()} 里出现的 mixin，与装配期真的交给注入的 mixin 是同一批</b>。插件说否决的
     * mixin 两边都不出现，插件说放行的两边都出现，判不了的按 {@code --strict} 两边同时进或同时不进。
     *
     * @param pluginGated     插件答案拿不到、因而判不了的配置（视野债，带码）
     * @param pluginDecisions 插件给出的逐条答案（放行／否决／判不了），是上面那条不变式的依据
     */
    public record Plan(
            Map<String, List<SlotClaim>> bySlot,
            List<OptionalMixinInapplicable> optionalInapplicable,
            List<SideInapplicable> sideInapplicable,
            List<PluginGatedMixin> pluginGated,
            List<PluginMixinGate.Decision> pluginDecisions,
            List<SoftProbe> softProbes) {
        public Plan {
            bySlot = Map.copyOf(bySlot);
            optionalInapplicable = List.copyOf(optionalInapplicable);
            sideInapplicable = List.copyOf(sideInapplicable);
            pluginGated = List.copyOf(pluginGated);
            pluginDecisions = List.copyOf(pluginDecisions);
            softProbes = List.copyOf(softProbes);
        }

        public Plan(Map<String, List<SlotClaim>> bySlot) {
            this(bySlot, List.of(), List.of(), List.of(), List.of(), List.of());
        }

        public Plan(Map<String, List<SlotClaim>> bySlot, List<OptionalMixinInapplicable> optionalInapplicable) {
            this(bySlot, optionalInapplicable, List.of(), List.of(), List.of(), List.of());
        }

        public Plan(
                Map<String, List<SlotClaim>> bySlot,
                List<OptionalMixinInapplicable> optionalInapplicable,
                List<SideInapplicable> sideInapplicable) {
            this(bySlot, optionalInapplicable, sideInapplicable, List.of(), List.of(), List.of());
        }

        public Plan(
                Map<String, List<SlotClaim>> bySlot,
                List<OptionalMixinInapplicable> optionalInapplicable,
                List<SideInapplicable> sideInapplicable,
                List<PluginGatedMixin> pluginGated) {
            this(bySlot, optionalInapplicable, sideInapplicable, pluginGated, List.of(), List.of());
        }

        /** 插件说「可以」的 mixin 条数：它们的注入既在计划里、也在注入里。 */
        public int pluginAllowed() {
            return countPlugin(PluginMixinGate.State.ALLOWED);
        }

        /** 插件说「不要」的 mixin 条数：它们两边都不出现（含「只否决了部分目标」那一档）。 */
        public int pluginVetoed() {
            return countPlugin(PluginMixinGate.State.VETOED);
        }

        /** 判不了的 mixin 条数：默认宽容进计划并留码，{@code --strict} 下不进。 */
        public int pluginUndecidable() {
            return countPlugin(PluginMixinGate.State.UNDECIDABLE);
        }

        private int countPlugin(PluginMixinGate.State state) {
            int count = 0;
            for (PluginMixinGate.Decision decision : pluginDecisions) {
                if (decision.state() == state) {
                    count++;
                }
            }
            return count;
        }

        /** 被插件否决的那些 mixin（{@code mixin 全限定名#配置}），按字典序：摘要里要点得出是谁。 */
        public java.util.List<String> pluginVetoedNames() {
            java.util.TreeSet<String> names = new java.util.TreeSet<>();
            for (PluginMixinGate.Decision decision : pluginDecisions) {
                if (decision.state() == PluginMixinGate.State.VETOED) {
                    names.add(decision.mixinClass() + "#" + decision.configId());
                }
            }
            return java.util.List.copyOf(names);
        }

        /**
         * 逐条依据：插件给出答案的每一行（放行也留一行，否决带码）。
         *
         * <p>放行也要留行，不是啰嗦：「插件放行了几条」与「插件根本没被问过」在报表上都表现为
         * 「计划里有这些注入」，只有这一行能把两者分开。
         */
        public java.util.List<String> pluginDecisionEntries() {
            java.util.ArrayList<String> entries = new java.util.ArrayList<>();
            for (PluginMixinGate.Decision decision : pluginDecisions) {
                entries.add(decision.evidenceLine());
            }
            return java.util.List.copyOf(entries);
        }

        /**
         * 插件闸门的分布：{@code plugin.allowed=N vetoed=M undecidable=K}。
         *
         * <p>三个数分开报：合成一个「受影响条数」会把「插件说可以」（正常）与「我们判不了」（债）
         * 算成同一件事，而后者要归零、前者不该动。
         */
        public String pluginDistribution() {
            return "plugin.allowed=" + pluginAllowed() + " vetoed=" + pluginVetoed()
                    + " undecidable=" + pluginUndecidable();
        }

        /**
         * 「条件适用」被跳过的留痕标记：{@code @Pseudo} 与带 {@code plugin} 的配置共用同一个 IR 槽
         * （{@link UmIr.MixinClass#optional()}），所以理由里两个来源都点名，读台账的人才不会以为
         * 「一定是插件跳的」。
         */
        public static final String CONDITIONAL_SKIP_MARKER = "conditional(@Pseudo|plugin-gated)";

        /** required=false 且目标缺失、因此被跳过的注入数；不计入任何拒绝桶。 */
        public int skipped() {
            return optionalInapplicable.size();
        }

        /**
         * 软依赖探测的条数：与 {@link #skipped()} <b>互不折算</b>，也与 {@code gaps}/{@code refused} 并列而不同轴。
         *
         * <p>它数的是「模组只是探了一下外部模组」的次数，不含认不出来的（{@code shape=UNRECOGNIZED}
         * 单独计数）——把「判不了」并进「判定为探测」会让这一栏失去意义。
         */
        public int softProbeCount() {
            int count = 0;
            for (SoftProbe probe : softProbes) {
                if (probe.shape() != SoftProbe.Shape.UNRECOGNIZED) {
                    count++;
                }
            }
            return count;
        }

        /** 认不出来的条数：既不是探测也不是债，等补证据。 */
        public int unrecognizedProbeCount() {
            return softProbes.size() - softProbeCount();
        }

        /** 指定模组名下的探测条数：逐件报表那一列要能按件归。 */
        public int softProbesFor(List<String> modIds) {
            int count = 0;
            for (SoftProbe probe : softProbes) {
                if (probe.shape() != SoftProbe.Shape.UNRECOGNIZED && modIds.contains(probe.modId())) {
                    count++;
                }
            }
            return count;
        }

        /** 逐条日志行：一条探测一行，字段齐全（{@code grep SOFT_PROBE} 能捞全）。 */
        public java.util.List<String> softProbeLines() {
            java.util.List<String> lines = new java.util.ArrayList<>();
            for (SoftProbe probe : softProbes) {
                lines.add(probe.line());
            }
            return java.util.List.copyOf(lines);
        }

        /**
         * 汇总行：{@code soft-probe summary total=N shapes=[…] unknown=K}。
         *
         * <p>{@code N=0} 也印，且写清为什么是 0——「本来就没有探测」与「判据没生效」在日志里长得一样，
         * 而这两件事要做的事完全不同。
         */
        public String softProbeSummaryLine() {
            java.util.TreeMap<String, Integer> byShape = new java.util.TreeMap<>();
            for (SoftProbe probe : softProbes) {
                byShape.merge(probe.shape().name(), 1, Integer::sum);
            }
            StringBuilder shapes = new StringBuilder();
            byShape.forEach((shape, count) -> {
                if (shapes.length() > 0) {
                    shapes.append(',');
                }
                shapes.append(shape).append('=').append(count);
            });
            String tail = softProbes.isEmpty()
                    ? " reason=本次没有软依赖探测（制品里没有 @Pseudo/required=false/require=0 指向外部命名空间的声明，"
                            + "也没有带 catch 兜底的反射探测）"
                    : "";
            return "soft-probe summary total=" + softProbes.size()
                    + " recognized=" + softProbeCount()
                    + " unknown=" + unrecognizedProbeCount()
                    + " shapes=[" + shapes + "]" + tail;
        }

        /**
         * 条件适用（{@code @Pseudo} / 带 {@code plugin} 的配置）而跳过的注入数。
         *
         * <p>与 {@code required=false} 那一族<b>分开计数</b>：那一族是模组自己声明了可缺，这一族是上游本来
         * 就不会应用它（插件把可选兼容的 mixin 排除掉）。两份数合成一个，报表上就分不出「模组允许缺」
         * 与「我们跳过了上游根本不要的那条」。
         */
        public int conditionalSkipped() {
            int count = 0;
            for (OptionalMixinInapplicable item : optionalInapplicable) {
                if (item.reason().contains(CONDITIONAL_SKIP_MARKER)) {
                    count++;
                }
            }
            return count;
        }

        /** 被跳过的条件适用目标（{@code mixin 全限定名#目标}），按字典序。 */
        public java.util.List<String> conditionalSkippedNames() {
            java.util.TreeSet<String> names = new java.util.TreeSet<>();
            for (OptionalMixinInapplicable item : optionalInapplicable) {
                if (item.reason().contains(CONDITIONAL_SKIP_MARKER)) {
                    names.add(item.mixinClass() + "#" + item.target());
                }
            }
            return java.util.List.copyOf(names);
        }

        /**
         * 启动摘要那一行：{@code mixin.skipped.plugin=<N> names=[…]}。
         *
         * <p>{@code N=0} 必须写清为什么是 0：否则「判据没生效」与「本来就没有」在报表上是同一个 0，
         * 而这正是这一整条线反复踩的坑。
         */
        public String conditionalSkipLine() {
            int count = conditionalSkipped();
            if (count == 0) {
                return "mixin.skipped.plugin=0 names=[]"
                        + " reason=本次没有条件适用的目标缺席（制品里没有带 plugin 的配置／@Pseudo 的 mixin，"
                        + "或者有、但它们的目标类都解析到了）";
            }
            return "mixin.skipped.plugin=" + count + " names=[" + String.join(",", conditionalSkippedNames()) + "]";
        }

        /**
         * 启动摘要那一行：{@code mixin.unknown.plugin-gated=<N> mods=[…]}。
         *
         * <p>与 {@link #conditionalSkipLine()} 是两件事：那一行说「目标缺席所以跳过」（已发生的事实），
         * 这一行说「插件可能根本不应用它，我们静态判不了」（视野债）。合成一行，报表上就分不出
         * 「我们跳了」与「我们不知道」。
         */
        public String pluginGatedUnknownLine() {
            if (pluginGated.isEmpty()) {
                return "mixin.unknown.plugin-gated=0 mods=[]"
                        + " code=" + dev.unimute.failure.LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN
                        + " reason=本次没有判不了的插件配置（制品里没有 plugin 配置，或者插件都答了）"
                        + " " + pluginDistribution() + vetoedNamesField();
            }
            java.util.TreeSet<String> mods = new java.util.TreeSet<>();
            int mixins = 0;
            for (PluginGatedMixin entry : pluginGated) {
                mods.add(entry.modId());
                mixins += entry.mixins();
            }
            return "mixin.unknown.plugin-gated=" + mixins
                    + " mods=[" + String.join(",", mods) + "]"
                    + " code=" + dev.unimute.failure.LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN
                    + " reason=" + PluginGatedMixin.REASON
                    + "：以下 " + mods.size() + " 个模组的 mixin 应用受运行时插件控制，静态检查覆盖不到"
                    + " " + pluginDistribution() + vetoedNamesField();
        }

        /**
         * 否决那一条的逐名留痕，接在摘要行尾部。
         *
         * <p>放行与判不了都能在别处读到（放行的在 {@code slot} 行，判不了的在上面的 {@code mods=[…]}），
         * 只有「插件说不要」这一档没有别的出口——不列名字，读日志的人只会看到 {@code vetoed=3} 而不知道是谁，
         * 也就无法判断该不该相信那三个否决。
         */
        private String vetoedNamesField() {
            java.util.List<String> names = pluginVetoedNames();
            return names.isEmpty() ? "vetoedNames=[]" : "vetoedNames=[" + String.join(",", names) + "]";
        }

        /**
         * 台账条目：每条「判不了」的配置一行 {@code UNKNOWN reason=plugin-gated}。
         *
         * <p>{@code pluginCode=} 是插件宿主给出的具体码（取不到／抛出）；没求值的那一档写的是
         * 「未求值」，两者分开——一个是我们没问，一个是问了没答上来。
         */
        public java.util.List<String> pluginGatedUnknownEntries() {
            java.util.List<String> rows = new java.util.ArrayList<>();
            for (PluginGatedMixin entry : pluginGated) {
                rows.add("UNKNOWN code=" + dev.unimute.failure.LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN
                        + " reason=" + PluginGatedMixin.REASON
                        + " mod=" + entry.modId()
                        + " config=" + entry.configId()
                        + " plugin=" + entry.pluginClass()
                        + " mixins=" + entry.mixins()
                        + " pluginCode=" + entry.detail());
            }
            return java.util.List.copyOf(rows);
        }

        /** 侧别与宿主不兼容、因此不进入计划的注入数；不计入任何拒绝桶。 */
        public int sideSkipped() {
            return sideInapplicable.size();
        }
    }

    public sealed interface Result {
        record Accepted(Plan plan) implements Result {}

        /** 拒绝时返回全部拒绝记录（按确定顺序），而不是只返回第一条。 */
        record Refused(List<LoadRefusal> refusals) implements Result {}
    }

    public Result check(List<UmIr.Mod> mods, InjectionTargetRegistry registry) {
        return check(mods, registry, pluginVerdicts);
    }

    /**
     * 现问插件再判：拿到制品路径的那条路（装配期真的能打开插件类）。
     *
     * <p><b>为什么先问再判</b>：插件说否决的 mixin 不该在静态计划里（否则计划与注入对不上），
     * 它的目标缺席也不该把这件制品整件拒掉（上游根本不会应用它）。这两件事都要求答案在判定之前就位，
     * 所以求值在这里发生，而不是等注入阶段再回头改计划。
     *
     * @param mods           本次放行的 UMIR
     * @param registry       注入目标注册表
     * @param jarsByFileName 制品文件名 → 路径（插件类在制品自己的 jar 里）
     * @param strict         玩家的 {@code --strict}：只影响「判不了」那一档
     */
    public Result check(
            List<UmIr.Mod> mods,
            InjectionTargetRegistry registry,
            java.util.Map<String, Path> jarsByFileName,
            boolean strict) {
        return check(mods, registry, PluginMixinGate.evaluate(mods, jarsByFileName, strict));
    }

    /**
     * 用一份已经求好的插件答案判定（装配层若已问过一遍，走这一条，不重复打开插件）。
     *
     * @param verdicts 插件对每条 mixin 的答案；{@link PluginMixinGate.Verdicts#none()} 表示这条路上没问过
     */
    public Result check(
            List<UmIr.Mod> mods, InjectionTargetRegistry registry, PluginMixinGate.Verdicts verdicts) {
        List<UmIr.Mod> ordered = new ArrayList<>(mods);
        ordered.sort(Comparator.comparing(mod -> mod.mod().id()));

        UmIr.Side hostSide = registry.hostSide();
        List<UmIr.Mod> applicable = new ArrayList<>();
        List<SideInapplicable> sideSkipped = new ArrayList<>();
        for (UmIr.Mod mod : ordered) {
            if (mod.side().appliesTo(hostSide)) {
                applicable.add(mod);
            } else {
                collectSideInapplicable(mod, hostSide, sideSkipped);
            }
        }

        List<LoadRefusal> refusals = new ArrayList<>();
        List<OptionalMixinInapplicable> optional = new ArrayList<>();
        List<SoftProbe> softProbes = new ArrayList<>();
        // 解析结果只取一次：插槽键用它、归因也用它。第二次 resolve 就有了两个入口，两个入口迟早各说各话。
        Map<String, List<SlotIdentity>> slots = new LinkedHashMap<>();
        for (UmIr.Mod mod : applicable) {
            collectUnresolvedTargets(mod, hostSide, registry, refusals, optional, softProbes, sideSkipped, slots, verdicts);
        }
        refusals.sort(Comparator.comparing(LoadRefusal::code).thenComparing(LoadRefusal::subject));
        if (!refusals.isEmpty()) {
            return new Result.Refused(List.copyOf(refusals));
        }

        List<LoadRefusal> conflicts = detectConflicts(applicable, hostSide, registry, slots, verdicts);
        conflicts.sort(Comparator.comparing(LoadRefusal::detail));
        if (!conflicts.isEmpty()) {
            return new Result.Refused(List.copyOf(conflicts));
        }
        return new Result.Accepted(buildPlan(applicable, optional, softProbes, sideSkipped, hostSide, slots, verdicts));
    }

    /** 侧别不兼容的模组：逐条记下它的注入目标，供静态计划解释“为什么这条注入没有生效”。 */
    private void collectSideInapplicable(UmIr.Mod mod, UmIr.Side hostSide, List<SideInapplicable> sink) {
        for (UmIr.MixinConfig config : mod.mixins()) {
            for (UmIr.MixinClass mixinClass : config.mixins()) {
                for (UmIr.InjectionTarget target : mixinClass.injectionTargets()) {
                    sink.add(new SideInapplicable(
                            mod.mod().id(),
                            target.targetClass() + "#" + target.member(),
                            mod.side(),
                            hostSide,
                            target.origin()));
                }
            }
        }
    }

    /** 类级侧别不兼容：逐条记下该类声明的注入，解释“为什么这条注入没有生效”。 */
    private void recordClassSideInapplicable(
            UmIr.Mod mod, UmIr.MixinClass mixinClass, UmIr.Side hostSide, List<SideInapplicable> sink) {
        for (UmIr.InjectionTarget target : mixinClass.injectionTargets()) {
            sink.add(new SideInapplicable(
                    mod.mod().id(),
                    target.targetClass() + "#" + target.member(),
                    mixinClass.side(),
                    hostSide,
                    target.origin()));
        }
    }

    /**
     * 按配置的 required 声明分流：
     * <ul>
     *   <li>{@code required=true}：目标缺失是模组声明落空，按 MOD_DEFECT 拒绝，并在 detail 里保留注册表给出的
     *       具体解析码与证据；</li>
     *   <li>{@code @Overwrite}：<b>与 required 无关，一律按上面那一档处置</b>。它换的是目标方法的整块方法体，
     *       目标成员不存在时这段方法体没有落地的地方；把它读成「可选」会让这件制品的一条声明永远不生效，
     *       而玩家只是少了一个功能。</li>
     *   <li>{@code required=false} 的其余策略：Mixin 语义允许该配置整体不生效（{@code @Inject} 一族本来就是
     *       soft-fail），放行并把跳过的注入记入静态计划。</li>
     * </ul>
     */
    /**
     * 一条探测记录的汇名：证据必须写清「凭什么算探测」与「缺的是谁的证据」。
     *
     * <p>只此一处构造 {@link SoftProbe}——三个产出点各拼一遍，字段迟早不齐，而缺字段的探测行读不出「算谁的」。
     */
    private static SoftProbe probe(
            UmIr.InjectionTarget target,
            UmIr.Mod mod,
            UmIr.MixinClass mixinClass,
            SoftProbe.Family family,
            SoftProbe.Shape shape,
            String innerCode) {
        return new SoftProbe(
                shape,
                family,
                mod.mod().id(),
                mod.artifact().fileName(),
                target.origin().path() + " " + target.origin().pointer(),
                target.targetClass() + "#" + target.member(),
                "目标是 " + family + " 命名空间里的东西，模组按上游语义声明了它可以缺席，"
                        + "所以这条注入不应用不构成加载器缺口；具体解析码 " + innerCode);
    }

    private void collectUnresolvedTargets(
            UmIr.Mod mod,
            UmIr.Side hostSide,
            InjectionTargetRegistry registry,
            List<LoadRefusal> refusals,
            List<OptionalMixinInapplicable> optional,
            List<SoftProbe> softProbes,
            List<SideInapplicable> sideSkipped,
            Map<String, List<SlotIdentity>> slots,
            PluginMixinGate.Verdicts verdicts) {
        for (UmIr.MixinConfig config : mod.mixins()) {
            for (UmIr.MixinClass mixinClass : config.mixins()) {
                // 插件说否决的这条 mixin 上游根本不会应用：它的目标缺不缺都不该进拒绝桶，也不该进任何
                // 跳过台账——那是别的理由。判据放在最前，是因为它比侧别、比目标解析都更靠前地决定「用不用」。
                if (verdicts.excluded(mixinClass.className())) {
                    continue;
                }
                if (!mixinClass.side().appliesTo(hostSide)) {
                    recordClassSideInapplicable(mod, mixinClass, hostSide, sideSkipped);
                    continue;
                }
                // 先把这条混入类的全部目标解析一遍：同一条注解的多个选择器（`method = {"method_1458",
                // "lambda$charTyped$5"}`）要一起看——上游 Mixin 的 require 计数按整条注入点算，
                // 只要有一个候选命中，其余候选缺席就不是失败。逐条各自判会把这形态判成缺口。
                List<UmIr.InjectionTarget> targets = mixinClass.injectionTargets();
                List<HostTarget> hostTargets = new ArrayList<>(targets.size());
                List<InjectionTargetRegistry.Resolution> resolutions = new ArrayList<>(targets.size());
                Set<String> satisfiedDeclarations = new HashSet<>();
                for (UmIr.InjectionTarget candidate : targets) {
                    HostTarget resolvedHost = translated(mixinClass, candidate);
                    InjectionTargetRegistry.Resolution resolved = registry.resolveIn(
                            resolvedHost.hostClass(), resolvedHost.hostMember(), namespaceOf(candidate.strategy()));
                    hostTargets.add(resolvedHost);
                    resolutions.add(resolved);
                    if (resolved instanceof InjectionTargetRegistry.Resolution.Resolved
                            || resolved instanceof InjectionTargetRegistry.Resolution.Multiple) {
                        satisfiedDeclarations.add(mixinDeclarationKey(candidate.origin(), candidate.targetClass()));
                    }
                }
                for (int targetIndex = 0; targetIndex < targets.size(); targetIndex++) {
                    UmIr.InjectionTarget target = targets.get(targetIndex);
                    // 进索引之前翻到宿主命名空间：制品写 mojmap 成员名（`die` / `getHeldItem`），
                    // 宿主成员表是 intermediary（`method_*`）。按原文查必然落空，而落空会被写成
                    // 「模组的目标不存在」——归因指向模组，实际是我们的名字坐标系没转。
                    HostTarget host = hostTargets.get(targetIndex);
                    InjectionTargetRegistry.Resolution resolution = resolutions.get(targetIndex);
                    // 只有「解析不到」才进拒绝。{@code Resolved} 与 {@code Multiple} 都是成功：
                    // 裸名选择器命中多条时上游就是全部注入，把它当成歧义拒绝等于删掉玩家本来该有的几处注入。
                    // 命中几条由注册表的自证行如实印出（那一条在实现侧），预检不替它数、也不替它挑。
                    if (resolution instanceof InjectionTargetRegistry.Resolution.Skipped skipped) {
                        // 「可选缺席」不是失败：记一行可见的跳过（记录码随记录走），既不产生 refusal，
                        // 也不进 gaps 与分母。跳过不留痕就是静默少做，所以 reason 由注册表写全（断点类名在内）。
                        //
                        // 但「可选」只对 required=false 且非 @Overwrite 成立。目标链断在本次集合之外的第三方
                        // 类型上时，这条注入**不许缺席**的那一档（required=true 或 @Overwrite）也必须拒绝——
                        // 否则「@Overwrite 一律拒绝」只写在 Unresolved 那条出口上，这一条却在日志里写
                        // 「可选目标缺席」而玩家整块功能消失。判据与另一条出口同一份，不各写一套。
                        if (config.required() || target.strategy() == UmIr.InjectionStrategy.OVERWRITE) {
                            // 「目标类由本批没装的模组提供」不是「我们证明不了它不存在」：前者是**确定的缺席**
                            // （宿主没有、本批全部制品的类表里也没有），上游对它的语义是不应用这条 mixin。
                            // 旧口径把这一档并进 NOT_PROVEN_ABSENT（按「不确定时默认拒绝」），于是正常模组
                            // 一旦带一份指向别的模组的 mixin 配置就被整件拒掉——实测 modernfix 的
                            // cofh FlagManager 就是这样。判据只看 origin，不看覆盖率：覆盖率回答的是
                            // 「我们的索引全不全」，origin 回答的是「这个类到底在不在」。
                            if (registry.targetOrigin(target.targetClass())
                                    == dev.unimute.preflight.host.HostClassBoundary.Origin.ABSENT) {
                                optional.add(new OptionalMixinInapplicable(
                                        mixinClass.className(),
                                        target.targetClass() + "#" + target.member(),
                                        host.hostClass(),
                                        target.origin(),
                                        "目标类 " + target.targetClass() + " 在宿主与本批全部制品的类表里都不存在"
                                                + "（由本批没装的模组提供）：按上游语义这条 mixin 不应用，"
                                                + "不是加载器判不了——记一行可见的缺席，不进拒绝"));
                                continue;
                            }
                            InjectionTargetRegistry.CoverageEvidence evidence =
                                    registry.coverageEvidence(target.targetClass());
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code(),
                                    mod.mod().id(),
                                    "CLS-005",
                                    skipped.reason() + "；目标 " + target.targetClass() + "#" + target.member()
                                            + " 声明于 " + target.origin().path() + " " + target.origin().pointer()
                                            + "，策略 " + target.strategy()
                                            + (target.strategy() == UmIr.InjectionStrategy.OVERWRITE
                                                    ? "（@Overwrite）" : "")
                                            + "，required=" + config.required()
                                            + "；这条注入的继承链断在本次集合之外的第三方类型上，"
                                            + "加载器判不了该成员在不在，而它是"
                                            + (config.required() ? "required=true" : "@Overwrite")
                                            + "（不许缺席）——按「不确定时默认拒绝」停下，不静默跳过；"
                                            + evidence.describe()
                                            + "（→ MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT，Attribution.LoaderInternal）",
                                    new Attribution.LoaderInternal(
                                            "mixin-preflight",
                                            "不许缺席的注入目标（required=true 或 @Overwrite）的继承链断在本索引之外的"
                                                    + "第三方类型上，无法证明它不存在",
                                            true))));
                            continue;
                        }
                        optional.add(new OptionalMixinInapplicable(
                                mixinClass.className(),
                                target.targetClass() + "#" + target.member(),
                                host.hostClass(),
                                target.origin(),
                                skipped.reason()));
                        continue;
                    }
                    // 「解析不到」有两种：**类在本批里根本不存在**，与**类在、成员判不了**。前者的上游语义是
                    // 不应用这条 mixin（模组带一份指向未安装模组的配置很正常，实测 modernfix 指向 cofh），
                    // 后者才是我们的盲区。判据先看 origin（这个类到底在不在），不看覆盖率（我们索引全不全）——
                    // 旧口径把两者并成 `NOT_PROVEN_ABSENT`，于是正常模组被整件拒掉。
                    if (registry.targetOrigin(target.targetClass())
                            == dev.unimute.preflight.host.HostClassBoundary.Origin.ABSENT) {
                        optional.add(new OptionalMixinInapplicable(
                                mixinClass.className(),
                                target.targetClass() + "#" + target.member(),
                                host.hostClass(),
                                target.origin(),
                                "目标类 " + target.targetClass() + " 在宿主与本批全部制品的类表里都不存在"
                                        + "（由本批没装的模组提供）：按上游语义这条 mixin 不应用，"
                                        + "不是加载器判不了——记一行可见的缺席，不进拒绝"));
                        continue;
                    }
                    if (!(resolution instanceof InjectionTargetRegistry.Resolution.Unresolved unresolved)) {
                        // 成功的那一半必须留下**命中身份**：`Multiple` 在这里就展开成每条命中一档，
                        // 否则下游拿到的还是那一个裸名原文，命中几条全丢——「全部注入」变成「随缘注入一条」。
                        slots.put(targetKey(mixinClass.className(), target.targetClass() + "#" + target.member(),
                                target.origin()), slotIdentities(host, resolution));
                        continue;
                    }
                    // 每条未解析目标都要有一句归属：yarn 名 / 模组自有 / 上游追加 / 缺口。没有这一句时，
                    // 「我们解析不到」与「成员不存在」在报表上长得一模一样，而修复动作分属三种人。
                    // 同制品声明从 IR 的 `@Unique` 成员来（不是在这里再读一遍 jar 字节）。
                    String attribution = registry
                            .attributionLine(host.hostClass(), host.hostMember(), mixinClass.uniqueMembers())
                            .map(line -> "；" + line)
                            .orElse("");
                    // 畸形选择器不进「可选/必须有」这条判定：`(I)V`、`tick(`、`tick()Vgarbage` 是模组把字写坏了，
                    // 与 require 无关，也与索引完整度无关。放它继续走，它会以 optionalInapplicable 的形式落地，
                    // 于是玩家少一次注入而日志里只有「可选目标不适用」——那正是「静默少做」。
                    //
                    // 判据先于 require：这是「模组缺陷」里唯一不需要任何证据链的一类（文本本身不成立）。
                    if (CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_MALFORMED.code()
                            .equals(unresolved.refusal().code())) {
                        refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                unresolved.refusal().code(),
                                mod.mod().id(),
                                unresolved.refusal().clause(),
                                unresolved.refusal().detail()
                                        + "；目标 " + target.targetClass() + "#" + target.member()
                                        + " 声明于 " + target.origin().path() + " " + target.origin().pointer()
                                        + "，策略 " + target.strategy() + "，required=" + config.required()
                                        + "；选择器文本本身不构成 name+descriptor，与 require 无关",
                                new Attribution.SingleModArtifact(
                                        mod.mod().id(),
                                        "Mixin 声明里的成员选择器必须是 name+descriptor",
                                        List.of(target.origin().path() + " " + target.origin().pointer(),
                                                target.targetClass() + "#" + target.member())))));
                        continue;
                    }
                    // `@Overwrite` 的目标解析不到，不许走「可选跳过」那一档，与配置写没写 required 无关：
                    // 它换的是目标方法的**整块方法体**，目标成员不存在，这段方法体就没有落地的地方——
                    // 那不是「这一处注入可选」，是这件制品的这条声明永远不会生效，而玩家的功能会静默消失。
                    // 其余策略（@Inject / @Redirect 一族）允许缺席：上游对它们本来就是 soft-fail。
                    // 「条件适用」不是「必需」：这类 mixin 的目标类缺席时，上游是跳过这条 mixin、不报错。
                    // 判据只认 IR 那一槽（{@link UmIr.MixinClass#optional()}），不在闸里再猜一次来源：
                    // @Pseudo 明写目标类可以不在；带 plugin 的配置由插件的 shouldApplyMixin/shouldApplyEnvironment
                    // 决定它应不应用（modernfix / oculus 打进 sodium、cofh 的那些就属这一类）。
                    // 只放行「类缺席」这一族：成员在类里不存在、选择器写坏是「适用但落不了地」，
                    // 跳过它们等于把玩家的功能静默删掉——那是另一种缺陷，不许借这一档洗掉。
                    // 探测闸（UNIM-385）：**只增加一条观察，不改结局**。
                    // 判据三步不许换序：归属 → 上游存在性 → 形态证据。结局仍由下面两条既有分支决定
                    // （optional 跳过 / required 拒）——本仓三条既定裁定不许被这一档改掉：
                    //   ① 索引不完整时「类查不到」的举证责任在加载器（NOT_PROVEN_ABSENT 归我方）；
                    //   ② 「类在、成员不在」是「适用但落不了地」，不许借探测洗成「不适用」；
                    //   ③ 缺 require 的注入点零匹配不报错，但必须留一行可数（那一档在注入记录表里，不在这里）。
                    Integer annotationRequire = target.requiredCount();
                    boolean annotationDemandsMatches = annotationRequire != null && annotationRequire > 0;
                    SoftProbe.Family family =
                            SoftProbeShapes.familyOf(target.targetClass(), Set.of(config.packageName()));
                    String conditionalCode = unresolved.refusal().code();
                    // 形态证据只看字节可判的两样：类级 @Pseudo 与配置级 required=false；
                    // 并且必须是**类缺席**那一族——成员缺席、选择器写坏都不在这一档（裁定 ②）。
                    boolean probeShape = CLASS_ABSENCE_CODES.contains(conditionalCode)
                            && (mixinClass.optional() || !config.required())
                            && SoftProbeShapes.notOurs(family);
                    if (probeShape) {
                        softProbes.add(probe(target, mod, mixinClass, family,
                                mixinClass.optional()
                                        ? SoftProbe.Shape.MIXIN_PSEUDO_TARGET_ABSENT
                                        : SoftProbe.Shape.MIXIN_CONFIG_NOT_REQUIRED,
                                conditionalCode));
                    }
                    // 两档「这不是失败」的缺席，按上游语义跳过并留一行可见记录（不静默少做，也不记债）：
                    //   ① 同一条注解的另一条选择器已经命中——`method = {"method_1458","lambda$charTyped$5"}` 里
                    //      前者解析得动，Mixin 的 require 计数按整条注入点算，缺的候选不构成失败；
                    //   ② 注解自己写了 require=0（不做计数要求），而这条点名的是「证明不了宿主有没有」的名字
                    //      （MEMBER_NOT_PROVEN：映射表里没有这一行，可能由别的加载器/别的模组追加）。
                    boolean declarationHasMatch =
                            satisfiedDeclarations.contains(mixinDeclarationKey(target.origin(), target.targetClass()));
                    boolean waivedByRequireZero = annotationRequire != null && annotationRequire == 0
                            && CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code().equals(conditionalCode);
                    if (declarationHasMatch || waivedByRequireZero) {
                        optional.add(new OptionalMixinInapplicable(
                                mixinClass.className(),
                                target.targetClass() + "#" + target.member(),
                                mod.mod().id(),
                                target.origin(),
                                OPTIONAL_SKIP_STAGE_CONFIG + "；" + (declarationHasMatch
                                        ? "同一注解的另一条选择器已经命中（Mixin 的 require 计数按整条注入点算），"
                                                + "这一条候选缺席不构成失败"
                                        : "注解写了 require=0（零匹配不算失败），而这条名字证明不了宿主有没有")
                                        + "（具体解析码 " + conditionalCode + "）；"
                                        + registry.coverageEvidence(target.targetClass()).describe()
                                        + "；按上游语义这条注入不应用，不拒绝也不记缺口，"
                                        + "但功能确实少了这一条，必须让玩家看见" + attribution));
                        continue;
                    }
                    if (mixinClass.optional() && CLASS_ABSENCE_CODES.contains(conditionalCode)) {
                        optional.add(new OptionalMixinInapplicable(
                                mixinClass.className(),
                                target.targetClass() + "#" + target.member(),
                                mod.mod().id(),
                                target.origin(),
                                OPTIONAL_SKIP_STAGE_CONFIG + "；" + Plan.CONDITIONAL_SKIP_MARKER
                                        + "：目标类 " + target.targetClass() + " 不在制品与本索引里，"
                                        + "上游对这条 mixin 是条件适用，所以跳过这一条注入而不是判整件制品；"
                                        + "配置 " + config.configId() + "，mixin " + mixinClass.className()
                                        + "，具体解析码 " + conditionalCode
                                        + "（" + unresolved.refusal().detail() + "）；"
                                        + registry.coverageEvidence(target.targetClass()).describe()));
                        continue;
                    }
                    // 注解级 `require=N` 与配置级 `required` 是两件事：required 管「目标类缺席就跳过这份配置」，
                    // require 管「这条注入至少要匹配 N 处」。写了 require>=1 的注入点在任何宿主上都要求至少一处，
                    // 目标成员根本不存在时这就是硬失败——不许因为配置写了 required=false 就静默跳过。
                    // `require=0` 已在上面按「探测」处置：它只在目标不属于我们的命名空间时才放过。
                    if (config.required()
                            || target.strategy() == UmIr.InjectionStrategy.OVERWRITE
                            || annotationDemandsMatches) {
                        String innerCode = unresolved.refusal().code();
                        String detail = unresolved.refusal().detail()
                                + "；目标 " + target.targetClass() + "#" + target.member()
                                + " 声明于 " + target.origin().path() + " " + target.origin().pointer()
                                // 触发原因必须按**实际**那一条写：`required=false` 的 `@Overwrite`
                                // 也进这一档，而它拒的理由是「整块方法体没有落点」，不是「模组要求必须有」。
                                // 无条件写 required=true 会让玩家去改一个本来就是 false 的键，改完照旧拒——
                                // 自述与事实不一致，比少一句话伤得更重。
                                + "，" + (config.required()
                                        ? "策略 " + target.strategy() + "，required=true"
                                        : target.strategy() == UmIr.InjectionStrategy.OVERWRITE
                                                ? "策略 " + target.strategy()
                                                        + "，required=false：这条拒不是因为模组要求必须注入，"
                                                        + "而是它换的是目标方法的整块方法体，目标成员不存在就没有落地的地方"
                                                : "策略 " + target.strategy() + "，注解写了 require="
                                                        + annotationRequire
                                                        + "（至少 " + annotationRequire + " 处匹配）："
                                                        + "注解级计数要求与配置级 required=false 是两件事，"
                                                        + "目标成员不存在就是硬失败")
                                + "（具体解析码 " + innerCode + "）" + attribution;
                        InjectionTargetRegistry.CoverageEvidence evidence =
                                registry.coverageEvidence(target.targetClass());
                        InjectionTargetRegistry.ClassCoverage coverage = evidence.coverage();
                        // 「类查不到」这一个码的归因由索引完整度决定：索引完整时它说的是「本版本确实没有这个类」
                        // （模组缺陷），索引不完整时它说的是「我们没看清」（加载器缺陷，举证责任在我们）。
                        // 把它无条件折进能力缺口桶，"分清模组缺陷与加载器缺陷"这条能力就退化成常量。
                        //
                        // 这一档认的是**一族码**，不是一个码字：`MIXIN_TARGET_COVERAGE_UNPROVEN` 是同一个事实的
                        // 另一种写法（视野没覆盖到那个命名空间 ⇒ 类在不在判不了），只认 CLASS_UNRESOLVED 会让
                        // 它掉进下面的缺口分支，于是 coverage=COMPLETE 也被记成我们的债——归因由一个码字决定，
                        // 而不是由证据决定。
                        boolean absentClass = CLASS_ABSENCE_CODES.contains(innerCode);
                        // 畸形选择器（{@code "(I)V"}、"tick("、"tick()Vgarbage"）是**模组把字写坏了**，
                        // 与我们的索引完整度无关：宿主清单再全，那段文本也不构成 name+descriptor。
                        // 所以这一档不查 coverage——让 coverage 决定它的归因，会把「模组写错」记成「我们没看清」，
                        // 那正是「把我们的债算成模组的错」的反向版本，代价同样是最贵的那种。
                        boolean modAuthoredSelector = CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_MALFORMED.code()
                                .equals(innerCode);
                        InjectionTargetRegistry.ClassCoverage complete =
                                InjectionTargetRegistry.ClassCoverage.COMPLETE;
                        // 宿主形状差异：这个成员只存在于**补丁后的宿主**（Forge 追加在原版类上的那一层），
                        // 我们的宿主是原版加垫片。它与「成员名写错」在报表上一模一样，归因却相反，所以先判它：
                        // 判据在 inject/patch/ForgeVanillaPatchTable 里逐行带着「上游补丁段」与「原版没有它」两份证据。
                        java.util.Optional<dev.unimute.inject.patch.ForgeVanillaPatchTable.Entry> hostShape =
                                modAuthoredSelector
                                        ? java.util.Optional.empty()
                                        : forgeAddedMember(target);
                        // 第二条证据路：`ForgeVanillaPatchTable` 只收了我们逐行核过的那 19 条，
                        // 剩下的「补丁追加成员」在三来源 surface 表里是 `MEMBER_UNRESOLVED` 那一档
                        // （补丁面见过、说不出它从哪来）。那一档同样说明「这份成员只存在于补丁后的宿主」，
                        // 真值一样是宿主形状差异，不是模组写错——真实误杀：`@Accessor("openSound")`。
                        java.util.Optional<String> surfaceOnly =
                                modAuthoredSelector
                                        ? java.util.Optional.empty()
                                        : dev.unimute.preflight.host.PatchProvenance.shared()
                                                .unlabeledEvidence(target.targetClass(), target.member());
                        // 两条证据（逐行表 / 三来源 surface）任一命中就是宿主形状差异，**两条都命中更是**。
                        // 此前写成 `(表命中 && surface 空) || (表空 && surface 命中)`，把「两条都说它是补丁追加」
                        // 这一格漏掉了——那一格两条证据互相印证，本该是最硬的一档，却掉进了下面的「成员未解析」，
                        // 于是我们把最确凿的宿主形状差异记成了模组侧的缺口。合并成一个判据，四种组合都覆盖。
                        java.util.Optional<String> hostShapeWhy = hostShapeAbsentEvidence(hostShape, surfaceOnly);
                        if (hostShapeWhy.isPresent()) {
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_TARGET_HOST_SHAPE_ABSENT.code(),
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + hostShapeWhy.get()
                                            + "（→ MIXIN_TARGET_HOST_SHAPE_ABSENT，Attribution.LoaderInternal）",
                                    new Attribution.LoaderInternal(
                                            "mixin-preflight",
                                            "宿主形状差异：模组按补丁后的宿主编译，加载器的宿主缺那一层成员",
                                            true))));
                        } else if (modAuthoredSelector) {
                            // 具体码原样带出（MIXIN_TARGET_MEMBER_MALFORMED），不折成伞码：
                            // 折了之后报表按码聚合时看不到「模组把选择器写坏了」这一族，而它是模组缺陷里最常见的一种。
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    innerCode,
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "；覆盖度只作为依据印出来，不参与这一档的归因——"
                                            + "选择器文本本身不构成 name+descriptor，与索引完整度无关"
                                            + "（→ " + innerCode + "，Attribution.SingleModArtifact）",
                                    new Attribution.SingleModArtifact(
                                            mod.mod().id(),
                                            "Mixin 声明里的成员选择器必须是 name+descriptor",
                                            List.of(target.origin().path() + " " + target.origin().pointer(),
                                                    target.targetClass() + "#" + target.member())))));
                        } else if (absentClass && coverage != complete) {
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code(),
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "，判不了「本版本没有这个类」，举证责任在加载器侧，先记加载器缺陷"
                                            + "（→ MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT，"
                                            + "Attribution.LoaderInternal）",
                                    // reproducibleWithoutAnyMod=true：被破坏的不变量是「索引在该命名空间上的完整度」，
                                    // 它是建源本身的属性，与任何模组的语义无关——同一套建源、不放任何模组，也复现得出
                                    // 「我们说不了完整」这个状态。填 false 会让分类器把它降级成 ATTRIBUTION_UNPROVEN，
                                    // 这个码就永远产不出来（那就是「判据看起来在工作、其实从没分过类」）。
                                    new Attribution.LoaderInternal(
                                            "mixin-preflight",
                                            "不许缺席的注入目标（required=true 或 @Overwrite）缺失时，必须能证明加载器侧类表在该命名空间上完整",
                                            true))));
                        } else if (absentClass && coverage == complete) {
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_UNRESOLVED.code(),
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "，该命名空间的类索引完整，本版本确实没有这个类"
                                            + "（→ MIXIN_REQUIRED_TARGET_UNRESOLVED，Attribution.SingleModArtifact）",
                                    new Attribution.SingleModArtifact(
                                            mod.artifact().fileName(),
                                            "Mixin 配置里不许缺席的目标（required=true 或 @Overwrite）必须可从宿主解析",
                                            List.of(target.origin().path() + " " + target.origin().pointer(),
                                                    target.targetClass() + "#" + target.member())))));
                        } else if (CapabilityGapCodes.isCapabilityGap(innerCode)) {
                            // 内层码原样带出，**不再过一次视野闸**：这一档的全部码都已经定性为「我们没做到」，
                            // 归因本来就落在我们这边，再拿视野证据去降级只会把码改成 `*_NOT_PROVEN`——
                            // 拒绝理由于是从「我们解析不到这个成员」变成「我们证不了宿主里有没有它」，
                            // 而玩家与复核者要的是前者（具体目标 + 我们查了哪张表）。
                            // 视野证据仍原样印在理由里：它解释的是「凭什么判不到」，不是「算谁的」。
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    innerCode,
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "，与本码的归因无关（其余解析码一律记加载器侧缺口）",
                                    new Attribution.LoaderInternal(
                                            "mixin-preflight",
                                            "不许缺席的注入目标（required=true 或 @Overwrite）必须能被加载器的解析器解析",
                                            true))));
                        } else if (dev.unimute.failure.AttributionTable.of(innerCode, coverage == complete)
                                == dev.unimute.failure.AttributionTable.Debt.MOD_DEFECT) {
                            // 码本身已定性为模组缺陷（例如描述符换算成功后签名确实不存在）：
                            // 这一档必须原样带出具体码，不许折成 NOT_PROVEN_ABSENT——折进去会让
                            // 「模组写错了」看起来像「我们没看清」，而归因表已经给出了答案。
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    innerCode,
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "；具体解析码 " + innerCode
                                            + " 的归因是模组缺陷（AttributionTable），不是视野不足",
                                    new Attribution.SingleModArtifact(
                                            mod.mod().id(),
                                            "Mixin 注入目标必须能从宿主成员表解析",
                                            List.of(target.origin().path() + " " + target.origin().pointer(),
                                                    target.targetClass() + "#" + target.member())))));
                        } else if (coverage == complete) {
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_UNRESOLVED.code(),
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "，该命名空间的类索引完整，本版本确实没有这个类"
                                            + "（→ MIXIN_REQUIRED_TARGET_UNRESOLVED，Attribution.SingleModArtifact）",
                                    new Attribution.SingleModArtifact(
                                            mod.artifact().fileName(),
                                            "Mixin 配置里不许缺席的目标（required=true 或 @Overwrite）必须可从宿主解析",
                                            List.of(target.origin().path() + " " + target.origin().pointer(),
                                                    target.targetClass() + "#" + target.member())))));
                        } else {
                            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                                    CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code(),
                                    mod.mod().id(),
                                    unresolved.refusal().clause(),
                                    detail + "；" + evidence.describe()
                                            + "，判不了「本版本没有这个类」，举证责任在加载器侧，先记加载器缺陷"
                                            + "（→ MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT，"
                                            + "Attribution.LoaderInternal）",
                                    new Attribution.LoaderInternal(
                                            "mixin-preflight",
                                            "不许缺席的注入目标（required=true 或 @Overwrite）缺失时，必须能证明加载器侧类表在该命名空间上完整",
                                            false))));
                        }
                    } else {
                        optional.add(new OptionalMixinInapplicable(
                                mixinClass.className(),
                                target.targetClass() + "#" + target.member(),
                                mod.mod().id(),
                                target.origin(),
                                OPTIONAL_SKIP_STAGE_CONFIG + "；可选配置里的注入目标不在宿主："
                                        + unresolved.refusal().detail()
                                        + "（具体解析码 " + unresolved.refusal().code() + "）；"
                                        + registry.coverageEvidence(target.targetClass()).describe()
                                        + "；配置写了 required=false，按上游语义这条配置整体跳过，"
                                        + "模组其余部分照常加载——所以这不是拒绝，也不是加载器的缺口债，"
                                        + "但功能确实少了这一条，必须让玩家看见" + attribution));
                    }
                }
            }
        }
    }

    private List<LoadRefusal> detectConflicts(
            List<UmIr.Mod> mods, UmIr.Side hostSide, InjectionTargetRegistry registry,
            Map<String, List<SlotIdentity>> slots, PluginMixinGate.Verdicts verdicts) {
        Map<String, List<SlotClaim>> claims = buildPlan(mods, hostSide, slots, verdicts).bySlot();
        List<LoadRefusal> refusals = new ArrayList<>();
        for (Map.Entry<String, List<SlotClaim>> slot : new TreeMap<>(claims).entrySet()) {
            List<SlotClaim> exclusive = slot.getValue().stream()
                    .filter(claim -> EXCLUSIVE_STRATEGIES.contains(claim.strategy()))
                    .toList();
            // 先把「同一份主张」折掉（多命中展开时同一条声明会重复出现），剩下的才是真正互不相干的几条。
            List<SlotClaim> distinct = new ArrayList<>();
            Set<String> seenDeclarations = new TreeSet<>();
            for (SlotClaim claim : exclusive) {
                if (seenDeclarations.add(declarationKey(claim))) {
                    distinct.add(claim);
                }
            }
            if (distinct.size() < 2) {
                continue;
            }
            // 只认「顶格并列」：两个排他声明生效优先级不同时，高者生效、低者被顶掉（merge-layer 既有裁决，
            // InjectionMerge 记 displaced），不构成冲突；只有最高优先级上并列两家以上才真的无法按顺序叠加。
            int topPriority = distinct.stream().mapToInt(SlotClaim::priority).max().orElseThrow();
            List<SlotClaim> top = distinct.stream().filter(claim -> claim.priority() == topPriority).toList();
            if (top.size() < 2) {
                continue;
            }
            Set<String> contenders = new TreeSet<>();
            for (SlotClaim claim : top) {
                contenders.add(claim.modId());
            }
            if (contenders.size() == 1) {
                // 同一个制品里的两条排他声明打同一个槽：字节层的结局与两家撞车一样（后一条把前一条整段换掉），
                // 而在这里不判的话，`InjectionEngine` 只会给第二条记一行 OVERWRITE_TARGET_ALREADY_REPLACED
                // 然后继续走——第一条照常落地、第二条静默消失，制品被判成「部分生效」。
                // 归因是单制品（同一个 id 不能当最小冲突见证的两方），判据是「两处声明都在这一件里」。
                String only = contenders.iterator().next();
                if (!eachPassesAlone(List.of(only), mods, hostSide, registry, verdicts)) {
                    // 它自己单独就过不了预检：那条缺口已经在讲它了，这里不再叠一条同因的拒绝。
                    continue;
                }
                refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                        MIXIN_SLOT_EXCLUSIVE_CONFLICT,
                        only,
                        "CLS-001",
                        "插槽 " + slot.getKey() + " 被同一个制品的两条整段替换（OVERWRITE）同时占用："
                                + "@Overwrite 是把整个方法体换掉，后一条会把前一条的实现整段丢掉，"
                                + "同一件制品里这两条无法按顺序叠加。声明原文："
                                + declaredByOf(top, List.of(only))
                                + "；该制品单独存在时预检通过（每条声明各自都能落地，冲突只在两条同时在场时成立）",
                        new Attribution.SingleModArtifact(
                                only,
                                "同一宿主插槽在同一制品内只许有一条排他（@Overwrite）声明",
                                top.stream()
                                        .map(claim -> claim.origin().path() + " " + claim.origin().pointer())
                                        .toList()))));
                continue;
            }
            List<String> minimalSet = List.copyOf(contenders);
            if (!eachPassesAlone(minimalSet, mods, hostSide, registry, verdicts)) {
                continue;
            }
            Map<String, Boolean> singletonVerdicts = new LinkedHashMap<>();
            for (String modId : minimalSet) {
                singletonVerdicts.put(modId, true);
            }
            refusals.add(Refusals.refuse(new FailureClassifier.Draft(
                    MIXIN_SLOT_EXCLUSIVE_CONFLICT,
                    String.join(",", minimalSet),
                    "CLS-001",
                    "插槽 " + slot.getKey() + " 被 " + minimalSet + " 以整段替换（OVERWRITE）占用："
                            + "两家都要求把同一个方法体整段换掉，无法按顺序叠加——后一家会把前一家的实现整段丢掉"
                            + "（这与「改同一个方法」不同：@Inject/@Redirect 落在同一方法上是可以依次应用、"
                            + "逐家校验字节的常态）。声明原文：" + declaredByOf(top, minimalSet)
                            + "；每个模组单独存在时预检通过",
                    new Attribution.ConflictWitness(minimalSet, singletonVerdicts))));
        }
        return refusals;
    }

    /**
     * 冲突见证里并排贴出两家的声明原文：谁、在哪个 Mixin 类、声明位置是哪一格。
     *
     * <p>没有这一段，见证只剩两个模组 id——读的人不知道是哪个类、哪条声明撞上了，
     * 也就无法判断该由哪一家改。按模组 id 升序输出，同一输入两次运行逐字相同。
     */
    private static String declaredByOf(List<SlotClaim> exclusive, List<String> minimalSet) {
        List<String> parts = new ArrayList<>();
        for (String modId : minimalSet) {
            for (SlotClaim claim : exclusive) {
                if (claim.modId().equals(modId)) {
                    // annotation 一栏写的是**声明用的那条注解**（由策略决定：这一族今天只有 @Overwrite），
                    // 少了它读的人只知道「两条声明撞了」，不知道撞的是哪一种注入。
                    parts.add(modId + " declaredBy=" + claim.declaredBy()
                            + " annotation=" + annotationOf(claim.strategy())
                            + " origin=" + claim.origin().path() + claim.origin().pointer());
                }
            }
        }
        return String.join(" | ", parts);
    }

    /** 排他策略对应的注解原文。新增排他策略时必须在这里补一档，否则见证里会出现 {@code annotation=<null>} 这种半状态。 */
    private static String annotationOf(UmIr.InjectionStrategy strategy) {
        return switch (strategy) {
            case OVERWRITE -> "@Overwrite";
            default -> throw new IllegalStateException(
                    "排他策略 " + strategy + " 没有对应注解名：新增排他策略要同时更新见证文案");
        };
    }

    /** 一条声明的身份：同一条声明的多命中展开会重复出现，折重时按这三样判，不按模组 id 判。 */
    private static String declarationKey(SlotClaim claim) {
        return claim.modId() + "|" + claim.declaredBy() + "|" + claim.origin().path() + claim.origin().pointer();
    }

    /** 独立重算每个单元素子集：这是冲突见证成立的前提。 */
    private boolean eachPassesAlone(
            List<String> modIds,
            List<UmIr.Mod> mods,
            UmIr.Side hostSide,
            InjectionTargetRegistry registry,
            PluginMixinGate.Verdicts verdicts) {
        for (String modId : modIds) {
            List<UmIr.Mod> alone = mods.stream().filter(mod -> mod.mod().id().equals(modId)).toList();
            List<LoadRefusal> unresolved = new ArrayList<>();
            Map<String, List<SlotIdentity>> ownSlots = new LinkedHashMap<>();
            for (UmIr.Mod mod : alone) {
                collectUnresolvedTargets(
                        mod, hostSide, registry, unresolved, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                        ownSlots, verdicts);
            }
            if (!unresolved.isEmpty()) {
                return false;
            }
            Map<String, List<SlotClaim>> ownClaims = buildPlan(alone, hostSide, ownSlots, verdicts).bySlot();
            for (List<SlotClaim> slotClaims : ownClaims.values()) {
                Set<String> ownContenders = new TreeSet<>();
                for (SlotClaim claim : slotClaims) {
                    if (EXCLUSIVE_STRATEGIES.contains(claim.strategy())) {
                        ownContenders.add(claim.modId());
                    }
                }
                if (ownContenders.size() > 1) {
                    return false;
                }
            }
        }
        return true;
    }

    private Plan buildPlan(
            List<UmIr.Mod> mods,
            UmIr.Side hostSide,
            Map<String, List<SlotIdentity>> slots,
            PluginMixinGate.Verdicts verdicts) {
        return buildPlan(mods, List.of(), List.of(), List.of(), hostSide, slots, verdicts);
    }

    /**
     * 配置里 {@code plugin} 字段写的插件类名；没写返回 {@code null}。
     *
     * <p>判据用转换阶段留下的事实（{@link UmIr.MixinConfig#ignoredKeys()} 里那条
     * {@code mixinConfig.plugin (=类名) (条目)}），不在这里重新猜一次来源——两处各判一次迟早会分歧。
     */
    static String configPluginClass(UmIr.MixinConfig config) {
        // 判据只有一份（在 PluginMixinGate 里）：IR 字段优先、转换期事实兜底。这里只转发。
        return PluginMixinGate.pluginClassOf(config);
    }

    /**
     * 一份带 {@code plugin} 的配置里，**我们没拿到答案**的那些 mixin 折成一行「判不了」。
     *
     * <p>三个来源分开算，因为它们要分开修：
     * <ol>
     *   <li>这条路上没求值（没有任何决策）：全部 mixin 都算判不了，理由是 {@link PluginGatedMixin#UNEVALUATED}；</li>
     *   <li>插件不可用／抛出：决策存在，状态是 {@code UNDECIDABLE}，理由与码原样带出；</li>
     *   <li>插件答了（放行／否决）：不算判不了——它们由 {@code pluginDecisions} 承载，进或不进计划都有据。</li>
     * </ol>
     *
     * @param decisions 收集插件给出答案的那些决策（放行与否决），由调用方汇总进计划
     */
    private static PluginGatedMixin undecidedRow(
            UmIr.Mod mod,
            UmIr.MixinConfig config,
            String pluginClass,
            PluginMixinGate.Verdicts verdicts,
            List<PluginMixinGate.Decision> decisions) {
        List<PluginMixinGate.Decision> answered = config.mixins().stream()
                .map(mixin -> verdicts.of(mixin.className()))
                .flatMap(java.util.Optional::stream)
                .toList();
        decisions.addAll(answered);
        long undecidable = answered.stream()
                .filter(decision -> decision.state() == PluginMixinGate.State.UNDECIDABLE)
                .count();
        // 没求值的那条路上「一条决策都没有」，差额就是判不了的条数；求值过的配置里差额恒为 0，
        // 判不了的条数由状态给出。两个来源相加，不需要再分一次支。
        int undecided = config.mixins().size() - answered.size() + (int) undecidable;
        String detail = answered.stream()
                .filter(decision -> decision.state() == PluginMixinGate.State.UNDECIDABLE)
                .findFirst()
                .map(decision -> decision.code() + "：" + decision.reason())
                .orElse(PluginGatedMixin.UNEVALUATED);
        return new PluginGatedMixin(mod.mod().id(), config.configId(), pluginClass, undecided, detail);
    }

    private Plan buildPlan(
            List<UmIr.Mod> mods,
            List<OptionalMixinInapplicable> optional,
            List<SoftProbe> softProbes,
            List<SideInapplicable> sideSkipped,
            UmIr.Side hostSide,
            Map<String, List<SlotIdentity>> slots,
            PluginMixinGate.Verdicts verdicts) {
        Set<String> skipped = new TreeSet<>();
        for (OptionalMixinInapplicable entry : optional) {
            skipped.add(targetKey(entry.mixinClass(), entry.target(), entry.origin()));
        }
        // 探测也不能进静态计划：它的语义正是「这条注入不应用」。漏在这里会让计划说「要注入」、
        // 注入期说「零匹配放行」，两边对不上。键取 (模组, 目标)：SoftProbe 不持有 mixin 类名，
        // 而 (modId, 类#成员) 在同一件制品里足以唯一定位那条声明。
        Set<String> probeKeys = new TreeSet<>();
        for (SoftProbe probe : softProbes) {
            probeKeys.add(probe.modId() + '\u0000' + probe.target());
        }
        Map<String, List<SlotClaim>> bySlot = new TreeMap<>();
        // 同一条声明只占一格：跨父同名库（`NESTED_LIBRARY_UNISOLATED`，两件制品各带一份同名库）会在 IR 里
        // 出现两个同 modId、同名 mixin 类，逐份展开会把同一条注入计划记两次——trace 自检随即判「记重」并崩。
        // 身份键与 LoadTrace 的登记表键同一份拼法：插槽 | 模组 | 声明者 | 成员 | 策略 | 来源。
        Set<String> claimKeys = new TreeSet<>();
        List<PluginGatedMixin> pluginGated = new ArrayList<>();
        List<PluginMixinGate.Decision> pluginDecisions = new ArrayList<>();
        for (UmIr.Mod mod : mods) {
            for (UmIr.MixinConfig config : mod.mixins()) {
                // 「判不了」才记 UNKNOWN。此前这一档的判据是「配置里写了 plugin」——那是对答案的猜测，
                // 而插件其实被问过了（见 PluginMixinGate）。插件给出答案的那些 mixin 由 pluginDecisions
                // 逐条承载：放行的进计划、否决的不进，两边与装配期的注入集合一一对上。
                String pluginClass = configPluginClass(config);
                if (pluginClass != null) {
                    PluginGatedMixin undecided = undecidedRow(mod, config, pluginClass, verdicts, pluginDecisions);
                    if (undecided.mixins() > 0) {
                        pluginGated.add(undecided);
                    }
                }
                for (UmIr.MixinClass mixinClass : config.mixins()) {
                    if (verdicts.excluded(mixinClass.className())) {
                        continue;
                    }
                    if (!mixinClass.side().appliesTo(hostSide)) {
                        continue;
                    }
                    for (UmIr.InjectionTarget target : mixinClass.injectionTargets()) {
                        String key = targetKey(mixinClass.className(),
                                target.targetClass() + "#" + target.member(), target.origin());
                        if (skipped.contains(key) || probeKeys.contains(
                                mod.mod().id() + '\u0000' + target.targetClass() + "#" + target.member())) {
                            continue;
                        }
                        // 插槽键按**命中身份**记：两个模组一个写 mojmap、一个写 intermediary 时，只有翻到
                        // 同一套名字才可能撞在同一个键上——否则真实的 @Overwrite 冲突会静默漏判。
                        // 解析命中多条时这里展开成多条插槽，一条命中一档（取不到解析结果才退回声明原文那一档）。
                        List<SlotIdentity> identities = slots.get(key);
                        if (identities == null) {
                            HostTarget host = translated(mixinClass, target);
                            identities = List.of(new SlotIdentity(host.hostClass(), host.hostMember()));
                        }
                        for (SlotIdentity identity : identities) {
                            String slotKey = identity.hostClass() + "#" + identity.hostMember();
                            String claimKey = slotKey + '|' + mod.mod().id() + '|' + mixinClass.className()
                                    + '|' + identity.hostMember() + '|' + target.strategy() + '|'
                                    + target.origin().pointer();
                            if (!claimKeys.add(claimKey)) {
                                continue;
                            }
                            bySlot.computeIfAbsent(slotKey, ignored -> new ArrayList<>())
                                    .add(new SlotClaim(
                                            mod.mod().id(),
                                            identity.hostClass(),
                                            identity.hostMember(),
                                            target.strategy(),
                                            mod.side(),
                                            target.origin(),
                                            mixinClass.className(),
                                            mixinClass.effectivePriority(config, target.member())));
                        }
                    }
                }
            }
        }
        Map<String, List<SlotClaim>> sorted = new LinkedHashMap<>();
        for (Map.Entry<String, List<SlotClaim>> entry : bySlot.entrySet()) {
            List<SlotClaim> claims = new ArrayList<>(entry.getValue());
            claims.sort(Comparator.comparing(SlotClaim::modId)
                    .thenComparing(claim -> claim.strategy().name())
                    .thenComparing(claim -> claim.origin().pointer()));
            sorted.put(entry.getKey(), List.copyOf(claims));
        }
        List<OptionalMixinInapplicable> sortedOptional = new ArrayList<>(optional);
        sortedOptional.sort(Comparator.comparing(OptionalMixinInapplicable::mixinClass)
                .thenComparing(OptionalMixinInapplicable::target)
                .thenComparing(OptionalMixinInapplicable::declaredBy)
                .thenComparing(entry -> entry.origin().path())
                .thenComparing(entry -> entry.origin().pointer()));
        List<SideInapplicable> sortedSideSkipped = new ArrayList<>(sideSkipped);
        sortedSideSkipped.sort(Comparator.comparing(SideInapplicable::modId)
                .thenComparing(SideInapplicable::target)
                .thenComparing(entry -> entry.origin().path())
                .thenComparing(entry -> entry.origin().pointer()));
        List<PluginGatedMixin> sortedPluginGated = new ArrayList<>(pluginGated);
        sortedPluginGated.sort(Comparator.comparing(PluginGatedMixin::modId)
                .thenComparing(PluginGatedMixin::configId));
        List<PluginMixinGate.Decision> sortedDecisions = new ArrayList<>(pluginDecisions);
        sortedDecisions.sort(Comparator.comparing(PluginMixinGate.Decision::mixinClass)
                .thenComparing(PluginMixinGate.Decision::artifact)
                .thenComparing(PluginMixinGate.Decision::configId));
        List<SoftProbe> sortedProbes = new ArrayList<>(softProbes);
        sortedProbes.sort(Comparator.comparing(SoftProbe::modId)
                .thenComparing(SoftProbe::target)
                .thenComparing(probe -> probe.shape().name()));
        return new Plan(sorted, sortedOptional, sortedSideSkipped, sortedPluginGated, sortedDecisions, sortedProbes);
    }
}
