package dev.unimute.failure;

import java.util.Objects;

/**
 * 一条「软依赖探测」观察：模组在问「某个外部东西在不在」，而它自己已经声明了可以不在。
 *
 * <h2>为什么它必须是第四族记录，而不是缺口/拒绝/记录码</h2>
 *
 * <ul>
 *   <li>{@link Refusals}／{@link CapabilityGap} 是「我们欠的东西」：一条下来就进债务统计、把制品推成
 *       {@code PARTIALLY_EFFECTIVE}。探测恰恰相反——{@code @Pseudo} 指向一个没装的模组、{@code require=0}
 *       零匹配被上游容许，这些情形<b>上游同样什么也不做</b>，我们并没有少做任何事。记成债就是假缺口。</li>
 *   <li>{@link LedgerCodes} 是「一条注入计划没按原样执行的原因」，它进「本次放弃了什么」。探测同样不属于那一栏：
 *       它没有放弃任何东西，把它列进去会让玩家以为少了功能。</li>
 * </ul>
 *
 * <p>所以它是独立的一族：只出现在日志（一条一行，{@code grep SOFT_PROBE} 能捞全）、报告的
 * {@code soft_probe=<n>} 列、以及转换期的可选诊断里；<b>不进</b> {@code gaps}、{@code refused}、
 * {@code abandonedLines()}，也不参与任何通过率口径。
 *
 * <h2>构造即校验</h2>
 *
 * <p>形状、归属、模组、目标、证据五样缺一样就不是可复核的观察，直接抛。理由长度与
 * {@link CapabilityGap} 同一口子（≥ 8 字）：「因为探测失败」这种话等于没说。
 *
 * @param shape    识别出的形态（{@link Shape}）；认不出时用 {@link Shape#UNRECOGNIZED} 并在证据里写为什么
 * @param family   目标归属（{@link Family}）：决定「这一条算谁的」
 * @param modId    声明探测的模组
 * @param artifact 制品文件名
 * @param where    制品内来源位置（路径 + 指针），取不到时留空
 * @param target   被探测的目标（{@code 类#成员} 或类名）
 * @param evidence 凭什么当成探测、以及缺的是谁的证据
 */
public record SoftProbe(
        Shape shape, Family family, String modId, String artifact, String where, String target, String evidence) {

    /**
     * 记录码：日志行前缀。字面量只在 {@link ObservationCodes#SOFT_PROBE} 一处定义，这里引用它——
     * 两处各写一次字面量，{@code CodeTableUniquenessTest} 会当场判重复定义。
     */
    public static final String CODE = ObservationCodes.SOFT_PROBE;

    /** 证据最小长度：与 {@link CapabilityGap} 的「缺口理由不得空泛」同一条口径。 */
    private static final int MIN_EVIDENCE_LENGTH = 8;

    /**
     * 六种可识别形态 + 一格「认不出来」。
     *
     * <p>{@link #UNRECOGNIZED} 必须存在：拼接出来的类名、第三方注入点、读不出来的常量池都落在这一格。
     * 把它折进最近的形态，等于替模组作证「这里允许缺席」——那是把真缺口洗成探测。
     */
    public enum Shape {
        /** {@code @Mixin(targets = "othermod.…", remap = false)} + 类级 {@code @Pseudo}：目标类不在就整条不应用。 */
        MIXIN_PSEUDO_TARGET_ABSENT,
        /** 配置级 {@code "required": false}：目标缺席时这份配置整体跳过（上游语义）。 */
        MIXIN_CONFIG_NOT_REQUIRED,
        /** 带 {@code MixinConfigPlugin} 的配置、插件答「不适用」：上游本来就不会应用它。 */
        MIXIN_PLUGIN_INAPPLICABLE,
        /** 注解级 {@code @Inject(require = 0)}（或不写 {@code require}、配置 {@code defaultRequire=0}）零匹配。 */
        ANNOTATION_REQUIRE_ZERO_NO_MATCH,
        /** {@code Class.forName("othermod.…")} 包在 catch 里。 */
        REFLECT_GUARDED_CLASS_FOR_NAME,
        /** {@code getMethod/getDeclaredMethod/getDeclaredField} 包在 catch 里。 */
        REFLECT_GUARDED_MEMBER_LOOKUP,
        /** {@code isModLoaded} 一类「装没装」守卫之后的第三方引用。 */
        MOD_LOADED_GUARD,
        /** 元数据里的软依赖声明（{@code recommends}/{@code suggests}/{@code mandatory=false}/{@code type=optional}）。 */
        MOD_METADATA_SOFT_DEPENDENCY,
        /** 认不出来：证据里写清缺哪一样，按 UNKNOWN 处理，不记债。 */
        UNRECOGNIZED
    }

    /**
     * 目标落在谁的命名空间里。这一格决定「谁欠谁」：只有 {@link #GAME} 与 {@link #LOADER_SHIM} 缺了才可能是我们的问题。
     */
    public enum Family {
        /** {@code net.minecraft.**}、{@code com.mojang.**}：游戏本体。 */
        GAME,
        /** 我们声称支持的加载器面（垫片包）：缺了我们负责。 */
        LOADER_SHIM,
        /** 另一个模组的包：缺了就是「没装」，不是我们的债。 */
        OTHER_MOD,
        /** 声明它的那件制品自己的包：API/实现分家时的自探。 */
        SELF,
        /** JDK / 运行平台：版本探测。 */
        PLATFORM,
        /** 判不出（空名、无点、容器路径、拼接字面量、常量池读不出来）。 */
        UNKNOWN
    }

    public SoftProbe {
        Objects.requireNonNull(shape, "probe.shape");
        Objects.requireNonNull(family, "probe.family");
        modId = requireText(modId, "probe.modId");
        artifact = requireText(artifact, "probe.artifact");
        where = where == null ? "" : where.strip();
        target = requireText(target, "probe.target");
        evidence = requireText(evidence, "probe.evidence");
        if (evidence.length() < MIN_EVIDENCE_LENGTH) {
            throw new IllegalArgumentException("探测证据过短，属于空泛理由（需 ≥ " + MIN_EVIDENCE_LENGTH + " 字）: " + evidence);
        }
    }

    /** 日志行：一条探测一行，字段齐全才能复核（少了 family 就读不出「算谁的」）。 */
    public String line() {
        return CODE + " absent shape=" + shape + " family=" + family + " mod=" + modId
                + " target=" + target + " artifact=" + artifact
                + " where=" + (where.isEmpty() ? "-" : where) + " evidence=" + evidence;
    }

    /** 「别的模组没装」：最常见的一档，摘要里单独点名。 */
    public boolean otherModAbsent() {
        return family == Family.OTHER_MOD;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("探测记录字段不得为空: " + field);
        }
        return value;
    }
}
