package dev.unimute.host.early;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

/**
 * Mixin 配置插件的执行点：把上游「配置里声明了 {@code plugin} 就由它逐类决定用不用」这件事，
 * 从「我们不执行插件、整份不应用」变成「问它、按它的答案做」。
 *
 * <p><b>Provenance</b>：{@code mixin@0.8.5 org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin}
 * （MIT）。本类只用到该接口的 {@code onLoad(String)} 与 {@code shouldApplyMixin(String,String)} 两个成员，
 * 接口本体由我们自己的垫片提供（{@code src/main/java/org/spongepowered/asm/mixin/extensibility/}）。
 * <b>上游调用点未取到源码</b>（Mixin 未随仓克隆，只有 0.8.5/0.8.7 的字节码），所以下面每一条行为都按
 * 接口契约实现，并在报告里标「未取到」而不假装对过源码行号。
 *
 * <h2>时序</h2>
 * 上游在<b>配置初始化时</b>建插件实例并调一次 {@code onLoad(配置名)}，之后每对「(目标类, mixin 类)」
 * 应用前问一次 {@code shouldApplyMixin}。这里的位置同样是「装配期、注入之前」：
 * 插件要判的东西（某个模组在不在、某个目标类在不在）在那一刻已经全部就位，而字节还没被改写。
 *
 * <h2>失败怎么处理</h2>
 * <ul>
 *   <li>类找不到 / 不是 {@code IMixinConfigPlugin} / 构造抛出 → {@link #UNRESOLVED}，
 *       调用方按「判不了」处理：默认宽容（全开）并留一行，{@code --strict} 下不应用；</li>
 *   <li>{@code onLoad} / {@code shouldApplyMixin} 抛出 → {@link #THREW}，同一处置。
 *       上游此时是硬失败；我们不把模组的插件缺陷升成整次启动失败（口径：模组级失败只停它自己），
 *       但必须让人看见——否则「插件把一半 mixin 关了」与「我们没执行插件」在日志里长得一样。</li>
 * </ul>
 *
 * <h2>类加载器</h2>
 * 插件类在制品自己的 jar 里，用「制品 jar + 我们这一侧的垫片（父加载器）」打开：
 * 插件要能看见 {@code org.spongepowered.asm.mixin.extensibility}、{@code net.fabricmc.loader.api.FabricLoader}、
 * {@code net.minecraftforge.fml.loading.LoadingModList} 这些我们作答的垫片，而这些只在父加载器里。
 * 用完即关：插件实例的生命周期就是这一次装配，不留给运行期（否则它会在游戏里被第二次加载出另一份）。
 */
public final class MixinPluginHost implements AutoCloseable {

    /** 插件类取不到 / 建不起来：这是制品与我们的垫片面之间的问题，不是模组逻辑错。 */
    public static final String UNRESOLVED = "MIXIN_PLUGIN_UNRESOLVED";

    /** 插件自己抛出：模组缺陷，按模组级失败记录，不升成整次启动失败。 */
    public static final String THREW = "MIXIN_PLUGIN_THREW";

    /**
     * 同一份配置里插件只否决了一部分目标：我们的注入单位是整类，做不到「按目标拆」，于是整条不应用。
     *
     * <p>码串只有一处定义：{@link dev.unimute.failure.CapabilityGapCodes.Code#MIXIN_PLUGIN_TARGET_VETO_PARTIAL}。
     * 这里写第二份字面量的话，改名只改一处就会漂移——产出点抛的码变成「未登记码」，报表里那条真实的
     * 「少做了一次注入」会静默落进「其它」。
     */
    public static final String PARTIAL_TARGET_VETO =
            dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_PLUGIN_TARGET_VETO_PARTIAL.code();

    /** 本次装配里「插件说可以、因而真的进了注入」的 mixin 类名（点分与斜杠两种写法都收）。 */
    private static final Set<String> APPLIED = new LinkedHashSet<>();

    /** 本次装配的记录行（每份配置一行 + 每条否决一行）：由装配层统一印，不散在几个流里。 */
    private static final List<String> LINES = new ArrayList<>();

