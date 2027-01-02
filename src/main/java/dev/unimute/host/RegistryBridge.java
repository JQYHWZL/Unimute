package dev.unimute.host;

import dev.unimute.failure.CapabilityGap;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.HostCodes;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * 注册桥：把模组经 Forge 垫片登记的延迟项转进原版注册表，并把「真的进去了几条」记成记录表。
 *
 * <p>为什么必须有这一层：Forge 模组登记的是 {@code DeferredRegister} 的延迟项，落地时刻由事件总线派发
 * {@code RegisterEvent} 决定。我们的事件总线还没接进启动路径，所以落地不能靠上游，只能由我们自己做——
 * 而且必须做得**可查**：每条落地留一行记录，落地失败带码记缺口，不许 catch 之后接着往下跑。
 *
 * <p>反射边界：本类属于应用加载器一侧，<b>不 import 任何垫片类型</b>（{@code net.minecraftforge.**}），
 * 也不 import 原版类型。原版入口一律用 {@code Class.forName(..., false, loader)} 在宿主加载器里按固定名字解析：
 * {@code net.minecraft.class_2378}（Registry）的 {@code method_10230(Registry, Identifier, Object)}、
 * {@code net.minecraft.class_7923}（BuiltInRegistries）里的注册表实例、{@code net.minecraft.class_2960}
 * （ResourceLocation）的 {@code (namespace, path)} 构造器。这样应用加载器侧的类加载器永远不需要看见游戏类型。
 *
 * <p>为什么注册表实例是「按自身的键」找的，不是按字段名找：原版字段名在 intermediary 里同样是混淆的
 * （{@code field_41177} 之类），拿字段名当判据等于把判据绑死在一张表上。这里遍历 {@code class_7923} 的静态字段，
 * 取每个值是 {@code class_2378} 的字段，读它自身的 {@code method_30517()}（ResourceKey）→
 * {@code method_29177()}（标识符），用标识符匹配「{@code minecraft:item}」这样的键。
 *
 * <p>三条不变式：
 * <ol>
 *   <li><b>只有真的调用成功才记记录表</b>：{@link Landed} 的产生点在 {@code method_10230} 返回之后。</li>
 *   <li><b>每个延迟项要么落地要么有缺口</b>：两条路的记录都带码（{@link CapabilityGapCodes}），不新增码。</li>
 *   <li><b>输出顺序与遍历顺序无关</b>：记录表按 (标识符, 注册表键) 排序，摘要行的 ids 取排序后的前三个。</li>
 * </ol>
 *
 * <p><b>证据口径</b>：单元夹具能证明的是「桥被调用」（账里有一条延迟项、缺口带码），不能证明「进了原版注册表」——
 * 后者要原版 {@code Bootstrap.bootStrap()} 跑过、注册表里有内容才谈得上，只能由真实启动给出。
 */
public final class RegistryBridge {

    /** 原版注册表接口（mojmap {@code net.minecraft.core.Registry}）。 */
    static final String VANILLA_REGISTRY = "net.minecraft.class_2378";

    /** 原版内建注册表集合（mojmap {@code net.minecraft.core.registries.BuiltInRegistries}）。 */
    static final String VANILLA_REGISTRIES = "net.minecraft.class_7923";

    /** 原版资源标识符（mojmap {@code net.minecraft.resources.ResourceLocation}）。 */
    static final String VANILLA_IDENTIFIER = "net.minecraft.class_2960";

    /** 原版注册表键（mojmap {@code net.minecraft.resources.ResourceKey}）。 */
    static final String VANILLA_RESOURCE_KEY = "net.minecraft.class_5321";

    /** {@code Registry.register(Registry, ResourceLocation, T)} 的 intermediary 名。 */
    static final String REGISTER_METHOD = "method_10230";

    /** {@code Registry#getKey()} 的 intermediary 名：返回这张表自己的 ResourceKey。 */
    static final String REGISTRY_KEY_METHOD = "method_30517";

    /**
     * {@code Registry#get(ResourceLocation)} 的 intermediary 名（取自索引 jar 的 {@code javap -p} 原样：
     * {@code public abstract java.lang.Object method_10223(net.minecraft.class_2960)}）。
     * 模组侧对应 {@code ForgeRegistries.X.getValue(id)}。
     */
    static final String REGISTRY_GET_METHOD = "method_10223";

    /**
     * {@code Registry#getKey(Object)} 的 intermediary 名（同上原样：
     * {@code public abstract net.minecraft.class_2960 method_10221(java.lang.Object)}）。
     * 模组侧对应 {@code ForgeRegistries.X.getKey(value)}。
     */
    static final String REGISTRY_GET_KEY_METHOD = "method_10221";

    /**
     * {@code Registry#entrySet()} 的 intermediary 名：{@code public abstract java.util.Set method_29722()}
     * （派生表 {@code mojmap-intermediary} 的 {@code net/minecraft/core/Registry} 行：
     * {@code entrySet} → {@code method_29722}，描述符 {@code ()Ljava/util/Set;}）。
     */
    static final String REGISTRY_ENTRIES_METHOD = "method_29722";

    /**
     * {@code ResourceKey.create(ResourceKey, ResourceLocation)} 的 intermediary 名：派生表里
     * {@code ResourceKey} 的 {@code create} 有两行，这一行描述符是
     * {@code (Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/resources/ResourceKey;}
     * → {@code method_29179}；另一行（两个 {@code ResourceLocation}）是 {@code method_29181}，按形参类型区分。
     */
    static final String RESOURCE_KEY_CREATE_METHOD = "method_29179";

    /** {@code ResourceKey#location()} 的 intermediary 名。 */
    static final String KEY_LOCATION_METHOD = "method_29177";

    /**
     * 注册表实例自报注册名的成员名：Forge 侧 {@code IForgeRegistry} 曾经有这个方法。
     *
     * <p>为什么要有这条退路：我们还没有 {@code ForgeRegistries}，夹具与将来的实现类用它把一个实例
     * 与自己那张表对上；只有它读不出、原版键也读不出时，才按能力缺口拒绝这一条（不猜表）。
     */
    static final String REGISTRY_NAME_METHOD = "registryKeyName";

    /** 落地失败（原版入口找不到 / 调用抛）的缺口码：属于「这个注册插槽我们还没接上」。 */
    static final String LANDING_GAP_CODE = CapabilityGapCodes.Code.REGISTRY_SLOT_UNSUPPORTED.code();

    /** 识不出目标注册表、或规则本身落地不了的缺口码：属于「调用可识别，但我们没有执行路径」。 */
    static final String UNMAPPED_GAP_CODE = CapabilityGapCodes.Code.REGISTRY_UNMAPPED.code();

    /** {@code RegisterEvent} 的二进名：既是反射加载用的类名，也是订阅扫描里那条事件类型的键。 */
    static final String REGISTER_EVENT_CLASS = "net.minecraftforge.registries.RegisterEvent";

    /** 原版标签键（mojmap {@code net.minecraft.tags.TagKey}）。 */
    static final String VANILLA_TAG_KEY = "net.minecraft.class_6862";

    /** 原版持有者集合（mojmap {@code net.minecraft.core.HolderSet}）。 */
    static final String VANILLA_HOLDER_SET = "net.minecraft.class_6885";

    /** 原版持有者（mojmap {@code net.minecraft.core.Holder}）。 */
    static final String VANILLA_HOLDER = "net.minecraft.class_6880";

    /**
     * {@code Registry#getTagNames()} 的 intermediary 名：{@code public abstract java.util.stream.Stream method_40273()}。
     *
     * <p>三处 Stream 零形参成员 {@code holders}/{@code getTags}/{@code getTagNames} 描述符完全相同，
     * 只能按「成员表里的位次」区分（同一份 jar 重映射，位次不变）：mojmap 第 39/40 行分别是
     * {@code getTags}/{@code getTagNames}，对应 intermediary 的 {@code method_40272}/{@code method_40273}。
     */
    static final String TAG_NAMES_METHOD = "method_40273";

    /**
     * {@code Registry#getTag(TagKey)} 的 intermediary 名：
     * {@code method_40266(net.minecraft.class_6862)Ljava/util/Optional;}——有这条标签就给 {@code HolderSet.Named}。
     */
    static final String TAG_METHOD = "method_40266";

    /**
     * {@code HolderSet#getRandomElement(RandomSource)} 的 intermediary 名：
     * {@code method_40243(net.minecraft.class_5819)Ljava/util/Optional;}。
     */
    static final String HOLDER_SET_RANDOM_METHOD = "method_40243";

    /** {@code HolderSet#stream()} 的 intermediary 名：{@code method_40239()Ljava/util/stream/Stream;}。 */
    static final String HOLDER_SET_STREAM_METHOD = "method_40239";

    /**
     * {@code Holder#value()} 的 intermediary 名：record 访问器 {@code comp_349()}。
     *
     * <p>为什么不按名字找：{@code class_6880} 里没有 {@code value} 这个名字，只有 {@code comp_349}——
     * 照 mojmap 名去反射会永远找不到，而那种「永远找不到」的判据会被当成「值不存在」。
     */
    static final String HOLDER_VALUE_METHOD = "comp_349";

    /** {@code TagKey.create(ResourceKey, ResourceLocation)} 的 intermediary 名：{@code method_40092}。 */
    static final String TAG_KEY_CREATE_METHOD = "method_40092";

    /** {@code TagKey#location()} 的 intermediary 名：record 访问器 {@code comp_327()}。 */
    static final String TAG_KEY_LOCATION_METHOD = "comp_327";

    /** 缺口记录表里「我方」的归属名：查询失败是我们自己的视野缺口，不许写成任何一个模组的 id。 */
    static final String HOST_SELF = "unimute";

    /** 声明分量没接线时 {@code registered=} 的取值：这是「没量过」，不是数字 0。 */
    static final String UNKNOWN = "UNKNOWN";

    private static final Object LOCK = new Object();

    /** 「能力缺席」的去重键：同一次运行里同一 (modId, 成员) 只记一行。 */
    private static final Set<String> ABSENCE_RECORDED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static boolean installed;
    private static List<Pending> pendings = new ArrayList<>();

    /**
     * 主线程（由 {@code HostLauncher} 拉起主线程时登记）。{@code null} 表示从没登记过——
     * 那时不做线程判断，行为与改前一致（测试线程与旧路径因此都不受影响）。
     */
    private static volatile Thread mainThread;

    /** 登记主线程：之后 `registerNow` 在**别的**线程上被调用时走安全排队，而不是直接落。 */
    public static void markMainThread(Thread thread) {
        mainThread = thread;
    }

    /**
     * 运行期（{@code RegisterEvent#register} / {@code DeferredRegister#register(bus)} 那两条路）产生的
     * **模组间冲突**：先攒在这里，由报告那一路 {@link #drainRuntimeConflicts()} 取走。
     *
     * <p>为什么必须攒：这两条路在模组字节码里被调用，它们拿到的冲突此前只写进一个**没有消费方**的局部表，
     * 然后 {@code return}——于是「两个模组抢同一个注册 id」在日志里、报表里、拒绝记录里都不存在，
     * 只表现为「某个注册项凭空没落地」。项目口径是冲突必须**显式拒绝并点名两侧**，所以这里把它接回
     * 同一个消费点（{@code HostLauncher.ReportSource#moreConflicts} 与 {@code HostRunner.execute}）。
     */
    private static final List<Conflict> RUNTIME_CONFLICTS = new ArrayList<>();

    /**
     * {@code install} 之前发生的延迟登记：**先记账、不拒绝**，install 时并进 {@link #pendings}。
     *
     * <p>为什么留这一格：模组的静态初始化时机由**类加载**决定，不由我们的装配顺序决定——
     * {@code ForgeMod} 的 {@code <clinit>} 就会在注册桥装好之前建 {@code DeferredRegister}。
     * 那种登记是真账（handle、供应者、目标表都在手里），拒绝它只会让一个正常的类初始化崩掉；
     * 而丢掉它则是静默少注册。两者都不许，所以它在这里等到 install。
     */
    private static List<Pending> beforeInstall = new ArrayList<>();
    /**
     * 本次运行的**注册声称**：谁往哪张表要放哪个 id（{@link Claim}）。
     *
     * <p>为什么它必须与 {@link Landed} 分开：记录表只记「真的落进去了的」，而唯一性要判的恰恰是
     * 「有没有两个单元想要同一格」——撞名的那一条永远进不了记录表（它在落地前就被挡下了）。
     * 所以在 {@link #landOne} 这一个卡口处先记声称，再判重：声称是事实，落地是结果。
     */
    private static List<Claim> claims = new ArrayList<>();
    private static List<HostRunner.Gap> recordedGaps = new ArrayList<>();
    /** 已记过的查询失败（表|查什么|原因）：查询可能每帧发生，缺口记录表不许跟着涨。 */
    private static Set<String> recordedQueryGaps = new java.util.TreeSet<>();
    /** 最近一次算出的摘要行：崩溃页与界面读它，不另算。 */
    private static Summary lastSummary;
    private static Map<Long, Object> landedValues = new HashMap<>();

    /**
     * 模组自建的动态注册表（{@code NewRegistryEvent#create} / {@code DeferredRegister.makeRegistry}）：
     * 表名 → 表实例。它们不在原版 {@code BuiltInRegistries} 索引里，所以落地侧必须先查这一张：
     * 命中就调表的 {@code register(String, Object)} 落进去，不命中才按原版注册表找。
     * 不查这里而直接拿表名去原版清单里找，会把模组自己建的表记成「原版没有这张表」。
     */
    private static final Map<String, Object> DYNAMIC_TABLES = new java.util.concurrent.ConcurrentHashMap<>();

