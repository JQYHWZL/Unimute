package net.minecraftforge.fml.loading;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.loading.FMLConfig}：加载器自己的配置文件
 * （{@code config/fml.toml}）的读取面。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * （{@code fmlloader/src/main/java/net/minecraftforge/fml/loading/FMLConfig.java}）。**只看行为，不抄代码**：
 * 这里记的是「每个配置项的键名与缺省值」这一层事实，代码按本仓风格另写。
 *
 * <p>为什么必须先拿对基准：我们手上有过一份 NeoForge 的 fork（{@code net.neoforged.fml.loading.FMLConfig}），
 * 它的常量集与 Forge 47.4.28 **不同**——多了 {@code DISABLE_CONFIG_WATCHER}/{@code DEBUG_OPENGL}/
 * {@code EARLY_LOADING_SCREEN_THEME}，少了 {@code EARLY_WINDOW_FBSCALE}/{@code EARLY_WINDOW_LOG_HELP_MSG}/
 * {@code EARLY_WINDOW_SHOW_CPU}/{@code EARLY_WINDOW_SKIP_GL_VERSIONS}/{@code EARLY_WINDOW_SQUIR}。
 * 拿 fork 当基准会出现「Forge 有这个键、我们给了别的缺省」。
 *
 * <h2>形态（2026-12-21 按上游 access 列对齐）</h2>
 *
 * <p>上游 {@code FMLConfig} 的配置表是**进程一份**的静态状态：基线里 8 个方法的 access 全含
 * {@code ACC_STATIC}（{@code defaultConfigPath}/{@code getBoolConfigValue}/{@code getConfigValue}/
 * {@code getIntConfigValue}/{@code getListConfigValue}/{@code load}/{@code updateConfig}，access=9），
 * 也就是 {@code FMLConfig.getIntConfigValue(...)} 这种静态调用。本类照此把 {@code values}/{@code loaded}
 * 与全部方法都改成静态——模组按上游形制链接，类里的状态在哪一格不影响它怎么调。
 *
 * <p>多实例语义：配置是全局单份（同一份 {@code fml.toml}），上游也没有「每实例一份配置」这回事，
 * 所以静态化不改变语义。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**；形状按基线 MEMBER 行（8 个方法 + 枚举 14 个常量）。
 *
 * <p><b>实现了</b>：四个静态 getter、{@link #updateConfig}、{@link #defaultConfigPath()}、
 * {@link #load()}（**真读一张表**：本仓不解析 {@code fml.toml}，所以表在初始化时就是 14 个缺省值；
 * 调 {@code load()} 不会变出文件里没有的值——这是事实，不是「加载完了但没生效」）。
 *
 * <p><b>没实现</b>：真正解析 {@code config/fml.toml}（要 TOML 解析与文件监视）。文件里写了别的值时，
 * 我们仍按缺省值答——**这一点写在这里**，不假装读过了。
 */
public class FMLConfig {

    /** 上游 14 个配置项：键名与缺省值取自 Forge 1.20.x 本体（见类注释的参考实现）。 */
    public enum ConfigValue {

        EARLY_WINDOW_CONTROL("earlyWindowControl", Boolean.TRUE),
        MAX_THREADS("maxThreads", -1),
        VERSION_CHECK("versionCheck", Boolean.TRUE),
        DEFAULT_CONFIG_PATH("defaultConfigPath", "defaultconfigs"),
        DISABLE_OPTIMIZED_DFU("disableOptimizedDFU", Boolean.TRUE),
        EARLY_WINDOW_PROVIDER("earlyWindowProvider", "fmlearlywindow"),
        EARLY_WINDOW_WIDTH("earlyWindowWidth", 854),
        EARLY_WINDOW_HEIGHT("earlyWindowHeight", 480),
        EARLY_WINDOW_FBSCALE("earlyWindowFBScale", 1),
        EARLY_WINDOW_MAXIMIZED("earlyWindowMaximized", Boolean.FALSE),
        EARLY_WINDOW_SKIP_GL_VERSIONS("earlyWindowSkipGLVersions", List.of()),
        EARLY_WINDOW_SQUIR("earlyWindowSquir", Boolean.FALSE),
        EARLY_WINDOW_SHOW_CPU("earlyWindowShowCPU", Boolean.FALSE),
        EARLY_WINDOW_LOG_HELP_MSG("earlyWindowLogHelpMessage", Boolean.TRUE);

        private final String entry;

        private final Object defaultValue;

        ConfigValue(String entry, Object defaultValue) {
            this.entry = entry;
            this.defaultValue = defaultValue;
        }

        public String entry() {
            return entry;
        }

        public Object defaultValue() {
            return defaultValue;
        }

        /** 上游 {@code updateValue(CommentedFileConfig, T)}：把值写进那张 TOML 表（按 {@code entry} 键）。 */
        public <T> void updateValue(com.electronwill.nightconfig.core.file.CommentedFileConfig configData, T value) {
            configData.set(this.entry, value);
        }
    }

    /** 上游的配置表是进程一份的静态状态（见类注释「形态」）。 */
    private static final Map<String, Object> VALUES = new LinkedHashMap<>();

    private static final boolean[] LOADED = {false};

    static {
        for (ConfigValue value : ConfigValue.values()) {
            VALUES.put(value.entry(), value.defaultValue());
        }
    }

    /**
     * 上游会在这里读 {@code config/fml.toml}。本仓不解析 TOML：**表保持缺省值**，
     * 并把「读过了」这一格置真——文件里的其它值我们答不出来，这一点写在类注释里。
     */
    public static void load() {
        LOADED[0] = true;
    }

    public static String getConfigValue(ConfigValue value) {
        return String.valueOf(raw(value));
    }

    public static boolean getBoolConfigValue(ConfigValue value) {
        Object raw = raw(value);
        if (!(raw instanceof Boolean)) {
            throw new IllegalStateException("配置项 " + value.entry() + " 的缺省值不是布尔（" + raw + "）");
        }
        return (Boolean) raw;
    }

    public static int getIntConfigValue(ConfigValue value) {
        Object raw = raw(value);
        if (!(raw instanceof Integer)) {
            throw new IllegalStateException("配置项 " + value.entry() + " 的缺省值不是整数（" + raw + "）");
        }
        return (Integer) raw;
    }

    @SuppressWarnings("unchecked")
    public static List<String> getListConfigValue(ConfigValue value) {
        Object raw = raw(value);
        if (!(raw instanceof List<?>)) {
            throw new IllegalStateException("配置项 " + value.entry() + " 的缺省值不是列表（" + raw + "）");
        }
        return (List<String>) raw;
    }

    /** 上游：改一个配置项的值（只改内存表；不写回文件——本仓没有配置文件写端）。 */
    public static void updateConfig(ConfigValue value, Object newValue) {
        if (value == null || newValue == null) {
            throw new IllegalArgumentException("配置项与值都要给：缺一件这次更新就没有意义");
        }
        VALUES.put(value.entry(), newValue);
    }

    /** 上游：缺省的配置目录名（服务端用）。 */
    public static String defaultConfigPath() {
        return getConfigValue(ConfigValue.DEFAULT_CONFIG_PATH);
    }

    /** 是否已经走过 {@code load()}（供宿主/用例分辨「缺省值」与「读过但没变」）。上游没有这一格。 */
    public static boolean loaded() {
        return LOADED[0];
    }

    private static Object raw(ConfigValue value) {
        if (value == null) {
            throw new IllegalArgumentException("配置项不得为空：空项无法查表");
        }
        return VALUES.get(value.entry());
    }
    // region generated by tools/shim-gen from net.minecraftforge:fmlloader:1.20.1-47.4.28 sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414；不要手改，改请改生成器
    public FMLConfig() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.FMLConfig#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
