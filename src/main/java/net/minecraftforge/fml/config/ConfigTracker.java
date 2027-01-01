package net.minecraftforge.fml.config;

import dev.unimute.failure.Refusals;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 上游 fmlcore 1.20.1-47.4.28 的 {@code ConfigTracker}（{@code javap -p -c} 原文逐条对齐）：
 * <pre>
 * public class ConfigTracker
 *   public static final ConfigTracker INSTANCE;
 *   void trackConfig(ModConfig);
 *   public void loadConfigs(ModConfig$Type, java.nio.file.Path);
 *   public void unloadConfigs(ModConfig$Type, java.nio.file.Path);
 *   public void loadDefaultServerConfigs();
 *   public java.lang.String getConfigFileName(java.lang.String, ModConfig$Type);
 *   public java.util.Map&lt;ModConfig$Type, java.util.Set&lt;ModConfig&gt;&gt; configSets();
 *   public java.util.concurrent.ConcurrentHashMap&lt;java.lang.String, ModConfig&gt; fileMap();
 * </pre>
 *
 * <p><b>全部实现</b>（不再是「记账一半、落盘一半」）：{@link #loadConfigs} 按上游的
 * <em>reader → setConfigData → fireEvent(Loading) → save</em> 四步把盘上的 TOML 挂到 spec 上，
 * {@link #unloadConfigs} 按 <em>handler.unload → fireEvent(Unloading) → save → setConfigData(null)</em> 摘掉。
 * 两步的字节码顺序在各方法注释里逐条对应，不是「看起来差不多」。
 *
 * <p><b>一处与上游不同的地方，写在明面上</b>：上游让一份坏配置的异常直接穿出去，整场加载中止。
 * 本实现对<b>每一份</b>配置单独兜住 {@link ConfigFileTypeHandler.ConfigLoadingException}，
 * 记进 {@link #outcomes()} 并继续加载其它模组的配置——「一件制品的坏文件不许打死别人的配置」，
 * 与仓里「失败只停它自己」的口径一致。异常没有被吞掉：它带着文件名、行号与原文留在 {@link #outcomes()} 里。
 *
 * <p>本类<b>不定义码</b>：它只回答「这一份配置的结局是哪一种形态」（{@link Outcome.Kind}），
 * 码由 {@code dev.unimute.host.ModConfigLoading} 一处给出——两处各写一份字面值，迟早会分叉。
 *
 * <p><b>同名文件冲突照上游拒绝</b>（{@link #trackConfig}：{@code Detected config file conflict} +
 * {@code RuntimeException("Config conflict detected!")}）：两个模组的配置写到同一个文件时，谁先谁后都是错的，
 * 让它们共用一个文件等于让一个模组读写另一个模组的键。
 * <p><b>与上游 47.4.28 的一处口径差，写在明面上</b>：上游 {@code trackConfig} 只要
 * {@code fileMap} 里已有同名文件就一律抛（连「同一模组、同一类型、同一文件」重复登记也算冲突）——那依赖
 * 「一个模组的 {@code ModConfig} 只构造一次」这个前提。本宿主里 {@code ModConfig} 可能被同一个模组的同一份
 * 逻辑配置构造两次（例如模组主类被两条路径各实例化一次时，构造器里的 {@code registerConfig} 会跑两遍），
 * 两次登记的是<b>同一模组同一类型同一文件</b>（同一个逻辑配置），不是「两处抢一个文件」：这里按幂等收下
 * （保留先登记的那一份，并打一行自证），而<b>不同模组同名</b>（谁先谁后都读错一方的键）与
 * <b>同一模组不同类型同名</b>（一份文件被声明成两种生命周期/文件名）仍是真冲突，照上游打码并抛出。
 * <p><b>{@code upstream:} 凭据的范围</b>：{@link #closeConfig} 的 {@code configData == null} 提前返回是上游同形
 * （上游 {@code closeConfig} 的第一句就是「没有已加载的数据就什么都不做」）；{@link #loadConfigs} 里逐份兜住
 * {@code ConfigLoadingException} 的那处 catch 是<b>我们的口径</b>（上游让异常穿出去、整场加载中止），
 * 它不吞信息：异常被折成 {@link Outcome} 交给 {@code ModConfigLoading} 落成带码的拒绝行。
 * upstream: fmlcore-1.20.1-47.4.28
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ConfigTracker {

    /** 上游的全局实例：{@code ModConfig} 一构造就挂到这里。 */
    public static final ConfigTracker INSTANCE = new ConfigTracker();

    /**
     * 一份配置在这次加载里的结局。
     *
     * <p>三态分开（{@link Kind#LOADED} / {@link Kind#FILE_ABSENT} / {@link Kind#PARSE_BROKEN} /
     * {@link Kind#LOAD_FAILED}）：「文件不存在所以按默认值跑」与「文件坏了被拒绝」在报表上是两件事，
     * 合成一个布尔就再也分不开。
     */
    public record Outcome(Kind kind, String fileName, String modId, String detail) {

        /** 结局的形态。 */
        public enum Kind {
            /** 读进来并挂上了（{@code isLoaded()} 为真）。 */
            LOADED,
            /** 文件不存在：按默认值跑，{@code isLoaded()} 保持假。 */
            FILE_ABSENT,
            /** 语法坏掉：带行号拒绝。 */
            PARSE_BROKEN,
            /** 读的时候抛了别的异常（权限、编码、监听挂不上）。 */
            LOAD_FAILED
        }

        public Outcome {
            java.util.Objects.requireNonNull(kind, "outcome.kind");
            java.util.Objects.requireNonNull(fileName, "outcome.fileName");
            java.util.Objects.requireNonNull(modId, "outcome.modId");
        }
    }

    private final ConcurrentHashMap<String, ModConfig> fileMap = new ConcurrentHashMap<>();

    private final Map<ModConfig.Type, Set<ModConfig>> configSets;

    private final ConcurrentHashMap<String, Map<ModConfig.Type, ModConfig>> configsByMod = new ConcurrentHashMap<>();

    /** 本次加载里每份配置的结局（按发生顺序）。 */
    private final List<Outcome> outcomes = Collections.synchronizedList(new ArrayList<>());

    private ConfigTracker() {
        Map<ModConfig.Type, Set<ModConfig>> sets = new EnumMap<>(ModConfig.Type.class);
        for (ModConfig.Type type : ModConfig.Type.values()) {
            sets.put(type, Collections.synchronizedSet(new LinkedHashSet<>()));
        }
        this.configSets = Collections.unmodifiableMap(sets);
    }

    /**
     * 上游 {@code trackConfig(ModConfig)}（包内可见）：把一份配置登记进账本。
     *
     * <p>三条裁定（判据都在这里，别处不再重复判）：
     * <ul>
     *   <li><b>同一份对象</b>再登记一次：幂等返回（{@link ConfigRegistration} 也挡了这条，但包内直接调也要稳）；</li>
     *   <li><b>同一模组、同一类型、同一文件名</b>的<b>另一份对象</b>：同一个逻辑配置被构造/登记了两次
     *       （真机形态：模组主类先后被事件监听绑定与入口点各实例化一次，构造器里的 {@code registerConfig} 跑了两遍，
     *       两遍包的是同一个静态 spec）。按幂等收下——保留<b>先登记</b>那一份，三张表（{@code fileMap} /
     *       {@code configSets} / {@code configsByMod}）都继续指向它，并打一行 {@code CONFIG_DUPLICATE_REGISTRATION}
     *       自证；不抛、不算冲突；</li>
     *   <li><b>不同模组同名</b>，或<b>同一模组不同类型同名</b>（文件被声明成两种类型）：真冲突，照上游打
     *       {@link Refusals#CONFIG_FILE_CONFLICT} 并抛 {@code RuntimeException("Config conflict detected! ...")}。</li>
     * </ul>
     */
    void trackConfig(ModConfig config) {
        ModConfig existing = fileMap.get(config.getFileName());
        if (existing == config) {
            return;
        }
        if (existing != null) {
            boolean sameOwner = existing.getModId().equals(config.getModId())
                    && existing.getType() == config.getType();
            if (sameOwner) {
                // 同一模组、同一类型、同一文件名的重复登记 = 同一个逻辑配置被登记了两次（不是冲突）：
                // 保留先登记的那一份（fileMap/configSets/configsByMod 三张表都指向它），后到的这一份不进账本。
                // 自证行：读日志的人要能看见「这次重复登记被按幂等收下」，否则「没冲突」与「没登记」分不开。
                System.out.println("CONFIG_DUPLICATE_REGISTRATION file=" + config.getFileName()
                        + " mod=" + config.getModId() + " type=" + config.getType()
                        + " detail=同一模组同一类型的同名配置重复登记，保留先登记的那一份（幂等，不算冲突）");
                return;
            }
            String why = existing.getModId().equals(config.getModId())
                    ? "同一个模组把这个文件名登记成了两种类型（先 " + existing.getType() + "，后 " + config.getType()
                            + "）：一份文件只能属于一种类型，两种类型就是两处声明在抢它"
                    : "两个模组登记了同一个配置文件，谁先谁后都读错一方的键";
            System.out.println(Refusals.CONFIG_FILE_CONFLICT + " file=" + config.getFileName() + " first=" + existing.getModId()
                    + " second=" + config.getModId() + " detail=" + why);
            throw new RuntimeException("Config conflict detected! " + config.getFileName()
                    + " 已被 " + existing.getModId() + " 登记，" + config.getModId() + " 又登记了一次");
        }
        fileMap.put(config.getFileName(), config);
        configSets.get(config.getType()).add(config);
        configsByMod.computeIfAbsent(config.getModId(), id -> new EnumMap<>(ModConfig.Type.class))
                .put(config.getType(), config);
    }

    /**
     * 上游 {@code loadConfigs(Type, Path)}：把该类型下已登记的每份配置读进来并挂到自己的 spec 上。
     *
     * <p>逐份的步骤照上游 {@code openConfig} 的字节码顺序：
     * {@code handler.reader(dir).apply(config)} → {@code config.setConfigData(...)}（里面调
     * {@code spec.acceptConfig}，于是 {@code isLoaded()} 变真）→ {@code fireEvent(Loading)} → {@code save()}。
     *
     * <p>文件不存在的处理见 {@link #openConfig}：不加载、留一条 {@link Outcome.Kind#FILE_ABSENT}，
     * {@code isLoaded()} 保持 {@code false}，模组读到的仍是声明里的默认值。
     */
    public void loadConfigs(ModConfig.Type type, Path configBasePath) {
        for (ModConfig config : List.copyOf(configSets.get(type))) {
            try {
                openConfig(config, configBasePath);
            } catch (ConfigFileTypeHandler.ConfigLoadingException broken) {
                record(Outcome.Kind.PARSE_BROKEN, config, broken.getLocation());
            } catch (RuntimeException unexpected) {
                record(Outcome.Kind.LOAD_FAILED, config,
                        unexpected.getClass().getName() + ": " + unexpected.getMessage());
            }
        }
    }

    /** 上游 {@code unloadConfigs(Type, Path)}：关闭该类型下已加载的文件句柄并摘掉监听。 */
    public void unloadConfigs(ModConfig.Type type, Path configBasePath) {
        for (ModConfig config : List.copyOf(configSets.get(type))) {
            closeConfig(config, configBasePath);
        }
    }

    /**
     * 上游 {@code loadDefaultServerConfigs()}：把 SERVER 类型按默认值准备一遍。
     *
     * <p>上游在同一处给服务端用默认值填一份内存配置（没有盘上文件也要有可读的值）。我们的 spec 在没有文件时
     * 本来就答默认值，所以这里不去伪造一份「已加载」——伪造会让 {@code isLoaded()} 撒谎。
     */
    public void loadDefaultServerConfigs() {
        System.out.println("CONFIG_SERVER_DEFAULTS configs=" + configSets.get(ModConfig.Type.SERVER).size()
                + " detail=没有服务端配置文件的那几份按声明里的默认值生效（isLoaded 保持 false）");
    }

    /** 上游 {@code getConfigFileName(String modId, ModConfig$Type)}：{@code <modId>-<type 后缀>.toml}。 */
    public String getConfigFileName(String modId, ModConfig.Type type) {
        if (modId == null || modId.isBlank()) {
            throw new IllegalArgumentException("配置文件名要模组 id，给的是空");
        }
        if (type == null) {
            throw new IllegalArgumentException("配置文件名要类型（COMMON/CLIENT/SERVER），给的是 null");
        }
        return modId + "-" + type.extension() + ".toml";
    }

    /** 上游 {@code configSets()}：按类型分组的已登记配置，只读视图。 */
    public Map<ModConfig.Type, Set<ModConfig>> configSets() {
        return configSets;
    }

    /** 上游 {@code fileMap()}：文件名 → 配置。 */
    public ConcurrentHashMap<String, ModConfig> fileMap() {
        return fileMap;
    }

    /** 按模组分组的已登记配置（上游同名字段的只读视图）。 */
    public Map<String, Map<ModConfig.Type, ModConfig>> configsByMod() {
        Map<String, Map<ModConfig.Type, ModConfig>> copy = new LinkedHashMap<>();
        configsByMod.forEach((modId, byType) -> copy.put(modId, Map.copyOf(byType)));
        return copy;
    }

    /** 本次（或刚刚结束的那一次）每份配置的结局，顺序即发生顺序。 */
    public List<Outcome> outcomes() {
        synchronized (outcomes) {
            return List.copyOf(outcomes);
        }
    }

    /** 一次新的加载开始：上一轮的结局记录不带过来（否则「这次红不红」会被旧账污染）。 */
    public void resetOutcomes() {
        outcomes.clear();
    }

    /** 给测试与诊断用：当前登记了几种类型、共几份配置。 */
    public String describe() {
        StringBuilder text = new StringBuilder("configs tracked=").append(fileMap.size());
        for (ModConfig.Type type : EnumSet.allOf(ModConfig.Type.class)) {
            text.append(' ').append(type.extension()).append('=').append(configSets.get(type).size());
        }
        return text.toString();
    }

    /**
     * 上游私有 {@code openConfig(ModConfig, Path)} 的等价体 + 「文件不存在就不加载」那一道判断。
     *
     * <p>为什么不交给 {@code reader} 去造文件：上游 {@code setupConfigFile} 会替玩家建一个空 TOML，
     * 于是「文件不存在」与「文件存在但全默认」在 {@code isLoaded()} 上分不开。这里先看一眼盘上有没有：
     * 没有就不能说「已加载」。
     */
    private void openConfig(ModConfig config, Path configBasePath) {
        Path configPath = configBasePath.resolve(config.getFileName());
        if (!Files.isRegularFile(configPath)) {
            record(Outcome.Kind.FILE_ABSENT, config,
                    "配置文件不存在: " + configPath + "（这一份按声明里的默认值生效，isLoaded 保持 false）");
            return;
        }
        var configData = config.getHandler().reader(configBasePath).apply(config);
        config.setConfigData(configData);
        config.fireEvent(IConfigEvent.loading(config));
        config.save();
        // 监听装在这之后：上面那一步 save 会把纠正后的文件写回，装早了就会监听到自己这次写（见 ConfigFileTypeHandler#watch）。
        config.getHandler().watch(configBasePath, config, configData);
        record(Outcome.Kind.LOADED, config, "keys=" + configData.size() + " path=" + configPath);
    }

    /** 上游私有 {@code closeConfig(ModConfig, Path)} 的等价体。 */
    private void closeConfig(ModConfig config, Path configBasePath) {
        if (config.getConfigData() == null) {
            return;
        }
        config.getHandler().unload(configBasePath, config);
        IConfigEvent unloading = IConfigEvent.unloading(config);
        if (unloading != null) {
            config.fireEvent(unloading);
        }
        config.save();
        config.setConfigData(null);
    }

    /** 一条结局进表（打印由 {@code ModConfigLoading} 统一做，免得两处各拼一套措辞）。 */
    private void record(Outcome.Kind kind, ModConfig config, String detail) {
        outcomes.add(new Outcome(kind, config.getFileName(), config.getModId(), detail));
        if (kind == Outcome.Kind.PARSE_BROKEN || kind == Outcome.Kind.LOAD_FAILED) {
            // 被拒绝的这份配置从此不给值：模组下一次取值会带码抛，而不是拿默认值继续跑。
            // 码一律引用 `Refusals` 的常量：同一个码两处各写一份字面量，改名只改一处就会漂移
            // （`RefusalTableAlignmentGuardTest#productionSitesReferenceConstantsNotBareStrings` 抓的就是这个）。
            config.getSpec().onConfigRefused(kind == Outcome.Kind.PARSE_BROKEN
                    ? dev.unimute.failure.Refusals.MOD_CONFIG_PARSE_BROKEN
                    : dev.unimute.failure.Refusals.MOD_CONFIG_LOAD_FAILED, detail);
        }
    }
    // region forge1211gen net/minecraftforge/fml/config/ConfigTracker
    public void forceUnload() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigTracker#forceUnload()V");
    }
    // endregion forge1211gen
}