    /** 已经收到过一次 NewRegistryEvent 的模组：每个模组只投一次；随 install/reset 一起清。 */
    private static final Set<String> NEW_REGISTRY_EVENT_DELIVERED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 本次运行的缺口首因账：同一条首因只展开一次（{@code #N} / {@code （同 #N）}），并在汇总里按首因分组计数。
     * 与 {@code pendings} 同寿命——一次运行一份，{@link #install()} 与 {@link #reset()} 都清空。
     */
    private static RootCauses rootCauses = new RootCauses();

    /** 「键 → 注册表实例」索引与产出它的加载器：同一个判断只算一次，换加载器才重算。 */
    private static volatile Map<String, Object> vanillaIndex;

    private static volatile ClassLoader vanillaIndexLoader;
    private static long nextHandle = 1L;

    private RegistryBridge() {}

    /**
     * 一条等待落地的延迟项。
     *
     * @param handle    句柄：{@code RegistryObject} 靠它来问「我落地了吗」
     * @param modId     归属模组（调用线程上的模组上下文，取不到时退回命名空间）
     * @param registry  目标注册表实例（{@code DeferredRegister.create(IForgeRegistry, ...)} 那条路），可为 null
     * @param registryId 目标注册表名（{@code minecraft:item} 这类）：{@code DeferredRegister.create(ResourceKey, ...)}
     *                  在登记时就能给出，落地时不必再靠表实例反射出来；为 null 时从 {@code registry} 推导
     * @param factory   造注册值的工厂：落地那一刻才调用，与上游 {@code DeferredRegister} 一致
     */
    record Pending(
            long handle,
            String modId,
            String namespace,
            String path,
            Object registry,
            String registryId,
            Supplier<?> factory,
            String declaration) {

        Pending {
            Objects.requireNonNull(modId, "pending.modId");
            Objects.requireNonNull(namespace, "pending.namespace");
            Objects.requireNonNull(path, "pending.path");
            Objects.requireNonNull(factory, "pending.factory");
            Objects.requireNonNull(declaration, "pending.declaration");
        }
    }

    /**
     * 一条注册声称：{@code modId} 要把 {@code identifier} 放进 {@code registryId} 这张表。
     *
     * <p>四个字段与 {@code plan/RegistrationFact} 一一对应（unitId / registryKey / identifier / sourceRef），
     * 所以唯一性那一档可以把运行期的事实直接喂给同一个键（{@link dev.unimute.plan.RegistrationFact#slot()}），
     * 不需要第二套「什么算同一格」的判据。
     *
     * @param registryId  注册表键（{@code minecraft:item} 这类）
     * @param identifier  完整 id（{@code namespace:path}）
     * @param modId       声称者（桥在登记时按命名空间归属；同一次运行里它是稳定的）
     * @param declaration 来处（人话：{@code DeferredRegister#…}、{@code RegisterEvent#…}）
     */
    public record Claim(String registryId, String identifier, String modId, String declaration) {

        public Claim {
            Objects.requireNonNull(registryId, "claim.registryId");
            Objects.requireNonNull(identifier, "claim.identifier");
            Objects.requireNonNull(modId, "claim.modId");
            Objects.requireNonNull(declaration, "claim.declaration");
        }

        /** 「同一格」的键：注册表 + 注册项 id，与 {@code plan/RegistrationFact#slot()} 同一形态。 */
        String slot() {
            return registryId + "#" + identifier;
        }

        /** 一行可审计记录。 */
        String line() {
            return "registry claim " + identifier + " kind=" + registryId + " mod=" + modId
                    + " from=" + declaration;
        }
    }

    /** 本次运行到目前为止的全部注册声称（去重后按 id、注册表、归属排序）。落地与不落地都在里面。 */
    public static List<Claim> claims() {
        synchronized (LOCK) {
            List<Claim> copy = new ArrayList<>(new java.util.LinkedHashSet<>(claims));
            copy.sort(java.util.Comparator.comparing(Claim::identifier)
                    .thenComparing(Claim::registryId)
                    .thenComparing(Claim::modId)
                    .thenComparing(Claim::declaration));
            return List.copyOf(copy);
        }
    }

    /** 一条真的落进原版注册表的注册：三个字段用来回答「哪个项、进哪张表、谁注册的」。 */
    public record Landed(String registryId, String identifier, String modId) {

        public Landed {
            Objects.requireNonNull(registryId, "landed.registryId");
            Objects.requireNonNull(identifier, "landed.identifier");
            Objects.requireNonNull(modId, "landed.modId");
        }

        /** 记录行：{@code registry registered <id> kind=<注册表键> mod=<模组>}。 */
        public String line() {
            return "registry registered " + identifier + " kind=" + registryId + " mod=" + modId;
        }
    }

    /** 一次落地的结论：真的进去的条目 + 全部带码的缺口。 */
    /**
     * 一条**模组间冲突**：两件模组往同一张原版注册表里注册了同一个 id。
     *
     * <p>为什么要与 {@link HostRunner.Gap} 分开：缺口是「我们还没做到」，冲突是模组之间自己打架。
     * 把重名记成缺口，玩家看到的是「我们的加载器少功能」，而真实原因是两个模组装了同一个物品 id——
     * 归因一错，坏的那件制品就永远不会被找出来。两个来源与完整 id 都必须留在记录里。
     */
    /** 冲突的两个来源是哪一种：两件模组（可重算的冲突见证），还是一件模组压在原版条目上（制品缺陷）。 */
    public enum Origin {
        MOD_VS_MOD,
        MOD_VS_VANILLA
    }

    public record Conflict(
            String code,
            String identifier,
            String firstModId,
            String secondModId,
            String detail,
            Origin origin) {

        public Conflict {
            if (code == null || code.isBlank()) {
                throw new IllegalArgumentException("conflict.code 不得为空");
            }
            if (identifier == null || identifier.isBlank()) {
                throw new IllegalArgumentException("conflict.identifier 不得为空");
            }
            if (firstModId == null || secondModId == null) {
                throw new IllegalArgumentException("冲突必须给出两个来源：" + firstModId + " / " + secondModId);
            }
            if (origin == null) {
                throw new IllegalArgumentException("冲突必须说清两个来源是哪一种：" + identifier);
            }
        }

        /** 一行可审计记录：{@code CONFLICT <code> id=<完整 id> first=<modA> second=<modB>}。 */
        public String line() {
            return "CONFLICT " + code + " id=" + identifier + " first=" + firstModId + " second=" + secondModId
                    + " detail=" + detail;
        }
    }

    public record Result(List<Landed> landed, List<HostRunner.Gap> gaps, List<Conflict> conflicts) {

        /** 老调用点：只关心落地与缺口时，冲突列表为空（没有任何冲突的调用点等价于这条）。 */
        public Result(List<Landed> landed, List<HostRunner.Gap> gaps) {
            this(landed, gaps, List.of());
        }

        public Result {
            landed = List.copyOf(landed);
            gaps = List.copyOf(gaps);
        }
    }

    /**
     * 启动摘要的七项行 + 记录表。
     *
     * <p>七项必须同一次取出、一行打印：分开取会印出自相矛盾的行（一条写着 matched=3、另一条写着 0 条注册）。
     *
     * <p><b>两条轴，不许折成一个数。</b>{@code scanned}/{@code matched}/{@code blocked}/
     * {@code executable}/{@code unmatched} 描述的是**我们看见了什么**（静态站点）；
     * {@code registered}/记录表描述的是**运行期真的调用成功了几条**（延迟项由模组字节码在运行期登记，
     * 一条站点可能对应多个落地项，也可能一个都不落地）。把两条轴相加，就等于把「我们看见了声明」
     * 算成「模组的东西进了注册表」。
     *
     * <p>静态轴内部有一条算得平的等式：{@code matched == executable + blocked}——
     * 每个命中的站点要么我们今天有执行路径（{@code executable}），要么在缺口里有一条点名它（{@code blocked}）。
     * 两栏由两处代码各自算出（{@code executable} 读种类判据，{@code blocked} 数真正产出的缺口），
     * 所以这条等式有内容：某个种类被判成没执行路径却不产缺口（藏记录），或者产了缺口其实是可执行的种类，
     * 都会在这里当场抛。
     *
     * @param scanned    扫过的类数
     * @param matched    命中规则表的注册站点数
     * @param executable 其中我们今天有执行路径的站点数
     * @param blocked    其中进了缺口记录表、逐条点名的站点数
     * @param unmatched  看起来像注册、但规则表没覆盖的调用数
     * @param landed     真的进了原版注册表的条目（{@code registered} 就是它的大小，不是扫描数）
     */
    /** 这一行是谁算的。两栏都要印：只印 {@code path} 仍可能把 {@code registered=0} 读成「扫描到 0 个」。 */
    public enum Route {
        /** 命令行路径：{@code HostRunner.execute} 跑过一次完整的绑定与落地。 */
        CLI("cli"),
        /** 游戏内路径：加载期只做扫描，落地要等引导跑过、延迟项在入口点里登记之后。 */
        GAME("game");

        private final String text;

        Route(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    /** 落地这件事到底做没做：{@code pending} 是自证的话，读的人不必从 0 里猜。 */
    public enum Landing {
        DONE("done"),
        PENDING("pending");

        private final String text;

        Landing(String text) {
            this.text = text;
        }

        public String text() {
            return text;
        }
    }

    public record Summary(
            int scanned,
            int matched,
            int executable,
            int blocked,
            int unmatched,
            List<Landed> landed,
            Route route,
            Landing landing,
            boolean declarationsWired) {

        /** 老调用点（只有计数与落地条目）：按命令行路径、落地已完成，与这条接口出现时唯一的形态一致。 */
        public Summary(int scanned, int matched, int executable, int blocked, int unmatched, List<Landed> landed) {
            this(scanned, matched, executable, blocked, unmatched, landed, Route.CLI, Landing.DONE);
        }

        /** 已知从未接线之外的一切调用点：声明分量来自真实扫描/读回。 */
        public Summary(
                int scanned,
                int matched,
                int executable,
                int blocked,
                int unmatched,
                List<Landed> landed,
                Route route,
                Landing landing) {
            this(scanned, matched, executable, blocked, unmatched, landed, route, landing, true);
        }

        /**
         * 同一批计数，但三个声明分量是占位的（装配点还没接线）。
         *
         * <p>为什么不直接印 {@code registered=0}：那个 0 的来源是「我们没把声明给进来」，不是「没有注册项落地」。
         * 两者在没有声明输入时长得一模一样，而空输入永远给出一个合法的结论——这正是要消掉的假零。
         */
        public Summary withDeclarationsUnwired() {
            return new Summary(
                    scanned, matched, executable, blocked, unmatched, landed, route, landing, false);
        }

        /** 三个声明分量是不是真的量过；未接线时 {@code registered} 是「没量」而不是「是 0」。 */
        public boolean declarationsWired() {
            return declarationsWired;
        }

        public Summary {
            if (scanned < 0 || matched < 0 || unmatched < 0 || executable < 0 || blocked < 0) {
                throw new IllegalArgumentException("注册摘要的计数不得为负: scanned=" + scanned
                        + " matched=" + matched + " executable=" + executable + " blocked=" + blocked
                        + " unmatched=" + unmatched);
            }
            Objects.requireNonNull(route, "summary.route");
            Objects.requireNonNull(landing, "summary.landing");
            if (matched != executable + blocked) {
                throw new IllegalArgumentException("命中的注册站点必须要么可执行、要么在缺口里被点名: matched="
                        + matched + " executable=" + executable + " blocked=" + blocked);
            }
            landed = List.copyOf(landed);
        }

        /**
         * 摘要行：{@code registry scanned=… matched=… blocked=… executable=… unmatched=… registered=… ids=<前三个>}。
         *
         * <p>{@code blocked=}/{@code executable=} 紧跟 {@code matched=}，是为了让
         * {@code matched == blocked + executable} 在一行里就能验，不用去翻缺口清单。
         */
        public String line() {
            return "registry scanned=" + scanned + " matched=" + matched + " blocked=" + blocked
                    + " executable=" + executable + " unmatched=" + unmatched
                    + " registered=" + (declarationsWired ? Integer.toString(landed.size()) : UNKNOWN)
                    + " ids=" + ids()
                    + " path=" + route.text() + " landing=" + landing.text();
        }

        /** 记录表（逐条落地行），顺序与 {@link #landed()} 一致。 */
        public List<String> ledger() {
            List<String> lines = new ArrayList<>();
            for (Landed entry : landed) {
                lines.add(entry.line());
            }
            return List.copyOf(lines);
        }

        /** 前三个标识符，逗号分隔；一条都没落地时是空串而不是省略整行——空着不打才是藏记录。 */
        private String ids() {
            StringBuilder joined = new StringBuilder();
            for (Landed entry : landed.subList(0, Math.min(3, landed.size()))) {
                if (!joined.isEmpty()) {
                    joined.append(',');
                }
                joined.append(entry.identifier());
            }
            return joined.toString();
        }
    }

    /**
     * 把若干次类文件扫描折成一份摘要——**唯一一份折算式**，两条路径（游戏内加载 / 命令行加载）都走它。
     *
     * <p>两处各写一遍计数，就会出现「一条路径说 matched=3、另一条说 2」而谁都没错的情形；
     * 这类数字是对外的证据，不许有两个算法。
     *
     * @param scans  逐个制品的扫描结果（顺序无关：全部是求和与计数）
     * @param landed 此刻真的落进原版注册表的条目；还没落地就是空表，{@code registered=0} 是实情
     */
    static Summary survey(
            List<RegistrySiteScanner.Scan> scans, List<Landed> landed, Route route, Landing landing) {
        int scanned = 0;
        int matched = 0;
        int executable = 0;
        int blocked = 0;
        int unmatched = 0;
        for (RegistrySiteScanner.Scan sites : scans) {
            // 没扫过的那一份不计入任何一个计数：它的 0 不是结论，而它缺席这件事已经按模组落了
            // NESTED_JAR_UNSUPPORTED 缺口（一条制品的视野限制一条记录，不在这里再编一个 0）。
            if (!sites.scannedSites()) {
                continue;
            }
            scanned += sites.scannedClasses();
            matched += sites.matched().size();
            unmatched += sites.unmatched().size();
            for (RegistrySiteScanner.Site site : sites.matched()) {
                if (site.kind().executable()) {
                    executable++;
                } else {
                    blocked++;
                }
            }
        }
        return new Summary(scanned, matched, executable, blocked, unmatched, landed, route, landing);
    }

    /** 本次加载产出的摘要行，供崩溃页与界面复用；还没算过时为空。 */
    static Optional<String> summaryLine() {
        synchronized (LOCK) {
            return Optional.ofNullable(lastSummary == null ? null : lastSummary.line());
        }
    }

    /** 记下本次摘要：崩溃页正文要原样印这一行，不许在那里另算一个数字。 */
    static void remember(Summary summary) {
        synchronized (LOCK) {
            lastSummary = summary;
        }
    }

    /**
     * 入口点跑完之后的那一步（游戏内路径把「落地」挂在这里）。
     *
     * <p>为什么是这个位置：延迟项的登记发生在入口点里，而落进原版注册表要求引导已经跑过——
     * 两个条件都成立的那一刻，只有入口点刚跑完这一格。挂早了注册表还没装填完，挂晚（Main 之后）玩家已经在用了。
     */
    private static Runnable afterEntrypoints;

    /** 登记这一次「入口点之后」的动作；上一次没跑的登记在这里被替换，不累积。 */
    static void armAfterEntrypoints(Runnable step) {
        synchronized (LOCK) {
            afterEntrypoints = step;
        }
    }

    /**
     * 由入口点触发器在跑完之后叫一次。
     *
     * <p>先取走再执行：落地本身可能抛（那是我们的缺陷），抛了也不许留着一份登记等下一次误跑。
     */
    static void runAfterEntrypoints() {
        Runnable step;
        synchronized (LOCK) {
            step = afterEntrypoints;
            afterEntrypoints = null;
        }
        if (step != null) {
            step.run();
        }
    }

    /** 本次运行换上全新的一套账（上一次的延迟项与缺口不带过来）。 */
    static void install() {
        synchronized (LOCK) {
            installed = true;
            // install 之前登记的那些**并进**待落地队列，而不是丢掉：模组的静态初始化完全可能早于宿主装好注册桥
            // （ForgeMod 的 {@code <clinit>} 就是这样——它建 DeferredRegister 的时机由类初始化决定，不由我们的
            // 装载顺序决定）。丢掉它们等于静默少注册，记一条日志等于「说了但没做」；并入队列才是「按顺序照做」。
            List<Pending> awaited = beforeInstall;
            beforeInstall = new ArrayList<>();
            if (!awaited.isEmpty()) {
                HostJournal.out().println("REGISTRY_PRE_INSTALL n=" + awaited.size()
                        + " —— 这些延迟登记发生在 RegistryBridge.install 之前，已并入本次待落地队列");
            }
            pendings = new ArrayList<>(awaited);
            claims = new ArrayList<>();
            recordedGaps = new ArrayList<>();
            recordedQueryGaps = new java.util.TreeSet<>();
            landedValues = new HashMap<>();
            lastSummary = null;
            afterEntrypoints = null;
            nextHandle = 1L;
            rootCauses = new RootCauses();
            NEW_REGISTRY_EVENT_DELIVERED.clear();
            // 上一次加载遗留的 Forge 线解冻窗口状态不带进本次加载（窗口的正常关闭点在 land 的 finally）。
            ForgeRegistryWindow.reset();
        }
    }

    /** 本次运行结束：清掉静态面，避免下一次运行读到上一次的记录。 */
    static void reset() {
        synchronized (LOCK) {
            installed = false;
            beforeInstall = new ArrayList<>();
            pendings = new ArrayList<>();
            claims = new ArrayList<>();
            recordedGaps = new ArrayList<>();
            recordedQueryGaps = new java.util.TreeSet<>();
            landedValues = new HashMap<>();
            lastSummary = null;
            afterEntrypoints = null;
            nextHandle = 1L;
            rootCauses = new RootCauses();
            DYNAMIC_TABLES.clear();
            NEW_REGISTRY_EVENT_DELIVERED.clear();
            ForgeRegistryWindow.reset();
        }
    }

    /**
     * 登记一张模组自建的动态注册表（由 {@code NewRegistryEvent#create} / {@code StandaloneForgeRegistry#of} 调用）。
     *
     * <p>同名后写覆盖前写：表名只对应一个实例（{@code StandaloneForgeRegistry} 按名字保证同一实例），
     * 所以这里只记「这个名字归这张表」，不另造对象。
     */
    public static void registerDynamicTable(String registryName, Object table) {
        Objects.requireNonNull(registryName, "registryName");
        Objects.requireNonNull(table, "table");
        DYNAMIC_TABLES.put(registryName, table);
    }

    /** 这个名字对应的模组自建动态注册表；它不是动态表（或没登记过）时为空。 */
    public static Optional<Object> dynamicTable(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        return Optional.ofNullable(DYNAMIC_TABLES.get(registryName));
    }

    /** 清掉动态表索引（一次运行结束 / {@code RegistryManager.clean()}）：表实例本身归它的持有者。 */
    public static void clearDynamicTables() {
        DYNAMIC_TABLES.clear();
    }

    /** 标记某个模组已经收过一次 NewRegistryEvent；已收过返回 {@code false}。 */
    public static boolean markNewRegistryEventDelivered(String owner) {
        Objects.requireNonNull(owner, "owner");
        return NEW_REGISTRY_EVENT_DELIVERED.add(owner);
    }

    /** 清掉 NewRegistryEvent 的投递记录（一次运行结束 / {@code RegistryManager.clean()}）。 */
    public static void clearNewRegistryEventDelivered() {
        NEW_REGISTRY_EVENT_DELIVERED.clear();
    }

    /**
     * 登记一条延迟项（由 {@code DeferredRegister.register(String, Supplier)} 调用）：只记账，不落地。
     *
     * @return 句柄，{@code RegistryObject} 用它问落地状态
     */
    public static long deferred(String namespace, String path, Object registry, Supplier<?> factory) {
        return deferredEntry(namespace, path, registry, null, factory);
    }

    /**
     * 按注册表名登记一条延迟项：{@code DeferredRegister.create(ResourceKey, ...)} 的目标表在登记时可能尚未建出
     * （模组自建表在 {@code makeRegistry} / {@code NewRegistryEvent} 才出现），所以把表名一起记下来，
     * 落地那一刻再按名字找动态表或原版表。
     */
    public static long deferred(String namespace, String path, String registryId, Supplier<?> factory) {
        Objects.requireNonNull(registryId, "registryId");
        return deferredEntry(namespace, path, null, registryId, factory);
    }

    private static long deferredEntry(String namespace, String path, Object registry, String registryId,
            Supplier<?> factory) {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(factory, "factory");
        synchronized (LOCK) {
            long handle = nextHandle++;
            String modId = modIdOf(namespace);
            Pending pending = new Pending(
                    handle, modId, namespace, path, registry, registryId, factory,
                    "DeferredRegister#" + namespace + ":" + path);
            if (installed) {
                pendings.add(pending);
            } else {
                // 注册桥还没装好时**不拒绝**：登记本身就是一条记录（handle + 供应者 + 目标表），
                // 落地要等到 land 那一刻，而 land 一定在 install 之后。拒绝在这里的代价是
                // 「类初始化早于宿主装配」的模组连同它的静态常量一起崩掉，而那与模组写错无关。
                beforeInstall.add(pending);
            }
            return handle;
        }
    }

    /**
     * 立刻落一条（由垫片 {@code net.minecraftforge.registries.RegisterEvent} 调用）：走 {@link #landOne}
     * 同一条落地路，不另写一份注册逻辑。
     *
     * <p>为什么需要它：{@code RegisterEvent#register} 的语义就是「现在写进这张表」，而延迟项那条路是「先记账、
     * 等落地时刻」。两者共用同一个落地实现与同一条缺口出口，只是触发时点不同。
     * 落不成时缺口进 {@code recordedGaps}，随报告逐条打印——不吞、不 no-op。
     */
    public static void registerNow(Object registry, String namespace, String path, Supplier<?> factory) {
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(factory, "factory");
        // 不在主线程上（且主线程登记过）：注册表是单线程的，直接落会被原版以它自己的异常原文拒掉，
        // 而玩家看不出那是**我们的债**。改成安全排队——进同一条 `pendings` 通道，等主线程下一次落地取走，
        // 并留一行「已排队」（这一档不出码，出码的是「冻结之后」那一档）。
        if (mainThread != null && Thread.currentThread() != mainThread) {
            Pending queued = new Pending(0L, modIdOf(namespace), namespace, path, registry, null, factory,
                    "RegisterEvent#" + namespace + ":" + path);
            synchronized (LOCK) {
                pendings.add(queued);
            }
            HostJournal.out().println("registry-queued declaration=RegisterEvent#" + namespace + ":" + path
                    + " thread=" + Thread.currentThread().getName()
                    + "（不在主线程上：已安全排队，等主线程落地）");
            return;
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            throw new IllegalStateException("registerNow 时 TCCL 为空：原版类型只能在宿主加载器里解析，"
                    + "拿应用加载器去解析会把游戏类装成第二份");
        }
        String declaration = "RegisterEvent#" + namespace + ":" + path;
        Pending pending = new Pending(0L, modIdOf(namespace), namespace, path, registry, null, factory, declaration);
        List<Landed> landed = new ArrayList<>();
        List<HostRunner.Gap> gaps = new ArrayList<>();
        List<Conflict> conflicts = new ArrayList<>();
        try {
            landOneLazy(loader, pending, landed, gaps, conflicts, new java.util.HashMap<>());
        } catch (Absent absent) {
            refuseLanding(gaps, pending, absent.code, absent.detail);
        } catch (RuntimeException late) {
            // 注册表已冻结，或这条注册不在主线程上：原版会抛它自己的 IllegalStateException 原文，
            // 玩家读不懂、也看不出这是**我们的债**（晚注册与安全排队我们还没做）。
            // 按口径换成我们的码 + 一句人话，并进缺口台账（本轮先只做这一档；安全排队随后接）。
            refuseLanding(gaps, pending,
                    dev.unimute.failure.CapabilityGapCodes.Code.REGISTRY_LATE_REGISTRATION.code(),
                    "注册表已冻结或不在主线程上（" + late.getClass().getSimpleName()
                            + "）：晚注册与安全排队加载器还没做到，这条注册没有落地");
        }
        // 冲突是第三种结局：这条注册没落地，但**不是**「凭空消失」，也不是我们的缺口——
        // 它必须带着两个来源进报表（否则两个模组抢同一个 id 这件事哪儿都看不见）。
        recordRuntimeConflicts(conflicts);
        if (landed.isEmpty() && gaps.isEmpty() && conflicts.isEmpty()) {
            throw new IllegalStateException("registerNow 既没落地、没记缺口、也没记冲突：" + declaration
                    + " —— 这条注册会凭空消失");
        }
        if (!gaps.isEmpty()) {
            synchronized (LOCK) {
                recordedGaps.addAll(gaps);
            }
        }
    }

    /**
     * 把运行期冲突攒进 {@link #RUNTIME_CONFLICTS}，并**逐条印一行**（{@link Conflict#line()}）。
     *
     * <p>两件事都做：印行保证日志当场可读（报告取不走的场合也不丢），攒队列保证报表能按制品挂行。
     */
    private static void recordRuntimeConflicts(List<Conflict> conflicts) {
        if (conflicts.isEmpty()) {
            return;
        }
        List<Conflict> copy = List.copyOf(conflicts);
        synchronized (LOCK) {
            RUNTIME_CONFLICTS.addAll(copy);
        }
        for (Conflict conflict : copy) {
            HostJournal.out().println(conflict.line());
        }
    }

    /**
     * 取走运行期攒下的冲突（取走即清空：同一份报告只该见到一次）。
     *
     * <p>唯一消费方是报告那一路（{@code HostLauncher.ReportSource#moreConflicts} 与
     * {@code HostRunner.execute} 的冲突列表）；没有消费者时它们会一直攒着——所以接上消费点是这条修复的一半，
     * 另一半见 {@code RegistryBridgeRuntimeConflictTest}。
     */
    public static List<Conflict> drainRuntimeConflicts() {
        synchronized (LOCK) {
            if (RUNTIME_CONFLICTS.isEmpty()) {
                return List.of();
            }
            List<Conflict> drained = List.copyOf(RUNTIME_CONFLICTS);
            RUNTIME_CONFLICTS.clear();
            return drained;
        }
    }

    /**
     * 延迟项落地时刻（由 {@code DeferredRegister.register(IEventBus)} 调用）。
     *
     * <p><b>展开发生在事件总线注册阶段</b>，也就是上游真正把延迟项写进注册表的那个时机：
     * 此时把本命名空间下**尚未落地**的延迟项逐条走 {@link #landOne} 的同一条路写进 {@code HostRegistry}，
     * 失败项照旧进缺口（不吞、不 no-op）。
     *
     * <p><b>幂等</b>：同一个 {@code DeferredRegister} 被 {@code register} 两次时，第二次找不到待落地项，
     * 直接返回——不重复注册、也不再记缺口（否则计数会翻倍）。
     *
     * <p>此前这一路只记一条缺口（「事件总线没接进启动路径」），于是每条 {@code DeferredRegister} 制品都带一行
     * {@code REGISTRY_UNMAPPED}，而它的注册项其实一条都没落地。
     */
    public static void deferredToBus(String namespace, int deferredEntries) {
        Objects.requireNonNull(namespace, "namespace");
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            throw new IllegalStateException("deferredToBus 时 TCCL 为空：原版类型只能在宿主加载器里解析，"
                    + "拿应用加载器去解析会把游戏类装成第二份");
        }
        List<Pending> mine;
        synchronized (LOCK) {
            requireInstalled();
            mine = new ArrayList<>();
            for (Pending pending : pendings) {
                if (pending.namespace().equals(namespace)) {
                    mine.add(pending);
                }
            }
            pendings.removeAll(mine);
        }
        if (mine.isEmpty()) {
            return;
        }
        List<Landed> landed = new ArrayList<>();
        List<HostRunner.Gap> gaps = new ArrayList<>();
        List<Conflict> conflicts = new ArrayList<>();
        Map<String, String> registeredBy = new java.util.HashMap<>();
        for (Pending pending : mine) {
            // 逐条解析落地环境：动态表（模组自建）不需要原版注册表清单，夹具里没有原版类型时
            // 也不能因为「另一条要落原版表」把这一条的落点一起拒掉。
            landOneLazy(loader, pending, landed, gaps, conflicts, registeredBy);
        }
        // 同上：冲突是第三种结局，先攒进报告队列再判「是不是真的什么都没发生」。
        recordRuntimeConflicts(conflicts);
        synchronized (LOCK) {
            recordedGaps.addAll(gaps);
            if (landed.isEmpty() && gaps.isEmpty() && conflicts.isEmpty()) {
                throw new IllegalStateException("延迟项既没落地、没记缺口、也没记冲突：" + namespace
                        + " 的 " + mine.size() + " 条 —— 这些注册会凭空消失");
            }
        }
    }

    /**
     * 可选标签的默认成员落地时刻（由 {@code DeferredRegister#register(IEventBus)} 调用）。
     *
     * <p>与延迟项同一处缺口、同一个码：这批默认值要等标签加载时才用得上，而我们没有那条路径。
     * 单独记一行，是因为「有 N 条延迟项」与「另有 M 条标签默认值」是两件事实——并进一行之后，
     * 读日志的人会以为标签默认值已经处理过了。
     */
    public static void deferredOptionalTags(String namespace, int tags, int members) {
        Objects.requireNonNull(namespace, "namespace");
        synchronized (LOCK) {
            requireInstalled();
            String modId = modIdOf(namespace);
            String declaration = "DeferredRegister@" + modId + " 的可选标签默认值 " + tags + " 个标签 / "
                    + members + " 条成员（" + namespace + "）";
            recordedGaps.add(gap(
                    UNMAPPED_GAP_CODE,
                    modId,
                    declaration,
                    declaration,
                    "可选标签的默认成员要在标签加载时并入，加载器还没有标签加载这条路径；"
                            + "这批默认值当前只记账、不落地"));
        }
    }

    /**
     * 某个垫片成员被调用、而我们实现不了它（缺口码 {@link HostFailure#SHIM_MEMBER_UNIMPLEMENTED}）。
     *
     * <p>记一行再抛：抛出点给的是「这一次调用失败了」，记录表给的是「本次启动放弃了哪些能力」。
     * 只抛不记，玩家看到的是一行异常；只记不抛，模组会拿着假值继续走。
     */
    public static void shimMemberUnimplemented(String namespace, String member, String capability) {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(member, "member");
        synchronized (LOCK) {
            requireInstalled();
            String modId = modIdOf(namespace);
            String declaration = member + "@" + modId;
            recordedGaps.add(gap(
                    HostFailure.SHIM_MEMBER_UNIMPLEMENTED,
                    modId,
                    declaration,
                    declaration,
                    "这个成员已在垫片上声明（链接得过），但它需要 " + capability + "，加载器还没有这一块；"
                            + "调用处按同一码抛 UnsupportedOperationException，不返回假值"));
        }
    }

    /**
     * 记一行「这次能力缺口没让调用失败，但本次启动确实缺它」（缺口码 {@link HostFailure#SHIM_MEMBER_UNIMPLEMENTED}）。
     *
     * <p>与 {@link #shimMemberUnimplemented} 的分工：那个是「调用处必须失败」（装配完之后才成立，所以它会
     * {@code requireInstalled()}）；这个是「上游语义允许空答案，因此不失败，但玩家仍有知情权」。
     * 它**不**要求装配完成——这些调用点可能落在装配之前的自检路径上，那时抛出去会把「记一笔」变成「启动失败」。
     *
     * <p>同一次运行里同一 (modId, 成员) 只记一行：这些缺口是「能力缺失」这一个事实，不是每次调用都新增一条。
     */
    public static void shimCapabilityAbsent(String namespace, String member, String capability) {
        Objects.requireNonNull(member, "member");
        synchronized (LOCK) {
            String modId = namespace == null || namespace.isBlank() ? "unimute-loader" : modIdOf(namespace);
            String declaration = member + "@" + modId;
            if (!ABSENCE_RECORDED.add(modId + "|" + declaration)) {
                return;
            }
            recordedGaps.add(gap(
                    HostFailure.SHIM_MEMBER_UNIMPLEMENTED,
                    modId,
                    declaration,
                    declaration,
                    "这个成员已声明且可调用，但它的真答案需要 " + capability
                            + "，加载器还没有这一块；返回的是上游对「没有」的表示（null / 空 / 空表），"
                            + "这一行就是那次放弃的记录"));
        }
    }

    /**
     * 缺口行（人读的那一份）：每条一行 {@code <码> <modId> <declaration>}。
     *
     * <p>给**装配之后**的只读查询用：验收断言、启动摘要、看门狗转储都印这一份。
     * 与 {@link #survey} / {@link #summaryLine} 同源于 {@code recordedGaps}，不会出现两份事实；
     * 只出字符串、不出内部的 {@code Gap} 对象——需要结构化读的是同包用例（{@link #gapsForTest}）。
     */
    public static List<String> gapLines() {
        synchronized (LOCK) {
            return recordedGaps.stream()
                    .map(recorded -> recorded.code() + " " + recorded.modId() + " " + recorded.declaration())
                    .toList();
        }
    }

    /** 只给用例读：本次运行记下的缺口行。
     *
     * <p><b>产品路径不调</b>——产品读的是 {@link #survey} / {@link #summaryLine} 那一份，
     * 两者都由同一个 {@code recordedGaps} 派生，不会出现两份事实。
     */
    static List<HostRunner.Gap> gapsForTest() {
        synchronized (LOCK) {
            return List.copyOf(recordedGaps);
        }
    }

    /** 只给用例读：已落地的句柄 → 值。产品路径不调（产品走 {@link #landedValue}）。 */
    static Map<Long, Object> landedValuesForTest() {
        synchronized (LOCK) {
            return Map.copyOf(landedValues);
        }
    }

    /** 一个句柄对应的落地值；没落地时是空的（{@code RegistryObject#get()} 据此按上游语义抛 NPE）。 */
    public static Optional<Object> landedValue(long handle) {
        synchronized (LOCK) {
            return Optional.ofNullable(landedValues.get(handle));
        }
    }

    /**
     * 按注册表键（{@code minecraft:item}）取这一次运行的原版注册表实例。
     *
     * <p>这是 <b>读</b> 的那一面：{@code ForgeRegistries.ITEMS.getValue(id)} 这类调用要的是一张真表，
     * 不是空表也不是 null。索引与落地用的是同一份 {@link #vanillaRegistries(ClassLoader)}——
     * 「哪个字段是哪张表」只许有一份判断，两处各算一遍必然在某天分叉。
     *
     * @return 表实例；这张表不存在（或是本版本没有的注册表）时为空
     */
    public static Optional<Object> registryByName(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        return Optional.ofNullable(registryIndex().get(registryName));
    }

    /**
     * 表里按标识符取值。
     *
     * @return 注册到那个标识符的值；**表里没有这一条时为空**（上游 {@code getValue} 此时给 null，
     *         「没有」是真实答案，不是我们的缺口）
     */
    public static Optional<Object> valueOf(String registryName, String namespace, String path) {
        Object registry = registryByName(registryName).orElseThrow(() -> absentQuery(
                registryName, namespace + ":" + path, "本版本没有这张原版注册表"));
        ClassLoader loader = requireLoader();
        Object identifier = vanillaIdentifier(loader, namespace, path);
        Method get = method(load(loader, VANILLA_REGISTRY), REGISTRY_GET_METHOD,
                load(loader, VANILLA_IDENTIFIER));
        return Optional.ofNullable(invoke(get, registry, identifier));
    }

    /**
     * 一个值在某张表里的键。
     *
     * @return 那条值的标识符；值不在这张表里时为空（上游 {@code getKey} 此时给 null）
     */
    public static Optional<Object> keyOf(String registryName, Object value) {
        Objects.requireNonNull(value, "value");
        Object registry = registryByName(registryName).orElseThrow(() -> absentQuery(
                registryName, "值 " + valueName(value), "本版本没有这张原版注册表"));
        ClassLoader loader = requireLoader();
        Method key = method(load(loader, VANILLA_REGISTRY), REGISTRY_GET_KEY_METHOD, Object.class);
        return Optional.ofNullable(invoke(key, registry, value));
    }

    /**
     * 模板入口的另一种形态：句柄要「全部键 / 全部值 / 全部条目」时读这张表的 {@code entrySet()}。
     *
     * <p>为什么三样都从 {@code entrySet} 一处取：{@code getKeys} / {@code getValues} / {@code getEntries} 三者
     * 必须描述**同一份内容**，分三条反射路径去读就会出现「键表里有它、值表里没有」这种自相矛盾的行。
     * 这也符合上游 {@code IForgeRegistry}:48-50 的语义——它们本来就是同一张表的三面。
     *
     * @return 这一次运行里那张表的 {@code entrySet()}（**活视图**，调用方要复制成不可变集合再交出去）；
     *         表不存在或宿主没挂上时带码抛（与 {@link #valueOf} 同一口径）
     */
    public static Set<?> entriesOf(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        Object registry = registryByName(registryName).orElseThrow(() -> absentQuery(
                registryName, "全部条目", "本版本没有这张原版注册表"));
        ClassLoader loader = requireLoader();
        Method entries = method(load(loader, VANILLA_REGISTRY), REGISTRY_ENTRIES_METHOD);
        Object raw = invoke(entries, registry);
        if (!(raw instanceof Set<?> set)) {
            throw new Absent(LANDING_GAP_CODE, "注册表 " + registryName + " 的 " + REGISTRY_ENTRIES_METHOD
                    + "() 返回的不是 Set（拿到 " + (raw == null ? "null" : raw.getClass().getName())
                    + "）：加载器的 intermediary 名与这一份客户端 jar 对不上");
        }
        return set;
    }

    /** 这张表自身的注册表键（{@code ResourceKey}）；表不存在或读不到时带码抛。 */
    public static Object registryKeyOf(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        Object registry = registryByName(registryName).orElseThrow(() -> absentQuery(
                registryName, "这张表自身的注册表键", "本版本没有这张原版注册表"));
        ClassLoader loader = requireLoader();
        return invoke(method(load(loader, VANILLA_REGISTRY), REGISTRY_KEY_METHOD), registry);
    }

    /**
     * 把一个标识符包成这张表的 {@code ResourceKey}（上游 {@code Registry#getResourceKey} 用的就是这个形态）。
     *
     * <p>按「形参类型」找静态入口，不按名字猜：{@code ResourceKey} 里有两个同名 {@code create}，
     * 只按名字找会命中「两个 ResourceLocation」那一条，编出来的键指向错误的表。
     */
    public static Object resourceKeyOf(String registryName, Object identifier) {
        Objects.requireNonNull(identifier, "identifier");
        Object registryKey = registryKeyOf(registryName);
        ClassLoader loader = requireLoader();
        Class<?> resourceKeyType = load(loader, VANILLA_RESOURCE_KEY);
        Class<?> identifierType = load(loader, VANILLA_IDENTIFIER);
        for (Method candidate : resourceKeyType.getMethods()) {
            Class<?>[] parameters = candidate.getParameterTypes();
            if (candidate.getName().equals(RESOURCE_KEY_CREATE_METHOD)
                    && Modifier.isStatic(candidate.getModifiers())
                    && parameters.length == 2
                    && parameters[0] == resourceKeyType
                    && parameters[1] == identifierType) {
                return invoke(candidate, null, registryKey, identifier);
            }
        }
        throw new Absent(LANDING_GAP_CODE, "宿主加载器里的 " + VANILLA_RESOURCE_KEY
                + " 没有静态入口 " + RESOURCE_KEY_CREATE_METHOD
                + "(ResourceKey, ResourceLocation)，包不出 ResourceKey");
    }

    /**
     * 一张表里**已绑定**的标签名（{@code TagKey} 实例，例如 {@code #minecraft:planks} 那个键）。
     *
     * <p>为什么空集合是**真值**而不是缺口：标签由数据包绑定，绑定之前原版这一层本来就没有名字，
     * 上游 {@code Registry#getTagNames()} 这时也返回空流。这里照抄上游，不把「还没绑定」说成「我们没取到」；
     * 只有「这张表不存在」或「宿主没挂上」才带码抛——那两种情形下的空集合会被模组读成「这个标签没有人用」。
     */
    public static Set<Object> tagNamesOf(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        Object registry = requireRegistry(registryName, "标签名");
        ClassLoader loader = requireLoader();
        Object raw = invoke(method(load(loader, VANILLA_REGISTRY), TAG_NAMES_METHOD), registry);
        java.util.LinkedHashSet<Object> names = new java.util.LinkedHashSet<>();
        if (raw instanceof java.util.stream.Stream<?> stream) {
            stream.forEach(names::add);
            return Set.copyOf(names);
        }
        throw absentQuery(registryName, "标签名", "Registry." + TAG_NAMES_METHOD
                + "() 返回的不是 Stream（拿到 " + (raw == null ? "null" : raw.getClass().getName())
                + "）：加载器的 intermediary 名与这一份客户端 jar 对不上");
    }

    /**
     * 一张表里某个标签的持有者集合。
     *
     * @return 标签已绑定时的 {@code HolderSet.Named}；标签存在但还没绑定（没有数据包）时为空——
     *         这是上游 {@code Registry#getTag} 的同一个答案，模组据此走 {@code isBound()==false} 那一支
     */
    public static Optional<Object> tagOf(String registryName, Object tagKey) {
        Objects.requireNonNull(tagKey, "tagKey");
        Object registry = requireRegistry(registryName, "标签 " + tagKeyText(tagKey));
        ClassLoader loader = requireLoader();
        Object raw = invoke(
                method(load(loader, VANILLA_REGISTRY), TAG_METHOD, load(loader, VANILLA_TAG_KEY)),
                registry, tagKey);
        if (raw instanceof Optional<?> optional) {
            return optional.map(value -> (Object) value);
        }
        throw absentQuery(registryName, "标签 " + tagKeyText(tagKey), "Registry." + TAG_METHOD
                + "(TagKey) 返回的不是 Optional（拿到 " + (raw == null ? "null" : raw.getClass().getName())
                + "）：加载器的 intermediary 名与这一份客户端 jar 对不上");
    }

    /**
     * 一个持有者集合里的值（按集合自己的顺序，逐个 {@code Holder#value()} 取出来）。
     *
     * <p>用 {@code stream()} 而不是 {@code iterator()}：{@code class_6885} 的 {@code iterator()} 来自
     * {@code Iterable} 的默认实现，而 {@code stream()} 在它自己的成员表里（{@code method_40239}），
     * 名字是按位次核对过的。
     */
    public static List<Object> tagValues(Object holderSet) {
        Objects.requireNonNull(holderSet, "holderSet");
        ClassLoader loader = requireLoader();
        Object raw = invoke(
                method(load(loader, VANILLA_HOLDER_SET), HOLDER_SET_STREAM_METHOD), holderSet);
        if (!(raw instanceof java.util.stream.Stream<?> holders)) {
            throw new Absent(LANDING_GAP_CODE, "HolderSet." + HOLDER_SET_STREAM_METHOD
                    + "() 返回的不是 Stream（拿到 " + (raw == null ? "null" : raw.getClass().getName()) + "）");
        }
        java.lang.reflect.Method value = method(load(loader, VANILLA_HOLDER), HOLDER_VALUE_METHOD);
        List<Object> values = new java.util.ArrayList<>();
        holders.forEach(holder -> values.add(invoke(value, holder)));
        return List.copyOf(values);
    }

    /**
     * 标签里的一个随机值：走原版 {@code HolderSet#getRandomElement(RandomSource)} 那一条，
     * 不在我们这边另写一份抽样（那样同一个随机源会给出与上游不同的序列）。
     *
     * @return 标签已绑定且非空时的一个值；未绑定或空标签时为空
     */
    public static Optional<Object> tagRandomValue(String registryName, Object tagKey, Object randomSource) {
        Objects.requireNonNull(tagKey, "tagKey");
        Objects.requireNonNull(randomSource, "randomSource");
        Optional<Object> holderSet = tagOf(registryName, tagKey);
        ClassLoader loader = requireLoader();
        java.lang.reflect.Method pick = method(
                load(loader, VANILLA_HOLDER_SET), HOLDER_SET_RANDOM_METHOD, load(loader, "net.minecraft.class_5819"));
        java.lang.reflect.Method value = method(load(loader, VANILLA_HOLDER), HOLDER_VALUE_METHOD);
        return holderSet
                .map(set -> invoke(pick, set, randomSource))
                .filter(Optional.class::isInstance)
                .map(picked -> ((Optional<?>) picked).orElse(null))
                .filter(Objects::nonNull)
                .map(holder -> invoke(value, holder));
    }

    /**
     * 把 {@code namespace:path} 包成这张表的标签键（{@code TagKey.create(registryKey, id)}）。
     *
     * <p>按「名字 + 形参个数 + static」找：{@code TagKey} 里还有一个同名的实例方法
     * {@code isFor(ResourceKey)}，按形参类型查会命中错的成员。
     */
    public static Object tagKeyOf(String registryName, Object identifier) {
        Objects.requireNonNull(identifier, "identifier");
        Object registryKey = registryKeyOf(registryName);
        ClassLoader loader = requireLoader();
        for (java.lang.reflect.Method candidate : load(loader, VANILLA_TAG_KEY).getMethods()) {
            if (candidate.getName().equals(TAG_KEY_CREATE_METHOD)
                    && java.lang.reflect.Modifier.isStatic(candidate.getModifiers())
                    && candidate.getParameterCount() == 2) {
                return invoke(candidate, null, registryKey, identifier);
            }
        }
        throw absentQuery(registryName, String.valueOf(identifier),
                "TagKey 里没有静态入口 " + TAG_KEY_CREATE_METHOD + "(ResourceKey, ResourceLocation)");
    }

    /** 标签键的人话形态（{@code #namespace:path}）：记录表与异常里都用它，别让人去猜一个 {@code TagKey} 是什么。 */
    public static String tagKeyText(Object tagKey) {
        ClassLoader loader = requireLoader();
        Object location = invoke(method(load(loader, VANILLA_TAG_KEY), TAG_KEY_LOCATION_METHOD), tagKey);
        return "#" + location;
    }

    /** 一张表本身；不存在时带码抛，并且记录表里留一条指名「哪张表、查什么、为什么没有」。 */
    private static Object requireRegistry(String registryName, String what) {
        return registryByName(registryName).orElseThrow(() -> absentQuery(
                registryName, what, "本版本没有这张原版注册表"));
    }

    /**
     * 一次**查询**答不出时的异常：消息里带码、带表名、带被查的键、带原因。
     *
     * <p>为什么查询失败也要进缺口记录表：这些查询发生在模组代码里，异常会顺着模组自己的栈抛出去，
     * 玩家只看到一段模组的栈；记录表里那一条才是我们能负责的形态——「哪个表、哪个键、为什么没有」。
     * 同一次运行里同一组三元组只记一条（查询可能每帧发生），记录表不跟着涨。
     */
    private static Absent absentQuery(String registryName, String what, String reason) {
        recordQueryGap(registryName, what, reason);
        return new Absent(LANDING_GAP_CODE, "注册表 " + registryName + " 查 " + what + " 答不出：" + reason);
    }

    private static void recordQueryGap(String registryName, String what, String reason) {
        synchronized (LOCK) {
            if (!recordedQueryGaps.add(registryName + "|" + what + "|" + reason)) {
                return;
            }
            recordedGaps.add(gap(LANDING_GAP_CODE, HOST_SELF, what, registryName, reason));
        }
    }

    /** 值的人话形态：用类名，不用 {@code Object#toString}（模组可以把它写成任何东西，甚至抛）。 */
    private static String valueName(Object value) {
        return value.getClass().getName();
    }

    /**
     * 投递 {@code FMLCommonSetupEvent}：模组的 {@code event.enqueueWork(...)} 与通用初始化回调在这里真正被执行。
     *
     * <p><b>为什么由本类发起</b>：事件类型 {@code net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent} 由
     * 宿主加载器独占定义，父加载器引用它就是两个不同的 {@code Class}。本类早就是那条边界的唯一反射入口
     * （{@code load}/{@code method}/{@code invoke}），所以投递也挂在这里，不另造一个反射帮工。
     *
     * <p><b>投递方式</b>（与上游一致的那部分）：<b>按模组各投一次</b>，每次事件的
     * {@code ModContainer} 就是那个模组的容器——监听器里写
     * {@code if (event.getContainer().getModId().equals("mymod"))} 的模组能在自己那一次命中。
     * 单总线上做到这一点靠 {@code EventDispatch.postModBus}：投 N 次，但每次只派发给「登记时模组上下文
     * 就是这个 id」的监听器，所以没有监听器会收到重复投递。
     *
     * <p><b>仍然与上游不同的两处，写进返回值那一行</b>：
     * <ol>
     *   <li>上游每个模组有自己的 mod bus 对象；我们全进程一个 {@code ForgeEventBus.INSTANCE}，
     *       {@code bus == otherBus} 这类身份比较在两模组之间会成立（上游为假）；</li>
     *   <li>{@code owner} 为空的登记项（宿主/集成自己登记、当时没有模组上下文）收不到按模组投递的事件，
     *       条数单独报出来（{@code ownerless=}），不静默。</li>
     * </ol>
     *
     * @param modIds 这一次要为其投递的模组 id（按启动计划给出，顺序即投递顺序）
     * @return 一行自证（投了几个模组、可收的监听器总数、多少条没有归属），供启动摘要打印
     */
    public static String postCommonSetup(java.util.Collection<String> modIds) {
        StageTally tally = postStage("COMMON_SETUP", modIds);
        return "forge-lifecycle stage=COMMON_SETUP mods=" + modIds.size() + " posted=" + tally.posted()
                + " canceled=" + tally.canceled() + " listeners=" + EventDispatch.subscribers().size()
                + " ownerless=" + EventDispatch.ownerless()
                + " divergence=上游每模组一条 mod bus（身份不等），加载器单总线按 owner 过滤投递";
    }

    /**
     * 投递 {@code EntityAttributeCreationEvent}：模组在这里往 {@code Map<EntityType, AttributeSupplier>}
     * 注册自己实体的属性（上游 47.4.28 在 mod 总线上发它，原版没有任何构造点）。
     *
     * <p><b>为什么宿主必须自己投</b>：模组只写 {@code event.put(MyEntities.FOO, Foo.createAttributes())}，
     * 不投事件它就永远不执行——建出来的实体什么属性都没有，而日志里一行都看不出来。
     *
     * <p><b>写回原版</b>：原版 {@code DefaultAttributes}（{@code class_5135}）的 {@code field_23730}
     * 是一张不可变表，上游靠它自己打的补丁往这张表里 {@code put}；我们跑的是原版 jar，所以只能把整张表
     * 抄成一个新的 {@code LinkedHashMap}、写入模组登记的那些条目，再把同一个静态字段指向新表。
     * 这一步失败（字段找不到/访问不了/不是 Map）一律抛 {@link Absent} 记缺口，绝不静默丢掉模组登记。
     *
     * <p><b>与上游的差异</b>：上游每模组一条 mod bus，我们全进程一条、靠 {@code EventDispatch.postModBus}
     * 按登记时的模组上下文过滤；所有模组共用同一张表，所以「两个模组抢同一个实体类型的属性」由垫片的
     * {@code put} 当场抛出并指名双方（与上游 {@code Duplicate DefaultAttributes entry} 同严格度）。
     *
     * @param modIds 这一次要为其投递的模组 id
     * @return 一行自证，供启动摘要打印
     */
    public static String postEntityAttributeCreation(java.util.Collection<String> modIds) {
        final String eventSimpleName = "EntityAttributeCreationEvent";
        try {
            ClassLoader loader = requireLoader();
            Class<?> eventType = load(loader, "net.minecraftforge.event.entity." + eventSimpleName);
            Class<?> defaultsType = load(loader, "net.minecraft.class_5135");
            java.util.Map<Object, Object> attributes = new java.util.LinkedHashMap<>();
            int posted = 0;
            int canceled = 0;
            for (String modId : modIds) {
                Object event = constructWithArgument(eventType, attributes);
                if (EventDispatch.postModBus(modId, event)) {
                    canceled++;
                }
                posted++;
            }
            int merged = publishEntityAttributes(defaultsType, attributes);
            return "forge-entity-attributes event=" + eventSimpleName + " mods=" + modIds.size()
                    + " posted=" + posted + " canceled=" + canceled + " registered=" + attributes.size()
                    + " merged=" + merged
                    + " divergence=上游由 Forge 补丁往可变的 SUPPLIERS 里 put；原版那张不可变，加载器整表换新写回同一字段";
        } catch (Absent missing) {
            // 事件投不出去 = 模组注册的实体属性不生效（建实体时属性全空），属我方缺口：记一行、启动继续。
            HostBridge.recordGap(missing.code, "forge-entity-attributes:" + eventSimpleName,
                    "实体属性注册事件投不出去（模组注册的实体属性不生效，建实体时属性为空）：" + missing.detail,
                    HostBridge.ATTRIBUTION_OURS);
            return "forge-entity-attributes event=" + eventSimpleName + " posted=0 failed=1 code="
                    + missing.code + " detail=" + missing.detail;
        }
    }

    /** 唯一形参构造：事件拿的是一张由宿主建好、所有模组共用的表。 */
    private static Object constructWithArgument(Class<?> eventType, Object argument) {
        for (Constructor<?> candidate : eventType.getConstructors()) {
            if (candidate.getParameterCount() == 1 && candidate.getParameterTypes()[0].isInstance(argument)) {
                try {
                    return candidate.newInstance(argument);
                } catch (InstantiationException | IllegalAccessException | InvocationTargetException failed) {
                    throw new Absent(LANDING_GAP_CODE,
                            "构造 " + eventType.getName() + " 失败：" + failed);
                }
            }
        }
        throw new Absent(LANDING_GAP_CODE, eventType.getName() + " 没有形参能接住属性表的公开构造："
                + "上游这一族事件由加载器替模组构造，构造器形态变了就得重核垫片");
    }

    /**
     * 把模组登记的实体属性写回原版 {@code DefaultAttributes}：换表、写回同一个静态字段。
     *
     * @return 写回了几条（没有模组登记时不碰原版那张表）
     */
    static int publishEntityAttributes(Class<?> defaultsType, java.util.Map<Object, Object> attributes) {
        if (attributes.isEmpty()) {
            return 0;
        }
        java.lang.reflect.Field suppliers;
        try {
            suppliers = defaultsType.getDeclaredField("field_23730");
            suppliers.setAccessible(true);
        } catch (NoSuchFieldException | SecurityException missing) {
            throw new Absent(LANDING_GAP_CODE, "原版 DefaultAttributes(class_5135) 找不到可访问的 field_23730："
                    + missing + "——这一版与垫片对不上，模组登记的实体属性写不回去");
        }
        Object current;
        try {
            current = suppliers.get(null);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "读不到 class_5135.field_23730：" + denied);
        }
        if (!(current instanceof java.util.Map<?, ?> table)) {
            throw new Absent(LANDING_GAP_CODE,
                    "class_5135.field_23730 不是 Map（是 " + current + "）：表形态变了，实体属性写不回去");
        }
        java.util.Map<Object, Object> merged = new java.util.LinkedHashMap<>();
        merged.putAll(table);
        merged.putAll(attributes);
        try {
            suppliers.set(null, merged);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "写不回 class_5135.field_23730：" + denied);
        }
        return attributes.size();
    }

    /**
     * 模组生命周期阶段事件 → 该阶段在 {@code ModLoadingStage} 里的常量名。
     *
     * <p>这五条都是 {@code ParallelDispatchEvent} 的子类（与 {@code FMLCommonSetupEvent} 同一族、同一个构造器
     * {@code (ModContainer, ModLoadingStage)}），投递方式因此与 {@link #postCommonSetup} 逐字同构：
     * 按模组各投一次、只派发给「登记时模组上下文就是这个 id」的监听器。
     *
     * <p>阶段名按上游 47.4.28 的 {@code ModLoadingStage} 取值：构造完成 {@code CONSTRUCT}、
     * 模组间通信入队 {@code ENQUEUE_IMC}、处理 {@code PROCESS_IMC}、客户端侧 setup {@code SIDED_SETUP}、
     * 全部完成 {@code COMPLETE}。取值写错会让模组读到的 {@code getModLoadingStage()} 与它的分支对不上，
     * 所以这里只写常量名，真正的值由垫片的枚举给。
     */
    private static final Map<String, String> LIFECYCLE_STAGES = lifecycleStageNames();

    /**
     * 阶段事件简单名 → {@code ModLoadingStage} 常量名。{@link DispatchSites} 从这里取键，不另写一份。
     *
     * <p>五条与上游在客户端上的阶段序列一一对应。{@code FMLClientSetupEvent} 曾经被冻结用例
     * {@code PostedForgeEventSubscriptionTest} 当成「没人 post 的事件」的样本钉着，于是它的投递路径写好了却不敢打开；
     * 2026-12-20 主导者裁定：**换样本，不许为了迁就用例而不打开投递**（样本已换成真的没人投递的
     * {@code InputEvent$Key}），这里因此按上游 {@code SIDED_SETUP} 正常投递。
     */
    static Map<String, String> lifecycleStageNames() {
        Map<String, String> stages = new java.util.LinkedHashMap<>();
        stages.put("FMLConstructModEvent", "CONSTRUCT");
        stages.put("FMLClientSetupEvent", "SIDED_SETUP");
        stages.put("InterModEnqueueEvent", "ENQUEUE_IMC");
        stages.put("InterModProcessEvent", "PROCESS_IMC");
        stages.put("FMLLoadCompleteEvent", "COMPLETE");
        return java.util.Collections.unmodifiableMap(stages);
    }

    /** 这一次投递里投给了几个模组、几次被取消。 */
    private record StageTally(int posted, int canceled) {}

    /**
     * 投递一条模组生命周期阶段事件（{@code FMLConstructModEvent} 这一族）。
     *
     * <p><b>为什么由宿主投</b>：上游由 FML 的阶段机在每阶段末尾投；我们没有上游那条阶段机，
     * 阶段推进由 {@code HostLauncher} 的装配序列负责，所以投递点跟着它走（次序写在
     * {@code HostLauncher#armAfterEntrypoints} 的注释里，与上游一致：construct → common setup →
     * enqueue → process → client setup → load complete）。
     *
     * <p><b>与上游的差异（与 {@link #postCommonSetup} 同一处）</b>：上游每模组一条 mod bus，我们全进程一条，
     * 靠 {@code EventDispatch.postModBus} 按登记时的模组上下文过滤；{@code owner} 为空的登记项收不到，
     * 条数由 {@code ownerless=} 单独报出来，不静默。
     *
     * <p><b>失败不吞</b>：事件类/阶段常量解析不到时抛 {@link Absent}（带码），由调用方并进缺口记录表——
     * 那意味着垫片面与这一份 Forge API 面对不上，是能力缺口不是模组缺陷。
     *
     * @param eventSimpleName 阶段事件类的简单名（必须是 {@link #LIFECYCLE_STAGES} 的键）
     * @param modIds          这一次要为其投递的模组 id
     * @return 一行自证，供启动摘要打印
     */
    public static String postLifecycleStage(String eventSimpleName, java.util.Collection<String> modIds) {
        String stage = LIFECYCLE_STAGES.get(eventSimpleName);
        if (stage == null) {
            throw new Absent(LANDING_GAP_CODE, "不是已登记的模组生命周期阶段事件：" + eventSimpleName
                    + "（已登记：" + LIFECYCLE_STAGES.keySet() + "）——要加一个阶段必须同时给它 ModLoadingStage 常量名");
        }
        try {
            StageTally tally = postStage(stage, modIds, eventSimpleName);
            return "forge-lifecycle stage=" + stage + " event=" + eventSimpleName
                    + " mods=" + modIds.size() + " posted=" + tally.posted() + " canceled=" + tally.canceled()
                    + " listeners=" + EventDispatch.subscribers().size()
                    + " ownerless=" + EventDispatch.ownerless()
                    + " divergence=上游每模组一条 mod bus（身份不等），加载器单总线按 owner 过滤投递";
        } catch (Absent missing) {
            // 阶段事件投不出去 = 这一阶段的全部订阅者收不到（我们没承载），不是模组写错。
            // 记缺口 + 印一行，启动继续：一个阶段投不出去不该让整场启动变成「加载器崩了」。
            HostBridge.recordGap(missing.code, "forge-lifecycle:" + eventSimpleName,
                    "阶段事件投不出去（这一阶段所有订阅者都收不到）：" + missing.detail,
                    HostBridge.ATTRIBUTION_OURS);
            return "forge-lifecycle stage=" + stage + " event=" + eventSimpleName + " posted=0 failed=1 code="
                    + missing.code + " detail=" + missing.detail;
        }
    }

    /**
     * 投递 {@code RegisterKeyMappingsEvent}：模组在这里把 {@code KeyMapping} 交给加载器。
     *
     * <p><b>为什么它不是原版锚点事件（也就不在「需原版锚点」那一桶里）</b>：上游 47.4.28 由
     * {@code net.minecraftforge.client.loading.ClientModLoader} 自己在客户端 setup 处理完之后发它，
     * 原版类里根本没有这个事件的构造点（对 Forge 打过补丁的客户端 jar 做锚点普查：{@code RegisterKeyMappingsEvent}
     * 的原版引用数 = 0，引用方全在 {@code net/minecraftforge/**}）。所以我们不需要新注入点，
     * 只需按上游的**次序**在自己的装配序列里投一次。
     *
     * <p><b>为什么必须紧跟 {@code FMLClientSetupEvent}</b>：上游客户端序列是
     * {@code FMLClientSetupEvent → RegisterKeyMappingsEvent → RegisterParticleProvidersEvent …}。
     * 提前投，模组拿到的 {@code Options} 还是空的；推后投（例如第一次 tick），原版已经把按键列表交给
     * GUI 了，模组登记的按键在那次会话里不会出现在「控制」界面上——而日志里一切正常。
     *
     * <p>投递方式与 {@link #postLifecycleStage} 逐字同构（按模组各投一次 + {@code owner} 过滤），
     * 因为这也是 {@code IModBusEvent}。事件类解析不到时记缺口并返回一行，不把启动打死。
     *
     * @param modIds 这一次要为其投递的模组 id
     * @return 一行自证，供启动摘要打印
     */
    public static String postKeyMappingsRegistration(java.util.Collection<String> modIds) {
        final String eventSimpleName = "RegisterKeyMappingsEvent";
        try {
            Class<?> eventType = load(requireLoader(), "net.minecraftforge.client.event." + eventSimpleName);
            int posted = 0;
            int canceled = 0;
            for (String modId : modIds) {
                Object event = constructNoArg(eventType);
                if (EventDispatch.postModBus(modId, event)) {
                    canceled++;
                }
                posted++;
            }
            return "forge-client-registration event=" + eventSimpleName + " mods=" + modIds.size()
                    + " posted=" + posted + " canceled=" + canceled;
        } catch (Absent missing) {
            HostBridge.recordGap(missing.code, "forge-client-registration:" + eventSimpleName,
                    "按键登记事件投不出去（订阅它的模组拿不到回调，登记的按键不会出现在控制界面）：" + missing.detail,
                    HostBridge.ATTRIBUTION_OURS);
            return "forge-client-registration event=" + eventSimpleName + " posted=0 failed=1 code="
                    + missing.code + " detail=" + missing.detail;
        }
    }

    /**
     * 投递 {@code RegisterCapabilitiesEvent}：模组在 mod 总线上登记自己的 {@code @AutoRegisterCapability}
     * 能力接口 / 自行 {@code register(Class)}。上游在 mod 装载阶段（CONSTRUCT 之后）由
     * {@code CapabilityManager.injectCapabilities} 构造并 {@code ModLoader.postEvent}，原版没有锚点；
     * 我们按同一位置（CONSTRUCT 之后、COMMON_SETUP 之前）逐模组投一次。
     *
     * @param modIds 这一次要为其投递的模组 id
     * @return 一行自证，供启动摘要打印
     */
    public static String postRegisterCapabilities(java.util.Collection<String> modIds) {
        final String eventSimpleName = "RegisterCapabilitiesEvent";
        try {
            Class<?> eventType = load(requireLoader(),
                    "net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent");
            int posted = 0;
            int canceled = 0;
            for (String modId : modIds) {
                Object event = constructNoArg(eventType);
                if (EventDispatch.postModBus(modId, event)) {
                    canceled++;
                }
                posted++;
            }
            return "forge-capabilities event=" + eventSimpleName + " mods=" + modIds.size()
                    + " posted=" + posted + " canceled=" + canceled;
        } catch (Absent missing) {
            HostBridge.recordGap(missing.code, "forge-capabilities:" + eventSimpleName,
                    "能力登记事件投不出去（订阅它的模组拿不到回调，登记的能力接口查不到）：" + missing.detail,
                    HostBridge.ATTRIBUTION_OURS);
            return "forge-capabilities event=" + eventSimpleName + " posted=0 failed=1 code="
                    + missing.code + " detail=" + missing.detail;
        }
    }

    /**
     * 投递客户端登记期的无参 IModBusEvent 族（上游 ForgeHooksClient 在客户端初始化时 post）：
     * {@code EntityRenderersEvent$RegisterLayerDefinitions}、{@code EntityRenderersEvent$RegisterRenderers}、
     * {@code RegisterGuiOverlaysEvent}。事件构造器无参、内部登记表自建；无头路径没有渲染阶段，
     * 但模组在这些事件里登记的回调与对象与上游同一触发时机收到（不再被记成 EVENT_UNMAPPED）。
     *
     * @param modIds 这一次要为其投递的模组 id
     * @return 一行自证，供启动摘要打印
     */
    public static String postClientRegistrationEvents(java.util.Collection<String> modIds) {
        String[] simpleNames = {
            "net.minecraftforge.client.event.EntityRenderersEvent$RegisterLayerDefinitions",
            "net.minecraftforge.client.event.EntityRenderersEvent$RegisterRenderers",
            "net.minecraftforge.client.event.RegisterGuiOverlaysEvent"
        };
        int posted = 0;
        int canceled = 0;
        java.util.List<String> failed = new java.util.ArrayList<>();
        for (String eventName : simpleNames) {
            try {
                Class<?> eventType = load(requireLoader(), eventName);
                for (String modId : modIds) {
                    Object event = constructNoArg(eventType);
                    if (EventDispatch.postModBus(modId, event)) {
                        canceled++;
                    }
                    posted++;
                }
            } catch (Absent missing) {
                HostBridge.recordGap(missing.code, "forge-client-registration:" + eventName,
                        "客户端登记事件投不出去（订阅它的模组拿不到回调）：" + missing.detail,
                        HostBridge.ATTRIBUTION_OURS);
                failed.add(eventName);
            }
        }
        return "forge-client-registration events=" + simpleNames.length + " mods=" + modIds.size()
                + " posted=" + posted + " canceled=" + canceled + " failed=" + failed.size();
    }

    /** 零形参构造（{@code RegisterKeyMappingsEvent} 这类「宿主替模组造事件」的形态）。 */
    private static Object constructNoArg(Class<?> eventType) {
        for (Constructor<?> candidate : eventType.getConstructors()) {
            if (candidate.getParameterCount() == 0) {
                try {
                    return candidate.newInstance();
                } catch (InstantiationException | IllegalAccessException | InvocationTargetException failed) {
                    throw new Absent(LANDING_GAP_CODE, "构造 " + eventType.getName() + " 失败：" + failed);
                }
            }
        }
        throw new Absent(LANDING_GAP_CODE, eventType.getName() + " 没有公开无参构造："
                + "上游这一族事件由加载器替模组构造，构造器形态变了就得重核垫片");
    }

    /** {@code FMLCommonSetupEvent} 走同一个 body（事件类是固定的那一个）。 */
    private static StageTally postStage(String stageConstant, java.util.Collection<String> modIds) {
        return postStage(stageConstant, modIds, "FMLCommonSetupEvent");
    }

    /**
     * 按模组各投一次某阶段事件：解析事件类与阶段常量 → 逐模组构造事件 → {@code postModBus}。
     *
     * <p>事件类名一律按 {@code net.minecraftforge.fml.event.lifecycle.<简单名>} 拼：那一族全是这个包下的类，
     * 逐条写死全名只会多一份可能过期的副本。
     */
    private static StageTally postStage(
            String stageConstant, java.util.Collection<String> modIds, String eventSimpleName) {
        ClassLoader loader = requireLoader();
        Class<?> eventType = load(loader, "net.minecraftforge.fml.event.lifecycle." + eventSimpleName);
        Class<?> stageType = load(loader, "net.minecraftforge.fml.ModLoadingStage");
        Class<?> containerType = load(loader, "net.minecraftforge.fml.ModContainer");
        Class<?> containers = load(loader, "dev.unimute.host.shims.ForgeModContainers");
        Method forMod = method(containers, "forMod", String.class);
        Object stage = stageOf(stageType, stageConstant);
        int posted = 0;
        int canceled = 0;
        for (String modId : modIds) {
            Object container = invoke(forMod, null, modId);
            Object event = construct(eventType, containerType, container, stage);
            if (EventDispatch.postModBus(modId, event)) {
                canceled++;
            }
            posted++;
        }
        return new StageTally(posted, canceled);
    }

    /**
     * 投递 {@code RegisterClientReloadListenersEvent}：模组在这里把资源重载监听器交给加载器。
     *
     * <p><b>为什么由重载入口发起</b>：上游在客户端 setup 阶段投一次，而我们没有独立的一步「客户端 setup」；
     * 客户端资源管理器第一次真正可用，是 {@code ReloadableResourceManager#createReload} 的入口。
     * 所以投递点是<b>第一次重载的 HEAD</b>（由 {@code ClientReloadListenersEvent} 保证只投一次）：
     * 模组响应事件把监听器登记进 {@code ReloadListeners}，同一次调用随后把它们并进本次重载的列表，
     * 于是「登记」与「首次生效」落在同一次重载里，与上游「setup 登记、首次重载生效」等价。
     *
     * <p><b>按模组各投一次</b>：与 {@link #postCommonSetup} 同一套口径（{@code EventDispatch.postModBus}），
     * 因为这是 {@code IModBusEvent}。没有归属（{@code owner} 为空）的登记项收不到，条数由
     * {@code EventDispatch.ownerless()} 单独报出来。
     *
     * <p>某一个模组的监听器抛出时<b>不让整次重载死掉</b>：记一条带码缺口（模组缺陷）并继续投下一个——
     * 一个模组的事件处理器写坏了，不该让其它模组的重载监听器也登记不上。
     *
     * @param resourceManager 本次重载的资源管理器（宿主的 {@code class_3304} 实例）；事件构造器要的就是它
     * @return 一行自证：投给了几个模组、几次被取消、几个模组的处理器抛了、本次共登记了几条监听器
     */
    public static String postClientReloadListeners(Object resourceManager) {
        ClassLoader loader = requireLoader();
        Class<?> eventType = load(loader, "net.minecraftforge.client.event.RegisterClientReloadListenersEvent");
        Class<?> managerType = load(loader, "net.minecraft.class_3304");
        Constructor<?> constructor = constructor(eventType, managerType);
        List<String> owners = modBusOwners();
        int posted = 0;
        int canceled = 0;
        int threw = 0;
        for (String modId : owners) {
            try {
                if (EventDispatch.postModBus(modId, constructor.newInstance(resourceManager))) {
                    canceled++;
                }
                posted++;
            } catch (ReflectiveOperationException | RuntimeException broken) {
                threw++;
                HostBridge.recordGap(
                        HostCodes.CLIENT_HOOK_FAILED,
                        "client-reload-listeners:" + modId,
                        "模组 " + modId + " 的 RegisterClientReloadListenersEvent 处理器抛出 "
                                + broken.getClass().getSimpleName() + ": " + broken.getMessage()
                                + "（这个模组的重载监听器本次登记不上，其它模组照常）",
                        "模组缺陷：事件处理器自己抛出");
            }
        }
        return "forge-client-reload-listeners event=RegisterClientReloadListenersEvent mods=" + owners.size()
                + " posted=" + posted + " canceled=" + canceled + " threw=" + threw
                + " listeners=" + dev.unimute.host.builtin.ReloadListeners.size()
                + " ownerless=" + EventDispatch.ownerless();
    }

    /** 挂在模组生命周期总线上的登记项分别属于哪些模组（去重、保序）：按模组投递要的正是这张表。 */
    private static List<String> modBusOwners() {
        Set<String> owners = new java.util.LinkedHashSet<>();
        for (EventDispatch.Subscriber subscriber : EventDispatch.subscribers()) {
            if (subscriber.modBus() && subscriber.dispatchable()) {
                owners.add(subscriber.owner());
            }
        }
        return List.copyOf(owners);
    }

    /** 按「名字 + 唯一形参类型」取构造器：只按名字取会命中同名的其它构造器。 */
    private static Constructor<?> constructor(Class<?> owner, Class<?> parameterType) {
        try {
            return owner.getConstructor(parameterType);
        } catch (NoSuchMethodException absent) {
            throw new Absent(LANDING_GAP_CODE, owner.getName() + " 里没有 (" + parameterType.getName()
                    + ") 构造器：加载器的垫片与这一份 Forge API 面对不上");
        }
    }

    /** {@code ModLoadingStage} 的常量按名字取：按序号取会在上游插入常量时静默错位。 */
    private static Object stageOf(Class<?> stageType, String name) {
        Object[] constants = stageType.getEnumConstants();
        if (constants == null) {
            throw new Absent(LANDING_GAP_CODE, stageType.getName() + " 不是枚举，取不到 " + name);
        }
        for (Object constant : constants) {
            if (constant instanceof Enum<?> value && value.name().equals(name)) {
                return constant;
            }
        }
        throw new Absent(LANDING_GAP_CODE,
                "ModLoadingStage 里没有常量 " + name + "：加载器的垫片与这一份 Forge API 面对不上");
    }

    /** 按「容器 + 阶段」构造生命周期事件：形参类型精确匹配，避免命中同名的其它构造器。 */
    private static Object construct(Class<?> eventType, Class<?> containerType, Object container, Object stage) {
        for (Constructor<?> candidate : eventType.getConstructors()) {
            Class<?>[] parameters = candidate.getParameterTypes();
            if (parameters.length == 2 && parameters[0] == containerType
                    && parameters[1] == stage.getClass()) {
                try {
                    return candidate.newInstance(container, stage);
                } catch (InstantiationException | IllegalAccessException | InvocationTargetException failed) {
                    throw new Absent(LANDING_GAP_CODE, "构造 " + eventType.getName() + " 失败：" + failed);
                }
            }
        }
        throw new Absent(LANDING_GAP_CODE, eventType.getName() + " 没有 (ModContainer, ModLoadingStage) 构造器："
                + "加载器的垫片与上游形状不一致");
    }

    /** 造一个原版标识符实例（{@code namespace:path}）；句柄返回 {@code ResourceLocation} 时用它，避免自己拼字段。 */
    public static Object identifierOf(String namespace, String path) {
        return vanillaIdentifier(requireLoader(), namespace, path);
    }

    /** 「键 → 注册表实例」索引，按加载器缓存：同一进程换加载器才重建（换加载器意味着换了一次装载）。 */
    private static Map<String, Object> registryIndex() {
        ClassLoader loader = requireLoader();
        Map<String, Object> cached = vanillaIndex;
        if (cached != null && vanillaIndexLoader == loader) {
            return cached;
        }
        Map<String, Object> built = vanillaRegistries(loader);
        vanillaIndex = built;
        vanillaIndexLoader = loader;
        return built;
    }

    private static ClassLoader requireLoader() {
        ClassLoader loader = HostLoaderHandle.get();
        if (loader == null) {
            throw new Absent(LANDING_GAP_CODE,
                    "宿主加载器还没挂上（HostLoaderHandle 为空），取不到原版注册表——这是一次过早的查询，不是模组的错");
        }
        return loader;
    }

    /** 零形参版的 {@link #method(Class, String, Class)}：{@code getMethod(name)} 只认零元，不会命中重载。 */
    private static Method method(Class<?> owner, String name) {
        try {
            return owner.getMethod(name);
        } catch (NoSuchMethodException absent) {
            throw new Absent(LANDING_GAP_CODE, owner.getName() + " 里没有零形参的 " + name + "()："
                    + "加载器的 intermediary 名与这一份客户端 jar 对不上");
        }
    }

    /** 按「名字 + 形参类型」取方法：只按名字取会命中同名的重载（同描述符两个成员在这个版本里是常态）。 */
    private static Method method(Class<?> owner, String name, Class<?> parameterType) {
        try {
            return owner.getMethod(name, parameterType);
        } catch (NoSuchMethodException absent) {
            throw new Absent(LANDING_GAP_CODE, owner.getName() + " 里没有 " + name + "(" + parameterType.getName()
                    + ")：加载器的 intermediary 名与这一份客户端 jar 对不上");
        }
    }

    /**
     * 把记录里的延迟项真的塞进原版注册表。
     *
     * @param loader 宿主加载器：原版类型只能在这里解析，不允许出现在应用加载器的常量池里
     */
    public static Result land(ClassLoader loader) {
        Objects.requireNonNull(loader, "loader");
        List<Pending> snapshot;
        List<HostRunner.Gap> gaps = new ArrayList<>();
        synchronized (LOCK) {
            snapshot = List.copyOf(pendings);
            gaps.addAll(recordedGaps);
        }
        List<Landed> landed = new ArrayList<>();
        List<Conflict> conflicts = new ArrayList<>();
        try {
            // 没有延迟项也要走这一趟：只在 RegisterEvent 里登记的模组（自己一个 DeferredRegister 都不建）
            // 的订阅者同样要在落地之前收到那条事件，而「有没有事件要投」不是由延迟项清单决定的。
            landAll(loader, snapshot, landed, gaps, conflicts);
        } finally {
            // Forge 线的注册表解冻窗口（入口点之前打开）在落地完成之后关闭：RegisterEvent 与延迟项都在
            // 窗口内落表，落完按上游 GameData.freezeData() 重新冻结；窗口关闭后普通写入重新被冻结判据拒绝。
            // 命令行路径与游戏路径都经过本方法，关闭点因此只有这一处。
            ForgeRegistryWindow.close();
        }
        landed.sort(Comparator.comparing(Landed::identifier).thenComparing(Landed::registryId));
        return new Result(landed, gaps, conflicts);
    }

    /**
     * 一条注册缺口：先过 {@link CapabilityGap} 的校验（码必须已登记、理由不许空泛），再折成报告行。
     * 校验留在这一处，产出点就不会出现「编一个码」或「一句『不支持』」。
     */
    static HostRunner.Gap gap(String code, String modId, String declaration, String location, String reason) {
        CapabilityGap checked = new CapabilityGap(code, declaration, location, reason);
        return new HostRunner.Gap(checked.code(), modId, checked.declaration() + " —— " + checked.reason());
    }

    private static void landAll(
            ClassLoader loader,
            List<Pending> snapshot,
            List<Landed> landed,
            List<HostRunner.Gap> gaps,
            List<Conflict> conflicts) {
        try {
            // 先发 RegisterEvent（上游同一位置：落地之前，模组在这条事件里直接 register），再落我们自己的延迟项。
            // 顺序反了的话，模组写在事件里的注册会撞上我们已经落下去的同名条目，而错在**我们**：
            // 上游从不抢在模组前面把表填满。
            postRegisterEvents(loader, snapshot);
            // 本次落地里「这个 id 已经被谁注册过」：重名的两个来源从这里拿到第一个的模组 id。
            // 只统计**我们**这一批落下去的：原版自带的条目由下面那条 "Adding duplicate key" 兜住。
            Map<String, String> registeredBy = new java.util.HashMap<>();
            for (Pending pending : snapshot) {
                landOneLazy(loader, pending, landed, gaps, conflicts, registeredBy);
            }
        } catch (Absent absent) {
            for (Pending pending : snapshot) {
                refuseLanding(gaps, pending, absent.code, absent.detail);
            }
        }
    }

    /**
     * 一条延迟项的落地入口（按需取环境）：动态表命中时走动态表的 {@code register}，不碰原版注册表；
     * 只有真正要落原版表时才解析 {@code Registry#register} 与 {@code BuiltInRegistries}。
     * 解析不出来（夹具没有原版类型）时按条记缺口——不把异常抛给调用方，也不牵连同批其它条目。
     */
    private static void landOneLazy(
            ClassLoader loader,
            Pending pending,
            List<Landed> landed,
            List<HostRunner.Gap> gaps,
            List<Conflict> conflicts,
            Map<String, String> registeredBy) {
        try {
            String registryId = registryIdOf(loader, pending);
            if (DYNAMIC_TABLES.containsKey(registryId)) {
                landOne(loader, null, java.util.Collections.emptyMap(), pending, landed, gaps, conflicts,
                        registeredBy);
            } else {
                landOne(loader, registerMethod(loader), vanillaRegistries(loader), pending, landed, gaps, conflicts,
                        registeredBy);
            }
        } catch (Absent absent) {
            refuseLanding(gaps, pending, absent.code, absent.detail);
        }
    }

    /**
     * 投递 {@code net.minecraftforge.registries.RegisterEvent}：**每张要落地的注册表、每个模组各一次**。
     *
     * <h2>为什么必须是一条真投递，而不是「表里有定义」</h2>
     *
     * <p>{@code RegisterEvent} 是 1.20.1 Forge 里模组登记条目的<b>主路径</b>
     * （{@code event.register(Registries.ITEM, id, supplier)}）。此前垫片里这个类、{@code register(...)}、
     * 以及它调到的 {@code RegistryBridge#registerNow} 都实现了，唯独**没有任何地方构造并投递它**——
     * 于是订阅者在游戏里一次也收不到，而日志里一切正常（0 条异常、0 条缺口）。
     * 这正是「已定义但无人消费」那一类：能力写好了，入口没接。
     *
     * <h2>为什么按模组各投一次</h2>
     *
     * <p>它是 {@code IModBusEvent}：上游每个模组一条 mod bus，各自收到一次。我们单表多总线
     * （{@code EventDispatch.Subscriber} 带 {@code bus} 字段），所以用 {@code postModBus} 逐模组投，
     * 登记在别人总线上的监听器收不到——与上游一致。
     *
     * <h2>只投「这次真的要落地的那几张表」</h2>
     *
     * <p>把原版全部注册表都投一遍（几十张 × 几十个模组）会在启动期产生上千次空派发，每次都走一遍订阅表扫描；
     * 而模组只有在**自己要往某张表里放东西**时才会关心那条事件。所以这里取「延迟项里出现过的注册表」
     * 与「模组 id 集合」的笛卡尔积，空集合时一条都不投（退化成 no-op，不打印噪声）。
     *
     * <p>构造事件走反射：{@code RegisterEvent} 的构造器在我们垫片里是包内可见（上游同形），
     * 而本类在 {@code dev.unimute.host}——跨包只能反射。构造失败折算成带码 {@link Absent}，
     * 由 {@link #landAll} 的 catch 折成缺口，不静默跳过。
     */
    private static void postRegisterEvents(ClassLoader loader, List<Pending> snapshot) {
        java.util.Set<String> registryLocations = new java.util.TreeSet<>();
        java.util.Set<String> modIds = new java.util.TreeSet<>();
        for (Pending pending : snapshot) {
            modIds.add(pending.modId());
            if (pending.registryId() != null) {
                registryLocations.add(pending.registryId());
            } else {
                registryKeyLocation(loader, pending.registry()).ifPresent(registryLocations::add);
            }
        }
        // 订阅了 RegisterEvent 的模组即使**一个延迟项都没有**也要收到这条事件：它的登记全写在事件回调里
        // （sbr_core 静态扫描的 2 个注册站点全是 RegisterEvent.register，一个 DeferredRegister 都不建）。
        // 此前 modIds 只从延迟项里取，于是这类模组连一条事件都收不到——登记没落地、报表却只说「注册形态认不出」。
        boolean registerEventSubscribed = false;
        for (EventDispatch.Subscriber subscriber : EventDispatch.subscribers()) {
            if (subscriber.modBus() && subscriber.dispatchable() && subscriber.eventType() != null
                    && REGISTER_EVENT_CLASS.equals(subscriber.eventType().getName())) {
                registerEventSubscribed = true;
                if (subscriber.owner() != null && !subscriber.owner().isBlank()) {
                    modIds.add(subscriber.owner());
                }
            }
        }
        if (modIds.isEmpty() || (registryLocations.isEmpty() && !registerEventSubscribed)) {
            return;
        }
        // 有 RegisterEvent 订阅者时，目标注册表不限于延迟项提到的那几张：模组往哪张表里登记**写在回调里**，
        // 静态扫描只有调用形态、没有键值。只投「延迟项记录到的那几张」会让它们在别的表里的登记永远收不到
        // （slashblade 的 RegisterEvent 往 ENTITY_TYPES / STAT_TYPES 里登记，这两张表都不来自 DeferredRegister）。
        // 上游本来就对每张注册表各发一次，所以这里取全部原版注册表 + 已建的动态表。
        Map<String, Object> registries = Map.of();
        if (registerEventSubscribed) {
            registries = vanillaRegistries(loader);
            registryLocations.addAll(registries.keySet());
            registryLocations.addAll(DYNAMIC_TABLES.keySet());
        }
        // 只有真的要投原版表时才解析原版索引：全是动态表（或夹具里没有原版类型）时不需要碰 class_7923。
        // keyOf 只在拿原版注册表时用（动态表自己带 getRegistryKey()），所以「有没有原版表」要从同一份
        // registries 里读，不另算一次——两处判据迟早会漂。
        if (registries.isEmpty()) {
            boolean anyVanillaLocation = false;
            for (String location : registryLocations) {
                if (!DYNAMIC_TABLES.containsKey(location)) {
                    anyVanillaLocation = true;
                    break;
                }
            }
            registries = anyVanillaLocation ? vanillaRegistries(loader) : Map.of();
        }
        boolean needsVanilla = !registries.isEmpty();
        Class<?> eventType = load(loader, "net.minecraftforge.registries.RegisterEvent");
        Method keyOf = needsVanilla ? method(load(loader, VANILLA_REGISTRY), "method_30517") : null;
        // 两个 MC 类型的形参都**不查**：事件构造器只收 Object。查一份 class_5321 / IForgeRegistry 等于把
        // 「垫片那份类型」与「调用方那份类型」钉成同一个 Class 对象，而夹具加载器或宿主加载器里它们可以同名
        // 不同源——那时 getDeclaredConstructor 按身份比较必然落空，一条本来能投出去的事件就被记成
        // 「垫片形状变了」。事件对象自己也因此不把类空间钉死在垫片一侧（见 RegisterEvent 的构造器注释）。
        Constructor<?> ctor = eventConstructor(eventType, Object.class, Object.class, Object.class);
        int posted = 0;
        for (String location : registryLocations) {
            Object registry = registries.get(location);
            Object dynamic = registry == null ? DYNAMIC_TABLES.get(location) : null;
            if (registry == null && dynamic == null) {
                // 这张表既不在原版注册表清单里、也不是已登记的动态表：它是我们的落地目标却查不到表本身。
                HostBridge.recordGap(LANDING_GAP_CODE, "register-event:" + location,
                        "要落地的注册表 " + location + " 在原版注册表清单里查不到，"
                                + "这一张表的 RegisterEvent 投不出去（订阅者收不到，模组在这条路上的注册会丢）",
                        HostBridge.ATTRIBUTION_OURS);
                continue;
            }
            boolean dynamicTable = registry == null;
            Object key;
            if (dynamicTable) {
                Optional<Object> dynamicKey = dynamicRegistryKey(dynamic);
                if (dynamicKey.isEmpty()) {
                    HostJournal.out().println("registry-event skipped registry=" + location
                            + "：动态表 " + dynamic.getClass().getName()
                            + " 没有可用的 getRegistryKey()，RegisterEvent 投不出去（延迟项仍直接落进该表）");
                    continue;
                }
                key = dynamicKey.get();
            } else {
                key = invoke(keyOf, registry);
            }
            Object forgeRegistry = dynamicTable ? dynamic : forgeRegistryOf(registry);
            Object vanillaRegistry = dynamicTable ? dynamic : registry;
            for (String modId : modIds) {
                EventDispatch.postModBus(modId, construct(ctor, eventType, key, forgeRegistry, vanillaRegistry));
                posted++;
            }
        }
        HostJournal.out().println("registry-event event=RegisterEvent registries=" + registryLocations.size()
                + " mods=" + modIds.size() + " posted=" + posted
                + " registries.list=" + registryLocations
                + " listeners=" + EventDispatch.subscribers().size());
    }

    /** {@code RegisterEvent} 的构造器（包内可见，跨包反射取）。找不到就是垫片面与这一份对不上，带码拒。 */
    private static Constructor<?> eventConstructor(Class<?> eventType, Class<?>... parameterTypes) {
        try {
            Constructor<?> ctor = eventType.getDeclaredConstructor(parameterTypes);
            ctor.setAccessible(true);
            return ctor;
        } catch (NoSuchMethodException absent) {
            throw new Absent(LANDING_GAP_CODE, eventType.getName() + " 没有形如 " + java.util.Arrays.toString(parameterTypes)
                    + " 的构造器：垫片的 RegisterEvent 形状变了，宿主这一侧要跟着改");
        }
    }

    private static Object construct(Constructor<?> ctor, Class<?> eventType, Object... arguments) {
        try {
            return ctor.newInstance(arguments);
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException failed) {
            throw new Absent(LANDING_GAP_CODE, "构造 " + eventType.getName() + " 失败：" + failed);
        }
    }

    /**
     * 这张原版注册表对应的 {@code IForgeRegistry} 句柄。
     *
     * <p>我们<b>没有</b>独立的 {@code ForgeRegistry} 包装对象：上游这两个访问器
     * （{@code getForgeRegistry()} / {@code getVanillaRegistry()}）指的就是同一张表，垫片里也是这么写的
     * （{@code RegisterEvent} 的类注释第 45 行起）。所以这里把原版注册表本身交出去，而不是再造一个包装——
     * 造包装的唯一后果是模组拿它注册时落到另一份表上。
     */
    private static Object forgeRegistryOf(Object registry) {
        return registry;
    }

    /** 动态表自己的注册表键（{@code ForgeRegistry#getRegistryKey()}）：{@code RegisterEvent} 需要一个键。 */
    private static Optional<Object> dynamicRegistryKey(Object table) {
        return publicMethod(table.getClass(), "getRegistryKey", 0)
                .map(getter -> invoke(getter, table));
    }

    /**
     * 把一条延迟项落进模组自建的动态注册表：调表的 {@code register(String, Object)}（立即登记，与上游一致）。
     *
     * <p>动态表不在原版 {@code BuiltInRegistries} 里，拿它去调原版 {@code Registry.register(Registry, ...)}
     * 只会在原版静态入口里把表强转成 {@code Registry} 然后抛 {@code ClassCastException}——那看起来像我们的
     * 垫片接错了，实际是「这张表本来就不归原版管」，所以在这里按它自己的登记入口走。
     */
    private static void registerInDynamic(Object table, String fullId, Object value) {
        Method register = null;
        for (Method candidate : table.getClass().getMethods()) {
            Class<?>[] parameters = candidate.getParameterTypes();
            if (candidate.getName().equals("register")
                    && parameters.length == 2
                    && parameters[0] == String.class
                    && parameters[1] == Object.class) {
                register = candidate;
                break;
            }
        }
        if (register == null) {
            throw new Absent(LANDING_GAP_CODE,
                    "动态注册表 " + table.getClass().getName() + " 没有 register(String, Object)："
                            + fullId + " 落不进去");
        }
        invoke(register, table, fullId, value);
    }

    private static void landOne(
            ClassLoader loader,
            Method register,
            Map<String, Object> registries,
            Pending pending,
            List<Landed> landed,
            List<HostRunner.Gap> gaps,
            List<Conflict> conflicts,
            Map<String, String> registeredBy) {
        try {
            String registryId = registryIdOf(loader, pending);
            Object dynamicTable = DYNAMIC_TABLES.get(registryId);
            Object registry = dynamicTable != null ? dynamicTable
                    : Optional.ofNullable(registries.get(registryId))
                            .orElseThrow(() -> new Absent(
                                    LANDING_GAP_CODE,
                                    "宿主里没有键为 " + registryId + " 的原版注册表（现有 "
                                            + registries.keySet() + "），这条注册没有落点"));
            String fullId = pending.namespace() + ":" + pending.path();
            // 先记声称再判重：撞名的那一条进不了记录表，而「有谁想要这一格」正是唯一性要读的事实。
            synchronized (LOCK) {
                claims.add(new Claim(registryId, fullId, pending.modId(), pending.declaration()));
            }
            String key = registryId + "|" + fullId;
            String previous = registeredBy.get(key);
            if (previous != null && !previous.equals(pending.modId())) {
                // 重名在这里就停：调下去会撞原版的 "Adding duplicate key"，那是同一件事的另一种写法。
                // 这一格必须给**两个来源**与完整 id，否则读的人只看到「多了一条」，不知道是谁和谁。
                conflicts.add(new Conflict(
                        dev.unimute.failure.Refusals.REGISTRY_DUPLICATE,
                        fullId,
                        previous,
                        pending.modId(),
                        "两个模组都往 " + registryId + " 注册了 " + fullId
                                + "（后者来自 " + pending.declaration() + "）",
                        Origin.MOD_VS_MOD));
                return;
            }
            Object value = factoryValue(pending);
            if (dynamicTable != null) {
                registerInDynamic(dynamicTable, fullId, value);
            } else {
                Object identifier = vanillaIdentifier(loader, pending.namespace(), pending.path());
                register.invoke(null, registry, identifier, value);
            }
            registeredBy.put(key, pending.modId());
            synchronized (LOCK) {
                landedValues.put(pending.handle(), value);
            }
            landed.add(new Landed(registryId, pending.namespace() + ":" + pending.path(), pending.modId()));
        } catch (Absent absent) {
            refuseLanding(gaps, pending, absent.code, absent.detail);
        } catch (InvocationTargetException thrown) {
            if (isDuplicateRegistration(thrown.getCause())) {
                // 原版自己已经占了这个 id（我们这一批没登记过它）：同样是模组间冲突，不是我们的能力缺口。
                // 判据用原版自己的那句话（class_2370 里的 "Adding duplicate key"），不猜异常类别：
                // 同一个语义在不同注册表实现里可能换异常类别，换不掉的是那句话。
                conflicts.add(new Conflict(
                        dev.unimute.failure.Refusals.REGISTRY_DUPLICATE,
                        pending.namespace() + ":" + pending.path(),
                        "minecraft",
                        pending.modId(),
                        "原版注册表里已经有 " + pending.namespace() + ":" + pending.path()
                                + "（后者来自 " + pending.declaration() + "）；首因 "
                                + rootCause(thrown.getCause(), thrown),
                        Origin.MOD_VS_VANILLA));
                return;
            }
            refuseLanding(gaps, pending, LANDING_GAP_CODE,
                    "原版注册入口 " + REGISTER_METHOD + " 抛了异常；首因 " + rootCause(thrown.getCause(), thrown));
        } catch (IllegalAccessException denied) {
            refuseLanding(gaps, pending, LANDING_GAP_CODE,
                    "原版注册入口不可访问；首因 " + rootCause(denied, denied));
        } catch (FactoryFailed failed) {
            // 模组自己的工厂失败：折成这条注册的缺口，其余条目继续落，绝不穿到 Main.main。
            refuseLanding(gaps, pending, LANDING_GAP_CODE, failed.getMessage()
                    + (failed.getCause() == null ? "" : "；首因 " + rootCause(failed.getCause(), failed)));
        } catch (LinkageError broken) {
            refuseLanding(gaps, pending, LANDING_GAP_CODE, "落地时链接失败；首因 " + rootCause(broken, broken));
        } catch (RuntimeException broken) {
            refuseLanding(gaps, pending, LANDING_GAP_CODE,
                    "这条注册在取值或落地时抛了异常；首因 " + rootCause(broken, broken));
        }
    }

    /**
     * 一条缺口行的首因片段：{@code #N <最内层类: 消息 @ 前 3 帧>}，同一首因第二次起写 {@code （同 #N）}。
     *
     * <p>{@code fallback} 只在原始异常为空时用（{@code InvocationTargetException} 没有 cause 这种形态）：
     * 那说明失败发生在反射层本身，原因就是这条包装异常，不许把「没有首因」写成空串。
     */
    private static String rootCause(Throwable thrown, Throwable fallback) {
        return rootCauses.describe(thrown == null ? fallback : thrown);
    }

    /**
     * 本次运行「按首因分组」的计数行，供启动输出在缺口之后打印一行。
     *
     * <p>为什么不逐行给：209 行各带一份完整首因会淹掉日志，而逐行只写「（同 #3）」又读不出有几族——
     * 分组计数是唯一能同时回答「一共几族」「每族几条」的那一行。
     */
    static List<String> rootCauseSummary() {
        return rootCauses.summary();
    }

    /**
     * 取一条延迟项的值：**模组自己的工厂抛异常不许穿到 {@code Main.main}**。
     *
     * <p>真机：ponder 的 {@code ForgePonder.lambda$static$0} 在 {@code <clinit>} 里抛
     * {@code NoSuchMethodError}，从 {@code factory.get()} 一路冒到 {@code Main.main}，于是「一个模组的静态块失败」
     * 被记成「加载器崩溃 {@code GAME_MAIN_THREW}」并带走了整局——比那件制品自己失败严重得多，而且归因是错的：
     * 失败的是模组，被记成崩溃的是我们。
     *
     * <p>所以取不到值折成 {@link FactoryFailed}，由 {@link #landOne} 的那条 catch 记成这条注册自己的缺口
     * （带码、点名到声明与 modId）。**绝不用 {@code null} 去碰注册表**——那会把「没落地」变成
     * 「落地了一个空对象」，两种事实就分不开了。
     *
     * <p>三条来源各自带自己的措辞，互不合并：工厂抛链接错误、工厂抛运行时异常、工厂返回 {@code null}。
     */
    private static Object factoryValue(Pending pending) {
        Object value;
        try {
            value = pending.factory().get();
        } catch (LinkageError broken) {
            throw new FactoryFailed("模组自己的工厂在链接期失败（" + broken.getClass().getName() + "）；"
                    + "这条注册没有落地，但不再是加载器崩溃", broken);
        } catch (RuntimeException broken) {
            throw new FactoryFailed("模组自己的工厂抛了异常（" + broken.getClass().getName() + "）；"
                    + "这条注册没有落地，但不再是加载器崩溃", broken);
        }
        if (value == null) {
            throw new FactoryFailed("模组自己的工厂返回了 null：没有值可落，这条注册没有落地", null);
        }
        return value;
    }

    /**
     * 「这条延迟项的值取不到」：只为把异常路径换成一条带证据的缺口，不出本类。
     *
     * <p><b>原始异常必须带上</b>：缺口的可读性全在首因链上——r31 的 209 条缺口里有 200 多条只写着
     * {@code ExceptionInInitializerError: null}，因为这一层当初把 cause 丢掉了，{@code getException()} 里
     * 那个真正的类再也读不回来。
     */
    private static final class FactoryFailed extends RuntimeException {
        private static final long serialVersionUID = 1L;

        FactoryFailed(String detail, Throwable cause) {
            super(detail, cause, false, false);
        }
    }

    /** 原版注册入口因「这个 id 已经有了」而失败：判据是原版自己那句话，不是异常类别。 */
    static boolean isDuplicateRegistration(Throwable cause) {
        for (Throwable current = cause; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null && message.contains("Adding duplicate key")) {
                return true;
            }
        }
        return false;
    }

