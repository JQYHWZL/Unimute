package dev.unimute.host;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 注册表的<b>默认键</b>：模组问 {@code IForgeRegistry#getDefaultKey()} 时我们答什么。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>上游的默认键来自建表参数 {@code RegistryBuilder#setDefaultKey(...)}：{@code GameData.init()} 逐张表
 * 声明好，{@code ForgeRegistry} 的构造器把它存进 {@code defaultKey} 字段，{@code getDefaultKey()} 原样返回。
 * 本仓此前那两条实现都<b>无条件返回 {@code null}</b>——模组拿默认键做兜底（{@code getValue(getDefaultKey())}、
 * {@code Objects.requireNonNull(...)}）时分不清「上游没有默认项」与「我们把它丢了」，而后者会让正常的模组
 * 在我们的加载器上崩。所以默认键只有一份数据：本类。
 *
 * <h2>数据从哪来（逐条可复核）</h2>
 *
 * <p>下面 10 条全部抄自 {@code forge-1.20.1-47.4.28-universal.jar} 里
 * {@code net.minecraftforge.registries.GameData#init()} 的字节码：每张表的写法都是
 * {@code getstatic ForgeRegistries$Keys.X; ldc "<默认键>"; invokestatic makeRegistry(ResourceKey, String)}，
 * 而 {@code makeRegistry(key, defaultKey)} 的实现是 {@code new RegistryBuilder().setName(key.location())
 * .setMaxID(MAX_ID).hasWrapper().setDefaultKey(new ResourceLocation(defaultKey))}。复核命令：
 *
 * <pre>
 *   javap -p -c -classpath forge-1.20.1-47.4.28-universal.jar net.minecraftforge.registries.GameData
 * </pre>
 *
 * <p>上游另外还给 {@code minecraft:item_display_context} 声明了 {@code minecraft:none}
 * （{@code GameData#getItemDisplayContextRegistryBuilder()}），但本仓没有对外暴露那张表的句柄，
 * 所以它不在下表里——列一张我们答不出来的表，等于在摘要里写一条做不到的承诺。
 *
 * <h2>模组自建的表</h2>
 *
 * <p>模组经 {@code NewRegistryEvent#create(RegistryBuilder)} 建自己的表时，默认键来自它自己的
 * {@code setDefaultKey(...)}。那一批记在 {@link #DECLARED_BY_MODS}：同一个 getter
 * （{@link #declaredDefault(String)}）同时服务「回答模组」与「印进摘要」，两处不各读一份。
 *
 * <h2>没有默认项的表答什么</h2>
 *
 * <p>答 {@code null}——上游同样如此（{@code defaultKey} 字段没被赋值就是 null）。<b>不许编一个</b>：
 * 编出来的默认项会让 {@code getValue(getDefaultKey())} 静默取到一个与该表无关的值。
 * 摘要里也照实写「未声明」，不写成 0 条。
 */
public final class RegistrationDefaults {

    /** 上游 {@code GameData#init()} 建表时声明了默认项的那 10 张表（顺序同 {@code ForgeRegistries} 字段序）。 */
    private static final Map<String, String> UPSTREAM = upstream();

    /** 模组自建表声明过的默认键；值为 {@code null} 表示「建表时没有 setDefaultKey」。 */
    private static final Map<String, String> DECLARED_BY_MODS = Collections.synchronizedMap(new LinkedHashMap<>());

    /**
     * 一张表的默认键状态。
     *
     * @param registry   注册表键，如 {@code minecraft:item}
     * @param defaultKey 默认项；{@code null} 表示这张表没有默认项（上游同样如此）
     * @param source     这一条是从哪儿来的：上游建表参数，还是模组建表时自己声明的
     */
    public record Entry(String registry, String defaultKey, String source) {

        /** 这张表答得出默认项没有——摘要的条数按这个数，不按总行数。 */
        public boolean declared() {
            return defaultKey != null && !defaultKey.isBlank();
        }

        /**
         * 摘要里的一行。
         *
         * <p>{@code defaultKey} 那一栏不许出现码形态与内部类名：这里印的是注册表键（形如
         * {@code minecraft:item}，玩家在模组配置里见过）与默认键，不印选择器。
         */
        public String line() {
            if (!declared()) {
                return registry + " → 未声明（来源：" + source + "，没有 setDefaultKey；上游同名的表也没有默认项）";
            }
            return registry + " → " + defaultKey + "（来源：" + source + "）";
        }
    }

    private RegistrationDefaults() {}

    private static Map<String, String> upstream() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("minecraft:block", "minecraft:air");
        map.put("minecraft:fluid", "minecraft:empty");
        map.put("minecraft:item", "minecraft:air");
        map.put("minecraft:potion", "minecraft:empty");
        map.put("minecraft:entity_type", "minecraft:pig");
        map.put("minecraft:painting_variant", "minecraft:kebab");
        map.put("minecraft:villager_profession", "minecraft:none");
        map.put("minecraft:memory_module_type", "minecraft:dummy");
        map.put("minecraft:sensor_type", "minecraft:dummy");
        map.put("minecraft:chunk_status", "minecraft:empty");
        return Collections.unmodifiableMap(map);
    }

    /**
     * 这张表此刻该答的默认键；没有默认项时返回 {@code null}（上游同一取值）。
     *
     * <p>模组自建的声明优先：同一个表名既是上游的表、又被模组以 {@code NewRegistryEvent} 重建时，
     * 模组自己声明的那份才是对它的表的回答。
     *
     * @param registryName 注册表键，如 {@code minecraft:item}
     */
    public static String declaredDefault(String registryName) {
        if (registryName == null || registryName.isBlank()) {
            throw new IllegalArgumentException("问默认键必须给注册表键：没有名字的表，答案只能是一个无关的值");
        }
        if (DECLARED_BY_MODS.containsKey(registryName)) {
            return DECLARED_BY_MODS.get(registryName);
        }
        return UPSTREAM.get(registryName);
    }

    /**
     * 记下「这张表建出来了、默认键是这个」。
     *
     * <p>调用点是建表工厂（{@code StandaloneForgeRegistry#of(String, String)}），所以摘要读到的是
     * <b>这一张表真实建表时</b>给的参数，不是事后按表名猜的。
     *
     * @param registryName 注册表键
     * @param defaultKey   模组声明的默认键；{@code null} 表示没声明（那一行摘要照实写「未声明」）
     */
    public static void declareByMod(String registryName, String defaultKey) {
        if (registryName == null || registryName.isBlank()) {
            throw new IllegalArgumentException("建表必须带注册表键：没有名字的表事后无处可查");
        }
        DECLARED_BY_MODS.put(registryName, defaultKey);
    }

    /** 摘要要印的全部行：上游那 10 张表 + 模组本次自建的表。 */
    public static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (Map.Entry<String, String> pair : UPSTREAM.entrySet()) {
            entries.add(new Entry(pair.getKey(), pair.getValue(), "上游建表参数"));
        }
        synchronized (DECLARED_BY_MODS) {
            for (Map.Entry<String, String> pair : DECLARED_BY_MODS.entrySet()) {
                entries.add(new Entry(pair.getKey(), pair.getValue(), "模组建表时声明"));
            }
        }
        return List.copyOf(entries);
    }

    /** 只清模组那一批（上游那张表是常量）；用例之间必须互不影响。 */
    public static void reset() {
        DECLARED_BY_MODS.clear();
    }
}