    /**
     * 「没有门」的那一个插件实例：插件取不到时用它顶上。
     *
     * <p>为什么是实例而不是 {@code null}：{@code null} 会让每个方法都长出一个「为 null 时返回默认值」的
     * 静默分支，而那些分支正是「我们判不了」被吞掉的地方。用它顶上以后，{}「判不了」这件事只剩一个出口：
     * {@link #failureCode()}，调用方必须读它。
     */
    private static final IMixinConfigPlugin LENIENT = new IMixinConfigPlugin() {
        @Override
        public void onLoad(String mixinPackage) {}

        @Override
        public String getRefMapperConfig() {
            return null;
        }

        @Override
        public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
            return true;
        }

        @Override
        public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

        @Override
        public List<String> getMixins() {
            return List.of();
        }

        @Override
        public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {}

        @Override
        public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {}
    };

    private final String artifact;
    private final String pluginClass;
    private final IMixinConfigPlugin plugin;
    private final URLClassLoader loader;
    private String failureCode;
    private String failureDetail;
    private int asked;
    private int vetoed;
    /** 是否已经问过「被裁掉的插件通道」（幂等，问一次就够）。 */
    private boolean channelsProbed;
    /** 插件用到了我们不执行的通道时的一句覆盖说明；{@code null} 表示没有用到。 */
    private String truncatedNote;

    private MixinPluginHost(
            String artifact,
            String pluginClass,
            IMixinConfigPlugin plugin,
            URLClassLoader loader,
            String failureCode,
            String failureDetail) {
        this.artifact = artifact;
        this.pluginClass = pluginClass;
        this.plugin = plugin;
        this.loader = loader;
        this.failureCode = failureCode;
        this.failureDetail = failureDetail;
    }

    /**
     * 打开一份配置声明的插件。**不抛**：取不到就把原因记在实例上，由调用方决定宽容还是严格。
     *
     * @param jar             插件类所在的制品
     * @param artifact        制品名（记录表里点名用）
     * @param pluginClassName 配置里 {@code plugin} 的值
     */
    public static MixinPluginHost open(Path jar, String artifact, String pluginClassName) {
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(artifact, "artifact");
        Objects.requireNonNull(pluginClassName, "pluginClassName");
        URLClassLoader loader = null;
        try {
            loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, MixinPluginHost.class.getClassLoader());
            Class<?> loaded = Class.forName(pluginClassName, true, loader);
            if (!IMixinConfigPlugin.class.isAssignableFrom(loaded)) {
                return new MixinPluginHost(artifact, pluginClassName, LENIENT, loader, UNRESOLVED,
                        "插件类 " + pluginClassName + " 没有实现 " + IMixinConfigPlugin.class.getName()
                                + "（它实现的是：" + String.join(",", interfaceNames(loaded)) + "）");
            }
            IMixinConfigPlugin instance = (IMixinConfigPlugin) loaded.getDeclaredConstructor().newInstance();
            return new MixinPluginHost(artifact, pluginClassName, instance, loader, null, null);
        } catch (Throwable unusable) {
            if (loader != null) {
                closeQuietly(loader);
            }
            return reportDefect(artifact, pluginClassName, unusable);
        }
    }

    /**
     * 「连制品都拿不到」的那一档：与 {@link #open} 同一个失败形态，只是原因在更前面。
     *
     * <p>单独给一个工厂而不是让调用方传 {@code null}：{@code null} 在这里会被读成「没有插件」，
     * 而那正好是最容易被静默放行的一种情况。
     */
    public static MixinPluginHost openMissing(String artifact, String pluginClassName, String detail) {
        return new MixinPluginHost(artifact, pluginClassName, LENIENT, null, UNRESOLVED, detail);
    }

    /**
     * 插件建起来了吗。
     *
     * <p>判据是「有没有失败码」，不是「字段是不是 null」：失败时字段被 {@link #LENIENT} 顶上，
     * 于是「没有门」这件事只有 {@link #failureCode()} 一个出口。
     */
    public boolean available() {
        return failureCode == null;
    }

    /** 建不起来时的码（{@link #UNRESOLVED} 或 {@link #THREW}）；可用时为 {@code null}。 */
    public String failureCode() {
        return failureCode;
    }

    /** 建不起来时的证据：类名、缺什么、异常首句。 */
    public String failureDetail() {
        return failureDetail;
    }

    public String artifact() {
        return artifact;
    }

    public String pluginClass() {
        return pluginClass;
    }

    /**
     * 一次配置初始化：上游在配置被读进来时调一次 {@code onLoad(配置名)}。
     *
     * @return 调成功了返回 {@code true}；插件不可用或抛出返回 {@code false}（调用方按失败处置）
     */
    public boolean onLoad(String configName) {
        if (!available()) {
            // 插件不可用（取不到 / 建不起来）：这个「门」根本不存在，{@code onLoad} 不许答「成功」。
            // 此前不可用时走 {@link #LENIENT} 的空 {@code onLoad} 返回 true，与这里 javadoc 写的约定相反——
            // 今天两条调用点都先判 {@link #available()} 所以没炸，但约定是写给下一个调用方的：
            // 只读返回值的调用方会把「没有插件」读成「插件同意了」，于是该当场拒绝的配置被静默放行。
            return false;
        }
        try {
            plugin.onLoad(configName);
            return true;
        } catch (Throwable thrown) {
            reportDefect("onLoad(" + configName + ")", thrown);
            return false;
        }
    }

    /**
     * 插件用到了我们「只问了两个问题」（{@code onLoad} / {@code shouldApplyMixin}）之外、尚未接线的通道时，
     * 返回一句覆盖说明；没有用到时返回空。
     *
     * <p><b>为什么要问、为什么必须留痕</b>：{@code getMixins()} 是上游「插件追加 mixin 类」的通道——
     * 不调它，那批追加类整条消失，而日志里干干净净，读者分不清「插件没追加」与「我们没问」。
     * {@code getRefMapperConfig()} 是 refmap 覆盖通道，{@code preApply}/{@code postApply} 是应用前后的回调。
     * 我们不执行这些通道是能力缺口（我们的债，不是插件的问题），所以这里只问、不执行，并把覆盖面写成一句话，
     * 由装配层记成一条带码缺口。
     *
     * <p>幂等：只探一次。插件不可用时返回空（那条「门根本不存在」由 {@link #failureCode()} 单独说）。
     */
    public java.util.Optional<String> unsupportedChannelNote() {
        if (!channelsProbed) {
            channelsProbed = true;
            if (available()) {
                truncatedNote = describeTruncatedChannels();
            }
        }
        return java.util.Optional.ofNullable(truncatedNote);
    }

    private String describeTruncatedChannels() {
        StringBuilder note = new StringBuilder();
        try {
            String refmap = plugin.getRefMapperConfig();
            if (refmap != null && !refmap.isBlank()) {
                note.append("插件 getRefMapperConfig() 返回 ").append(refmap)
                        .append("，加载器忽略这份 refmap 覆盖（仍按配置名推约定文件）；");
            }
            List<String> extra = plugin.getMixins();
            if (extra != null && !extra.isEmpty()) {
                note.append("插件 getMixins() 追加了 ").append(extra.size()).append(" 条 mixin 类（")
                        .append(String.join(",", extra))
                        .append("），加载器只执行了 onLoad/shouldApplyMixin、不应用这些追加类，整条通道消失；");
            }
        } catch (Throwable thrown) {
            // 插件自己的取值方法抛出：按插件缺陷记（模组级），不升成整次启动失败。
            reportDefect("getMixins/getRefMapperConfig", thrown);
            return null;
        }
        if (note.length() == 0) {
            return null;
        }
        return note + "preApply/postApply 两个回调也未接线——这是「执行了插件但只问了两个问题」的覆盖缺口，"
                + "是加载器没做到，不是插件的问题";
    }

    /**
     * 「这条 mixin 要不要落到这个目标类上」。
     *
     * <p>插件不可用或抛出时返回 {@code true}：上游的语义是「没有插件就没有门」，所以宽容方向是「应用」；
     * 而「我们判不了」这件事由 {@link #failureCode()} 单独说出来，不靠一个静默的 {@code true} 表达。
     *
     * @param targetClassName 目标类的点分名（与 mixin 声明里那个同形）
     * @param mixinClassName  mixin 自己的点分名
     */
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        asked++;
        try {
            boolean apply = plugin.shouldApplyMixin(targetClassName, mixinClassName);
            if (!apply) {
                vetoed++;
            }
            return apply;
        } catch (Throwable thrown) {
            reportDefect("shouldApplyMixin(" + targetClassName + ", " + mixinClassName + ")", thrown);
            return true;
        }
    }

    private void reportDefect(String where, Throwable thrown) {
        StringBuilder detail = new StringBuilder("插件 ").append(pluginClass).append('@').append(artifact)
                .append(" 在 ").append(where).append(" 抛出 ")
                .append(thrown.getClass().getName())
                .append(thrown.getMessage() == null ? "" : ": " + thrown.getMessage());
        StackTraceElement[] frames = thrown.getStackTrace();
        for (int i = 0; i < Math.min(2, frames.length); i++) {
            detail.append(" | at ").append(frames[i]);
        }
        if (!THREW.equals(failureCode)) {
            failureCode = THREW;
            failureDetail = detail.toString();
        }
    }

    /** 一行记录：这份配置的插件叫什么、问了几次、否决了几条。 */
    public String evidenceLine(String configId) {
        return "mixin-plugin config=" + configId + " plugin=" + pluginClass + " artifact=" + artifact
                + " state=" + (available() ? "READY" : "UNAVAILABLE")
                + " asked=" + asked + " vetoed=" + vetoed
                + " code=" + (failureCode == null ? "-" : failureCode);
    }

    @Override
    public void close() {
        // 连制品都没打开的那一档（{@link #openMissing}）没有加载器可关：这里只处理「有加载器」的情形，
        // 不是静默退出——关不掉的那一路由 {@link #closeQuietly} 记录。
        if (loader != null) {
            closeQuietly(loader);
        }
    }

    // ------------------------------------------------------------------ 本次装配的静态证据

    /** 装配开始时清空：证据属于这一次启动，跨启动不许串。 */
    public static void resetEvidence() {
        APPLIED.clear();
        LINES.clear();
    }

    /** 记一行记录（每份配置一行 + 每条否决一行）。 */
    public static void noteLine(String line) {
        LINES.add(Objects.requireNonNull(line, "line"));
    }

    /** 本次装配的记录行，顺序即发生顺序。 */
    public static List<String> evidenceLines() {
        return List.copyOf(LINES);
    }

    /** 记下「插件说可以、且真的进了注入」的 mixin：摘要据此不再把它写成「按条件适用跳过」。 */
    public static void noteApplied(String mixinClassName) {
        Objects.requireNonNull(mixinClassName, "mixinClassName");
        APPLIED.add(mixinClassName);
        APPLIED.add(mixinClassName.replace('.', '/'));
    }

    /** 本次装配里因插件放行而应用的 mixin（两种写法都在集合里）。 */
    public static Set<String> appliedMixins() {
        return Set.copyOf(APPLIED);
    }

    private static List<String> interfaceNames(Class<?> type) {
        List<String> names = new ArrayList<>();
        for (Class<?> candidate : type.getInterfaces()) {
            names.add(candidate.getName());
        }
        return names;
    }

    private static void closeQuietly(URLClassLoader loader) {
        try {
            loader.close();
        } catch (IOException unclosable) {
            reportDefect(artifactOf(loader), "close", unclosable);
        }
    }

    /** 加载器关不上时点名用：路径里最后一段就是制品文件名。 */
    private static String artifactOf(URLClassLoader loader) {
        URL[] urls = loader.getURLs();
        return urls.length == 0 ? "-" : urls[0].getPath();
    }

    /**
     * 失败汇：把「取不到 / 建不起来 / 关不掉」折成一个带码的实例（唯一的失败汇，SC008）。
     */
    private static MixinPluginHost reportDefect(String artifact, String pluginClassName, Throwable unusable) {
        return new MixinPluginHost(artifact, pluginClassName, null, null, UNRESOLVED,
                "插件类 " + pluginClassName + " 取不到或建不起来：" + unusable.getClass().getName()
                        + (unusable.getMessage() == null ? "" : ": " + unusable.getMessage()));
    }
}