    /** 落地失败的唯一出口：带码记缺口，随后由报告逐条打印。 */
    private static void refuseLanding(List<HostRunner.Gap> gaps, Pending pending, String code, String reason) {
        gaps.add(gap(code, pending.modId(), pending.declaration(), "registry/" + pending.path(), reason));
    }

    /** 目标注册表的键：先问实例自报的名字，再读原版 {@code ResourceKey}；两条都读不出就带码拒绝这一条。 */
    private static String registryIdOf(ClassLoader loader, Pending pending) {
        if (pending.registryId() != null) {
            return pending.registryId();
        }
        return Optional.ofNullable(pending.registry())
                .map(registry -> registryIdOf(loader, registry))
                .orElseThrow(() -> new Absent(
                        LANDING_GAP_CODE,
                        "延迟项 " + pending.declaration() + " 的目标注册表没有句柄（上游 ForgeRegistries 加载器还没提供），"
                                + "识别不出该进哪张表"));
    }

    private static String registryIdOf(ClassLoader loader, Object registry) {
        Optional<String> byName = publicMethod(registry.getClass(), REGISTRY_NAME_METHOD, 0)
                .map(method -> String.valueOf(invoke(method, registry)));
        return byName.or(() -> registryKeyLocation(loader, registry))
                .orElseThrow(() -> new Absent(
                        LANDING_GAP_CODE,
                        "注册表实例 " + registry.getClass().getName() + " 既没有 " + REGISTRY_NAME_METHOD + "()，"
                                + "也读不出自身的注册表键"));
    }

