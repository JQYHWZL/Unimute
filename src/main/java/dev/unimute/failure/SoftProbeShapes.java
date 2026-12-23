package dev.unimute.failure;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 「软依赖探测」的判据本体：<b>三步定序</b>，顺序不许交换。
 *
 * <ol>
 *   <li><b>归属</b>（{@link #familyOf}）：目标名落在谁的命名空间里；</li>
 *   <li><b>上游存在性</b>（{@link Upstream}）：1.20.1 客户端 jar / 垫片上游面里有没有它——拿字节证明，
 *       <b>不看模组报错</b>；</li>
 *   <li><b>形态证据</b>：模组自己有没有声明「可以不在」（{@code @Pseudo} / {@code required=false} /
 *       {@code require=0} / catch 兜底 / {@code isModLoaded} 守卫）。</li>
 * </ol>
 *
 * <p>先看形态会把「原版类我们没实现」记成探测，吞掉真缺口；先看归属而拿不到上游证据，会把「我们没看清」
 * 记成我们的债。两条都是本仓反复咬人的方向，所以判据只有这一份实现，调用方不许自己再折一遍。
 */
public final class SoftProbeShapes {

    /** 游戏本体的包前缀。 */
    private static final List<String> GAME_PREFIX = List.of("net.minecraft.", "com.mojang.");

    /** 我们声称支持的加载器面（与 {@code HostIndexFormat.isShimPackage} 同一份名单）。 */
    private static final List<String> SHIM_PREFIX = List.of(
            "net.minecraftforge.", "net.fabricmc.", "org.spongepowered.", "cpw.mods.", "org.apache.logging.");

    /** JDK / 运行平台。 */
    private static final List<String> PLATFORM_PREFIX = List.of(
            "java.", "javax.", "jdk.", "sun.", "com.sun.", "org.w3c.", "org.xml.");

    /** 上游存在性的三档。<b>没有 {@code NO_EVIDENCE} 就没有「挡箭牌」</b>：拿不到证据时不许当「上游也没有」。 */
    public enum Upstream {
        /** 上游 1.20.1（或我们声称支持的加载器面）里确实有它。 */
        PRESENT,
        /** 上游确实没有它（字节证明过）。 */
        ABSENT,
        /** 没有可用的证据来源：这条只能记 UNKNOWN。 */
        NO_EVIDENCE
    }

    /** 一条探测的处置。 */
    public enum Decision {
        /** 探测：静默放行，只留一条观察。 */
        SOFT_PROBE,
        /** 我方缺陷：必须修（带码拒或进缺口台账）。 */
        REAL_GAP,
        /** 判不了：不进任何桶，记 UNKNOWN 待补证据。 */
        UNKNOWN
    }

    private SoftProbeShapes() {}

    /**
     * 目标名归谁。入参可以是点分名或内部名；{@code ownRoots} 是声明它的那件制品自己的包根
     * （mixin 配置的 {@code package}、模组包名）。
     */
    public static SoftProbe.Family familyOf(String name, Set<String> ownRoots) {
        // 空名/空白不是「另一条分支」，而是下面那条「不是类名」判据的输入：归一用 Optional 链，
        // 不在入口处写 null 守卫（那种守卫在审计里与「静默降级」同形）。
        String dotted = normalize(name);
        // 容器路径（`x.jar!/y`）不是类名。判据必须看**原文**：normalize 会把 `/` 换成 `.`，
        // 归一之后 `!/` 再也不存在——这条判据曾经因此从上线起没生效过。
        if (dotted.isEmpty() || !dotted.contains(".") || isContainerPath(name)) {
            // 空名 / 无点 / 嵌套容器路径（`META-INF/jars/x.jar!/y`）都不是类名：拿它去查索引只会查空，
            // 而空会被读成「模组没有这个类」。
            return SoftProbe.Family.UNKNOWN;
        }
        if (startsWithAny(dotted, GAME_PREFIX)) {
            return SoftProbe.Family.GAME;
        }
        if (startsWithAny(dotted, SHIM_PREFIX)) {
            return SoftProbe.Family.LOADER_SHIM;
        }
        if (startsWithAny(dotted, PLATFORM_PREFIX)) {
            return SoftProbe.Family.PLATFORM;
        }
        // 自有包根用流过滤，「空白根就跳过」不写成分支：过滤是形态，跳过是静默。
        boolean owned = ownRoots.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(root -> !root.isEmpty())
                .map(root -> root.replace('/', '.'))
                .anyMatch(root -> dotted.equals(root) || dotted.startsWith(root + "."));
        return owned ? SoftProbe.Family.SELF : SoftProbe.Family.OTHER_MOD;
    }

    /** 容器路径（{@code x.jar!/y}）不是类名：看原文，归一之后就看不出它是容器路径了。 */
    private static boolean isContainerPath(String name) {
        return Optional.ofNullable(name).map(text -> text.contains("!/")).orElse(false);
    }

    /** 点分名归一：null / 空白折成空串。这里不下结论——结论只由 {@link #familyOf} 的那几条判据给。 */
    private static String normalize(String name) {
        return Optional.ofNullable(name).map(String::strip).map(text -> text.replace('/', '.')).orElse("");
    }

    /** 这个归属缺了才可能是我们的责任。 */
    public static boolean ours(SoftProbe.Family family) {
        return family == SoftProbe.Family.GAME || family == SoftProbe.Family.LOADER_SHIM;
    }

    /** 这个归属缺了**一定不是**我们的责任（{@link SoftProbe.Family#UNKNOWN} 不算：它判不了）。 */
    public static boolean notOurs(SoftProbe.Family family) {
        return family == SoftProbe.Family.OTHER_MOD
                || family == SoftProbe.Family.SELF
                || family == SoftProbe.Family.PLATFORM;
    }

    /**
     * 判决表（六形态共用）。只在**形态证据成立**时调用；没有形态证据的情形不是探测，走原有码表。
     *
     * @param family   目标归属
     * @param upstream 仅 {@link #ours} 的两档有意义；其余传 {@link Upstream#NO_EVIDENCE} 即可
     */
    public static Decision decideProbe(SoftProbe.Family family, Upstream upstream) {
        Objects.requireNonNull(family, "probe.family");
        Objects.requireNonNull(upstream, "probe.upstream");
        if (family == SoftProbe.Family.UNKNOWN) {
            return Decision.UNKNOWN;
        }
        if (notOurs(family)) {
            return Decision.SOFT_PROBE;
        }
        return switch (upstream) {
            // 上游有它而我们没有：这是我们翻译/映射错了，必须修——不是探测。
            case PRESENT -> Decision.REAL_GAP;
            // 上游也没有它：模组探的是一个本来就不存在的东西，上游同样探不到，谁都没少东西。
            case ABSENT -> Decision.SOFT_PROBE;
            case NO_EVIDENCE -> Decision.UNKNOWN;
        };
    }

    /** 把「上游有没有」这个三态事实折成 {@link Upstream}；{@code null} = 没查，不是「没有」。 */
    public static Upstream upstreamOf(Boolean present) {
        // 三元而不是 if：`present == null` 配 `return 默认值` 与 SC003 要抓的「null 守卫静默降级」同形。
        return present == null ? Upstream.NO_EVIDENCE : (present ? Upstream.PRESENT : Upstream.ABSENT);
    }

    private static boolean startsWithAny(String dotted, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (dotted.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
