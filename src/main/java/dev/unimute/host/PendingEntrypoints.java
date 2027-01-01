package dev.unimute.host;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * 待执行入口点：<b>登记</b>与<b>触发</b>分成两步，且只触发一次。
 *
 * <p>为什么必须分开：原版 {@code net.minecraft.server.Bootstrap.bootStrap()}（mojmap）在
 * {@code net.minecraft.client.main.Main} 里才被调用，而我们在它之前就拿到了模组入口点。
 * 在那之前执行入口点，任何碰原版注册表的模组都会撞 {@code IllegalStateException: Not bootstrapped}，
 * 却会被报成模组缺陷（见 {@link HostFailure#REGISTRY_NOT_BOOTSTRAPPED}）。所以入口点先登记在这里，
 * 由「引导真的发生过」的那一刻触发：
 *
 * <ol>
 *   <li>② 主路：{@code BootstrapHook} 注入到 {@code bootStrap()} 的 RETURN，处理器调 {@link #triggerFromBootstrap()}；</li>
 *   <li>① 兜底：② 装不上时，{@link HostLauncher} 在调 {@code Main} 之前用反射自己引导，
 *       再走同一个触发器（{@link #bootstrapBeforeMain}）。</li>
 * </ol>
 *
 * <p>「只点火一次」由 {@link AtomicBoolean} 保证：RETURN 注入在有多条返回指令的方法上会插入多处，
 * 而引导状态是进程级事实，重复执行入口点等于让模组初始化两遍。守卫让第二、第三次触发返回
 * {@code false}，且一行记录都不多写。
 *
 * <p>登记的有界性：一个 {@code PendingEntrypoints} 实例归属一次加载。{@link #open} 建立当前实例，
 * {@link HostRunner#close()} 结束时 {@link #reset()} 把它作废，因此下一次加载不会读到上一次的登记项。
 */
public final class PendingEntrypoints {

    /** 兜底行的码面：读日志的人据此知道「这次没有钩子，引导是我们自己补的」。 */
    static final String HOOK_UNAVAILABLE = "BOOTSTRAP_HOOK_UNAVAILABLE";

    /** 当前这次加载的登记簿；没有加载在跑时为 {@code null}（触发器于是无对象可点）。 */
    private static PendingEntrypoints current;
    /** 原版引导是否已经发生过（{@code Bootstrap.bootStrap()} 返回过）：兜底的唯一判据。 */
    private static boolean bootstrapped;

    /** 上一次加载的入口点结局：{@link #reset()} 之后仍然可读，报表在游戏退出后才装配。 */
    private static List<EntrypointOutcome> lastOutcomes = List.of();

    /**
     * 入口点全部跑完之后要执行的动作（记录表落点由它决定），由装配层安装。
     *
     * <p><b>为什么是一个钩子而不是直接调用配置读取器</b>：模组配置的读盘属于宿主装配层
     * （{@code ModConfigLoading}），而本类被「编译视图生成器」的闭包带进去编译——那条闭包的 classpath
     * 没有 nightconfig 与 commons-lang3，直接引用会把 {@code ForgeConfigSpec} 拖进闭包，`compileAtgenJava`
     * 当场红（实测：`程序包org.apache.commons.lang3.tuple不存在`）。钩子把依赖方向翻过来：
     * 装配层知道本类，本类不知道装配层。
     */
    private static volatile Consumer<Consumer<String>> afterEntrypoints;

    /**
     * 入口点开跑之前的动作（一次加载装一次）：游戏路径装的是「Forge 线解冻原版注册表窗口」。
     *
     * <p>为什么要有这个钩子：入口点就是 Forge 线的模组构造（CONSTRUCT），上游在这段时间窗里原版寄存器可写
     * （{@code GameData.unfreezeData()} 之后、{@code freezeData()} 之前）。窗口必须在**入口点执行之前**打开，
     * 而打开窗口要拿宿主加载器；本类不直接引用宿主加载器/原版类型（它被编译视图生成器的闭包带进去编译），
     * 所以由装配层装一个 {@link Runnable}，这里只负责在开跑前调它一次。命令行路径不装钩子（没有装配层），
     * 由 {@code HostRunner#execute} 自己开窗。
     */
    private static volatile Runnable beforeEntrypoints;

    private final EntrypointInvoker invoker;
    private final Consumer<String> ledger;

    /**
     * 本次装载的宿主加载器（父是 {@code HostClassLoader} 时就是它，否则 {@code null}）。
     *
     * <p>为什么登记时顺手记：扩展点静态表住在宿主加载器独占定义的那一份 {@code dev.unimute.host.shims.ExtensionPoints}
     * 里，模组往那一份登记；读应用副本恒得 0（见 {@code HostShimAccess}）。父不是宿主加载器时（单测）为
     * {@code null}，走直调回退。
     */
    private volatile ClassLoader hostView;
    private final List<Deferred> deferred = new ArrayList<>();
    private final List<String> executed = new ArrayList<>();
    /** 真的执行过的登记项序号：{@link #unexecuted()} 据此指出「差的是哪几条」，不靠字符串反查。 */
    private final Set<Integer> executedIndexes = new LinkedHashSet<>();
    private final List<LoadRefusal> failures = new ArrayList<>();

    /** 失败的登记项：索引 → 码。报表按制品记一维「入口点结局」时用的就是它。 */
    private final Map<Integer, String> failedIndexes = new LinkedHashMap<>();
    /** 触发守卫：第一次 {@link #runPending()} 拿到它，之后所有触发都返回 {@code false}。 */
    private final AtomicBoolean fired = new AtomicBoolean();

    /**
     * preLaunch 的独立守卫：它与「引导之后点火」是两次不同位置的触发，各自只发生一次。
     *
     * <p>为什么不能共用 {@link #fired}：上游 preLaunch 的位置在<b>游戏主类之前</b>
     * （fabric-loader {@code Knot.java:156}），而 INIT/CLIENT_INIT 的入口点必须在原版引导之后——
     * 两件事要是共用一个开关，先发生的那一次会把后一次吞掉，症状是「模组进游戏了但没初始化」。
     */
    private final AtomicBoolean preLaunchFired = new AtomicBoolean();

    /**
     * 已经失败过的模组：preLaunch 阶段失败的模组，到引导那一次也不再执行它的后续入口点。
     *
     * <p>上游一个模组的 preLaunch 抛出即整场启动失败；我们的口径是「模组级失败只停它自己」，
     * 但停的是<b>这个模组的全部后续入口点</b>，不是只跳过当下这一条——半个模组跑起来比停在这里更糟。
     */
    private final Set<String> stopped = new LinkedHashSet<>();

    /** 一条登记项：谁（模组）在哪个加载器里要执行哪个入口点。 */
    private record Deferred(String modId, ModClassLoader loader, UmIr.Entrypoint entrypoint) {
        private Deferred {
            Objects.requireNonNull(modId, "deferred.modId");
            Objects.requireNonNull(loader, "deferred.loader");
            Objects.requireNonNull(entrypoint, "deferred.entrypoint");
        }
    }

    private PendingEntrypoints(EntrypointInvoker invoker, Consumer<String> ledger) {
        this.invoker = Objects.requireNonNull(invoker, "invoker");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
    }

    /**
     * 建立本次加载的登记簿，并把它设为当前实例——触发器（{@link #triggerFromBootstrap()}）找的就是它。
     *
     * @param ledger 记录行的落点（一行一条，不打散到多个流里，否则两处日志对不上）
     */
    static synchronized PendingEntrypoints open(EntrypointInvoker invoker, Consumer<String> ledger) {
        PendingEntrypoints session = new PendingEntrypoints(invoker, ledger);
        current = session;
        return session;
    }

    /**
     * 本次加载结束：登记簿与引导事实一起作废，下一次加载从干净状态开始。
     *
     * <p>结局在作废前留一份（{@link #lastOutcomes}）：报表要等游戏退出之后才装配，那一份是它唯一的正例来源——
     * 留的是<b>结局</b>而不是「执行过的类名表」：后者不带失败码，报表里跑败的入口点会只剩一句「没跑到」。
     */
    static synchronized void reset() {
        if (current != null) {
            lastOutcomes = current.outcomes();
        }
        current = null;
        bootstrapped = false;
        afterEntrypoints = null;
        beforeEntrypoints = null;
    }

    /**
     * 安装「入口点开跑之前」的动作（一次加载装一次；{@code null} 表示这次加载不装）。
     *
     * @param action 入口点循环开始前要做的动作（游戏路径：打开 Forge 线注册表解冻窗口）
     */
    static void onBeforeEntrypoints(Runnable action) {
        beforeEntrypoints = action;
    }

    /**
     * 安装「入口点全部跑完之后」的动作（一次加载装一次）。
     *
     * @param action 收记录表落点的动作；{@code null} 表示这次加载不装（命令行路径没有游戏目录）
     */
    static void onEntrypointsFinished(Consumer<Consumer<String>> action) {
        afterEntrypoints = action;
    }

    /**
     * 本次登记的入口点条数；还没有登记簿时返回 {@code -1}。
     *
     * <p>返回 {@code -1} 而不是 {@code 0}：界面上的 {@code 0/0} 会被读成「这次没有入口点」，
     * 而真实情况是「登记簿还没建起来」，这是两件事，必须能分开。
     */
    public static synchronized int pendingCountSnapshot() {
        PendingEntrypoints session = current;
        return session == null ? -1 : session.deferred.size();
    }

    /** 本次真的执行过的入口点条数；还没有登记簿时返回 {@code -1}（理由同 {@link #pendingCountSnapshot()}）。 */
    public static synchronized int ranCountSnapshot() {
        PendingEntrypoints session = current;
        return session == null ? -1 : session.executed.size();
    }

    /** 本次的入口点级失败（只读快照，顺序即发生顺序）；还没有登记簿时为空。 */
    public static synchronized List<LoadRefusal> failuresSnapshot() {
        PendingEntrypoints session = current;
        return session == null ? List.of() : session.failures();
    }

    /** 登记一个模组的全部入口点（不执行、不打印：一行 total 记录表由 {@link #announceDeferred()} 打）。 */
    void register(String modId, ModClassLoader loader, List<UmIr.Entrypoint> entrypoints) {
        Objects.requireNonNull(loader, "loader");
        if (hostView == null) {
            hostView = HostShimAccess.hostViewOf(loader.parentLoader());
        }
        for (UmIr.Entrypoint entrypoint : Objects.requireNonNull(entrypoints, "entrypoints")) {
            deferred.add(new Deferred(modId, loader, entrypoint));
        }
    }

    /**
     * 一条可对外作答的入口点：谁（哪个模组）+ 那个实例。
     *
     * <p>给 {@code FabricLoader#getEntrypoints} 一族用。实例与 {@link EntrypointInvoker#entrypointInstance}
     * 是同一份缓存，所以模组拿到的就是正在被我们执行的那个对象（上游同样按容器缓存）。
     */
    public record EntrypointRecord(String modId, Object instance) {}

    /**
     * 按 Fabric 入口点键取逐条登记项，顺序即登记顺序（modId 字典序 → 插槽序 → 类名）。
     *
     * <p>为什么这条不能抛「没实现」：真实模组（模组菜单一类的集成、附属模组发现主模组的入口点）会在自己的
     * {@code onInitialize} 里调它，一调就崩。这份数据本来就在登记簿里，答案照上游形态给出去即可。
     *
     * <p>三条界线写死在这里，不留给调用方猜：
     * <ul>
     *   <li><b>登记簿还没建</b> → {@link IllegalStateException}（「我们还没准备好」与「没有这一条」是两个答案，
     *       折成空表会让模组走错分支）；</li>
     *   <li><b>键不认识</b> → 空表（上游语义：没有这个 key 就是没人登记它）；</li>
     *   <li><b>只算 Fabric 形态的入口点</b>：方法名必须等于该键的契约方法（{@code main → onInitialize()V}）。
     *       Forge 的 {@code @Mod} 构造器入口点不在这一栏，否则 Fabric 侧会看见别的加载器的模组。</li>
     * </ul>
     */
    public static synchronized List<EntrypointRecord> entrypointsSnapshot(String key) {
        PendingEntrypoints session = current;
        if (session == null) {
            throw new IllegalStateException(
                    "宿主还没有建立入口点登记簿：FabricLoader 的入口点查询在加载期绑定之前被调用了（key=" + key + "）");
        }
        return session.entrypointsOf(key);
    }

    @dev.unimute.check.ExplicitAbstain(
            clause = "CLS-003",
            reason = "loader==null 表示这个模组没有任何登记项被延迟执行（例如只声明自定义入口点的伴随模组），没有可实例化它的加载器，跳过而不是编造对象")
    private List<EntrypointRecord> entrypointsOf(String key) {
        java.util.Optional<dev.unimute.convert.FabricConverter.EntrypointContract> standard =
                dev.unimute.convert.FabricConverter.entrypointContracts().stream()
                        .filter(candidate -> candidate.key().equals(key))
                        .findFirst();
        if (standard.isPresent()) {
            return recordsFor(standard.get());
        }
        // Fabric 的自定义入口点键（fabric.mod.json 里任意 entrypoints.<key>）不经我们的标准插槽执行，
        // 但 FabricLoader#getEntrypoints(key, type) 必须能按需加载并实例化它们（JEI 的 jei_mod_plugin 就是）。
        List<EntrypointRecord> custom = new ArrayList<>();
        for (String[] declaration : FabricModIndex.customEntrypointDeclarations(key)) {
            String modId = declaration[0];
            String className = declaration[1];
            ModClassLoader loader = deferred.stream()
                    .filter(item -> item.modId().equals(modId))
                    .map(Deferred::loader)
                    .findFirst()
                    .orElse(null);
            if (loader == null) {
                continue;
            }
            custom.add(new EntrypointRecord(modId, invoker.customEntrypointInstance(loader, modId, className)));
        }
        return List.copyOf(custom);
    }

    /** 登记簿里与该契约同形的条目（插槽 + 方法名 + 描述符三样都要对上），按登记顺序。 */
    private List<EntrypointRecord> recordsFor(dev.unimute.convert.FabricConverter.EntrypointContract contract) {
        return deferred.stream()
                .filter(item -> item.entrypoint().slot() == contract.slot())
                .filter(item -> item.entrypoint().methodName().equals(contract.methodName()))
                .filter(item -> item.entrypoint().descriptor().equals(contract.descriptor()))
                .map(item -> new EntrypointRecord(
                        item.modId(),
                        invoker.entrypointInstance(item.loader(), item.modId(), item.entrypoint())))
                .toList();
    }

    /** 登记记录表：{@code entrypoints deferred pending=N}。 */
    /** 这一次登记的模组数（去重）：看门狗写 {@code mods.constructed} 的分母。 */
    private int deferringModCount() {
        return (int) deferred.stream().map(Deferred::modId).distinct().count();
    }

    void announceDeferred() {
        ledger.accept("entrypoints deferred pending=" + deferred.size());
    }

    /**
     * preLaunch 的触发点：**游戏主类之前**执行 {@link UmIr.Slot#PRE_LAUNCH} 那一批登记项。
     *
     * <p>位置照上游：fabric-loader 在 {@code Knot.java:156} 于 {@code Main} 之前调
     * {@code invokeEntrypoints("preLaunch", …)}，而 {@code PreLaunchEntrypoint} 的 javadoc 写的是
     * 「比 main/client/server 入口点早若干秒」「不要在这时碰游戏」。所以这一批既不能等引导
     * （那时主类已经在跑），也不能和 INIT 混在一起排。
     *
     * <p>本次加载里没有 preLaunch 声明时<b>什么都不打</b>：多一行「ran=0」会把「模组没有这个入口」
     * 与「我们漏掉了这个入口」印成同一行，而这两件事的处置完全不同。
     *
     * @return 真的到了执行这一步返回 {@code true}；没有 preLaunch 登记项、或已经触发过返回 {@code false}
     */
    boolean runPreLaunch() {
        if (!preLaunchFired.compareAndSet(false, true)) {
            return false;
        }
        int declared = 0;
        for (Deferred item : deferred) {
            if (item.entrypoint().slot() == UmIr.Slot.PRE_LAUNCH) {
                declared++;
            }
        }
        if (declared == 0) {
            return false;
        }
        // 阶段标记：它与上游次序的对表点（Knot 的 preLaunch 在 Main 之前，本行也必须在 `entrypoints ran=` 之前）。
        ledger.accept("phase=prelaunch");
        int invoked = 0;
        for (int index = 0; index < deferred.size(); index++) {
            Deferred item = deferred.get(index);
            if (item.entrypoint().slot() != UmIr.Slot.PRE_LAUNCH || stopped.contains(item.modId())) {
                continue;
            }
            WatchdogHooks.stage("STAGE_MOD_PRELAUNCH", item.modId(), 1);
            HeadlessClientAnchor.applyOptionsVisibilityForLoader(item.loader().sourceLoader());
            try {
                executed.add(invoker.invoke(item.loader(), item.modId(), item.entrypoint()).describe());
                executedIndexes.add(index);
                invoked++;
            } catch (ModClassLoader.HostFailureException failure) {
                recordFailure(index, item, this.stopped, refuseFailure(failure.failure()));
            } catch (RuntimeException | LinkageError unclassified) {
                // 与引导那一批同一个边界：模组级失败只停它自己，不把整场启动打成加载器崩溃。
                recordFailure(index, item, this.stopped, refuseFailure(HostFailure.refuseLoaderGap(
                        EntrypointInvoker.COMPONENT,
                        HostFailure.ENTRYPOINT_UNEXPECTED_FAILURE,
                        "CLS-022",
                        item.modId(),
                        "模组 " + item.modId() + " 的 preLaunch 入口点执行时逃出一条未分类异常："
                                + describeThrowable(unclassified))));
            }
        }
        ledger.accept("entrypoints prelaunch ran=" + invoked + " remaining=" + (deferred.size() - invoked));
        return true;
    }

    /**
     * 触发器：真的执行登记项。
     *
     * @return 这一次真的执行了返回 {@code true}；已经触发过（或登记簿已作废）返回 {@code false}
     */
    boolean runPending() {
        if (!fired.compareAndSet(false, true)) {
            return false;
        }
        // Forge 线：入口点即模组构造（CONSTRUCT）。上游在构造期到落地结束之间原版注册表处于解冻状态
        // （GameData.unfreezeData → freezeData），所以开跑前按装配层装的钩子打开同一格窗口；
        // 关闭点在 RegistryBridge#land 的 finally（落地完成之后）。窗口关着时普通写入仍被原版冻结判据拒绝。
        Runnable before = beforeEntrypoints;
        if (before != null) {
            before.run();
        }
        // 构造到第几个模组：看门狗要的就是这个数——「刚加载到哪个模组」是卡死时唯一答不出来的那件事。
        // 数的是**真的进去构造过的模组**，不是入口点条数：一个模组多个入口点时条数会把进度说得比实际靠前。
        int modsConstructed = 0;
        for (int index = 0; index < deferred.size(); index++) {
            Deferred item = deferred.get(index);
            // preLaunch 那一批已经在它自己的位置上跑过了（主类之前），这里不许再跑第二遍。
            if (executedIndexes.contains(index)) {
                continue;
            }
            // 失败模组不再执行后续入口点（半个模组跑起来比停在这里更糟），其余模组继续收集证据。
            if (stopped.contains(item.modId())) {
                continue;
            }
            WatchdogHooks.stage("STAGE_MOD_CTOR", item.modId(), 1);
            // 按加载器线切 options 可见性：Fabric 线 null（fabric-key-binding-api 时序）、Forge 线真实 options。
            HeadlessClientAnchor.applyOptionsVisibilityForLoader(item.loader().sourceLoader());
            try {
                executed.add(invoker.invoke(item.loader(), item.modId(), item.entrypoint()).describe());
                executedIndexes.add(index);
                modsConstructed++;
                WatchdogHooks.note("NOTE_MODS_CONSTRUCTED", modsConstructed + "/" + deferringModCount());
            } catch (ModClassLoader.HostFailureException failure) {
                recordFailure(index, item, this.stopped, refuseFailure(failure.failure()));
            } catch (RuntimeException | LinkageError unclassified) {
                // 模组级失败的边界就在这一层：任何从这个模组的装载/入口点里逃出来的异常都只停它自己，
                // 其余模组继续跑。整场启动只有「宿主自己（加载器、主类）失败」才允许中止——
                // 此前一条类读取的裸 IllegalStateException 就是从这里穿出去，把启动记成了 GAME_MAIN_THREW。
                recordFailure(index, item, this.stopped, refuseFailure(HostFailure.refuseLoaderGap(
                        EntrypointInvoker.COMPONENT,
                        HostFailure.ENTRYPOINT_UNEXPECTED_FAILURE,
                        "CLS-022",
                        item.modId(),
                        "模组 " + item.modId() + " 的入口点 " + item.entrypoint().slot() + " 执行时逃出一条未分类异常："
                                + describeThrowable(unclassified))));
            }
        }
        // 入口点全部跑完（含失败的）：把「跑完」与「跑到一半」在看门狗那一侧分开。跑完就写满格的分母，
        // 否则卡死与跑完在转储里都是同一个残数。
        WatchdogHooks.note("NOTE_MODS_CONSTRUCTED", modsConstructed + "/" + deferringModCount());
        // 这一行的格式被既有用例逐字断言，不许改；deferred 的条数由上面那行 `entrypoints deferred pending=N` 给出，
        // 失败原因由紧跟的 `entrypoints failed …` 行给出——三者合起来才分得清「没登记」与「登记了没跑成」。
        ledger.accept("entrypoints ran=" + executed.size());
        // 一件制品一行：报表按制品记一维「入口点结局」读的就是这些行（ran / failed(code) / deferred）。
        for (EntrypointOutcome outcome : outcomes()) {
            ledger.accept(outcome.line());
        }
        // 模组在入口点里登记的扩展点（Forge 侧 registerExtensionPoint）：条数 + 类型名。
        // 只报条数的时候，「模组登记了 1 条」与「我们的垫片把登记吞了」在日志里长得一样。
        // 读宿主加载器那一份 ExtensionPoints（模组登记进的就是那一份）：读应用副本会把「登记了」报成 0。
        ledger.accept("extension-points registered=" + HostShimAccess.extensionPointCount(hostView)
                + " types=" + HostShimAccess.extensionPointDescription(hostView));
        // 入口点跑完了，延迟项都登记了，引导也过了：该落地了。它只属于这一次加载，跑完即清。
        RegistryBridge.runAfterEntrypoints();
        // 模组的配置在入口点里登记（registerConfig 是真实制品构造器的第一行），所以读盘放在这里：
        // 早了记录表是空的，晚了模组已经拿着默认值跑过第一轮。逐份结局带码进记录表（含「文件不存在」与「拒绝」）。
        // 没有装配层钩子＝命令行路径（没有游戏目录）：不读配置、也不往这四行记录里加第五行——
        // 记录表的条数被既有用例逐字钉住（登记 / 执行 / 回执 / 扩展点自证），多一行就不是记录表了。
        Consumer<Consumer<String>> finish = afterEntrypoints;
        if (finish != null) {
            finish.accept(ledger);
        }
        return true;
    }

    /** 一条入口点的结局。三态必须分开：没跑与跑败在报表上是两件事。 */
    public record EntrypointOutcome(String modId, String slot, String entrypoint, State state, String code) {

        /** 入口点的三种结局。 */
        public enum State {
            /** 真的跑过了。 */
            RAN,
            /** 跑了但失败；码在 {@link #code} 里。 */
            FAILED,
            /** 登记了却没执行（例如同一模组前面的入口点失败后停掉了）。 */
            DEFERRED
        }

        public EntrypointOutcome {
            Objects.requireNonNull(modId, "outcome.modId");
            Objects.requireNonNull(slot, "outcome.slot");
            Objects.requireNonNull(entrypoint, "outcome.entrypoint");
            Objects.requireNonNull(state, "outcome.state");
            if (state == State.FAILED && (code == null || code.isBlank())) {
                throw new IllegalArgumentException(
                        "失败的入口点必须带码: " + modId + " " + entrypoint);
            }
        }

        /** 一行记录：按制品记一维的表格直接读它，不用再从聚合数字里推。 */
        public String line() {
            return "entrypoints outcome mod=" + modId + " slot=" + slot + " state=" + state
                    + " code=" + (code == null ? "-" : code) + " entrypoint=" + entrypoint;
        }
    }

    /** 本次（或刚刚结束的那一次）每一条入口点的结局，顺序即登记顺序。 */
    List<EntrypointOutcome> outcomes() {
        List<EntrypointOutcome> outcomes = new ArrayList<>();
        for (int index = 0; index < deferred.size(); index++) {
            Deferred item = deferred.get(index);
            String entrypoint = item.entrypoint().className() + "#" + item.entrypoint().methodName()
                    + item.entrypoint().descriptor();
            if (executedIndexes.contains(index)) {
                outcomes.add(new EntrypointOutcome(item.modId(), item.entrypoint().slot().name(), entrypoint,
                        EntrypointOutcome.State.RAN, null));
                continue;
            }
            String code = failedIndexes.get(index);
            outcomes.add(code == null
                    ? new EntrypointOutcome(item.modId(), item.entrypoint().slot().name(), entrypoint,
                            EntrypointOutcome.State.DEFERRED, null)
                    : new EntrypointOutcome(item.modId(), item.entrypoint().slot().name(), entrypoint,
                            EntrypointOutcome.State.FAILED, code));
        }
        return List.copyOf(outcomes);
    }

    /**
     * 一件制品一行的入口点结局：本次没有登记簿时为空。
     *
     * <p>报表模型里没有「入口点」这一维时，「入口点跑成功、没有 mixin」的制品会被记成 UNKNOWN——
     * 把成绩抹掉和把债藏起来一样糟。所以这里把已有的记录原样交出去：
     * 判据只有一套（{@link #runPending()} 里的执行与失败），报表不另算一遍。
     */
    public static synchronized List<EntrypointOutcome> outcomesSnapshot() {
        PendingEntrypoints session = current;
        return session == null ? lastOutcomes : session.outcomes();
    }

    /** 真的执行过的入口点（执行记录，顺序即登记顺序）；未触发时为空。 */
    List<String> executed() {
        return List.copyOf(executed);
    }

    /** 登记条数：与 {@link #announceDeferred()} 打出的 {@code pending=N} 同一个数。 */
    int pendingCount() {
        return deferred.size();
    }

    /** 真的执行过的条数：与 {@link #runPending()} 打出的 {@code ran=N} 同一个数。 */
    int ranCount() {
        return executed.size();
    }

    /**
     * 登记了但没执行的入口点（{@code 模组:类#方法}，顺序即登记顺序）。
     *
     * <p>核对方拿它写「差在哪里」：只说 {@code pending=3 ran=1} 的拒绝记录等于让复查者自己猜是哪两条没跑。
     */
    List<String> unexecuted() {
        List<String> missing = new ArrayList<>();
        for (int index = 0; index < deferred.size(); index++) {
            if (executedIndexes.contains(index)) {
                continue;
            }
            Deferred item = deferred.get(index);
            missing.add(item.modId() + ":" + item.entrypoint().className() + "#" + item.entrypoint().methodName());
        }
        return List.copyOf(missing);
    }

    /** 执行期失败（模组缺陷与宿主缺口都已按三分法折好）；未触发时为空。 */
    List<LoadRefusal> failures() {
        return List.copyOf(failures);
    }

    /**
     * ② 的触发器：{@code Bootstrap.bootStrap()} 的 RETURN 上被调用的就是这一行。
     *
     * <p>先置「已引导」再点火：即使处理器在别的线程上重入，兜底也不会看到「没引导过」而去引导第二次。
     *
     * @return 这一次真的执行了返回 {@code true}；重复触发返回 {@code false}
     */
    public static boolean triggerFromBootstrap() {
        bootstrapped = true;
        PendingEntrypoints session = current;
        return session != null && session.runPending();
    }

    /**
     * ① 的兜底：② 没装上时，在调 {@code Main} 之前用反射把原版引导补上，然后走同一个触发器。
     *
     * <p>判据是<b>我们自己记录的</b>「已引导」事实（{@link #triggerFromBootstrap()} 置位），不去猜
     * {@code Bootstrap} 的私有状态：猜错一次就会引导两次，而原版的守卫只保护它自己那一层。
     *
     * @param bootstrap 反射调用 {@code Bootstrap.bootStrap()} 的动作；只会在需要兜底时被调用
     * @param hook      ② 的落地状态；{@code applied=true} 时调用方应直接跳过本方法
     * @param ledger    记录行的落点
     * @return 真的兜底了返回 {@code true}；已经引导过、什么都没做返回 {@code false}
     */
    static boolean bootstrapBeforeMain(Runnable bootstrap, InjectionWiring.HookStatus hook, Consumer<String> ledger) {
        Objects.requireNonNull(bootstrap, "bootstrap");
        Objects.requireNonNull(hook, "hook");
        Objects.requireNonNull(ledger, "ledger");
        synchronized (PendingEntrypoints.class) {
            if (bootstrapped) {
                return false;
            }
            bootstrapped = true;
            ledger.accept("entrypoints fallback=" + HOOK_UNAVAILABLE + " reason=" + hook.reason());
            bootstrap.run();
            PendingEntrypoints session = current;
            if (session != null) {
                session.runPending();
            }
            return true;
        }
    }

    /** 一条执行期失败折算成拒绝记录；catch 块里的合法出路（静态检查认可的 refuse* 汇）。 */
    private static LoadRefusal refuseFailure(HostFailure failure) {
        return failure.asRefusal();
    }

    /**
     * 落一条模组级失败：记拒绝记录、停掉这个模组后续入口点、并当场打出一行带码的记录表。
     *
     * <p>为什么当场打：只在退出时由 {@code requireEntrypointsRan} 报的话，游戏跑到一半就看不到原因，
     * 而「{@code ran=0} 且没有任何一行解释」与「模组根本没有入口点」在日志里长得一模一样。
     */
    /**
     * 一条逃逸异常的可复核描述：类型 + 消息 + {@code cause} + 首两帧。
     *
     * <p>此前只写 {@code toString()}，于是每条 {@code ENTRYPOINT_UNEXPECTED_FAILURE} 都只有一句
     * 「模组 X 抛出 com.example.Something」——首帧与 cause 从未出现过，「模组炸了」与「我们炸了」压成同一句话。
     */
    static String describeThrowable(Throwable thrown) {
        StringBuilder text = new StringBuilder(String.valueOf(thrown));
        Throwable cause = thrown.getCause();
        if (cause != null) {
            text.append(" | cause=").append(cause);
        }
        StackTraceElement[] frames = thrown.getStackTrace();
        for (int i = 0; i < Math.min(2, frames.length); i++) {
            text.append(" | at ").append(frames[i]);
        }
        return text.toString();
    }

    private void recordFailure(int index, Deferred item, Set<String> stopped, LoadRefusal refusal) {
        failures.add(refusal);
        failedIndexes.put(index, refusal.code());
        stopped.add(item.modId());
        String line = "entrypoints failed mod=" + item.modId() + " slot=" + item.entrypoint().slot() + " "
                + dev.unimute.failure.RefusalLine.fields()
                        .code(refusal.code()).subject(refusal.subject()).detail(refusal.detail()).render();
        ledger.accept(line);
        System.err.println(line);
    }
}