    /**
     * 注册表实例自身的键：{@code Registry#getKey()} → {@code ResourceKey#location()}。
     *
     * <p>只对<b>真的是</b>本次宿主 {@code Registry} 的实例作答：延迟项的句柄可能是夹具里随便一个对象
     * （或 {@code null}），拿它去调原版方法会抛 {@code IllegalArgumentException}/{@code NullPointerException}，
     * 而那条异常不在带码 {@link Absent} 的 catch 里，会把「这条注册落不了地」升级成加载器崩溃。
     * 不是原版注册表实例就交回空——由 {@link #registryIdOf} 带码拒绝这条延迟项。
     */
    private static Optional<String> registryKeyLocation(ClassLoader loader, Object registry) {
        Class<?> registryType = load(loader, VANILLA_REGISTRY);
        return Optional.ofNullable(registry)
                .filter(registryType::isInstance)
                .flatMap(member -> publicMethod(registryType, REGISTRY_KEY_METHOD, 0)
                        .flatMap(key -> publicMethod(load(loader, VANILLA_RESOURCE_KEY), KEY_LOCATION_METHOD, 0)
                                .map(location -> String.valueOf(invoke(location, invoke(key, member))))));
    }

    /** 原版注册表实例清单：键（标识符）→ 注册表。键读不出来的字段不参与匹配，也不静默当成空表。 */
    /**
     * 内建注册表：**按注册表自己登记的键**建索引（{@code minecraft:item} 这类），而不是按字段名列表。
     *
     * <p>为什么包内可见：读回（{@link RegistryReadbackWiring}）要用同一份对照，否则「哪个字段是哪张表」
     * 会在两个地方各写一遍——那种漂移今天已经出现过好几次。
     */
    static Map<String, Object> vanillaRegistries(ClassLoader loader) {
        Class<?> registries = load(loader, VANILLA_REGISTRIES);
        Class<?> registryType = load(loader, VANILLA_REGISTRY);
        Map<String, Object> byKey = new TreeMap<>();
        for (Field field : registries.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !registryType.isAssignableFrom(field.getType())) {
                continue;
            }
            Object value = staticValue(field);
            registryKeyLocation(loader, value).ifPresent(location -> byKey.putIfAbsent(location, value));
        }
        return byKey;
    }

    /**
     * 一个静态字段的值；读不动、或静态初始化器炸了都折算成带码的 {@link Absent}，不返回 null 装成功。
     *
     * <p><b>为什么捕 {@code LinkageError} 而不是只捕 {@code ExceptionInInitializerError}</b>：
     * 同一个 JVM 里对**已经初始化失败过**的类再取一次，抛的是
     * {@code NoClassDefFoundError: Could not initialize class …}——它也是 {@code LinkageError}，
     * 但不是 {@code ExceptionInInitializerError}。只捕后者时，第一次拿到带码的 {@code Absent}、
     * 第二次直接 {@code NoClassDefFoundError} 崩穿调用方：同一件事在同一个进程里有两种结局，
     * 而玩家看到的是「加载器崩了」而不是「这张表这次没有」。真机上引导失败时就是这种形态。
     */
    private static Object staticValue(Field field) {
        try {
            field.setAccessible(true);
            return field.get(null);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "读不到原版注册表字段 " + field.getName() + "：" + denied);
        } catch (LinkageError broken) {
            throw new Absent(LANDING_GAP_CODE, "原版注册表集合的静态初始化失败（引导尚未发生？）：" + broken);
        }
    }

    /**
     * 原版注册入口 {@code method_10230(Registry, Identifier, Object)}：按签名找，不按名字猜。
     *
     * <p>为什么包内可见：包装式拦截（{@code HostBridge#method_10230}）要在记账之后原样调用同一个方法，
     * 两处各找一遍就会出现「记账记的是 A、转调的是 B」。
     */
    static Method registerMethod(ClassLoader loader) {
        Class<?> registryType = load(loader, VANILLA_REGISTRY);
        Class<?> identifierType = load(loader, VANILLA_IDENTIFIER);
        for (Method method : registryType.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (method.getName().equals(REGISTER_METHOD)
                    && Modifier.isStatic(method.getModifiers())
                    && parameters.length == 3
                    && parameters[0] == registryType
                    && parameters[1] == identifierType
                    && parameters[2] == Object.class) {
                return method;
            }
        }
        throw new Absent(
                LANDING_GAP_CODE,
                "宿主加载器里的 " + VANILLA_REGISTRY + " 没有静态入口 " + REGISTER_METHOD
                        + "(Registry, Identifier, Object)，注册没法落到原版表里");
    }

    /** 构造原版资源标识符：{@code new ResourceLocation(namespace, path)}。 */
    private static Object vanillaIdentifier(ClassLoader loader, String namespace, String path) {
        Class<?> identifier = load(loader, VANILLA_IDENTIFIER);
        try {
            Constructor<?> constructor = identifier.getConstructor(String.class, String.class);
            return constructor.newInstance(namespace, path);
        } catch (NoSuchMethodException | InstantiationException | IllegalAccessException | InvocationTargetException absent) {
            throw new Absent(
                    LANDING_GAP_CODE, "构造原版资源标识符 " + namespace + ":" + path + " 失败：" + absent);
        }
    }

    /** 在宿主加载器里解析一个原版类型；解析不到就是带码的缺口，不是「没有这个类所以跳过」。 */
    private static Class<?> load(ClassLoader loader, String binaryName) {
        try {
            return Class.forName(binaryName, false, loader);
        } catch (ClassNotFoundException absent) {
            throw new Absent(
                    LANDING_GAP_CODE,
                    "宿主加载器 " + loader + " 里没有原版类型 " + binaryName + "（" + absent.getMessage() + "）");
        }
    }

    /** 某个公开方法；没有就空着——「没有这个方法」是合法形态（原版键与 Forge 自报名两条路各走各的）。 */
    private static Optional<Method> publicMethod(Class<?> owner, String name, int parameterCount) {
        for (Method method : owner.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == parameterCount) {
                return Optional.of(method);
            }
        }
        return Optional.empty();
    }

    /** 调用一个无参方法；抛了或不可访问都是带码缺口，不吞。 */
    private static Object invoke(Method method, Object target) {
        try {
            return method.invoke(target);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "调不到 " + method + "：" + denied);
        } catch (InvocationTargetException thrown) {
            throw new Absent(LANDING_GAP_CODE, method + " 抛了：" + thrown.getCause());
        }
    }

    /** 调用一个单参方法；抛了或不可访问都是带码缺口，不吞。 */
    private static Object invoke(Method method, Object target, Object first, Object second) {
        try {
            return method.invoke(target, first, second);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "调不到 " + method + "：" + denied);
        } catch (InvocationTargetException thrown) {
            throw new Absent(LANDING_GAP_CODE, method + " 抛了：" + thrown.getCause());
        }
    }

    private static Object invoke(Method method, Object target, Object argument) {
        try {
            return method.invoke(target, argument);
        } catch (IllegalAccessException denied) {
            throw new Absent(LANDING_GAP_CODE, "调不到 " + method + "：" + denied);
        } catch (InvocationTargetException thrown) {
            throw new Absent(LANDING_GAP_CODE, method + " 抛了：" + thrown.getCause());
        }
    }

    private static String modIdOf(String namespace) {
        return Optional.ofNullable(HostBridge.currentMod()).orElse(namespace);
    }

    private static void requireInstalled() {
        if (!installed) {
            throw new IllegalStateException(
                    "注册桥没有安装：RegistryBridge.install 未调用就发生了延迟登记——那是执行器的缺陷，不是模组的");
        }
    }

    /**
     * 一条失败：**带码** + 具体细节，由调用点的 catch 折成缺口记录表。
     *
     * <p>消息里带码是刻意的：这个异常会顺着模组自己的栈抛出去，日志里那一行如果不写码，
     * 报表就把它算成「未登记码」，一条真实失败从此消失在「其它」里。
     */
    private static final class Absent extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final String code;
        private final String detail;

        private Absent(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
            this.detail = detail;
        }
    }

    /**
     * 投递 NewRegistryEvent 一次（实现与订阅表在 {@code net.minecraftforge.registries.RegistryManager}）。
     *
     * <p>为什么经反射而不直接引那个类：构建的 atgen 源集只显式编译 CompileView，闭包靠 javac 的
     * -sourcepath 拉；那个源集既不继承 compileOnly 的索引 jar 也不许碰 MC 类型。本类已在它的闭包里，
     * 直接 import {@code net.minecraftforge.registries.RegistryManager} 会把整个 registries 包拉进去，
     * 那份源码引用 {@code net.minecraft.class_*}，atgen 立刻编译失败。反射调用把这条编译期边断开，
     * 运行期行为不变。
     *
     * @param hostView 宿主类加载器。**必须用它**：RegistryManager（垫片族）引用原版
     *                 intermediary 类（{@code class_2960} 等），只有宿主加载器答得上——
     *                 用应用加载器（{@code RegistryBridge.class} 自己的定义者）装载它，
     *                 验证期就要解析 {@code class_2960}，应用加载器答不上，全场以
     *                 {@code NoClassDefFoundError} 崩溃（真机 solmaid 组，退出码 3）。
     *                 与 {@code HostShimAccess.shimClass} 同一条口径：垫片一律经宿主加载器。
     */
    public static void postNewRegistryEvent(ClassLoader hostView) {
        try {
            Class<?> manager = Class.forName(
                    "net.minecraftforge.registries.RegistryManager", false, hostView);
            manager.getMethod("postNewRegistryEvent").invoke(null);
        } catch (LinkageError | ReflectiveOperationException failed) {
            // 降级为带码缺口，不崩：RegistryManager（垫片族）的验证期要解析它引用的原版类
            // （class_2960 等）。真机路径宿主加载器答得上；夹具路径（改写器未接，如
            // HostNamespaceOwnershipTest）无从产出——那一档里「派发做不了」是能力缺口，
            // 记一次、模组侧的动态注册面按缺口处理，不该把整场加载炸成 INTERNAL_DEFECT。
            // 码沿用本类落地区同一个（REGISTRY_SLOT_UNSUPPORTED：注册面没铺全是加载器自己的事）。
            HostBridge.recordGap(
                    LANDING_GAP_CODE,
                    "new-registry-event-dispatch",
                    "RegistryManager 在当前上下文无法装载或调用：" + failed,
                    HostBridge.ATTRIBUTION_OURS);
        }
    }
}
