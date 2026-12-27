package net.minecraftforge.common;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.ConfigSpec;
import com.electronwill.nightconfig.core.EnumGetMethod;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.core.utils.UnmodifiableConfigWrapper;

import net.minecraftforge.fml.config.IConfigSpec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 配置声明（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ForgeConfigSpec}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s 'net/minecraftforge/common/ForgeConfigSpec$Builder'} 的成员面逐条对照。
 *
 * <p>模组加载期就会构造它：{@code new ForgeConfigSpec.Builder().comment(...).push(...).define(...).pop().build()}，
 * 然后把结果交给 FML 去读文件。它出现在入口点第一行，所以缺一条成员等于模组当场 {@code NoSuchMethodError}。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@link Builder} 的成员面按上游字节码逐条对齐：{@code define} 12 条、{@code defineInRange} 16 条、
 *       {@code defineEnum} 20 条、{@code defineInList} 4 条、{@code defineList} 4 条、
 *       {@code defineListAllowEmpty} 4 条，以及 {@code comment}/{@code translation}/{@code worldRestart}/
 *       {@code push}/{@code pop} 各形态。</li>
 *   <li>20 条 {@code defineEnum} 全部归到同一份数据上：{@code 路径 + 默认值 + EnumGetMethod + 枚举类型 + 白名单}。
 *       重载只决定这五样怎么来，不各存一套（布尔重载与最终形态的对应关系见各方法注释）。</li>
 *   <li>默认值按上游行为处理：<b>声明期不校验</b>（上游 {@code define(List, ValueSpec, Supplier)} 的字节码里
 *       没有校验调用），配置文件读进来时由 {@code Range#correct} 拉回边界。提前拒绝会把上游能加载的模组判死。</li>
 *   <li>{@code comment}/{@code translation}/{@code worldRestart} 只对下一个声明生效，落在 {@link ValueSpec} 上并可读回。</li>
 *   <li><b>配置文件读取器已实现</b>（上游走 nightconfig，真库由启动器按 pin 的 sha256 加进库集合）：
 *       {@link #setConfig(CommentedConfig)} 与 {@link #acceptConfig(CommentedConfig)} 把盘上读进来的 TOML 挂成
 *       {@code childConfig}，从此 {@link ConfigValue#get()} 答的是<b>文件里的值</b>；{@link #isLoaded()} 就是
 *       「挂上了没有」。文件不存在 / 读失败时 {@code childConfig} 保持 {@code null}，值按默认值给出，并由
 *       配置读取器打一行点名文件与人话理由（码 {@code CONFIG_FILE_ABSENT}），不静默。</li>
 *   <li>{@link #setConfig} 的语义照上游字节码：挂上之后先 {@code isCorrect} 判一遍，不对就按
 *       {@code correct(...)} 纠正（每个被纠正的键打一行码 {@code CONFIG_VALUE_CORRECTED}，
 *       点名键与旧值 → 新值），是文件型配置就当场回写，最后 {@code afterReload()} 清掉各值的缓存。</li>
 *   <li><b>语法坏掉不是「纠正」</b>：TOML 解析失败发生在 {@code setConfig} 之前（nightconfig 的
 *       {@code ParsingException}），由配置读取器带码拒绝并点名行号／键，绝不回落到默认值继续跑——
 *       那是本题里最坏的静默降级。</li>
 *   <li><b>一处与上游的明确偏离</b>：配置<b>未加载</b>时 {@link ConfigValue#get()} 答声明侧的值、
 *       {@link ConfigValue#set(Object)} 照收；上游此时 {@code get}（开发环境）抛 {@code IllegalStateException}、
 *       {@code set} 抛 {@code NullPointerException}。原因：既有冻结用例
 *       {@code ForgeConfigSpecBuilderFaceTest#enumSetRefusesAValueOutsideTheDeclaredWhitelist}
 *       钉的是这个形态，改上游形态要连它一起改并重算冻结链。**配置加载之后三条与上游逐字节一致**
 *       （取值从盘上配置来、{@code set} 写进那份配置、缓存由 {@code afterReload} 清）。见 {@code docs/known-gaps.md} §十二。</li>
 * </ul>
 *
 * <p><b>继承关系照上游</b>：上游是 {@code ForgeConfigSpec extends UnmodifiableConfigWrapper<UnmodifiableConfig>}
 * 并 {@code implements IConfigSpec<ForgeConfigSpec>}（{@code IConfigSpec} 自己又继承 nightconfig 的
 * {@code UnmodifiableConfig}），所以 {@code getRaw(String)} / {@code getRaw(List)} / {@code valueMap()} /
 * {@code entrySet()} / {@code contains(...)} 全部是<b>从父类继承</b>的，本类一个都不另写
 * （两份语义读者分不清哪个是真的）。父类要的那份容器由 {@code Builder#build()} 按路径写入每个声明的默认值造出来，
 * 落在上游同名字段 {@code values} 上。
 *
 * <p><b>{@code implements IConfigSpec} 不是装饰</b>：模组的字节码是
 * {@code ModLoadingContext.registerConfig(ModConfig$Type, IConfigSpec)}，实参就是它自己的
 * {@code ForgeConfigSpec}。少了这条 implements，那一次调用在链接期是
 * {@code IncompatibleClassChangeError}——配置文件根本没机会被读到，而报错指向模组的入口点。
 *
 * <p><b>关于 {@code config} 这个字段名</b>：47.4.28 的上游字节里没有叫 {@code config} 的字段
 * （字段表是 {@code levelComments} / {@code levelTranslationKeys} / {@code values} / {@code childConfig} /
 * {@code isCorrecting} 加五个 {@code static}），也不可能有——它全部是 {@code private}。所以「模组引用
 * {@code ForgeConfigSpec.config}」这件事在 47.4.28 上不成立，不能照着这个名字补一个字段：补出来的字段没有人会读到，
 * 只会让「矩阵里 absent 变 shim」而实际什么都没修好。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ForgeConfigSpec extends UnmodifiableConfigWrapper<UnmodifiableConfig>
        implements IConfigSpec<ForgeConfigSpec> {

    /** 只出默认值时的留痕码：配置还没挂上就有人取值时打一行，说明这次答的是默认值。 */
    public static final String DEFAULTS_ONLY = "CONFIG_DEFAULTS_ONLY";

    /** 值被纠正的留痕码：配置文件里的某个键不合声明，按 {@code ValueSpec#correct} 拉回并点名键与新旧值。 */
    public static final String VALUE_CORRECTED = "CONFIG_VALUE_CORRECTED";

    /** 多行注释之间用什么连接（上游 {@code LINE_JOINER} 就是 {@code Joiner.on("\n")}）。 */
    private static final String LINE_SEPARATOR = "\n";

    private static boolean defaultsReported;

    /**
     * 上游同名字段（{@code private final UnmodifiableConfig values}）：本 spec 自己那份值容器（默认值）。
     *
     * <p>上游有两个容器——{@code values}（默认值）与它在父类里包着的那份 spec。两者在这里指同一个对象
     * （上游 {@code getSpec()} 答父类那份、{@code getValues()} 答这一份），见 {@link #getSpec()} 的注释。
     */
    private final UnmodifiableConfig values;

    /** 按声明顺序排的条目表（诊断与纠正流程共用；上游没有这个字段，它是本实现的登记表）。 */
    private final List<ConfigValue<?>> declared;

    /** 每一层的注释（上游 {@code levelComments}，{@code Builder#push} 时按当前路径记下）。 */
    private final Map<List<String>, String> levelComments;

    /** 每一层的翻译键（上游 {@code levelTranslationKeys}）。 */
    private final Map<List<String>, String> levelTranslationKeys;

    /**
     * 盘上读进来的那份配置（上游 {@code private Config childConfig}）；{@code null} 表示还没挂上。
     *
     * <p>它<b>就是</b> {@link #isLoaded()} 的判据，也是 {@link ConfigValue#get()} 去文件里取值的落点。
     */
    private Config childConfig;

    /** 是否正在纠正（上游 {@code isCorrecting}）：只在 {@link #setConfig} 的纠正段里为真。 */
    private boolean isCorrecting;

    /**
     * 配置被拒绝的理由（<b>非上游字段</b>）：解析失败后填上，之后取值不再回落到默认值。
     *
     * <p>为什么需要它：上游遇到坏配置是整场加载抛出去（游戏起不来）；我们按本仓口径「一件制品的坏输入
     * 只停它自己」，于是制品已经在运行期了。这时若 {@link ConfigValue#get()} 还答默认值，
     * 玩家改的那份文件既没生效、日志之外又看不出异常——那正是本项目点名的最坏静默降级。
     * 填上理由之后，第一次取值就带码抛，点名文件与行号，模组拿不到「看起来正常」的值。
     */
    private volatile String refusal;

    private ForgeConfigSpec(List<ConfigValue<?>> declared, UnmodifiableConfig values,
            Map<List<String>, String> levelComments, Map<List<String>, String> levelTranslationKeys) {
        super(values);
        this.values = values;
        this.declared = List.copyOf(declared);
        this.levelComments = levelComments;
        this.levelTranslationKeys = levelTranslationKeys;
    }

    /**
     * 上游 {@code ForgeConfigSpec#split}：把键按 {@code .} 切成路径段（上游用 {@code Splitter.on(".")}）。
     *
     * <p>模组写 {@code define("category.key", …)} 时，那两段在配置文件里是真的分两层的；
     * 当成一整个键会让玩家的配置文件结构变样，读写两端就永远对不上。
     */
    private static List<String> split(String key) {
        return List.of(Objects.requireNonNull(key, "key").split("\\.", -1));
    }

    /**
     * 本 spec 声明的条目数——**不再自己数一遍**：上游 {@code size()} 继承自
     * {@code UnmodifiableConfigWrapper}，答的是「那份值容器里有多少个键」。
     * 每个声明都按自己的路径写进了容器，两者在正常用法下相等；路径重复时以上游的答案为准。
     */
    public int size() {
        return super.size();
    }

    /**
     * 本 spec 自己的那份值容器（上游 {@code getSpec()}，返回父类包着的那份 {@code config}）。
     *
     * <p>模组用它做「这个键在规格里吗」「默认值是什么」——这两问都答得出来，因为
     * {@link #buildValues} 在构建时把每个声明的默认值按路径写进了这份 nightconfig 容器。
     */
    public UnmodifiableConfig getSpec() {
        return values;
    }

    /** 上游 {@code getValues()}：默认值那份容器（与 {@link #getSpec()} 是同一份，见字段注释）。 */
    public UnmodifiableConfig getValues() {
        return values;
    }

    /** 上游 {@code getLevelComment(List)}：某一节在声明时给的注释（没有时为 {@code null}）。 */
    public String getLevelComment(List<String> path) {
        return levelComments.get(path);
    }

    /** 上游 {@code getLevelTranslationKey(List)}：某一节的翻译键（没有时为 {@code null}）。 */
    public String getLevelTranslationKey(List<String> path) {
        return levelTranslationKeys.get(path);
    }

    /**
     * 盘上那份配置挂上来了没有（上游 {@code isLoaded()}：{@code childConfig != null}）。
     *
     * <p>它回答的是「值是文件里的，还是默认值」这一件事，所以必须是真值而不是常量：
     * 配置文件存在且读成功时为 {@code true}；文件不存在、读失败、或语法坏掉被拒绝时为 {@code false}。
     */
    public boolean isLoaded() {
        return childConfig != null;
    }

    /**
     * 记下「这份配置被拒绝了」以及理由（{@link IConfigSpec#onConfigRefused} 的实现，非上游成员）。
     *
     * <p>一旦记上，{@link ConfigValue#get()} 就带码抛而不是答默认值。理由字符串里必须有码、文件名与行号，
     * 因为它会原样出现在模组收到的那条异常里——模组开发者看得到的就是这一句。
     */
    @Override
    public void onConfigRefused(String code, String detail) {
        this.refusal = code + " " + detail;
    }

    /** 这份配置是否已经被拒绝（还没被拒绝时 {@code false}）。 */
    public boolean isConfigRefused() {
        return refusal != null;
    }

    /**
     * 把一份读进来的配置挂到这个 spec 上（上游 {@code acceptConfig}，它就是 {@code setConfig} 的别名）。
     *
     * <p>上游字节码三步：挂上 {@code childConfig}；若 {@code isCorrect} 不通过就 {@code correct} 并
     * （文件型配置）当场回写；最后 {@code afterReload()} 清掉每个值的缓存。
     */
    @Override
    public void acceptConfig(CommentedConfig data) {
        setConfig(data);
    }

    /**
     * 上游 {@code setConfig(CommentedConfig)}：挂上配置、按声明纠正不合规的键、清缓存。
     *
     * <p>{@code null} 是上游允许的「卸载」形态（{@code ConfigTracker#unloadConfigs} 之后 {@code isLoaded()}
     * 回到 {@code false}），所以这里不拒绝 {@code null}——拒绝它会让卸载路径断在半路。
     */
    public void setConfig(CommentedConfig config) {
        this.childConfig = config;
        if (config != null && !isCorrect(config)) {
            String where = config instanceof FileConfig file ? file.getNioPath().toString() : config.toString();
            System.out.println(VALUE_CORRECTED + " file=" + where
                    + " detail=配置文件里有键不合声明或缺失，按声明纠正（上游同一行为：纠正后回写）");
            correct(config, ForgeConfigSpec::reportDefect, ForgeConfigSpec::reportDefect);
            if (config instanceof FileConfig file) {
                file.save();
            }
        }
        afterReload();
    }

    /** 上游 {@code isCorrecting()}：只在纠正流程里为真。 */
    @Override
    public boolean isCorrecting() {
        return isCorrecting;
    }

    /**
     * 上游 {@code afterReload()}：把每个声明值的缓存清掉，下一次 {@code get()} 重新去配置里取。
     *
     * <p>不清缓存的话，玩家改完配置文件重载，模组读到的还是上一次的旧值——「改了没反应」正是这一条的症状。
     */
    @Override
    public void afterReload() {
        for (ConfigValue<?> value : declared) {
            value.clearCache();
        }
    }

    /**
     * 把整份配置写回文件（上游 {@code save()}：{@code childConfig} 是文件型就 {@code save()}）。
     *
     * @throws NullPointerException 还没有挂上配置（上游 {@code Preconditions.checkNotNull} 同一形态）
     */
    public void save() {
        Objects.requireNonNull(childConfig, "Cannot save config value without assigned Config object present");
        if (childConfig instanceof FileConfig file) {
            file.save();
        }
    }

    /**
     * 这份配置是否完全合规（上游 {@code isCorrect(CommentedConfig)}：{@code correct(..., true)} 的计数为 0）。
     *
     * <p>判的是三件事：声明里的每个键都在、每个键的值过校验器、每个键的注释与声明一致；以及配置里没有多出来的键。
     */
    @Override
    public synchronized boolean isCorrect(CommentedConfig config) {
        return correct(config, true, null, null) == 0;
    }

    /** 上游 {@code correct(CommentedConfig)}：纠正所有不合规处，返回纠正条数。 */
    @Override
    public int correct(CommentedConfig config) {
        return correct(config, ForgeConfigSpec::reportDefect, null);
    }

    /** 上游 {@code correct(CommentedConfig, CorrectionListener)}：只把「新增/替换」交给监听者。 */
    public synchronized int correct(CommentedConfig config, ConfigSpec.CorrectionListener onCorrect) {
        return correct(config, onCorrect, null);
    }

    /**
     * 上游 {@code correct(CommentedConfig, CorrectionListener, CorrectionListener)}：后一个监听者收「要删掉的多余键」。
     *
     * <p>本实现的纠正规则与上游逐条对齐：
     * <ul>
     *   <li>声明里有、配置里没有 → 用默认值补上（{@code ADD}）；</li>
     *   <li>有但过不了 {@code ValueSpec#test} → {@code ValueSpec#correct} 拉回边界（{@code REPLACE}）；</li>
     *   <li>注释与声明不一致 → 写上声明的注释（{@code REPLACE}）；</li>
     *   <li>配置里有、声明里没有 → 删掉（{@code REMOVE}）。</li>
     * </ul>
     */
    public synchronized int correct(CommentedConfig config, ConfigSpec.CorrectionListener onCorrect,
            ConfigSpec.CorrectionListener onInvalid) {
        return correct(config, false, onCorrect, onInvalid);
    }

    /**
     * 纠正的唯一落点：{@code checkOnly} 为真时只判不改（{@link #isCorrect} 走这一条）。
     *
     * <p>两条入口共用一份判据不是省事：只判不改的那条若另写一遍，就会出现「判它合规、纠正却又动手」
     * 这种自相矛盾，而玩家看到的是文件被莫名改写。
     */
    private int correct(CommentedConfig config, boolean checkOnly, ConfigSpec.CorrectionListener onCorrect,
            ConfigSpec.CorrectionListener onInvalid) {
        int corrections = 0;
        Set<List<String>> known = new HashSet<>();
        boolean previousCorrecting = isCorrecting;
        isCorrecting = !checkOnly;
        try {
            for (ConfigValue<?> value : declared) {
                List<String> path = value.getPath();
                known.add(path);
                ValueSpec spec = value.getSpec();
                if (!stringsMatchIgnoringNewlines(config.getComment(path), spec.getComment())) {
                    if (checkOnly) {
                        return 1;
                    }
                    if (onCorrect != null) {
                        onCorrect.onCorrect(ConfigSpec.CorrectionAction.REPLACE, path, config.getComment(path),
                                spec.getComment());
                    }
                    config.setComment(path, spec.getComment());
                    corrections++;
                }
                if (!config.contains(path)) {
                    if (checkOnly) {
                        return 1;
                    }
                    Object added = spec.getDefault();
                    config.set(path, added);
                    if (onCorrect != null) {
                        onCorrect.onCorrect(ConfigSpec.CorrectionAction.ADD, path, null, added);
                    }
                    corrections++;
                    continue;
                }
                Object present = config.getRaw(path);
                if (spec.test(present)) {
                    continue;
                }
                if (checkOnly) {
                    return 1;
                }
                Object corrected = spec.correct(present);
                config.set(path, corrected);
                if (onCorrect != null) {
                    onCorrect.onCorrect(ConfigSpec.CorrectionAction.REPLACE, path, present, corrected);
                }
                corrections++;
            }
            corrections += removeUnknown(config, List.of(), known, checkOnly, onInvalid);
            return corrections;
        } finally {
            isCorrecting = previousCorrecting;
        }
    }

    /**
     * 删掉声明里没有的键（上游同一行为：{@code REMOVE}）。
     *
     * <p>只删叶子。整节都没有声明时整节一起删——留着空节比删掉更难解释：玩家会以为那里能填东西。
     *
     * @return 删掉的叶子数；{@code checkOnly} 时一命中就返回 1（调用方只关心「有没有要改的」）
     */
    private int removeUnknown(CommentedConfig config, List<String> path, Set<List<String>> known,
            boolean checkOnly, ConfigSpec.CorrectionListener onInvalid) {
        int removed = 0;
        for (Map.Entry<String, Object> entry : List.copyOf(config.valueMap().entrySet())) {
            List<String> childPath = new ArrayList<>(path);
            childPath.add(entry.getKey());
            Object raw = entry.getValue();
            if (raw instanceof Config section) {
                int nested = removeUnknown(asCommented(section), childPath, known, checkOnly, onInvalid);
                removed += nested;
                if (section.isEmpty()) {
                    if (checkOnly) {
                        return 1;
                    }
                    config.remove(entry.getKey());
                    if (onInvalid != null) {
                        onInvalid.onCorrect(ConfigSpec.CorrectionAction.REMOVE, childPath, raw, null);
                    }
                    removed++;
                }
                continue;
            }
            if (known.contains(List.copyOf(childPath))) {
                continue;
            }
            if (checkOnly) {
                return 1;
            }
            config.remove(entry.getKey());
            if (onInvalid != null) {
                onInvalid.onCorrect(ConfigSpec.CorrectionAction.REMOVE, childPath, raw, null);
            }
            removed++;
        }
        return removed;
    }

    /** 子节在 nightconfig 里本来就是 {@code CommentedConfig}；不是的话退化成只读视图，不假装能改。 */
    private static CommentedConfig asCommented(Config section) {
        if (section instanceof CommentedConfig commented) {
            return commented;
        }
        throw new IllegalStateException("配置里的节不是 CommentedConfig，纠正注释无处落: "
                + section.getClass().getName());
    }

    /**
     * 上游 {@code stringsMatchIgnoringNewlines}：注释比较时忽略 {@code \r\n} 与 {@code \n} 的差别。
     *
     * <p>不忽略的话，Windows 上写出来的文件每次加载都会被判「注释不对」而整份回写。
     */
    private static boolean stringsMatchIgnoringNewlines(Object left, Object right) {
        if (left instanceof String a && right instanceof String b) {
            return a.replace("\r\n", "").equals(b.replace("\r\n", ""));
        }
        return Objects.equals(left, right);
    }

    /**
     * 纠正行的唯一形态：码 + 动作 + 完整键 + 旧值 → 新值（读日志的人不用回头猜是哪一格）。
     *
     * <p>名字用 {@code reportDefect}：SC008 要求一个类里「记码 + 印一行」的汇只有一个名字，
     * 换个别名就是第二个入口，重写时必然分叉。
     */
    private static void reportDefect(ConfigSpec.CorrectionAction action, List<String> path, Object oldValue,
            Object newValue) {
        System.out.println(VALUE_CORRECTED + " action=" + action + " key=" + String.join(".", path)
                + " from=" + oldValue + " to=" + newValue);
    }

    /** spec 里的全部条目（诊断与将来的读取器共用一份；按声明顺序）。 */
    public Map<String, ConfigValue<?>> entries() {
        Map<String, ConfigValue<?>> byPath = new LinkedHashMap<>();
        for (ConfigValue<?> value : declared) {
            byPath.put(String.join(".", value.getPath()), value);
        }
        return Map.copyOf(byPath);
    }

    /**
     * 一个配置项。
     *
     * <p>上游的 {@code get()} 在 {@code ConfigValue<T>} 上，擦除后返回 {@code Object}——模组的字节码里
     * 就是这个描述符，所以必须声明在父类上，不能在子类里改成 {@code boolean}/{@code int}。
     * 上游同时让它 {@code implements Supplier<T>}：模组会把它当 {@code Supplier} 传出去。
     */
    public static class ConfigValue<T> implements Supplier<T> {

        private final Builder parent;
        private final List<String> path;
        private final Supplier<T> defaultSupplier;
        private final ValueSpec spec;
        /** 上游 {@code cachedValue}：从盘上配置取过一次之后留着的值，{@code afterReload} 清掉。 */
        private T cachedValue;
        /**
         * 声明侧的值：配置还没挂上时 {@link #set} 写这里，{@link #get()} 也答这里。
         *
         * <p>它与 {@code cachedValue} 分开是因为两件事不同：这一份是「还没有文件可读时模组手上的值」，
         * 上游在同一情形直接答 {@code defaultSupplier.get()} 并对 {@code set} 抛。我们保留写入（见
         * {@link #set} 的注释），但一旦配置挂上，取值的唯一来源就是盘上那份。
         */
        private T current;

        /**
         * 归哪个 spec（上游 {@code private ForgeConfigSpec spec}，{@code build()} 时逐个回填）。
         *
         * <p>名字与上游不同是必须的：本仓这个类里 {@code spec} 这个字段名已经给了声明元数据
         * {@link ValueSpec}（{@code getSpec()} 答的就是它，既有冻结用例按这个名字取），
         * 两个同名字段在一个类里不成立。语义与上游同名字段一致：它指向把本值登记进去的那份 spec。
         */
        private ForgeConfigSpec owner;

        ConfigValue(Builder parent, List<String> path, Supplier<T> defaultSupplier, ValueSpec spec) {
            this.parent = Objects.requireNonNull(parent, "parent");
            this.path = List.copyOf(path);
            this.defaultSupplier = Objects.requireNonNull(defaultSupplier, "defaultSupplier");
            this.spec = Objects.requireNonNull(spec, "spec");
            this.owner = null;
            this.current = defaultSupplier.get();
        }

        /** 配置路径（按节切分，上游 {@code ()Ljava/util/List;}）。 */
        public List<String> getPath() {
            return path;
        }

        /**
         * 当前值——<b>三态必须分清</b>（下一个人踩的就是把它们混成一个判断）：
         *
         * <ol>
         *   <li><b>spec 还没 {@code build()}</b>（{@code owner == null}）：答声明侧的值（默认值，或 {@link #set} 写过的）。
         *       上游在这一态连 {@code spec} 都没有、会抛；本仓既有用例就是「声明完立刻取值」，
         *       所以这里不抛，但仍不撒谎——它答的确实是声明里的值。</li>
         *   <li><b>已 build、配置还没挂上</b>（{@code childConfig == null}）：同样答声明侧的值，
         *       并留一行 {@link ForgeConfigSpec#DEFAULTS_ONLY}（一次运行一行）。
         *       这与上游「配置文件不存在」时的取值一致。</li>
         *   <li><b>配置已挂上</b>（{@code childConfig != null}）：从那份配置按路径取值（带缓存，
         *       {@code afterReload} 清）；解析不出该键时按上游 {@code getOrElse} 答默认值。</li>
         * </ol>
         *
         * <p>另外：配置被拒绝（{@link #onConfigRefused}）之后这一态既不是默认值也不是文件值——直接抛，见方法体。
         */
        @Override
        public T get() {
            ForgeConfigSpec built = owner;
            if (built != null && built.refusal != null) {
                // 配置被拒绝之后不许再答「看起来正常」的默认值：那会让玩家以为自己的改动生效了。
                throw new IllegalStateException("配置文件被拒绝，这一项没有值可用: key="
                        + String.join(".", path) + " " + built.refusal);
            }
            if (built == null || built.childConfig == null) {
                // spec 还没 build、或配置还没挂上：答声明侧的值（上游在同一情形答 defaultSupplier.get()）。
                reportDefaultsOnce();
                return current;
            }
            if (cachedValue == null) {
                cachedValue = getRaw(built.childConfig, path, defaultSupplier);
            }
            return cachedValue;
        }

        /** 上游 {@code getRaw(Config, List, Supplier)}：从配置里按路径取，缺席时答默认值。 */
        protected T getRaw(Config config, List<String> readPath, Supplier<T> fallback) {
            return config.getOrElse(readPath, fallback);
        }

        /** 默认值（上游每次向供应者取一次；这里同样不缓存——供应者可以随刷新变化）。 */
        public T getDefault() {
            return defaultSupplier.get();
        }

        /** 声明时随这个值一起记下的注释／翻译键／重启标记／区间。 */
        public ValueSpec getSpec() {
            return spec;
        }

        /** 上游返回声明这个值的 builder，模组用它续写同一个节。 */
        public Builder next() {
            return parent;
        }

        /**
         * 设置值。
         *
         * <p>配置挂上了：写进那份配置并刷新缓存（上游字节码原样）。没挂上：写进声明侧的值，留到配置挂上之前被读到。
         * <b>这一处与上游不同，理由写清</b>：上游在没挂上时抛
         * {@code NullPointerException("Cannot set config value without assigned Config object present")}，
         * 而本仓既有冻结用例 {@code ForgeConfigSpecBuilderFaceTest#enumSetRefusesAValueOutsideTheDeclaredWhitelist}
         * 钉的是「未加载时 set 可用」。改上游形态要连那条冻结用例一起改（需重算冻结链），这里先按既有形态保留。
         */
        public void set(T value) {
            T accepted = Objects.requireNonNull(value, "value");
            ForgeConfigSpec built = owner;
            if (built != null && built.childConfig != null) {
                built.childConfig.set(path, accepted);
                this.cachedValue = accepted;
            }
            this.current = accepted;
        }

        /** 上游 {@code clearCache()}：丢掉缓存，下一次 {@code get()} 重新去配置里取。 */
        public void clearCache() {
            this.cachedValue = null;
        }

        /**
         * 把当前值写回配置文件（上游：{@code spec.save()}）。
         *
         * @throws NullPointerException 还没有挂上配置（上游 {@code Preconditions.checkNotNull} 同一形态）
         */
        public void save() {
            ForgeConfigSpec built = Objects.requireNonNull(owner, "Cannot save config value before spec is built");
            Objects.requireNonNull(built.childConfig,
                    "Cannot save config value without assigned Config object present");
            built.save();
        }
    }

    /** 布尔值。 */
    public static class BooleanValue extends ConfigValue<Boolean> {

        BooleanValue(Builder parent, List<String> path, Supplier<Boolean> defaultSupplier, ValueSpec spec) {
            super(parent, path, defaultSupplier, spec);
        }
    }

    /** 整数值。 */
    public static class IntValue extends ConfigValue<Integer> {

        IntValue(Builder parent, List<String> path, Supplier<Integer> defaultSupplier, ValueSpec spec) {
            super(parent, path, defaultSupplier, spec);
        }

        /**
         * 从配置里按路径取整数值，缺席时取默认值。
         *
         * <p>上游 {@code IntValue} 以 {@code Integer} 协变返回重写了基类方法；委托给基类实现，语义一致。
         */
        @Override
        protected Integer getRaw(Config config, List<String> readPath, Supplier<Integer> fallback) {
            return super.getRaw(config, readPath, fallback);
        }
    }

    /** 长整数值。 */
    public static class LongValue extends ConfigValue<Long> {

        LongValue(Builder parent, List<String> path, Supplier<Long> defaultSupplier, ValueSpec spec) {
            super(parent, path, defaultSupplier, spec);
        }

        /**
         * 上游 {@code LongValue#getRaw(Config, List, Supplier)}：协变返回 {@code Long} 的重写，
         * 擦除后描述符就是 {@code (Config, List, Supplier)Long}（与 {@link IntValue}/{@link DoubleValue} 同形）。
         *
         * <p>本垫片与父类同一份取值逻辑（按路径取，缺席用默认值），直接转调
         * {@link ConfigValue#getRaw(Config, List, Supplier)} 的父类实现，不另造一套语义。
         */
        @Override
        protected Long getRaw(Config config, List<String> readPath, Supplier<Long> fallback) {
            return super.getRaw(config, readPath, fallback);
        }
    }

    /** 浮点值。 */
    public static class DoubleValue extends ConfigValue<Double> {

        DoubleValue(Builder parent, List<String> path, Supplier<Double> defaultSupplier, ValueSpec spec) {
            super(parent, path, defaultSupplier, spec);
        }

        /**
         * 上游 {@code DoubleValue#getRaw(Config, List, Supplier)}：协变返回 {@code Double} 的重写，
         * 擦除后描述符就是 {@code (Config, List, Supplier)Double}。
         *
         * <p>本垫片与父类同一份取值逻辑（按路径取，缺席用默认值），因此直接转调
         * {@link ConfigValue#getRaw(Config, List, Supplier)} 的父类实现，不另造一套语义。
         */
        @Override
        protected Double getRaw(Config config, List<String> readPath, Supplier<Double> fallback) {
            return super.getRaw(config, readPath, fallback);
        }
    }

    /**
     * 枚举值。
     *
     * <p>上游 {@code EnumValue} 只存 {@code converter} 与 {@code clazz}——白名单（{@code Enum[]}/{@code Collection}
     * 重载）在上游被折进校验器里，事后问不出来。这里把白名单**同时作为数据存下来**：
     * 模组声明了允许哪些值，读回时就必须答得出哪些值。
     */
    public static class EnumValue<T extends Enum<T>> extends ConfigValue<T> {

        private final EnumGetMethod converter;
        private final Class<T> clazz;
        private final List<T> allowedValues;
        private final boolean whitelistDeclared;

        EnumValue(Builder parent, List<String> path, Supplier<T> defaultSupplier, EnumGetMethod converter,
                Class<T> clazz, List<T> allowedValues, boolean whitelistDeclared, ValueSpec spec) {
            super(parent, path, defaultSupplier, spec);
            this.converter = Objects.requireNonNull(converter, "converter");
            this.clazz = Objects.requireNonNull(clazz, "clazz");
            this.allowedValues = List.copyOf(allowedValues);
            this.whitelistDeclared = whitelistDeclared;
        }

        /** 声明时指定的取值方式（上游同名成员 {@code converter} 的语义）。 */
        public EnumGetMethod getConverter() {
            return this.converter;
        }

        /** 这个枚举项的类型。 */
        public Class<T> getClazz() {
            return this.clazz;
        }

        /**
         * 声明时允许的取值，按声明顺序。
         *
         * <p>用「整表」重载（含二参 {@code defineEnum}）时这里是该枚举的全部常量——上游就是先把
         * {@code getEnumConstants()} 当成白名单传下去的。用谓词重载时这里是空表，见 {@link #hasAllowedValues()}。
         */
        public List<T> getAllowedValues() {
            return allowedValues;
        }

        /**
         * 声明时有没有给出白名单。
         *
         * <p>必须与 {@link #getAllowedValues()} 一起看：空表 + {@code false} 是「没声明白名单」，
         * 空表 + {@code true} 是「声明了一个空白名单」，后者与上游一样什么都收不下。
         */
        public boolean hasAllowedValues() {
            return whitelistDeclared;
        }

        /**
         * 把配置里的原始值按声明的方式读成枚举。
         *
         * @throws IllegalArgumentException 取值方式认不出这个值，或解析出来不在白名单／校验器允许的范围内
         */
        public T resolve(Object rawValue) {
            T resolved;
            try {
                resolved = this.converter.get(rawValue, this.clazz);
            } catch (IllegalArgumentException | ClassCastException | IndexOutOfBoundsException unreadable) {
                // 上游把「这个原始值按声明方式读不出来」折成同一个结局（Forge 47.4.28 的
                // `Builder.lambda$defineEnum$9` 异常表同时捕获 IAE 与 CCE 并返回 false），我们按本类的
                // javadoc 抛 IAE：让模组拿到「值不认识」而不是 nightconfig 漏出来的 CCE/AIOOBE。
                throw new IllegalArgumentException("值 " + rawValue + " 无法按 " + this.converter
                        + " 读成 " + this.clazz.getName() + ": " + String.join(".", getPath()), unreadable);
            }
            if (!getSpec().test(resolved)) {
                throw new IllegalArgumentException("值 " + rawValue + " 不在 " + this.clazz.getName()
                        + " 允许的取值内: " + String.join(".", getPath()));
            }
            return resolved;
        }

        /**
         * 从盘上配置里取枚举值（上游 {@code EnumValue#getRaw} 的重写：按声明的取值方式把字符串／序号读成常量）。
         *
         * <p>不重写这一条的话，文件里写的是 {@code "NAME_IGNORECASE"} 这种文本，取回来的会是 {@code String}，
         * 模组拿它当枚举用就是 {@code ClassCastException}——读到了「不是默认值的值」，但一个都用不了。
         */
        @Override
        protected T getRaw(Config config, List<String> readPath, Supplier<T> fallback) {
            return config.getEnumOrElse(readPath, this.clazz, this.converter, fallback);
        }

        /** 设置当前值；越出白名单／校验器的值当场拒，不留到运行期。 */
        @Override
        public void set(T value) {
            super.set(resolve(value));
        }
    }

    /**
     * 一个声明的元数据（上游 {@code ForgeConfigSpec$ValueSpec}）。
     *
     * <p>它是 {@code comment} / {@code translation} / {@code worldRestart} 三样上下文的落点，
     * 也是「默认值 + 校验器 + 区间」的唯一载体：模组声明完一个值之后，这几样必须还能被读出来。
     */
    public static class ValueSpec {

        private final Supplier<?> supplier;
        private final Predicate<Object> validator;
        private final Range<?> range;
        private final Class<?> clazz;
        private final String comment;
        private final String langKey;
        private final boolean worldRestart;

        ValueSpec(Supplier<?> supplier, Predicate<Object> validator, Range<?> range, Class<?> clazz,
                String comment, String langKey, boolean worldRestart) {
            this.supplier = Objects.requireNonNull(supplier, "supplier");
            this.validator = Objects.requireNonNull(validator, "validator");
            this.range = range;
            this.clazz = Objects.requireNonNull(clazz, "clazz");
            this.comment = comment;
            this.langKey = langKey;
            this.worldRestart = worldRestart;
        }

        /** 声明时给的注释（没有时上游同样返回 {@code null}）。 */
        public String getComment() {
            return comment;
        }

        /** {@code Builder#translation(String)} 给的翻译键（没有时为 {@code null}）。 */
        public String getTranslationKey() {
            return langKey;
        }

        /** 区间声明的上下界（没有区间时上游同样返回 {@code null}）。 */
        @SuppressWarnings("unchecked")
        public <V extends Comparable<? super V>> Range<V> getRange() {
            return (Range<V>) range;
        }

        /** {@code Builder#worldRestart()} 是否对这一个值生效。 */
        public boolean needsWorldRestart() {
            return worldRestart;
        }

        public Class<?> getClazz() {
            return clazz;
        }

        /** 这个值能不能被接受（{@link EnumValue#resolve} 走的就是这条路）。 */
        public boolean test(Object value) {
            return validator.test(value);
        }

        /** 把越界的值拉回边界（上游 {@code Range#correct} 的语义，配置文件读入时用）。 */
        public Object correct(Object value) {
            return range == null ? value : range.correct(value, getDefault());
        }

        public Object getDefault() {
            return supplier.get();
        }
    }

    /** 一个有上下界的可比较值（上游 {@code ForgeConfigSpec$Range}）。 */
    /**
     * 上游 {@code ForgeConfigSpec.BuilderContext}：Builder 处理「下一个声明」的上下文
     * （待用注释、翻译键、区间、是否要重启世界、值类型）。语义与上游一致：{@code ensureEmpty} 在
     * 声明读出后拒绝残留状态，{@code buildComment} 在注释全空白时按生产/开发环境分别警告与抛错。
     */
    private static class BuilderContext {
        private final List<String> comment = new LinkedList<>();
        private String langKey;
        private Range<?> range;
        private boolean worldRestart;
        private Class<?> clazz;

        private BuilderContext() {
        }

        public void addComment(String value) {
            comment.add(Objects.requireNonNull(value, "Passed in null value for comment"));
        }

        public void clearComment() {
            comment.clear();
        }

        public boolean hasComment() {
            return !comment.isEmpty();
        }

        public String buildComment() {
            return buildComment(List.of("unknown", "unknown"));
        }

        public String buildComment(List<String> path) {
            if (comment.stream().allMatch(String::isBlank)) {
                if (!net.minecraftforge.fml.loading.FMLEnvironment.production) {
                    throw new IllegalStateException("Can not build comment for config option " + String.join(".", path)
                            + " as it comprises entirely of blank lines/whitespace. This is not allowed as it causes a "
                            + "\"constantly correcting config\" bug with NightConfig in Forge's config system.");
                }
                return "A developer of this mod has defined this config option with a blank comment, which causes "
                        + "obscure bugs in Forge's config system and will cause a crash in the future. Please report this "
                        + "to the mod author.";
            }
            return String.join(LINE_SEPARATOR, comment);
        }

        public void setTranslationKey(String value) {
            langKey = value;
        }

        public String getTranslationKey() {
            return langKey;
        }

        public <V extends Comparable<? super V>> void setRange(Range<V> value) {
            range = value;
            setClazz(value.getClazz());
        }

        @SuppressWarnings("unchecked")
        public <V extends Comparable<? super V>> Range<V> getRange() {
            return (Range<V>) range;
        }

        public void worldRestart() {
            worldRestart = true;
        }

        public boolean needsWorldRestart() {
            return worldRestart;
        }

        public void setClazz(Class<?> clazz) {
            this.clazz = clazz;
        }

        public Class<?> getClazz() {
            return clazz;
        }

        public void ensureEmpty() {
            validate(hasComment(), "Non-empty comment when empty expected");
            validate(langKey, "Non-null translation key when null expected");
            validate(range, "Non-null range when null expected");
            validate(worldRestart, "Dangeling world restart value set to true");
        }

        private void validate(Object value, String message) {
            if (value != null) {
                throw new IllegalStateException(message);
            }
        }

        private void validate(boolean value, String message) {
            if (value) {
                throw new IllegalStateException(message);
            }
        }
    }

    public static class Range<V extends Comparable<? super V>> implements Predicate<Object> {

        private final Class<? extends V> clazz;
        private final V min;
        private final V max;

        Range(Class<V> clazz, V min, V max) {
            this.clazz = Objects.requireNonNull(clazz, "clazz");
            this.min = Objects.requireNonNull(min, "min");
            this.max = Objects.requireNonNull(max, "max");
            if (this.min.compareTo(this.max) > 0) {
                throw new IllegalArgumentException("ForgeConfigSpec 区间上下界反了: [" + min + "," + max + "]");
            }
        }

        public Class<? extends V> getClazz() {
            return clazz;
        }

        public V getMin() {
            return min;
        }

        public V getMax() {
            return max;
        }

        @Override
        public boolean test(Object value) {
            return clazz.isInstance(value) && within(clazz.cast(value));
        }

        private boolean within(V value) {
            return min.compareTo(value) <= 0 && max.compareTo(value) >= 0;
        }

        /** 越界时拉回最近的边界；取不成该类型时退回默认值。 */
        public Object correct(Object value, Object defaultValue) {
            return clazz.isInstance(value) ? clamp(clazz.cast(value)) : defaultValue;
        }

        private V clamp(V value) {
            if (min.compareTo(value) > 0) {
                return min;
            }
            return max.compareTo(value) < 0 ? max : value;
        }

        @Override
        public String toString() {
            return "Range [min=" + min + ", max=" + max + "]";
        }
    }

    /** 配置声明器：模组用它链式写出整棵配置树。 */
    public static class Builder {

        /**
         * 上游最常见的静态初始化写法：{@code SPEC = new Builder().configure(Common::new)}。
         *
         * <p>语义与上游一致：用这个 builder 调一次工厂，再 {@code build()}，把两者装进 {@code Pair}——
         * 值的第一个分量是工厂的产物（通常是模组自己的配置持有类），第二个才是 spec。
         */
        public <T> org.apache.commons.lang3.tuple.Pair<T, ForgeConfigSpec> configure(
                Function<Builder, T> factory) {
            Objects.requireNonNull(factory, "configure.factory");
            T built = factory.apply(this);
            return org.apache.commons.lang3.tuple.Pair.of(built, build());
        }

        private final List<ConfigValue<?>> values = new ArrayList<>();
        private final List<String> currentPath = new ArrayList<>();
        private final List<String> pendingComments = new ArrayList<>();
        private String pendingLangKey;
        private boolean pendingWorldRestart;
        /** 每一节的注释（上游 {@code levelComments}）：{@code push} 时把待用的注释记到该节路径上。 */
        private final Map<List<String>, String> levelComments = new LinkedHashMap<>();
        /** 每一节的翻译键（上游 {@code levelTranslationKeys}）。 */
        private final Map<List<String>, String> levelTranslationKeys = new LinkedHashMap<>();

        /** 上游无参构造器（模组最常见的第一行就是 {@code new ForgeConfigSpec.Builder()}）。 */
        public Builder() {}

        /**
         * 对 builder 做一段配置的回调（对标上游 {@code ForgeConfigSpec.Builder.BuilderConsumer}）。
         *
         * <p>上游形态是 {@code public interface BuilderConsumer { void accept(Builder); }}，
         * 声明在 {@code Builder} 里、只有一个抽象成员，所以是函数式接口——模组的
         * {@code .configure(...)} 一族写法可以直接传 lambda / 方法引用。
         */
        @FunctionalInterface
        public interface BuilderConsumer {

            void accept(Builder builder);
        }

        /** 给下一个声明加一行注释；注释只影响配置文件的可读性，不影响取值。 */
        public Builder comment(String comment) {
            pendingComments.add(Objects.requireNonNull(comment, "comment"));
            return this;
        }

        /** 给下一个声明加多行注释。 */
        public Builder comment(String... lines) {
            for (String line : Objects.requireNonNull(lines, "lines")) {
                comment(line);
            }
            return this;
        }

        /**
         * 给下一个声明加翻译键（上游用法：{@code builder.translation("modid.config.foo").define(...)}）。
         *
         * <p>键<b>必须被记下来</b>：模组的语言文件按这个键找这条配置的显示名，
         * 声明完就丢等于让玩家的界面上出现原始路径。
         */
        public Builder translation(String translationKey) {
            this.pendingLangKey = Objects.requireNonNull(translationKey, "translationKey");
            return this;
        }

        /**
         * 声明下一个值要重启世界才生效（上游语义：写进 spec，由 FML 在配置界面上提示玩家）。
         *
         * <p>我们没有配置界面，所以这条标记当前没有读者；它仍然必须被记住——
         * 模组声明了「改它要重启」，事后读回却是 {@code false} 就是撒谎。
         */
        public Builder worldRestart() {
            this.pendingWorldRestart = true;
            return this;
        }

        /** 进一节：之后的键都在它下面（上游同样先按 {@code .} 切）。 */
        public Builder push(String section) {
            return push(split(section));
        }

        /** 一次进多节（上游 {@code push(List)}）：待用的注释／翻译键记到新节上，然后清掉它们。 */
        public Builder push(List<String> section) {
            currentPath.addAll(Objects.requireNonNull(section, "section"));
            List<String> level = List.copyOf(currentPath);
            if (!pendingComments.isEmpty()) {
                levelComments.put(level, String.join(LINE_SEPARATOR, pendingComments));
                pendingComments.clear();
            }
            if (pendingLangKey != null) {
                levelTranslationKeys.put(level, pendingLangKey);
                pendingLangKey = null;
            }
            return this;
        }

        /** 退一节。空栈时抛——上游同样不接受多余的 pop，静默忽略会让整棵树错位。 */
        public Builder pop() {
            if (currentPath.isEmpty()) {
                throw new IllegalStateException("ForgeConfigSpec.Builder#pop 在没有 push 的情况下被调用："
                        + "配置树会因此错位，上游同样拒绝");
            }
            currentPath.remove(currentPath.size() - 1);
            return this;
        }

        /** 一次退多节（上游 {@code pop(int)}）；退得比进得多同样拒。 */
        public Builder pop(int count) {
            if (count < 0 || count > currentPath.size()) {
                throw new IllegalArgumentException("ForgeConfigSpec.Builder#pop(int) 退 " + count
                        + " 节，但当前只有 " + currentPath.size() + " 节：" + currentPath);
            }
            for (int index = 0; index < count; index++) {
                pop();
            }
            return this;
        }

        // ---------------------------------------------------------------- define

        /** 布尔项（模组最常用的一条：语料里 26 次引用）。 */
        public BooleanValue define(String key, boolean defaultValue) {
            return declareBoolean(split(key), () -> defaultValue);
        }

        /** 布尔项（路径表形态）。 */
        public BooleanValue define(List<String> key, boolean defaultValue) {
            return declareBoolean(key, () -> defaultValue);
        }

        /** 布尔项（供应者形态：默认值在声明时才取）。 */
        public BooleanValue define(String key, Supplier<Boolean> defaultSupplier) {
            return declareBoolean(split(key), defaultSupplier);
        }

        /** 布尔项（供应者 + 路径表）。 */
        public BooleanValue define(List<String> key, Supplier<Boolean> defaultSupplier) {
            return declareBoolean(key, defaultSupplier);
        }

        /** 任意类型的项（擦除后就是 {@code ConfigValue}）。 */
        public <T> ConfigValue<T> define(String key, T defaultValue) {
            return declareValue(split(key), () -> defaultValue, nonNull(), Object.class);
        }

        /** 任意类型的项（路径表形态）。 */
        public <T> ConfigValue<T> define(List<String> key, T defaultValue) {
            return declareValue(key, () -> defaultValue, nonNull(), Object.class);
        }

        /** 带校验器的项。 */
        public <T> ConfigValue<T> define(String key, T defaultValue, Predicate<Object> validator) {
            return declareValue(split(key), () -> defaultValue, validator, Object.class);
        }

        /** 带校验器的项（路径表形态）。 */
        public <T> ConfigValue<T> define(List<String> key, T defaultValue, Predicate<Object> validator) {
            return declareValue(key, () -> defaultValue, validator, Object.class);
        }

        /** 带校验器、默认值由供应者给的项。 */
        public <T> ConfigValue<T> define(String key, Supplier<T> defaultSupplier, Predicate<Object> validator) {
            return declareValue(split(key), defaultSupplier, validator, Object.class);
        }

        /** 带校验器、默认值由供应者给的项（路径表形态）。 */
        public <T> ConfigValue<T> define(List<String> key, Supplier<T> defaultSupplier, Predicate<Object> validator) {
            return declareValue(key, defaultSupplier, validator, Object.class);
        }

        /** 带校验器与显式类型的项（上游用它把元素类型记进 spec）。 */
        public <T> ConfigValue<T> define(List<String> key, Supplier<T> defaultSupplier, Predicate<Object> validator,
                Class<?> clazz) {
            return declareValue(key, defaultSupplier, validator, clazz);
        }

        /**
         * 用一个现成的 {@link ValueSpec} 声明（上游的最终形态：其余 {@code define} 都归到它）。
         *
         * <p>上游字节码里这个方法只做三件事：拼当前节、把默认值写进存储、重置声明上下文——
         * <b>不校验默认值</b>。我们同一口径，见 {@link ConfigValue#get()} 的注释。
         */
        public <T> ConfigValue<T> define(List<String> key, ValueSpec spec, Supplier<T> defaultSupplier) {
            Objects.requireNonNull(spec, "spec");
            ConfigValue<T> value = new ConfigValue<>(this, fullPath(key), defaultSupplier, spec);
            values.add(value);
            return value;
        }

        // ------------------------------------------------------- defineInRange

        /** 泛型区间项：上游 {@code (String, V, V, V, Class<V>)}，模组自定义可比较类型走这条。 */
        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(
                String key, V defaultValue, V min, V max, Class<V> clazz) {
            return declareRange(split(key), () -> defaultValue, min, max, clazz);
        }

        /** 泛型区间项（路径表形态）。 */
        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(
                List<String> key, V defaultValue, V min, V max, Class<V> clazz) {
            return declareRange(key, () -> defaultValue, min, max, clazz);
        }

        /** 泛型区间项（默认值由供应者给）。 */
        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(
                String key, Supplier<V> defaultSupplier, V min, V max, Class<V> clazz) {
            return declareRange(split(key), defaultSupplier, min, max, clazz);
        }

        /** 泛型区间项（供应者 + 路径表）。 */
        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(
                List<String> key, Supplier<V> defaultSupplier, V min, V max, Class<V> clazz) {
            return declareRange(key, defaultSupplier, min, max, clazz);
        }

        /** 整数区间项。 */
        public IntValue defineInRange(String key, int defaultValue, int min, int max) {
            return declareInt(split(key), () -> defaultValue, min, max);
        }

        /** 整数区间项（路径表形态）。 */
        public IntValue defineInRange(List<String> key, int defaultValue, int min, int max) {
            return declareInt(key, () -> defaultValue, min, max);
        }

        /** 整数区间项（默认值由供应者给）。 */
        public IntValue defineInRange(String key, Supplier<Integer> defaultSupplier, int min, int max) {
            return declareInt(split(key), defaultSupplier, min, max);
        }

        /** 整数区间项（供应者 + 路径表）。 */
        public IntValue defineInRange(List<String> key, Supplier<Integer> defaultSupplier, int min, int max) {
            return declareInt(key, defaultSupplier, min, max);
        }

        /** 浮点区间项。 */
        public DoubleValue defineInRange(String key, double defaultValue, double min, double max) {
            return declareDouble(split(key), () -> defaultValue, min, max);
        }

        /** 浮点区间项（路径表形态）。 */
        public DoubleValue defineInRange(List<String> key, double defaultValue, double min, double max) {
            return declareDouble(key, () -> defaultValue, min, max);
        }

        /** 浮点区间项（默认值由供应者给）。 */
        public DoubleValue defineInRange(String key, Supplier<Double> defaultSupplier, double min, double max) {
            return declareDouble(split(key), defaultSupplier, min, max);
        }

        /** 浮点区间项（供应者 + 路径表）。 */
        public DoubleValue defineInRange(List<String> key, Supplier<Double> defaultSupplier, double min, double max) {
            return declareDouble(key, defaultSupplier, min, max);
        }

        /** 长整数区间项。 */
        public LongValue defineInRange(String key, long defaultValue, long min, long max) {
            return declareLong(split(key), () -> defaultValue, min, max);
        }

        /** 长整数区间项（路径表形态）。 */
        public LongValue defineInRange(List<String> key, long defaultValue, long min, long max) {
            return declareLong(key, () -> defaultValue, min, max);
        }

        /** 长整数区间项（默认值由供应者给）。 */
        public LongValue defineInRange(String key, Supplier<Long> defaultSupplier, long min, long max) {
            return declareLong(split(key), defaultSupplier, min, max);
        }

        /** 长整数区间项（供应者 + 路径表）。 */
        public LongValue defineInRange(List<String> key, Supplier<Long> defaultSupplier, long min, long max) {
            return declareLong(key, defaultSupplier, min, max);
        }

        // -------------------------------------------------------- defineInList

        /** 取值必须落在给定集合里。 */
        public <T> ConfigValue<T> defineInList(String key, T defaultValue, Collection<? extends T> acceptableValues) {
            return declareInList(split(key), () -> defaultValue, acceptableValues);
        }

        /** 取值必须落在给定集合里（默认值由供应者给）。 */
        public <T> ConfigValue<T> defineInList(
                String key, Supplier<T> defaultSupplier, Collection<? extends T> acceptableValues) {
            return declareInList(split(key), defaultSupplier, acceptableValues);
        }

        /** 取值必须落在给定集合里（路径表形态）。 */
        public <T> ConfigValue<T> defineInList(
                List<String> key, T defaultValue, Collection<? extends T> acceptableValues) {
            return declareInList(key, () -> defaultValue, acceptableValues);
        }

        /** 取值必须落在给定集合里（供应者 + 路径表）。 */
        public <T> ConfigValue<T> defineInList(
                List<String> key, Supplier<T> defaultSupplier, Collection<? extends T> acceptableValues) {
            return declareInList(key, defaultSupplier, acceptableValues);
        }

        // ------------------------------------------------------------ lists

        /** 列表项；{@code validator} 校验每个元素。 */
        public <T> ConfigValue<List<? extends T>> defineList(
                String key, List<? extends T> defaultValue, Predicate<Object> validator) {
            return declareList(split(key), () -> List.copyOf(defaultValue), validator);
        }

        /** 列表项（默认表由供应者给）。 */
        public <T> ConfigValue<List<? extends T>> defineList(
                String key, Supplier<List<? extends T>> defaultSupplier, Predicate<Object> validator) {
            return declareList(split(key), defaultSupplier, validator);
        }

        /** 列表项（路径表形态）。 */
        public <T> ConfigValue<List<? extends T>> defineList(
                List<String> key, List<? extends T> defaultValue, Predicate<Object> validator) {
            return declareList(key, () -> List.copyOf(defaultValue), validator);
        }

        /** 列表项（供应者 + 路径表）。 */
        public <T> ConfigValue<List<? extends T>> defineList(
                List<String> key, Supplier<List<? extends T>> defaultSupplier, Predicate<Object> validator) {
            return declareList(key, defaultSupplier, validator);
        }

        /** 空表也合法的列表项。 */
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(
                String key, List<? extends T> defaultValue, Predicate<Object> validator) {
            return declareListAllowEmpty(split(key), () -> List.copyOf(defaultValue), validator);
        }

        /** 空表也合法的列表项（默认表由供应者给）。 */
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(
                String key, Supplier<List<? extends T>> defaultSupplier, Predicate<Object> validator) {
            return declareListAllowEmpty(split(key), defaultSupplier, validator);
        }

        /** 空表也合法的列表项（路径表形态）。 */
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(
                List<String> key, List<? extends T> defaultValue, Predicate<Object> validator) {
            return declareListAllowEmpty(key, () -> List.copyOf(defaultValue), validator);
        }

        /** 空表也合法的列表项（供应者 + 路径表）。 */
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(
                List<String> key, Supplier<List<? extends T>> defaultSupplier, Predicate<Object> validator) {
            return declareListAllowEmpty(key, defaultSupplier, validator);
        }

        // ----------------------------------------------------------- defineEnum

        /**
         * 枚举项（二参形态）。白名单 = 该枚举的全部常量，取值方式 {@link EnumGetMethod#NAME_IGNORECASE}。
         *
         * <p>两者都照上游字节码：上游先 {@code getDeclaringClass().getEnumConstants()} 当白名单传给
         * 集合重载，集合重载再把 converter 缺省成 {@code NAME_IGNORECASE}。
         */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue) {
            return defineEnum(split(key), defaultValue);
        }

        /** 枚举项（二参形态，路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue) {
            Class<V> clazz = typeOf(defaultValue);
            return declareEnumWithWhitelist(key, () -> defaultValue, EnumGetMethod.NAME_IGNORECASE,
                    allValues(clazz), clazz);
        }

        /** 枚举项 + 显式取值方式（白名单仍为全部常量，与上游一致）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, EnumGetMethod converter) {
            return defineEnum(split(key), defaultValue, converter);
        }

        /** 枚举项 + 显式取值方式（路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue, EnumGetMethod converter) {
            Class<V> clazz = typeOf(defaultValue);
            return declareEnumWithWhitelist(key, () -> defaultValue, Objects.requireNonNull(converter, "converter"),
                    allValues(clazz), clazz);
        }

        /** 枚举项 + 白名单（varargs）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                V... acceptableValues) {
            return defineEnum(split(key), defaultValue, acceptableValues);
        }

        /** 枚举项 + 白名单（varargs，路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                V... acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE, acceptableValues);
        }

        /** 枚举项 + 显式取值方式 + 白名单（varargs）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                EnumGetMethod converter, V... acceptableValues) {
            return defineEnum(split(key), defaultValue, converter, acceptableValues);
        }

        /** 枚举项 + 显式取值方式 + 白名单（varargs，路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                EnumGetMethod converter, V... acceptableValues) {
            return defineEnum(key, defaultValue, converter, Arrays.asList(acceptableValues));
        }

        /** 枚举项 + 白名单（集合形态）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                Collection<V> acceptableValues) {
            return defineEnum(split(key), defaultValue, acceptableValues);
        }

        /** 枚举项 + 白名单（集合形态，路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                Collection<V> acceptableValues) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE, acceptableValues);
        }

        /** 枚举项 + 显式取值方式 + 白名单（集合形态）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                EnumGetMethod converter, Collection<V> acceptableValues) {
            return defineEnum(split(key), defaultValue, converter, acceptableValues);
        }

        /** 枚举项 + 显式取值方式 + 白名单（集合形态，路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                EnumGetMethod converter, Collection<V> acceptableValues) {
            List<V> allowed = new ArrayList<>(Objects.requireNonNull(acceptableValues, "acceptableValues"));
            return declareEnumWithWhitelist(key, () -> defaultValue, Objects.requireNonNull(converter, "converter"),
                    allowed, typeOf(defaultValue));
        }

        /** 枚举项 + 谓词（缺省取值方式 {@code NAME_IGNORECASE}）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, Predicate<Object> validator) {
            return defineEnum(split(key), defaultValue, validator);
        }

        /** 枚举项 + 谓词（路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                Predicate<Object> validator) {
            return defineEnum(key, defaultValue, EnumGetMethod.NAME_IGNORECASE, validator);
        }

        /** 枚举项 + 显式取值方式 + 谓词。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue,
                EnumGetMethod converter, Predicate<Object> validator) {
            return defineEnum(split(key), defaultValue, converter, validator);
        }

        /** 枚举项 + 显式取值方式 + 谓词（路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, V defaultValue,
                EnumGetMethod converter, Predicate<Object> validator) {
            return declareEnum(key, () -> defaultValue, Objects.requireNonNull(converter, "converter"),
                    Objects.requireNonNull(validator, "validator"), typeOf(defaultValue), List.of(), false);
        }

        /** 枚举项 + 供应者 + 谓词 + 显式枚举类型（缺省取值方式 {@code NAME_IGNORECASE}）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, Supplier<V> defaultSupplier,
                Predicate<Object> validator, Class<V> clazz) {
            return defineEnum(split(key), defaultSupplier, validator, clazz);
        }

        /** 枚举项 + 供应者 + 谓词 + 显式枚举类型（路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, Supplier<V> defaultSupplier,
                Predicate<Object> validator, Class<V> clazz) {
            return defineEnum(key, defaultSupplier, EnumGetMethod.NAME_IGNORECASE, validator, clazz);
        }

        /** 枚举项 + 供应者 + 显式取值方式 + 谓词 + 显式枚举类型。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, Supplier<V> defaultSupplier,
                EnumGetMethod converter, Predicate<Object> validator, Class<V> clazz) {
            return defineEnum(split(key), defaultSupplier, converter, validator, clazz);
        }

        /** 枚举项 + 供应者 + 显式取值方式 + 谓词 + 显式枚举类型（路径表）。 */
        public <V extends Enum<V>> EnumValue<V> defineEnum(List<String> key, Supplier<V> defaultSupplier,
                EnumGetMethod converter, Predicate<Object> validator, Class<V> clazz) {
            return declareEnum(key, Objects.requireNonNull(defaultSupplier, "defaultSupplier"),
                    Objects.requireNonNull(converter, "converter"), Objects.requireNonNull(validator, "validator"),
                    Objects.requireNonNull(clazz, "clazz"), List.of(), false);
        }

        /** 结束声明，产出一份 spec。 */
        public ForgeConfigSpec build() {
            ForgeConfigSpec spec = new ForgeConfigSpec(values, buildValues(values),
                    Map.copyOf(levelComments), Map.copyOf(levelTranslationKeys));
            for (ConfigValue<?> value : values) {
                value.owner = spec;
            }
            return spec;
        }

        /**
         * 把每个声明的默认值按路径写进一份 nightconfig 内存容器——上游 {@code build()} 做的是同一件事，
         * 也是 {@link ForgeConfigSpec#getRaw} 一族的答案来源。
         *
         * <p><b>为什么要真的建一份容器，而不是自己去实现 {@code getRaw}</b>：上游 {@code getRaw(String)} 与
         * {@code getRaw(List)} 是 {@code UnmodifiableConfig} 的 default/abstract 成员，由
         * {@code UnmodifiableConfigWrapper} 继承下来。自己再写一份就是同一个语义两个实现，读者分不清哪个是真的。
         */
        private static UnmodifiableConfig buildValues(List<ConfigValue<?>> declared) {
            Config config = Config.inMemory();
            for (ConfigValue<?> value : declared) {
                // 取**默认值**而不是 get()：build() 的时刻 spec 还没有挂到各值上（owner 在 build 末尾回填），
                // get() 在那时会拒绝；而这份容器装的本就是「声明里的默认值」，语义上也该问供应者。
                config.set(value.getPath(), value.getDefault());
            }
            return config;
        }

        // ------------------------------------------------------------- 内部实现

        private BooleanValue declareBoolean(List<String> key, Supplier<Boolean> defaultSupplier) {
            return declare(new BooleanValue(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, value -> value instanceof Boolean, Boolean.class)));
        }

        private <T> ConfigValue<T> declareValue(List<String> key, Supplier<T> defaultSupplier,
                Predicate<Object> validator, Class<?> clazz) {
            return declare(new ConfigValue<>(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, validator, clazz)));
        }

        private <V extends Comparable<? super V>> ConfigValue<V> declareRange(List<String> key,
                Supplier<V> defaultSupplier, V min, V max, Class<V> clazz) {
            Objects.requireNonNull(clazz, "clazz");
            Range<V> range = new Range<>(clazz, min, max);
            pendingComments.add("Range: " + range);
            return declare(new ConfigValue<>(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, range, clazz, range)));
        }

        private IntValue declareInt(List<String> key, Supplier<Integer> defaultSupplier, int min, int max) {
            Range<Integer> range = new Range<>(Integer.class, min, max);
            pendingComments.add("Range: " + range);
            return declare(new IntValue(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, range, Integer.class, range)));
        }

        private DoubleValue declareDouble(List<String> key, Supplier<Double> defaultSupplier, double min, double max) {
            Range<Double> range = new Range<>(Double.class, min, max);
            pendingComments.add("Range: " + range);
            return declare(new DoubleValue(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, range, Double.class, range)));
        }

        private LongValue declareLong(List<String> key, Supplier<Long> defaultSupplier, long min, long max) {
            Range<Long> range = new Range<>(Long.class, min, max);
            pendingComments.add("Range: " + range);
            return declare(new LongValue(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, range, Long.class, range)));
        }

        private <T> ConfigValue<T> declareInList(List<String> key, Supplier<T> defaultSupplier,
                Collection<? extends T> acceptableValues) {
            List<T> allowed = List.copyOf(Objects.requireNonNull(acceptableValues, "acceptableValues"));
            return declare(new ConfigValue<>(this, fullPath(key), defaultSupplier,
                    takeSpec(defaultSupplier, allowed::contains, Object.class)));
        }

        private <T> ConfigValue<List<? extends T>> declareList(List<String> key,
                Supplier<List<? extends T>> defaultSupplier, Predicate<Object> elementValidator) {
            Predicate<Object> validator = listOf(elementValidator);
            ValueSpec spec = takeSpec(defaultSupplier, validator, List.class, null,
                    (supplier, v, range, clazz, comment, langKey, worldRestart) ->
                            new ValueSpec(supplier, v, range, clazz, comment, langKey, worldRestart) {
                                @Override
                                public Object correct(Object value) {
                                    if (value == null || !(value instanceof java.util.List<?> list)
                                            || list.isEmpty()) {
                                        return this.getDefault();
                                    }
                                    java.util.List<Object> copy = new java.util.ArrayList<>(list);
                                    copy.removeIf(elementValidator.negate());
                                    if (copy.isEmpty()) {
                                        return this.getDefault();
                                    }
                                    return copy;
                                }
                            });
            return declare(new ConfigValue<>(this, fullPath(key), defaultSupplier, spec));
        }

        private <T> ConfigValue<List<? extends T>> declareListAllowEmpty(List<String> key,
                Supplier<List<? extends T>> defaultSupplier, Predicate<Object> elementValidator) {
            Predicate<Object> validator = listOf(elementValidator);
            ValueSpec spec = takeSpec(defaultSupplier, validator, List.class, null,
                    (supplier, v, range, clazz, comment, langKey, worldRestart) ->
                            new ValueSpec(supplier, v, range, clazz, comment, langKey, worldRestart) {
                                @Override
                                public Object correct(Object value) {
                                    if (value == null || !(value instanceof java.util.List<?> list)) {
                                        return this.getDefault();
                                    }
                                    java.util.List<Object> copy = new java.util.ArrayList<>(list);
                                    copy.removeIf(elementValidator.negate());
                                    if (copy.isEmpty()) {
                                        return this.getDefault();
                                    }
                                    return copy;
                                }
                            });
            return declare(new ConfigValue<>(this, fullPath(key), defaultSupplier, spec));
        }

        private interface SpecMaker {
            ValueSpec make(Supplier<?> defaultSupplier, Predicate<Object> validator, Range<?> range,
                    Class<?> clazz, String comment, String langKey, boolean worldRestart);
        }

        /**
         * 20 条 {@code defineEnum} 的唯一落点。
         *
         * <p>五样数据在这里一次成型：路径、默认值供应者、{@code EnumGetMethod}、枚举类型、白名单。
         * 白名单同时充当校验器（{@code acceptance} 由同一个集合派生），不存两份。
         *
         * <p>上游还会把「允许的取值」写成一行注释（字节码里 {@code Collectors.joining(", ")} 后接
         * {@code comment(...)}），这里照做——玩家在配置文件里看到的就是哪些值能写。
         */
        private <V extends Enum<V>> EnumValue<V> declareEnum(List<String> key, Supplier<V> defaultSupplier,
                EnumGetMethod converter, Predicate<Object> acceptance, Class<V> clazz,
                List<V> allowedValues, boolean whitelistDeclared) {
            pendingComments.add("Allowed Values: " + names(clazz, acceptance));
            ValueSpec spec = takeSpec(defaultSupplier, acceptance, clazz);
            return declare(new EnumValue<>(this, fullPath(key), defaultSupplier, converter, clazz,
                    allowedValues, whitelistDeclared, spec));
        }

        /** 白名单形态的统一入口：白名单既是数据也是校验器，共用同一个实例。 */
        private <V extends Enum<V>> EnumValue<V> declareEnumWithWhitelist(List<String> key,
                Supplier<V> defaultSupplier, EnumGetMethod converter, List<V> allowedValues, Class<V> clazz) {
            List<V> allowed = List.copyOf(allowedValues);
            return declareEnum(key, defaultSupplier, converter, allowed::contains, clazz, allowed, true);
        }

        private <V extends ConfigValue<?>> V declare(V value) {
            values.add(value);
            return value;
        }

        private static <V extends Enum<V>> Class<V> typeOf(V defaultValue) {
            return Objects.requireNonNull(defaultValue, "defaultValue").getDeclaringClass();
        }

        /** 该枚举的全部常量（上游二参族先把它们当白名单传下去）。 */
        private static <V extends Enum<V>> List<V> allValues(Class<V> clazz) {
            return Arrays.asList(clazz.getEnumConstants());
        }

        /** 上游把白名单写进注释时用的是枚举常量名，按 {@code ", "} 连接。 */
        private static <V extends Enum<V>> String names(Class<V> clazz, Predicate<Object> shown) {
            return Arrays.stream(clazz.getEnumConstants())
                    .filter(shown)
                    .map(Enum::name)
                    .collect(Collectors.joining(", "));
        }

        private List<String> fullPath(List<String> key) {
            List<String> full = new ArrayList<>(currentPath.size() + key.size());
            full.addAll(currentPath);
            full.addAll(key);
            return List.copyOf(full);
        }

        private ValueSpec takeSpec(Supplier<?> defaultSupplier, Predicate<Object> validator, Class<?> clazz) {
            return takeSpec(defaultSupplier, validator, clazz, null);
        }

        /**
         * 取走「下一个声明」的上下文并清空它。
         *
         * <p>上游同一口径：注释、翻译键、重启标记只对它后面那一个声明生效；
         * 不清空会让第二条配置莫名带上第一条的注释，而玩家看到的是一份错位的配置文件。
         */
        private ValueSpec takeSpec(Supplier<?> defaultSupplier, Predicate<Object> validator, Class<?> clazz,
                Range<?> range) {
            return takeSpec(defaultSupplier, validator, clazz, range,
                    (s, v, r, c, comment, langKey, worldRestart) ->
                            new ValueSpec(s, v, r, c, comment, langKey, worldRestart));
        }

        private ValueSpec takeSpec(Supplier<?> defaultSupplier, Predicate<Object> validator, Class<?> clazz,
                Range<?> range, SpecMaker maker) {
            ValueSpec spec = maker.make(defaultSupplier, validator, range, clazz,
                    pendingComments.isEmpty() ? null : String.join(LINE_SEPARATOR, pendingComments),
                    pendingLangKey, pendingWorldRestart);
            pendingComments.clear();
            pendingLangKey = null;
            pendingWorldRestart = false;
            return spec;
        }

        /** 上游 {@code define} 家族的默认校验器：只拒绝 {@code null}。 */
        private static Predicate<Object> nonNull() {
            return value -> value != null;
        }

        /** 列表项：值本身得是表且每个元素都过校验器。 */
        private static Predicate<Object> listOf(Predicate<Object> elementValidator) {
            Objects.requireNonNull(elementValidator, "validator");
            return value -> value instanceof List<?> list && list.stream().allMatch(elementValidator);
        }
            // region forge1211gen2 net/minecraftforge/common/ForgeConfigSpec$Builder
        public net.minecraftforge.common.ForgeConfigSpec.ByteValue defineInRange(java.lang.String a0, byte a1, byte a2, byte a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;BBB)Lnet/minecraftforge/common/ForgeConfigSpec$ByteValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.FloatValue defineInRange(java.lang.String a0, float a1, float a2, float a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;FFF)Lnet/minecraftforge/common/ForgeConfigSpec$FloatValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ByteValue defineInRange(java.lang.String a0, java.util.function.Supplier a1, byte a2, byte a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;Ljava/util/function/Supplier;BB)Lnet/minecraftforge/common/ForgeConfigSpec$ByteValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.FloatValue defineInRange(java.lang.String a0, java.util.function.Supplier a1, float a2, float a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;Ljava/util/function/Supplier;FF)Lnet/minecraftforge/common/ForgeConfigSpec$FloatValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ShortValue defineInRange(java.lang.String a0, java.util.function.Supplier a1, short a2, short a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;Ljava/util/function/Supplier;SS)Lnet/minecraftforge/common/ForgeConfigSpec$ShortValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ShortValue defineInRange(java.lang.String a0, short a1, short a2, short a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/lang/String;SSS)Lnet/minecraftforge/common/ForgeConfigSpec$ShortValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ByteValue defineInRange(java.util.List a0, byte a1, byte a2, byte a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;BBB)Lnet/minecraftforge/common/ForgeConfigSpec$ByteValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.FloatValue defineInRange(java.util.List a0, float a1, float a2, float a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;FFF)Lnet/minecraftforge/common/ForgeConfigSpec$FloatValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ByteValue defineInRange(java.util.List a0, java.util.function.Supplier a1, byte a2, byte a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;Ljava/util/function/Supplier;BB)Lnet/minecraftforge/common/ForgeConfigSpec$ByteValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.FloatValue defineInRange(java.util.List a0, java.util.function.Supplier a1, float a2, float a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;Ljava/util/function/Supplier;FF)Lnet/minecraftforge/common/ForgeConfigSpec$FloatValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ShortValue defineInRange(java.util.List a0, java.util.function.Supplier a1, short a2, short a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;Ljava/util/function/Supplier;SS)Lnet/minecraftforge/common/ForgeConfigSpec$ShortValue;");
        }
        public net.minecraftforge.common.ForgeConfigSpec.ShortValue defineInRange(java.util.List a0, short a1, short a2, short a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeConfigSpec.Builder#defineInRange(Ljava/util/List;SSS)Lnet/minecraftforge/common/ForgeConfigSpec$ShortValue;");
        }
        // endregion forge1211gen2
    }

    /**
     * 配置还没挂上就有人取值时留一行痕（一次运行一行）。
     *
     * <p>这时答的是声明里的默认值——与上游「配置文件不存在」时的行为一致，但玩家与模组都得知道
     * 「这次答的不是文件里的值」，否则改完配置文件没反应而日志里一个字都没有。
     */
    private static void reportDefaultsOnce() {
        if (defaultsReported) {
            return;
        }
        defaultsReported = true;
        System.out.println(DEFAULTS_ONLY + ": 有一处配置在配置文件挂上之前被取值，这次答的是声明里的默认值"
                + "（文件存在时，声明的值会在配置加载后改成文件里的值）");
    }
public static class ByteValue extends net.minecraftforge.common.ForgeConfigSpec.ConfigValue {
    public ByteValue() {
        super(null, null, null, null);
    }
}
public static class FloatValue extends net.minecraftforge.common.ForgeConfigSpec.ConfigValue {
    public FloatValue() {
        super(null, null, null, null);
    }
}
public static class ShortValue extends net.minecraftforge.common.ForgeConfigSpec.ConfigValue {
    public ShortValue() {
        super(null, null, null, null);
    }
}
}
