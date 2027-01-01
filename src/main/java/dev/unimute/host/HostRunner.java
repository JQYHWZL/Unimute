package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.boot.ClientEventAnchors;
import dev.unimute.boot.FabricRegistrySyncAnchors;
import dev.unimute.boot.IdentityAnchors;
import dev.unimute.boot.VanillaBootstrapAnchors;
import dev.unimute.adapt.client.ClientBinder;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import dev.unimute.adapt.client.ClientRegistration;
import dev.unimute.adapt.client.ClientScanResult;
import dev.unimute.adapt.client.ModelDeclaration;
import dev.unimute.adapt.event.EventBinder;
import dev.unimute.adapt.event.EventKind;
import dev.unimute.adapt.event.EventRule;
import dev.unimute.adapt.event.EventScanResult;
import dev.unimute.adapt.event.EventSubscription;
import dev.unimute.adapt.event.UnmappedEventSubscription;
import dev.unimute.adapt.registry.RegistryBinder;
import dev.unimute.adapt.registry.RegistryRule;
import dev.unimute.adapt.registry.RegistryScanResult;
import dev.unimute.adapt.registry.UnmappedRegistryCall;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 宿主执行驱动：把 UMIR 里声明的东西真的跑起来，与 {@link RuntimeKernel} 的 trace 内核分工明确。
 *
 * <p>{@link RuntimeKernel} 只产出可比的 trace（确定性判据），它的 REGISTER/INIT 阶段写的是事件字符串；
 * 本类做的是相反的事——<b>真的执行</b>，顺序固定：
 *
 * <pre>
 *   打开类加载器 → 注册（物品/方块/实体）→ 事件订阅 → 客户端钩子 → 服务端启动事件
 *   → 入口点登记（PRE_LAUNCH/INIT/CLIENT_INIT/SERVER_INIT，由引导结束触发）→ 服务端已启动事件
 *   → tick × N（客户端 START/END tick 钩子）→ 停止事件 → 关闭
 * </pre>
 *
 * <p>入口点不再由本类直接调用：登记交给 {@link PendingEntrypoints}，触发点是原版引导
 * （{@code Bootstrap.bootStrap()}）的 RETURN。原因写在 {@link HostFailure#REGISTRY_NOT_BOOTSTRAPPED}——
 * 引导之前的入口点撞原版注册表守卫，会被误读成模组缺陷。
 *
 * <p>执行结果不进入 trace，因此四份真实制品的 golden trace 一个字节都不变。
 *
 * <p>失败口径：<b>模组自己的缺陷</b>（入口点抛异常、非法标识符、同模组重复注册/重复订阅）与
 * <b>宿主能力缺口</b>（没有这个类、接不上的监听器、我们不承载的事件类型）分开记。前者进
 * {@code Outcome.Refused}（命令行走 {@link #run}，整包拒绝、不返回部分成功）；后者进 {@link Report#gaps()}，
 * 让缺口在报告里看得见，但不把一个合法模组判成坏的——那是误杀，优先级高于「报告好看」。
 *
 * <p><b>游戏路径的差别要说清</b>：{@link #bindInGame} 只产出证据、不替调用方决定停机，模组缺陷装进
 * {@link GameBinding#failures()}。那条链要求调用方消费这一栏，且**不许**把它当「没进运行期」处理——
 * 绑定发生在模组类加载器建好之后，这些制品已经在运行期里，所以它们走「已交付 + 部分生效」
 * （{@code LoadReportWriter#bindingFailures}），不走 {@code REFUSED}。
 */
public final class HostRunner implements AutoCloseable {

    /** 入口点执行顺序的插槽序：与 {@link UmIr.Slot} 的声明序一致（PRE_LAUNCH 最先）。 */
    private static final List<UmIr.Slot> EXECUTION_SLOTS =
            List.of(UmIr.Slot.PRE_LAUNCH, UmIr.Slot.INIT, UmIr.Slot.CLIENT_INIT, UmIr.Slot.SERVER_INIT);

    private static final String CLIENT_TICK_START = "START_CLIENT_TICK";
    private static final String CLIENT_TICK_END = "END_CLIENT_TICK";

    private final Map<String, ModClassLoader> loaders = new LinkedHashMap<>();
    private final EntrypointInvoker invoker;
    private final HostRegistry registry = new HostRegistry();
    private HostEvents events;
    private ClientHooks clientHooks;

    /** 本次加载的唯一类集合（{@code null} 表示调用方没有现成的一份，加载器按自己的制品各建一份）。 */
    private final LoadClassSet classes;

    /**
     * 注入层为模组自有类产出的改写字节（内部名 → 字节）。空表 = 本次装配没有装载口，
     * 那时注入层已经把这些落点带码拒掉，这里只负责按交给它的字节定义（判据不重复）。
     */
    private final Map<String, byte[]> injectionProducts;

    /**
     * 本次装载的宿主加载器（{@code parent instanceof HostClassLoader} 时就是它本身，否则 {@code null}）。
     *
     * <p>为什么存一份：容器元数据与扩展点的静态表住在<b>宿主加载器独占定义的那一份</b>垫片里，
     * 开装载时（{@link #openModLoaders}）与关闭时（{@link #close}）必须清同一张表；而关闭时手里已没有
     * {@code parent} 参数，只能记在这里。见 {@link HostShimAccess}。
     */

    /**
     * Fabric registry-sync 把注册表 freeze 推迟到了「客户端/服务端启动」：原版 Bootstrap.bootStrap 里
     * 只剩 createContents（登记待注册项）之后直接调 CreativeModeTabs.validate 会因 holder 未绑定失败。
     * 上游此刻（入口点执行期间）注册表**还没冻结**，模组在 onInitialize 里直接注册原版条目是合法用法；
     * 所以这里记下「冻结待补」，等入口点执行完、DeferredRegister 落地完再按上游序列冻结+校验。
     */
    private static volatile boolean fabricFreezeDeferred;
    private volatile ClassLoader hostView;

    private HostRunner(EntrypointArgumentProvider arguments) {
        this(arguments, null, Map.of());
    }

    /**
     * Forge 事件类（内部名）→ 宿主的规范事件身份（{@link EventKind}）。
     *
     * <p><b>为什么要有这张表</b>：{@link EventKind} 是**版本与加载器都无关**的规范身份
     * （{@code server_lifecycle:server_starting}），Forge/Fabric/NeoForge 的事件类只是它在某个加载器里的投影。
     * 扫描器读到的是 {@code @SubscribeEvent} 方法的形参类型——那是投影，不是身份；把投影翻成身份，
     * 才能挂到同一张表上、用同一份报告口径数。所以这张表是**两边各自的投影**，不是另立一套判据。
     *
     * <p><b>只收这六种</b>：宿主今天只有六个规范事件身份（服务端四个生命周期 + 玩家进出各一个）。
     * 表外的 Forge 事件类型不是「写错了」，是**我们没有承载**：进缺口记录表记 {@code EVENT_UNMAPPED}，
     * 默认继续加载（判据写在 {@code EventBinder} 类头）。加新身份要同时加 {@link EventKind} 的成员与这里的投影，
     * 两处缺一就会出现「订阅进了表、派发时找不到事件类」。
     *
     * <p><b>只认精确类</b>：订阅父事件类（例如 {@code ServerLifecycleEvent}）在上游会收到它所有子类的事件，
     * 而我们一条订阅只挂一个身份，按父类派发还没有实现——那种情形落缺口，理由写明是父类型，
     * 不许把它硬塞进某一个子身份里（那会让监听器收到它没声明要的事件）。
     */
    private static final Map<String, EventKind> FORGE_EVENT_KINDS = Map.of(
            "net/minecraftforge/event/server/ServerStartingEvent", EventKind.SERVER_STARTING,
            "net/minecraftforge/event/server/ServerStartedEvent", EventKind.SERVER_STARTED,
            "net/minecraftforge/event/server/ServerStoppingEvent", EventKind.SERVER_STOPPING,
            "net/minecraftforge/event/server/ServerStoppedEvent", EventKind.SERVER_STOPPED,
            "net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent", EventKind.PLAYER_JOIN,
            "net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedOutEvent", EventKind.PLAYER_LEAVE,
            "net/minecraftforge/event/entity/EntityAttributeCreationEvent", EventKind.ENTITY_ATTRIBUTE_CREATION);

    /**
     * 本路径**有派发点**的事件种类：{@code run} 在这里真的调用一次 {@link HostEvents#fire(EventKind, Object)}。
     *
     * <p>为什么这张表必须存在：{@link EventKind} 有六个身份，而能触发它们的协作对象并不都在这条路径上——
     * 玩家进出要一个玩家实例，我们这条装载/启动路径里没有。订阅如果只进表不派发，报告里它和「派发过」长得一模一样，
     * 玩家看到的是功能静默缺失；所以表外的每一种，凡是有人订阅，都要在报告成型之前落一行缺口，写明缺的是协作对象。
     */
    private static final java.util.Set<EventKind> DISPATCHED = java.util.EnumSet.of(
            EventKind.SERVER_STARTING, EventKind.SERVER_STARTED, EventKind.SERVER_STOPPING, EventKind.SERVER_STOPPED);

    /**
     * 表外事件种类的订阅：记下过、但本路径发不出回调，逐条落缺口。
     *
     * <p>与 {@code unresolved} / {@code incomplete} 分开写：那两种是**派发时**没接上（监听器解析不到、荷载不全），
     * 这一种是**根本到不了派发**。三种都进同一栏「派发了但没落地」，理由必须让人直接看懂缺的是哪一档。
     */
    static List<Gap> subscriptionsWithoutDispatch(HostEvents events) {
        List<Gap> gaps = new ArrayList<>();
        for (EventKind kind : EventKind.values()) {
            if (DISPATCHED.contains(kind)) {
                continue;
            }
            for (HostEvents.Subscription subscription : events.subscriptions(kind)) {
                gaps.add(new Gap(
                        HostEvents.GAP_DISPATCH_INCOMPLETE,
                        subscription.modId(),
                        kind.key() + " <- " + subscription.callbackClass() + "#" + subscription.callbackMethod()
                                + "：本路径没有能触发它的协作对象（玩家实例），订阅记下了但回调不会发生"));
            }
        }
        return gaps;
    }

    /**
     * 我们承载的六种事件类型的**父类型**（内部名 → 人话）。
     *
     * <p>为什么单列一张表：订阅父类型在上游是合法且常见的写法——{@code ServerLifecycleEvent} 的回调会收到
     * 四个生命周期事件中的每一个。我们的缺口理由若只说「不在规范事件身份表里」，读的人会以为
     * 「我们完全不认识这个事件类型」；实际认识它的每个子类，缺的是「一条订阅挂多个身份 / 按父类型派发」
     * 这一档。两种缺口的修法不同，理由必须分开写。
     */
    private static final Map<String, String> FORGE_EVENT_SUPERTYPES = Map.of(
            "net/minecraftforge/event/server/ServerLifecycleEvent", "服务端生命周期事件的父类型",
            "net/minecraftforge/event/entity/player/PlayerEvent", "玩家事件的父类型",
            "net/minecraftforge/eventbus/api/Event", "所有 Forge 事件的根类型");

    /**
     * 这个事件类属于 Forge 自有事件族吗（{@code net/minecraftforge/**}）。
     *
     * <p><b>为什么这条判据决定「记缺口还是记观测」</b>：Forge 自有事件的投递点在我们这边——模组只负责订阅，
     * 事件由我们的补丁/垫片在正确的时机发。而模组/第三方自己声明的事件类，投递由**发起方**决定：
     * 谁 {@code post} 谁派发，总线按类型投给所有订阅者，上游与我们是同一套语义。我们没有可补的投递点，
     * 把它记成 {@code EVENT_UNMAPPED}（「加载器没承载」）会让模组作者去追一个不存在的加载器缺陷——
     * 所以这一类走观测行，写明「收到与否取决于有没有人 post 它」。
     */
    static boolean isForgeEventClass(String eventType) {
        return eventType.startsWith("net/minecraftforge/");
    }

    /**
     * 订阅了父事件类型时的缺口理由；不是父类型时返回空。
     *
     * <p>返回理由而不是布尔：缺口行要能被人直接读懂缺的是哪一档，调用点不该再拼一遍话。
     */
    static Optional<String> parentEventReason(String eventType) {
        return Optional.ofNullable(FORGE_EVENT_SUPERTYPES.get(eventType))
                .map(parent -> "订阅的是父事件类型 " + eventType + "（" + parent
                        + "）：上游会把它的每个子类事件都投给这条回调，而宿主一条订阅只挂一个规范身份，"
                        + "按父类型派发还没实现——这是加载器没承载，不是模组写错了");
    }

    /**
     * 「垫片里有 post 调用、但宿主没有调用点」那三条的归因（{@link PostedForgeEvents#notPostedByUs()}）。
     *
     * <p>它们与「我们不认识这个事件类型」不是一回事：一个是**接了但没接上**，一个是我们压根没实现。
     * 同一条缺口行里必须能分开，否则读日志的人会去补一个已经写好的投递点。
     */
    static Optional<String> notPostedReason(String eventType) {
        return Optional.ofNullable(PostedForgeEvents.notPostedByUs().get(eventType))
                .map(why -> "订阅的 Forge 事件 " + eventType + " 加载器暂不代投递：" + why
                        + "。这条不会被派发，是加载器没接上，不是模组写错了");
    }

    private HostRunner(EntrypointArgumentProvider arguments, LoadClassSet classes) {
        this(arguments, classes, Map.of());
    }

    private HostRunner(EntrypointArgumentProvider arguments, LoadClassSet classes,
            Map<String, byte[]> injectionProducts) {
        this.classes = classes;
        this.injectionProducts = Map.copyOf(injectionProducts);
        this.invoker = new EntrypointInvoker(arguments);
    }

    /**
     * 一个模组在适配层的声明：注册调用、事件订阅、客户端注册。缺少扫描结果就是空列表——
     * 「没有声明」与「扫描失败」是两件事，后者在扫描结果里以未映射项出现。
     *
     * @param source 三个列表的来处。{@code NOT_WIRED} 表示装配点还没接线、列表只是占位空表：
     *               这时候「0 条注册」不是量出来的结论，界面与摘要必须以「没量过」呈现
     */
    public record ModDeclarations(
            List<RegistryScanResult> registry,
            List<EventScanResult> events,
            List<ClientScanResult<ClientRegistration>> client,
            List<ModelDeclaration> models,
            RegistrySiteScanner.Scan sites,
            Source source,
            List<EventSubscriberScanner.SubscriberClass> busSubscribers) {

        /** 三个声明分量的来处。两种状态必须能在类型上分开——空列表本身分不出「没有」与「没量」。 */
        public enum Source {
            /** 真实声明（源码级或扫描/读回）。 */
            MOD_DECLARED,
            /**
             * 只有类文件级的扫描面：注册站点（{@code RegistrySiteScanner}）与
             * {@code @Mod.EventBusSubscriber} 类（{@code EventSubscriberScanner}）。
             *
             * <p>仍然是「部分」而不是 {@link #MOD_DECLARED}：Fabric 风格的 `EVENT.register(...)` 调用、
             * 客户端钩子注册、模型声明这三类都还没有扫描器，所以由这三个列表导出的计数只能报 UNKNOWN。
             * 归进 MOD_DECLARED 会把「没量」印成「0 条」。
             */
            SCANNED_PARTIAL,
            /** 装配点还没接线：三个列表是占位空表，任何由它们导出的计数都是「没量」。 */
            NOT_WIRED
        }

        public ModDeclarations {
            registry = List.copyOf(Objects.requireNonNull(registry, "registry"));
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            client = List.copyOf(Objects.requireNonNull(client, "client"));
            models = List.copyOf(Objects.requireNonNull(models, "models"));
            Objects.requireNonNull(sites, "sites");
            Objects.requireNonNull(source, "source");
            busSubscribers = List.copyOf(Objects.requireNonNull(busSubscribers, "busSubscribers"));
        }

        /** 老的六参形态（没有 `@Mod.EventBusSubscriber` 的类级清单）：等价于「这一类一条都没有」。 */
        public ModDeclarations(
                List<RegistryScanResult> registry,
                List<EventScanResult> events,
                List<ClientScanResult<ClientRegistration>> client,
                List<ModelDeclaration> models,
                RegistrySiteScanner.Scan sites,
                Source source) {
            this(registry, events, client, models, sites, source, List.of());
        }

        /** 没有资源级模型扫描面的声明（源码级声明、或用不到模型的那几条路径）。 */
        public ModDeclarations(
                List<RegistryScanResult> registry,
                List<EventScanResult> events,
                List<ClientScanResult<ClientRegistration>> client,
                RegistrySiteScanner.Scan sites,
                Source source) {
            this(registry, events, client, List.of(), sites, source, List.of());
        }

        /** 只有源码级声明、没有制品字节可扫时的声明：扫描面是空表，不假装扫过。 */
        public ModDeclarations(
                List<RegistryScanResult> registry,
                List<EventScanResult> events,
                List<ClientScanResult<ClientRegistration>> client) {
            this(registry, events, client, List.of(), RegistrySiteScanner.Scan.notScanned(), Source.MOD_DECLARED, List.of());
        }

        /** 真实声明带扫描面：来处是 {@link Source#MOD_DECLARED}。 */
        public ModDeclarations(
                List<RegistryScanResult> registry,
                List<EventScanResult> events,
                List<ClientScanResult<ClientRegistration>> client,
                RegistrySiteScanner.Scan sites) {
            this(registry, events, client, List.of(), sites, Source.MOD_DECLARED, List.of());
        }

        /** 三个列表真的量过没有。 */
        public boolean countsMeasured() {
            return source == Source.MOD_DECLARED;
        }

        public static ModDeclarations none() {
            return new ModDeclarations(List.of(), List.of(), List.of());
        }
    }

    /**
     * 一条未承载的声明：宿主收下了模组，但这条声明没有真的生效。码 + 模组 + 声明原文，三件齐全才可查。
     *
     * <p>降级可见性是新口径的兜底：放开整件拒绝之后，这些条目就是唯一能说明「哪里没跑起来」的证据，
     * 因此它们不是日志噪音——每一条都必须在启动输出里出现。
     */
    public record Gap(String code, String modId, String declaration) {

        public Gap {
            requireText(code, "gap.code");
            requireText(modId, "gap.modId");
            requireText(declaration, "gap.declaration");
        }

        /**
         * 一行可审计记录：{@code GAP <code> mod=<id> decl=<声明>}。
         *
         * <p><b>{@code decl=} 那一段默认不出，{@code -Dunimute.verboseEventGaps=true} 才出</b>
         * （只对事件缺口生效）：同一条事件声明此前会被印两遍——一遍是这里带 {@code decl=} 的形式，
         * 一遍是启动摘要里「放弃：…」那条玩家视图。按行聚合时整批数字因此翻倍（实测 curios 48 行 =
         * 23 条真实缺口 × 2 + 汇总 1 + 提示 1）。判据是「一件事一行」：玩家视图常显，
         * 排查视图收进开关，两边都不丢信息。
         */
        public String line() {
            boolean verbose = Boolean.getBoolean("unimute.verboseEventGaps");
            boolean eventGap = dev.unimute.failure.CapabilityGapCodes.Code.EVENT_UNMAPPED.code().equals(code);
            return "GAP " + code + " mod=" + modId + (eventGap && !verbose ? "" : " decl=" + declaration);
        }
    }

    /**
     * 执行记录：全部是确定性字符串，顺序固定。{@code gaps} 是宿主能力缺口，不是拒绝。
     *
     * @param registry 注册扫描与落地的四项摘要：{@code registered} 是注册桥记录表的长度（真的进了原版注册表的条数），
     *                 不是扫描命中数——两个数混起来，报告就会把「我们看见了声明」说成「模组注册成功」
     */
    public record Report(
            List<String> executed,
            List<String> registered,
            List<String> subscribed,
            List<String> clientHooks,
            List<Gap> gaps,
            int ticks,
            RegistryBridge.Summary registry,
            Set<String> unmeasuredRegistrations,
            Set<String> unmeasuredSubscriptions,
            Set<String> unmeasuredHooks) {

        public Report {
            executed = List.copyOf(executed);
            registered = List.copyOf(registered);
            subscribed = List.copyOf(subscribed);
            clientHooks = List.copyOf(clientHooks);
            gaps = List.copyOf(gaps);
            Objects.requireNonNull(registry, "registry");
            unmeasuredRegistrations =
                    Set.copyOf(Objects.requireNonNull(unmeasuredRegistrations, "unmeasuredRegistrations"));
            unmeasuredSubscriptions =
                    Set.copyOf(Objects.requireNonNull(unmeasuredSubscriptions, "unmeasuredSubscriptions"));
            unmeasuredHooks = Set.copyOf(Objects.requireNonNull(unmeasuredHooks, "unmeasuredHooks"));
            if (ticks < 0) {
                throw new IllegalArgumentException("ticks 不得为负: " + ticks);
            }
        }

        /**
         * 三栏同值的便利构造：语义就是「三栏按同一个集合算」，不是第二个判据。
         * 调用方若是真的分栏，请用 canonical 构造三参形态。
         */
        public Report(
                List<String> executed,
                List<String> registered,
                List<String> subscribed,
                List<String> clientHooks,
                List<Gap> gaps,
                int ticks,
                RegistryBridge.Summary registry,
                Set<String> countUnmeasured) {
            this(executed, registered, subscribed, clientHooks, gaps, ticks, registry,
                    countUnmeasured, countUnmeasured, countUnmeasured);
        }

        /**
         * 某个模组真的落表的注册项数。
         *
         * <p>计数直接从本报告自己的登记行派生（每行以 {@code @modId} 结尾，格式由 {@link #report} 这一处写死），
         * 因此界面与日志不会各算一遍；没有记录时就是 0，不是默认值兜底。
         */
        public int registrationsOf(String modId) {
            return countTagged(registered, modId);
        }

        public int subscriptionsOf(String modId) {
            return countTagged(subscribed, modId);
        }

        public int clientHooksOf(String modId) {
            return countTagged(clientHooks, modId);
        }

        /**
         * 这三个计数对这个模组是否有量过。
         *
         * <p>{@code false} 表示装配点还没接线：那三个 0 的来处是「没有输入」，不是「没有落地」。
         * 界面必须把这个区别印出来——空输入永远给出一个合法的 0，而那个 0 会被读成结论。
         */
        public boolean countsMeasured(String modId) {
            // 聚合口径：三栏全量过才算量过。**它不是独立判据**，也没有自己的一份事实——
            // 判据只在 measured(Column, modId) 里，这里只是它的合取。
            return measured(dev.unimute.host.ModList.RuntimeLedger.Column.REGISTRATIONS, modId)
                    && measured(dev.unimute.host.ModList.RuntimeLedger.Column.SUBSCRIPTIONS, modId)
                    && measured(dev.unimute.host.ModList.RuntimeLedger.Column.CLIENT_HOOKS, modId);
        }

        /**
         * 某一栏对这一件量过没有。三栏各自回答，折回一个布尔就会让「没量过」与「没落地」重新混成一个数。
         */
        public boolean measured(dev.unimute.host.ModList.RuntimeLedger.Column column, String modId) {
            return switch (column) {
                case REGISTRATIONS -> !unmeasuredRegistrations.contains(modId);
                case SUBSCRIPTIONS -> !unmeasuredSubscriptions.contains(modId);
                case CLIENT_HOOKS -> !unmeasuredHooks.contains(modId);
            };
        }

        /**
         * 整次运行有没有任何一个模组的计数是「没量过」——三栏全过的聚合口径，不是独立判据。
         * 任何一栏有未量过的模组就为 {@code false}。
         */
        public boolean allCountsMeasured() {
            return unmeasuredRegistrations.isEmpty() && unmeasuredSubscriptions.isEmpty() && unmeasuredHooks.isEmpty();
        }

        private static int countTagged(List<String> lines, String modId) {
            String suffix = "@" + modId;
            int count = 0;
            for (String line : lines) {
                if (line.endsWith(suffix)) {
                    count++;
                }
            }
            return count;
        }

        /** 有未承载声明的模组标识（去重、升序）。 */
        public List<String> degradedMods() {
            java.util.TreeSet<String> mods = new java.util.TreeSet<>();
            for (Gap gap : gaps) {
                mods.add(gap.modId());
            }
            return List.copyOf(mods);
        }

        /** 降级摘要一行：几个模组降级、几条声明未承载。没有缺口时也是明确的一句 0。 */
        public String degradedSummary() {
            return "degraded mods=" + degradedMods().size() + " declarations=" + gaps.size();
        }

        /** 按缺口码聚合的计数（升序）：报告与界面共用这一份，不各算一遍。 */
        public Map<String, Integer> gapCountByCode() {
            Map<String, Integer> counts = new java.util.TreeMap<>();
            for (Gap gap : gaps) {
                counts.merge(gap.code(), 1, Integer::sum);
            }
            return java.util.Collections.unmodifiableMap(counts);
        }
    }

    /** 一次执行的结果：要么全部跑完（含执行记录），要么给出全部失败记录。 */
    public sealed interface Outcome {
        record Ran(Report report) implements Outcome {}

        /** 有失败：不返回部分成功；{@code report} 保留失败之前真的跑完的部分用于审计。 */
        record Refused(List<LoadRefusal> failures, Report report) implements Outcome {}
    }

    /** 只跑入口点：没有注册/事件/客户端声明，也不跑主循环。 */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments)
            throws IOException {
        return run(mods, jarsByFileName, parent, arguments, Map.of(), 0);
    }

    /**
     * 执行一次完整的加载。
     *
     * @param mods           已通过预检的 UMIR
     * @param jarsByFileName 制品文件名 → 制品路径；文件名取自 {@link UmIr.Artifact#fileName()}
     * @param parent         宿主 API 的可见来源（模组类引用宿主 API 时解析到这里）
     * @param arguments      入口点实参来源；预检用的同一份能力声明
     * @param declarations   模组标识 → 适配层扫描结果
     * @param ticks          tick 次数；0 表示不跑主循环
     */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments,
            Map<String, ModDeclarations> declarations,
            int ticks)
            throws IOException {
        Objects.requireNonNull(mods, "mods");
        Objects.requireNonNull(jarsByFileName, "jarsByFileName");
        Objects.requireNonNull(declarations, "declarations");
        if (ticks < 0) {
            throw new IllegalArgumentException("tick 次数不得为负: " + ticks);
        }
        return run(byModId(mods), jarsByFileName, parent, arguments, declarations, ticks, null);
    }

    /**
     * 带着**本次加载的唯一类集合**跑一次：产品路径走这条，注入看得见的类与加载器能定义的类是同一份。
     *
     * @param classes {@link LoaderPipeline} 建的那一份；{@code null} 只给没有现成集合的调用方
     */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments,
            Map<String, ModDeclarations> declarations,
            int ticks,
            LoadClassSet classes)
            throws IOException {
        // 没有给出口的调用方（夹具、无命令行路径）落到标准输出；产品路径走下面那个带出口的重载。
        return run(mods, jarsByFileName, parent, arguments, declarations, ticks, classes, System.out::println);
    }

    /**
     * 带**统一出口**的一次加载：入口点记录表、落地记录表与摘要都从这个出口出去。
     *
     * <p>为什么出口必须传进来：装配点写死 {@code System.out::println} 时，任何换流的调用方（夹具收行、
     * 界面重定向、启动器自己的日志通道）都会丢掉这一段——而入口点记录表正是「我们的入口点真的执行了」
     * 的唯一证据，它断在半路的表现与「模组没有入口点」一模一样。
     */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments,
            Map<String, ModDeclarations> declarations,
            int ticks,
            LoadClassSet classes,
            Consumer<String> out)
            throws IOException {
        return run(mods, jarsByFileName, parent, arguments, declarations, ticks, classes, Map.of(), out);
    }

    /**
     * 同 {@link #run(List, Map, ClassLoader, EntrypointArgumentProvider, Map, int, LoadClassSet, Consumer)}，
     * 另带模组自有类的注入产物：命令行那条产品路径有注入产物，夹具通常没有。
     *
     * <p>空表不是「注入失败」，而是「本次装配没有模组自有类的落点」——两者在记录表上是两条不同的行，
     * 这一层不替注入层判。
     */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments,
            Map<String, ModDeclarations> declarations,
            int ticks,
            LoadClassSet classes,
            Map<String, byte[]> injectionProducts,
            Consumer<String> out)
            throws IOException {
        return run(mods, jarsByFileName, parent, arguments, declarations, ticks, classes,
                injectionProducts, out, null);
    }

    /**
     * 同上一个，另带**本次运行的启动目录**（{@code FabricLoader.getGameDir()} 的唯一来源）。
     *
     * <p>{@code --run} 不是「没有启动目录」：它是一条真的把模组初始化跑完的产品路径，模组在入口点里
     * 读自己的配置目录是常态（cloth-config / modmenu / cardinal-components 都在 onInitialize 里读）。
     * 启动目录留空时这些正常模组会在第一行就撞 {@code IllegalStateException}，却按加载器缺口记账。
     * 夹具（没有游戏目录这条概念）传 {@code null}，此时 {@code getGameDir()} 按原样抛。
     */
    public static Outcome run(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            EntrypointArgumentProvider arguments,
            Map<String, ModDeclarations> declarations,
            int ticks,
            LoadClassSet classes,
            Map<String, byte[]> injectionProducts,
            Consumer<String> out,
            Path gameDir)
            throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(injectionProducts, "injectionProducts");
        try (HostRunner runner = new HostRunner(arguments, classes, injectionProducts)) {
            return runner.execute(byModId(mods), jarsByFileName, parent, declarations, ticks, out, gameDir);
        }
    }

    /**
     * 打开本次加载的模组类加载器，并把宿主 API 垫片装进每一个。
     *
     * <p>包内可见是因为接缝（{@link HostLauncher}）也要在调 {@code Main} 之前把它们建好：登记项里带的就是
     * 这些加载器，而登记发生在 {@code Main} 之前、执行发生在 {@code Bootstrap.bootStrap()} 返回之后。
     * 两条路径共用这一份建立逻辑，垫片装法不会分叉成两套。
     *
     * @throws IOException 制品不可读
     * @throws IllegalStateException UMIR 声明的制品没有对应路径（装配与执行两侧的输入对不上，不静默跳过）
     */
    static Map<String, ModClassLoader> openModLoaders(
            List<UmIr.Mod> mods, Map<String, Path> jarsByFileName, ClassLoader parent) throws IOException {
        return openModLoaders(mods, jarsByFileName, parent, null, null);
    }

    /** 同上，带唯一类集合，但不问玩家（夹具与没有界面的调用方）。 */
    static Map<String, ModClassLoader> openModLoaders(
            List<UmIr.Mod> mods, Map<String, Path> jarsByFileName, ClassLoader parent, LoadClassSet classes)
            throws IOException {
        return openModLoaders(mods, jarsByFileName, parent, classes, null);
    }

    /**
     * 打开模组类加载器。
     *
     * @param classes 本次加载的**唯一**类集合；非空时每个加载器都转发它，于是「注入看得见的类」与
     *                「加载器能定义的类」是同一个集合。{@code null} 只给没有现成集合的调用方
     *                （夹具 / 只跑单模组的路径），那时每个模组按自己的制品建一份。
     */
    static Map<String, ModClassLoader> openModLoaders(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            LoadClassSet classes,
            ContainerChoices.Choice choice)
            throws IOException {
        return openModLoaders(mods, jarsByFileName, parent, classes, choice, Map.of());
    }

    /**
     * 同上，另带<b>模组自有类的注入产物</b>（内部名 → 改写后的字节）。
     *
     * <p>不传就是空表：那时模组类按 jar 原字节定义，注入层已经把这类落点带码拒掉
     * （{@code MIXIN_TARGET_MOD_CLASS_UNSINKED}）。两边各判一次「装不装得上」会漂，
     * 所以判据只在注入层，这里只负责<b>照交过来的字节定义</b>。
     *
     * @param injectionProducts 注入产物的全集；每个加载器只取自己类集合里有的那几格
     */
    static Map<String, ModClassLoader> openModLoaders(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            LoadClassSet classes,
            ContainerChoices.Choice choice,
            Map<String, byte[]> injectionProducts)
            throws IOException {
        return openModLoaders(mods, jarsByFileName, parent, classes, choice, injectionProducts, java.util.Set.of());
    }

    /** 一个模组单元在开加载器前备齐的事实：制品路径、类集合、该模组自己的注入产物。 */
    private record PreparedUnit(
            UmIr.Mod mod,
            String artifactName,
            Path jar,
            List<String> containers,
            LoadClassSet own,
            Map<String, byte[]> ownProducts) {}

    private static Optional<PreparedUnit> prepareUnit(
            UmIr.Mod mod,
            Map<String, java.util.Set<String>> modContainersByArtifact,
            Map<String, Path> jarsByFileName,
            LoadClassSet classes,
            Map<String, byte[]> injectionProducts) throws IOException {
        Optional<Path> resolved = ArtifactSources.outerPath(jarsByFileName, mod.artifact().fileName());
        if (resolved.isEmpty()) {
            // 同样不许抛：没有路径是我们的债，记一行、跳过这件的加载器，
            // 它的入口点会以带码失败出现在记录表里，而不是把整次启动拒掉。
            HostJournal.out().println(InjectionWiring.ARTIFACT_UNRESOLVED + " mod=" + mod.mod().id()
                    + " artifact=" + mod.artifact().fileName() + "：本次不建加载器");
            return Optional.empty();
        }
        Path jar = resolved.get();
        // **每个制品只装自己的容器**（外层 jar 或它里面那一层内嵌 jar）：真机证据是四个模组的
        // modclass 行里 classes 全是 3762（= 外层整只 create.jar 的规模），于是 ponder 的加载器也
        // 「含有」com.simibubi.create.Create，冲突判据只好报「同一个类出现在四个模组里」。
        // 判据是对的，喂进去的输入是错的：整集是按**制品**合起来的，不是按模组分的。
        // 跨制品引用不走类集合，走宿主加载器的 modClass() 那一条（按名问到定义它的模组加载器）。
        String artifactName = mod.artifact().fileName();
        String container = artifactName.contains(ArtifactSources.NESTED_SEPARATOR)
                ? artifactName
                : ArtifactSources.outerFileName(artifactName);
        LoadClassSet base = classes == null ? LoadClassSet.ofJar(jar) : classes;
        // 打包方（自己就是外层容器的那件）额外带上同一制品里没有模组身份的嵌套容器；
        // 内嵌模组只拿自己那一层，不拿别人的，也不拿同一制品里其它模组的。
        List<String> containers = new ArrayList<>();
        containers.add(container);
        if (container.equals(ArtifactSources.outerFileName(artifactName))) {
            java.util.Set<String> modules = modContainersByArtifact.getOrDefault(
                    ArtifactSources.outerFileName(artifactName), java.util.Set.of());
            for (String candidate : base.containers()) {
                if (candidate.startsWith(ArtifactSources.outerFileName(artifactName)
                        + ArtifactSources.NESTED_SEPARATOR) && !modules.contains(candidate)) {
                    containers.add(candidate);
                }
            }
        }
        // 固定排序：同一次加载的输出不许随容器枚举顺序漂移。
        java.util.Collections.sort(containers);
        Optional<LoadClassSet> own = base.onlyContainers(containers);
        if (own.isEmpty()) {
            // 名字在 UMIR 里、集合里却没有这个容器：这件的类我们一份都没拿进来。不回落整集
            // （回落就是把别人的类当成自己的），也不静默跳过（跳过等于「这件没声明」）。
            HostJournal.out().println(InjectionWiring.ARTIFACT_UNRESOLVED + " mod=" + mod.mod().id()
                    + " artifact=" + artifactName + "：类集合里没有容器 " + containers + "，本次不建加载器");
            return Optional.empty();
        }
        // 这个模组自己那几格注入产物：按它的类集合过滤，别的模组的产物一格都不许进来
        // （同一份字节被两个加载器各定义一次 = 两个同名 Class）。
        Map<String, byte[]> ownProducts = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> product : injectionProducts.entrySet()) {
            if (own.get().find(product.getKey()).isPresent()) {
                ownProducts.put(product.getKey(), product.getValue());
            }
        }
        return Optional.of(new PreparedUnit(mod, artifactName, jar, List.copyOf(containers), own.get(), ownProducts));
    }

    /**
     * 同上，另带「共存房间」的 mod id 集合：这些 mod id 的多个不同 payload 原件不丢弃、不拒绝，
     * 全部同时装进同一个 {@link ModClassLoader}（房间内变体共享 Class 空间与 API 解析）。
     */
    static Map<String, ModClassLoader> openModLoaders(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            LoadClassSet classes,
            ContainerChoices.Choice choice,
            Map<String, byte[]> injectionProducts,
            java.util.Set<String> coexistRoomModIds)
            throws IOException {
        // 一次装载的容器身份从这里开始：上表若不清，同一 JVM 里同 id 装载两次会撞「元数据已经声明过了」。
        // 清的是宿主加载器那一份表（模组读的也是那一张）：父不是宿主加载器时（单测）退回直调，见 HostShimAccess。
        HostShimAccess.resetForgeContainers(HostShimAccess.hostViewOf(parent));
        // 一个 mod id 只对应一个容器（上游语义）。同一个 id 落在多件单元上是合法形态（两件父制品各带一份
        // 同一个库），但容器只有一个：先按 payload 归类，同字节去重、不同字节带码拒绝——两条都不许落到
        // 垫片那句「元数据已经声明过了」的 IllegalStateException 上（那会把整批装载打成 DID_NOT_RUN）。
        ContainerPlan containerPlan = containerPlan(mods, choice, coexistRoomModIds);
        for (String note : containerPlan.notes()) {
            HostJournal.out().println(note);
        }
        // 每个制品里**哪些容器是模组自己的**：先收齐再开加载器，因为「随包依赖库」正是补集——
        // 同一个制品里没有自己模组身份的那几层嵌套 jar（真机是 create…jar!/META-INF/jarjar/
        // Registrate-MC1.20-1.3.3.jar）不属于任何模组，但它们必须对**打包它的那个模组**可见，
        // 否则 create 会以 MOD_CLASS_UNRESOLVED: com.tterrag.registrate.AbstractRegistrate 失败。
        Map<String, java.util.Set<String>> modContainersByArtifact = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            String artifact = mod.artifact().fileName();
            // 键必须是**外层文件名**：内嵌模组的 artifact() 是复合名（a.jar!/inner.jar），
            // 用复合名做键就把同一制品的模块分到不同组里，打包方会把它们全看成「库」并挂进自己的集合——
            // 真机后果是 create 的集合里多了 ponder/flywheel/mixinextras，冲突判据报「同一个类出现在两个模组里」。
            modContainersByArtifact
                    .computeIfAbsent(ArtifactSources.outerFileName(artifact), unused -> new java.util.LinkedHashSet<>())
                    .add(artifact.contains(ArtifactSources.NESTED_SEPARATOR)
                            ? artifact
                            : ArtifactSources.outerFileName(artifact));
        }
        Map<String, ModClassLoader> opened = new LinkedHashMap<>();
        Map<String, List<UmIr.Mod>> keepById = new LinkedHashMap<>();
        for (UmIr.Mod mod : containerPlan.keep()) {
            keepById.computeIfAbsent(mod.mod().id(), unused -> new ArrayList<>()).add(mod);
        }
        for (Map.Entry<String, List<UmIr.Mod>> entry : keepById.entrySet()) {
            List<PreparedUnit> units = new ArrayList<>();
            for (UmIr.Mod mod : entry.getValue()) {
                prepareUnit(mod, modContainersByArtifact, jarsByFileName, classes, injectionProducts)
                        .ifPresent(units::add);
            }
            if (units.isEmpty()) {
                continue;
            }
            ModClassLoader loader;
            if (units.size() == 1) {
                PreparedUnit unit = units.get(0);
                loader = ModClassLoader.open(
                        unit.mod().mod().id(), unit.mod().sourceLoader(), unit.jar(), parent,
                        unit.own(), unit.ownProducts());
            } else {
                java.util.List<ModClassLoader.RoomMember> members = new ArrayList<>();
                for (PreparedUnit unit : units) {
                    members.add(new ModClassLoader.RoomMember(
                            unit.mod().sourceLoader(), unit.jar(), unit.own(), unit.ownProducts()));
                }
                loader = ModClassLoader.openRoom(entry.getKey(), parent, members);
                HostJournal.out().println("modclass-room mod=" + entry.getKey() + " variants="
                        + units.stream().map(unit -> unit.mod().artifact().fileName()).sorted().toList()
                        + " classes=" + loader.loadedClassNames().size());
            }
            for (PreparedUnit unit : units) {
                if (!unit.ownProducts().isEmpty()) {
                    HostJournal.out().println("modclass-injection mod=" + unit.mod().mod().id()
                            + " products=" + unit.ownProducts().size());
                }
                // 宿主 API 面必须在模组类装载之前可见：垫片装进这个模组自己的加载器，
                // 于是「执行模组」这件事从任何入口进来都先有同一套 API，而不是只有 CLI 那条路径装得上。
                FabricCompat.install();
                ForgeCompat.install();
                reportModClass(unit.mod(), unit.artifactName(), unit.containers(), loader);
            }
            // 容器回答 IModInfo 的四项真数据从这里来（flywheel 用 getVersion() 比版本）。
            // 声明必须落到宿主加载器那一份 ForgeModContainers 的容器上：模组经 ModList 查到的是那一份，
            // 落在应用副本上等于没声明（embeddium 的「元数据还没有声明」直接根因）。
            UmIr.Mod primary = units.get(0).mod();
            HostShimAccess.declareContainerMetadata(HostShimAccess.hostViewOf(parent),
                    primary.mod().id(), primary.mod().name(), primary.mod().version(), primary.dependencies());
            opened.put(entry.getKey(), loader);
        }
        // 双向可见：宿主类里的注入代码引用模组类时必须解析得到（Sodium 的真崩溃）。
        // 只在这里接一次，因为宿主加载器只有一个入口（loadClass），没有第二条拼名字的路。
        if (parent instanceof HostClassLoader host) {
            host.exposeModClasses(opened);
        } else {
            HostJournal.out().println("modclass-visibility host-loader=" + (parent == null ? "无" : parent.getName())
                    + " exposed=0：父加载器不是 HostClassLoader，宿主类里的注入代码解析不到模组类");
        }
        return opened;
    }

    /**
     * 一次装载里「每件单元要不要建容器」的判决：同 id 多件单元按 payload 归类。
     *
     * <p>上游的容器是 <b>按 mod id</b> 建的（{@code ForgeModContainers.forMod(id)}），所以同一个 id 只能有一个容器。
     * 而「同一个 id 落在多件单元上」本身是合法形态：两件父制品各自把同一个库打进 {@code META-INF/jars/}
     * （{@code NESTED_LIBRARY_UNISOLATED} 隔离缺口）。此前这里没有归类，第二件直接把
     * {@code ModContainer#declareMetadata} 调第二次 → 垫片抛「元数据已经声明过了」→ 整批 {@code DID_NOT_RUN}。
     *
     * <p>分档判据先看「这份单元是原件还是内嵌副本」，再看 payload：
     *
     * <ul>
     *   <li>不同 id → 原样通过；</li>
     *   <li>同 id、payload 逐字节相同 → 留一份（按制品名字典序取第一个），其余跳过并打一行 note；</li>
     *   <li>同 id、payload 不同、<b>两件以上都是原件</b>（整件制品自己声明这个 id，制品名不带
     *       {@code !/}）→ {@link DuplicateModIdUnits} 带码拒绝（跨容器撞 id，容器只有一个、谁生效无法决定，
     *       不做先到者胜）；</li>
     *   <li>同 id、payload 不同、<b>分歧双方里有内嵌副本</b>（形如 {@code a.jar!/META-INF/jars/x.jar}）→
     *       <b>合并成一份</b>并打一行 note（哪几份、各自 payload sha）。这是 JiJ 的正常形态：模组把公共库
     *       拆成多份打进内嵌 jar，各次打包的字节只因 zip 元数据不同而不同；判成「重复声明」等于把正常模组
     *       判死。原件与内嵌副本同时在场时原件胜（它就是这次装上的那个模组，内嵌那份是它随包带的副本，
     *       与上游 JarJar「外层已装则跳过内嵌」同口径）。</li>
     * </ul>
     *
     * <p>payload 身份取 {@code UmIr.Artifact#sha256()}——转换期记下的那一份字节摘要（内嵌单元是**内层 jar
     * 自己的**字节，见 {@code SourceJar#sub}），不需要在这里重读 jar。
     */
    static ContainerPlan containerPlan(List<UmIr.Mod> mods) {
        return containerPlan(mods, null);
    }

    /**
     * 同上，另接「跨容器同 id、payload 不同时问玩家用哪一份」的接缝。
     *
     * @param choice 玩家选择；{@code null} 表示没有接缝（夹具、或调用方明确不问）——那时跨容器的不同
     *               payload 一律按 {@link DuplicateModIdUnits} 带码拒绝，与接线前同形。内嵌副本之间的
     *               分歧不走这条接缝：它们是同一个库的多份副本，合并即可，没有可问的选择
     */
    static ContainerPlan containerPlan(List<UmIr.Mod> mods, ContainerChoices.Choice choice) {
        return containerPlan(mods, choice, java.util.Set.of());
    }

    /**
     * 同上，另带「共存房间」的 mod id 集合：这些 mod id 的多个原件变体不丢弃、不拒绝，
     * 全部留在装载集合里（由 {@link ModClassLoader#openRoom} 同时装进同一容器）。
     */
    static ContainerPlan containerPlan(
            List<UmIr.Mod> mods, ContainerChoices.Choice choice, java.util.Set<String> coexistRoomModIds) {
        Map<String, List<UmIr.Mod>> byId = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            byId.computeIfAbsent(mod.mod().id(), unused -> new ArrayList<>()).add(mod);
        }
        List<UmIr.Mod> keep = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (Map.Entry<String, List<UmIr.Mod>> entry : byId.entrySet()) {
            List<UmIr.Mod> units = entry.getValue();
            if (units.size() == 1) {
                keep.add(units.get(0));
                continue;
            }
            if (coexistRoomModIds.contains(entry.getKey())) {
                List<UmIr.Mod> originals = new ArrayList<>();
                for (UmIr.Mod unit : units) {
                    if (!unit.artifact().fileName().contains(ArtifactSources.NESTED_SEPARATOR)) {
                        originals.add(unit);
                    }
                }
                if (originals.size() >= 2) {
                    originals.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
                    notes.add("共存房间 id=" + entry.getKey() + " variants="
                            + originals.stream().map(unit -> unit.artifact().fileName()).toList()
                            + " —— 房间输出已过闸，多个变体同时装进同一容器（共享 Class 空间与 API 解析）");
                    keep.addAll(originals);
                    continue;
                }
            }
            Set<String> payloads = new LinkedHashSet<>();
            for (UmIr.Mod unit : units) {
                payloads.add(unit.artifact().sha256());
            }
            if (payloads.size() > 1) {
                List<UmIr.Mod> originals = new ArrayList<>();
                for (UmIr.Mod unit : units) {
                    if (!unit.artifact().fileName().contains(ArtifactSources.NESTED_SEPARATOR)) {
                        originals.add(unit);
                    }
                }
                if (originals.size() < 2) {
                    // 分歧里至少一方是内嵌副本（或全部都是）：同一个 id 的副本合并成一份装载。
                    List<UmIr.Mod> merged = new ArrayList<>(units);
                    merged.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
                    UmIr.Mod keptUnit = originals.size() == 1 ? originals.get(0) : merged.get(0);
                    List<String> copies = new ArrayList<>();
                    for (UmIr.Mod unit : merged) {
                        copies.add(unit.artifact().fileName() + "#" + unit.artifact().sha256());
                    }
                    notes.add((originals.size() == 1
                                    ? "同 id 原件与内嵌副本同时在场，按原件装载 id="
                                    : "同 id 多份内嵌副本，已合并成一份装载 id=")
                            + entry.getKey() + " kept=" + keptUnit.artifact().fileName()
                            + " copies=" + String.join(",", copies)
                            + " —— 一个 mod id 只对应一个容器；这些是同一个库的多份副本，"
                            + "各自的 payload sha256 见 copies，容器内合并，不算重复声明");
                    keep.add(keptUnit);
                    continue;
                }
                Optional<String> picked = choice == null ? Optional.empty() : choice.decide(entry.getKey(), units);
                if (picked.isEmpty()) {
                    throw new DuplicateModIdUnits(entry.getKey(), units);
                }
                List<UmIr.Mod> sorted = new ArrayList<>(units);
                sorted.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
                List<String> dropped = new ArrayList<>();
                UmIr.Mod kept = null;
                for (UmIr.Mod unit : sorted) {
                    if (unit.artifact().fileName().equals(picked.get())) {
                        kept = unit;
                    } else {
                        dropped.add(unit.artifact().fileName());
                    }
                }
                if (kept == null) {
                    // 选择回了一个不在这一批里的制品名：不许就地挑一个顶替，那是接线错。
                    throw new IllegalStateException("容器选择回了不在这批里的制品：" + picked.get()
                            + "（id=" + entry.getKey() + "，在场 " + sorted.stream()
                                    .map(unit -> unit.artifact().fileName()).toList() + "）");
                }
                notes.add("同 id 多 payload，按玩家选择装载 id=" + entry.getKey() + " kept="
                        + kept.artifact().fileName() + " dropped=" + String.join(",", dropped)
                        + " sha256=" + kept.artifact().sha256()
                        + " —— 一个 mod id 只对应一个容器；选择已落盘，下一次同集合不再问");
                keep.add(kept);
                continue;
            }
            List<UmIr.Mod> sorted = new ArrayList<>(units);
            sorted.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
            List<String> dropped = new ArrayList<>();
            for (int index = 1; index < sorted.size(); index++) {
                dropped.add(sorted.get(index).artifact().fileName());
            }
            notes.add("同 id 同 payload，已去重 id=" + entry.getKey() + " kept="
                    + sorted.get(0).artifact().fileName() + " dropped=" + String.join(",", dropped)
                    + " sha256=" + sorted.get(0).artifact().sha256()
                    + " —— 一个 mod id 只对应一个容器；两份字节相同，去重不少任何代码");
            keep.add(sorted.get(0));
        }
        return new ContainerPlan(List.copyOf(keep), List.copyOf(notes));
    }

    /** 容器计划：留下建容器的单元 + 必须打出来的一行行 note（去重不是静默的）。 */
    record ContainerPlan(List<UmIr.Mod> keep, List<String> notes) {}

    /**
     * 同一个 mod id 的多件单元 payload 不同：容器只有一个，谁生效无法决定。
     *
     * <p>带码（{@code MOD_ID_DECLARED_TWICE}，与转换期同一条码）抛给接缝层，由它折成带码拒绝——
     * 它不是「加载器崩了」，所以不许落到 {@code MOD_LOADER_UNRESOLVED} 那条通用兜底上。
     */
    static final class DuplicateModIdUnits extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final String code = Refusals.MOD_ID_DECLARED_TWICE;
        /** 两件（及以上）制品文件名：出口行要能点名「删哪一个」，不能只有一句「重名了」。 */
        private final List<String> parties;

        DuplicateModIdUnits(String modId, List<UmIr.Mod> units) {
            super(detail(modId, units));
            List<String> each = new ArrayList<>();
            for (UmIr.Mod unit : units) {
                each.add(unit.artifact().fileName());
            }
            java.util.Collections.sort(each);
            this.parties = List.copyOf(each);
        }

        String code() {
            return code;
        }

        /** 参与方（这一 id 落在哪几件制品上），按文件名排序，结果与输入顺序无关。 */
        List<String> parties() {
            return parties;
        }

        private static String detail(String modId, List<UmIr.Mod> units) {
            List<String> each = new ArrayList<>();
            for (UmIr.Mod unit : units) {
                String sha = unit.artifact().sha256();
                // 指纹取前 12 位：界面选项里给的是 sha8（前 8 位），这里多给 4 位只为把两份报错日志也能区分开，
                // 前 8 位与选项完全一致。
                each.add(unit.artifact().fileName() + "#" + (sha.length() > 12 ? sha.substring(0, 12) : sha));
            }
            List<String> sorted = new ArrayList<>(each);
            java.util.Collections.sort(sorted);
            return "模组 id " + modId + " 落在 " + units.size() + " 件单元上，payload 不同："
                    + String.join("、", sorted)
                    + "；一个 mod id 只对应一个容器，谁生效无法决定——按重复声明带码拒绝，不做先到者胜";
        }
    }

    /**
     * 一件制品的类集合归属自证：**它自己的入口点主类到底在不在我们交给加载器的集合里**。
     *
     * <p>真实事故（2026-11-30，Create 组）：入口点以 {@code MOD_CLASS_UNRESOLVED} 失败，而
     * {@code com.simibubi.create.Create} 明明就在那件外层 jar 里——日志上分不出「类集合里没有」
     * 与「有名字却读不出字节」与「加载器挑错了件」。这一行三样都写出来，一句话就能定案。
     *
     * <p>{@code present} 三档：{@code true} / {@code false}（集合里确实没有）/ {@code none}（这件没声明入口点）。
     */
    private static void reportModClass(
            UmIr.Mod mod, String artifactName, java.util.List<String> containers, ModClassLoader loader) {
        // 报的是**这个加载器自己的容器**：共享并集曾经让四件的 classes 全等于外层 jar 的规模，
        // 报出来看不出「这件的集合里到底有没有它自己的类」；而 jar= 只打外层文件名时，
        // 内嵌模块看起来也像在装外层，日志自己就把事实抹掉了。所以两样都印全名。
        LoadClassSet set = loader.classSet();
        String entrypoint = mod.entrypoints().isEmpty() ? "" : mod.entrypoints().get(0).className();
        String present = entrypoint.isEmpty()
                ? "none"
                : Boolean.toString(loader.contains(entrypoint));
        HostJournal.out().println("modclass mod=" + mod.mod().id()
                + " artifact=" + artifactName
                + " container=" + String.join("+", containers)
                + " set=own"
                + " classes=" + set.size()
                + " entrypoint=" + (entrypoint.isEmpty() ? "-" : entrypoint)
                + " present=" + present);
    }

    /**
     * 入口点两步里的第一步：建立登记簿、按固定顺序登记每个模组的入口点、打出 {@code deferred pending=N}。
     *
     * <p>登记与执行分成两个方法，是因为两者的时机分属两个世界：登记在调 {@code Main} 之前，执行在原版引导
     * 返回之后。游戏路径（{@link HostLauncher}）只调这一个方法登记，由 ② 的 RETURN 注入去点火；
     * 无游戏路径（{@link #execute}）登记完紧接着自己触发一次。登记逻辑只有这一份，两处不各写一遍。
     */
    static PendingEntrypoints deferEntrypoints(
            List<UmIr.Mod> mods,
            Map<String, ModClassLoader> modLoaders,
            EntrypointInvoker invoker,
            Consumer<String> ledger) {
        PendingEntrypoints pending = PendingEntrypoints.open(invoker, ledger);
        for (UmIr.Mod mod : byModId(mods)) {
            pending.register(mod.mod().id(), modLoaders.get(mod.mod().id()), orderedEntrypoints(mod));
        }
        pending.announceDeferred();
        return pending;
    }

    /**
     * 本次加载集合里有没有 Forge 线（Forge / NeoForge）制品。判据只有 {@link IdentityAnchors#forgeLine} 一处：
     * 只有 Forge 线才需要 {@link ForgeRegistryWindow} 的解冻窗口（Fabric 线走 fabric-registry-sync 的推迟补偿）。
     */
    private static boolean anyForgeLine(List<UmIr.Mod> mods) {
        for (UmIr.Mod mod : mods) {
            if (IdentityAnchors.forgeLine(mod.sourceLoader())) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code --run} 路径的入口点前置：把原版 {@code Bootstrap.bootStrap()} 补跑一次。
     *
     * <p>游戏路径由 {@code net.minecraft.client.main.Main} 自己调它，然后 ② 的 RETURN 注入点火；
     * 命令行路径没有主类，此前直接点火入口点，于是任何在静态初始化里碰原版注册表的模组都会撞
     * {@code IllegalStateException: Not bootstrapped}（实测：Botania / balm / curios / registry-sync）。
     * 这里与 {@link HostLauncher} 的兜底同一件事：反射调同一个 {@code method_12851()V}，再置引导标记。
     *
     * @param loader 宿主加载器；不是 {@link HostClassLoader} 的调用方（夹具、单元测试）没有游戏类，直接返回空
     * @return 引导失败时的带码拒绝；成功或无游戏类可导时空
     */
    static Optional<LoadRefusal> bootstrapRegistries(ClassLoader loader) {
        if (!(loader instanceof HostClassLoader host)) {
            return Optional.empty();
        }
        String reference = "原版引导 " + VanillaBootstrapAnchors.BOOTSTRAP_CLASS + "#"
                + VanillaBootstrapAnchors.BOOTSTRAP_METHOD + "()V";
        if (!host.supplies(VanillaBootstrapAnchors.BOOTSTRAP_CLASS)) {
            // 宿主里没有原版引导类（最小宿主夹具/无游戏类可导）：没有注册表需要引导，直接返回空。
            return Optional.empty();
        }
        try {
            Class<?> bootstrap = Class.forName(VanillaBootstrapAnchors.BOOTSTRAP_CLASS, false, loader);
            // Main 在调 bootStrap() 之前先调 SharedConstants.tryDetectVersion()：
            // 少了它，注册表里的 GameVersion 为 null，Entities/Items 的静态初始化抛 "Game version not set"。
            java.lang.reflect.Method detectVersion = Class.forName(
                            VanillaBootstrapAnchors.DETECT_VERSION_CLASS, false, loader)
                    .getMethod(VanillaBootstrapAnchors.DETECT_VERSION_METHOD);
            detectVersion.invoke(null);
            java.lang.reflect.Method bootStrap = bootstrap.getMethod(VanillaBootstrapAnchors.BOOTSTRAP_METHOD);
            bootStrap.invoke(null);
            PendingEntrypoints.triggerFromBootstrap();
            return Optional.empty();
        } catch (java.lang.reflect.InvocationTargetException thrown) {
            Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
            // Fabric 的 fabric-registry-sync 把 Bootstrap.bootStrap 里的 BuiltInRegistries.bootStrap()（完整版：
            // 登记待注册项 + freeze 绑定 holder + 校验全部注册表）用 @Redirect 换成了
            // BuiltInRegistries.createContents()（只登记），把真正的 freeze 推迟到客户端/服务端启动时：
            // 上游 fabric-registry-sync-v0 0.92.12 的 MinecraftClientMixin.onStart / MinecraftServerMixin.beforeSetupServer
            // 就是依次调 CreativeModeTabs/Registries 的 bootStrap()（class_7923#method_47476）与 validate（class_7706#method_47334）。
            // 原版 Bootstrap.bootStrap 在重定向之后仍会直接调 CreativeModeTabs.validate()，于是这里拿到的是
            // 「holder 已登记但未绑定」（unbound value …creative_mode_tab）——不是模组的错，是 --run 没有客户端启动那一步
            // 来补 freeze/validate。按上游同一条调用序列补跑一次；补跑再失败才照旧拒绝。
            if (isFabricDeferredRegistryFreeze(cause)) {
                // 不在这里立刻 freeze：上游 fabric-registry-sync 的 freeze 发生在客户端/服务端启动时，
                // 晚于模组入口点（MinecraftClient.onStart / MinecraftServer.beforeSetupServer）。
                // 若在入口点之前冻结，模组在 onInitialize 里直接往原版注册表登记条目
                // （jei/patchouli/create-fabric 的真实形态）会撞 "Registry is already frozen"。
                // createContents 已由 BootstrapMixin 的重定向执行完；冻结+validate 推迟到入口点与落地之后。
                fabricFreezeDeferred = true;
                HostJournal.out().println("bootstrap.registry-freeze-deferred source=fabric-registry-sync"
                        + " reason=entrypoints-before-freeze call=" + FabricRegistrySyncAnchors.SEQUENCE);
                return Optional.empty();
            }
            return Optional.of(HostFailure.refuseLoaderGap(
                    "bootstrap",
                    HostFailure.REGISTRY_NOT_BOOTSTRAPPED,
                    "CLS-022",
                    reference,
                    reference + " 抛出，入口点执行前注册表未引导：" + EntrypointInvoker.describe(cause))
                    .asRefusal());
        } catch (ReflectiveOperationException | LinkageError failure) {
            return Optional.of(HostFailure.refuseLoaderGap(
                    "bootstrap",
                    HostFailure.REGISTRY_NOT_BOOTSTRAPPED,
                    "CLS-022",
                    reference,
                    reference + " 无法执行，入口点执行前注册表未引导：" + EntrypointInvoker.describe(failure))
                    .asRefusal());
        }
    }

    /**
     * 这个引导失败是不是「Fabric registry-sync 推迟了 freeze」造成的：注册表里 holder 已登记但值尚未绑定
     * （原版原文 {@code Trying to access unbound value '…creative_mode_tab…'}）。
     *
     * <p>只认这一种现场：键名里必须是 creative_mode_tab 注册表，别的 unbound 失败不属于这条补偿，
     * 不许拿它顺带放行。
     */
    private static boolean isFabricDeferredRegistryFreeze(Throwable cause) {
        String text = EntrypointInvoker.describe(cause);
        return text.contains("Trying to access unbound value")
                && text.contains("creative_mode_tab");
    }

    /**
     * 按 fabric-registry-sync 在客户端/服务端启动时的同一条调用序列收尾：
     * 先直接调 {@code BuiltInRegistries.bootStrap()}（class_7923#method_47476：登记已被 RegistriesMixin 的
     * 幂等守卫取消，实际执行 freeze 绑定 + 全注册表校验），再调 {@code CreativeModeTabs.validate()}
     * （class_7706#method_47334）。
     *
     * <p>依据（字节码一手证据）：fabric-registry-sync-v0 0.92.12 的
     * {@code net/fabricmc/fabric/mixin/registry/sync/client/MinecraftClientMixin#onStart}（注入到
     * {@code MinecraftClient.run}）与 {@code .../MinecraftServerMixin#beforeSetupServer}（注入到
     * {@code MinecraftServer.runServer}）里正是这两条 invokestatic：
     * {@code class_7923.method_47476:()V} 然后 {@code class_7706.method_47334:()V}。
     *
     * @return 空表示补偿成功；有值则是第二次失败的人话原因（调用方据此照旧拒绝）
     */
    private static Optional<LoadRefusal> retryAfterFabricRegistrySync(ClassLoader loader) {
        try {
            Class<?> builtInRegistries = Class.forName(
                    FabricRegistrySyncAnchors.BUILT_IN_REGISTRIES_CLASS, false, loader);
            builtInRegistries.getMethod(FabricRegistrySyncAnchors.BOOTSTRAP_METHOD).invoke(null);
            Class<?> creativeModeTabs = Class.forName(
                    FabricRegistrySyncAnchors.CREATIVE_MODE_TABS_CLASS, false, loader);
            creativeModeTabs.getMethod(FabricRegistrySyncAnchors.VALIDATE_METHOD).invoke(null);
            return Optional.empty();
        } catch (java.lang.reflect.InvocationTargetException thrown) {
            Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
            return Optional.of(HostFailure.refuseLoaderGap(
                    "bootstrap",
                    HostFailure.REGISTRY_NOT_BOOTSTRAPPED,
                    "CLS-022",
                    FabricRegistrySyncAnchors.SEQUENCE_ARROW,
                    "Fabric registry-sync 补偿序列（" + FabricRegistrySyncAnchors.SEQUENCE_ARROW + "）再次失败："
                            + EntrypointInvoker.describe(cause))
                    .asRefusal());
        } catch (ReflectiveOperationException | LinkageError failure) {
            return Optional.of(HostFailure.refuseLoaderGap(
                    "bootstrap",
                    HostFailure.REGISTRY_NOT_BOOTSTRAPPED,
                    "CLS-022",
                    FabricRegistrySyncAnchors.SEQUENCE_ARROW,
                    "Fabric registry-sync 补偿序列（" + FabricRegistrySyncAnchors.SEQUENCE_ARROW + "）无法执行："
                            + EntrypointInvoker.describe(failure))
                    .asRefusal());
        }
    }

    private Outcome execute(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            ClassLoader parent,
            Map<String, ModDeclarations> declarations,
            int ticks,
            Consumer<String> out,
            Path gameDir)
            throws IOException {
        // 本次装载的宿主视图入口（父不是 HostClassLoader 时为 null，见 HostShimAccess）：close() 清表时要用。
        this.hostView = HostShimAccess.hostViewOf(parent);
        List<String> registered = new ArrayList<>();
        List<String> subscribed = new ArrayList<>();
        List<String> clientHookLines = new ArrayList<>();
        List<Gap> gaps = new ArrayList<>();
        List<LoadRefusal> failures = new ArrayList<>();
        Set<String> unmeasured = unmeasured(declarations);

        loaders.putAll(openModLoaders(mods, jarsByFileName, parent, classes, null, injectionProducts));
        ModListenerResolver listeners = new ModListenerResolver(loaders);
        events = new HostEvents(listeners);
        clientHooks = ClientHooks.headless(listeners);

        // 运行期注册/订阅的落点：桥接层与执行层共用这几张表，计数口径因此只有一份。
        HostBridge.install(registry, events, clientHooks, registered, subscribed, clientHookLines);
        // 注册桥的记录换成这一次运行的新一套：上一次的延迟项与缺口不带过来。
        RegistryBridge.install();
        fabricFreezeDeferred = false;
        ModByteProjection.resetGaps();
        // 加载器身份查询的唯一数据源：与下面绑定同一批模组、同一张 jar 表，不另算一份。
        // 必须在原版 Bootstrap 引导之前装配：上游 Fabric Loader 在进入 Minecraft Bootstrap.bootStrap() 之前
        // 模组表就已可查询，模组 Mixin 在注册表引导阶段调 FabricLoader.getAllMods() 是上游合法用法。
        // 实证：sodium-fabric 在 class_2588/Text 初始化期间经 Mixin 调 getAllMods()，旧顺序在引导后才 install，
        // 直接抛 IllegalStateException「宿主还没有装配模组表：FabricLoader 在加载期绑定之前被调用了」。
        // 启动目录由调用方给（命令行产品路径是进程工作目录）；夹具没有这一项，传 null 时 getGameDir 抛。
        FabricModIndex.install(mods, jarsByFileName, gameDir);
        // 入口点之前把原版引导补上（--run 没有 Main 来调 Bootstrap.bootStrap()），否则碰注册表的入口点
        // 一律撞 Not bootstrapped。必须放在 openModLoaders 之后：宿主类（class_1937 等）的接口/父链解析
        // 需要模组类来源（Fabric API 的接口）已经暴露给宿主加载器。失败按加载器缺口带码拒绝。
        Optional<LoadRefusal> bootstrapFailure = bootstrapRegistries(parent);
        bootstrapFailure.ifPresent(failures::add);
        // 无头 --run 没有真实客户端实例：引导成功后装一个只填 options/gameDirectory 的最小实例，
        // 让入口点里的 Minecraft.getInstance() 不再返回 null（只在这里装：游戏内路径有自己的真实例）。
        if (bootstrapFailure.isEmpty()) {
            HeadlessClientAnchor.install(parent, gameDir);
            // fabric-key-binding-api 的 registerKeyBinding 要求 options 尚未初始化（上游 Fabric 入口点先于
            // Options 构造）；入口点期间把 options 暂存为 null，入口点全部执行完再写回。
            HeadlessClientAnchor.suspendOptionsForEntrypoints();
        }
        failures.addAll(bind(mods, declarations, registered, subscribed, clientHookLines, gaps));
        // 扫描面在绑定之后取：它读的是适配层交上来的字节扫描结果，与注册表绑定不共享状态。
        // 认出来却没有执行路径的入口、以及我们认不出的形如注册的调用，在这里逐条变成带码缺口。
        RegistryScan scan = scanRegistrations(
                mods, declarations, RegistryBridge.Route.CLI, RegistryBridge.Landing.DONE);
        gaps.addAll(scan.gaps());
        RegistryBridge.Summary summary = scan.summary(List.of());
        if (!failures.isEmpty()) {
            return refused(failures, registered, subscribed, clientHookLines, gaps, summary, unmeasured);
        }

        collect(dispatch(EventKind.SERVER_STARTING, "starting"), gaps, failures);
        // 客户端生命周期第一档（上游在客户端初始化开始时触发）：无头宿主同样有「绑定 → 入口点 → tick → 收尾」
        // 相位序列，所以按上游语义真派发，监听器真的被调用（锚点与口径见 dev.unimute.boot.ClientEventAnchors）。
        ClientHooks.LifecycleDispatch clientStarting =
                clientHooks.fireLifecycle(ClientEventAnchors.CLIENT_STARTING, null);
        collect(clientStarting.unresolved(), List.of(), gaps);
        failures.addAll(asRefusals(clientStarting.failures()));
        out.accept(clientLifecycleLine(ClientEventAnchors.CLIENT_STARTING, clientStarting));
        if (!failures.isEmpty()) {
            return refused(failures, registered, subscribed, clientHookLines, gaps, summary, unmeasured);
        }

        // 入口点分两步：先登记，再触发。「引导必须已经发生」是它们的前提，而引导发生在原版 Bootstrap 里，
        // 不在本类的相位序列里，所以触发器只有两个合法来源：② 的 RETURN 注入（BootstrapHook），
        // 或无游戏路径（--run / 夹具）里没人会来触发时的本次加载自己（下面这一行）。
        // 一次性守卫决定只执行一次：游戏路径里钩子先到，这一行就返回 false，入口点不会跑第二遍。
        //
        // Forge 线的注册表解冻窗口：上游在 CONSTRUCT（模组构造/入口点）到 LOAD_REGISTRIES 落地结束之间
        // 把原版 MappedRegistry 解冻（GameData.unfreezeData → postRegisterEvents → freezeData），本宿主按同一
        // 时钟在入口点之前开窗、RegistryBridge.land 落地后关窗；Fabric 线不开（走 fabric-registry-sync 补偿）。
        boolean forgeRegistryWindow = anyForgeLine(mods) && ForgeRegistryWindow.openForConstruct(parent);
        PendingEntrypoints pending;
        RegistryBridge.Result landing;
        List<String> executed;
        try {
            pending = deferEntrypoints(mods, loaders, invoker, out);
            pending.runPending();
            HeadlessClientAnchor.resumeOptionsAfterEntrypoints();
            executed = pending.executed();
            // 建表事件：入口点里（或模组构造期）在 mod 总线上订阅了 NewRegistryEvent 的模组在这里真的收到一次。
            // 必须早于 RegistryBridge.land：动态注册表要先建出来，延迟项落地时才按表名找得到那张表。
            RegistryBridge.postNewRegistryEvent(parent);
            // 落地时刻：模组在入口点里登记的延迟项到这里才进原版注册表；真的调用成功一条才记一条记录表。
            // 窗口的关闭在 RegistryBridge.land 的 finally 里（落地一完成就重新冻结）。
            landing = RegistryBridge.land(parent);
            gaps.addAll(landing.gaps());
            if (fabricFreezeDeferred) {
                // 入口点与 DeferredRegister 落地都已完成：现在补 fabric-registry-sync 在客户端/服务端启动时
                // 才做的 freeze + CreativeModeTabs.validate（与上游同一条调用序列：BuiltInRegistries.bootStrap → validate）。
                Optional<LoadRefusal> freezeFailure = retryAfterFabricRegistrySync(parent);
                if (freezeFailure.isPresent()) {
                    failures.add(freezeFailure.get());
                } else {
                    HostJournal.out().println("bootstrap.registry-freeze-compensation source=fabric-registry-sync"
                            + " phase=after-entrypoints call=" + FabricRegistrySyncAnchors.SEQUENCE + " state=ok");
                }
                fabricFreezeDeferred = false;
            }
        } finally {
            // 落地路径自己会在 RegistryBridge.land 的 finally 里关窗；这里兜住「开窗之后、落地之前抛出」的路径，
            // 不让一个没关的窗口带进下一次加载（close 是幂等的：已经关过时直接返回 wasOpen=false）。
            if (forgeRegistryWindow) {
                ForgeRegistryWindow.close();
            }
        }
        // 模组类加载时因缺表而未投影的那些类：在报告成型之前并进来，缺口头条数因此可核。
        gaps.addAll(ModByteProjection.takeGaps());
        summary = scan.summary(landing.landed());
        RegistryBridge.remember(summary);
        out.accept(registryColumns(summary));
        if (!pending.failures().isEmpty()) {
            return new Outcome.Refused(
                    pending.failures(),
                    new Report(executed, registered, subscribed, clientHookLines, gaps, 0, summary,
                            unmeasured, unmeasured, unmeasured));
        }

        collect(dispatch(EventKind.SERVER_STARTED, "started"), gaps, failures);
        fireFabricServerStarted(out);
        // 客户端生命周期第二档（上游在客户端启动完成时触发）：入口点执行完、延迟项落地之后、tick 之前。
        ClientHooks.LifecycleDispatch clientStarted =
                clientHooks.fireLifecycle(ClientEventAnchors.CLIENT_STARTED, null);
        collect(clientStarted.unresolved(), List.of(), gaps);
        failures.addAll(asRefusals(clientStarted.failures()));
        out.accept(clientLifecycleLine(ClientEventAnchors.CLIENT_STARTED, clientStarted));
        for (int tick = 0; tick < ticks && failures.isEmpty(); tick++) {
            ClientHooks.TickDispatch start = clientHooks.fireTick(CLIENT_TICK_START, tick);
            ClientHooks.TickDispatch end = clientHooks.fireTick(CLIENT_TICK_END, tick);
            // 真的调用到了才写证据行：这是「tick 派发发生过」的唯一凭据，不是声明的回声。
            for (ClientHooks.Binding delivered : start.delivered()) {
                HostBridge.recordTick(CLIENT_TICK_START, delivered.listener(), delivered.modId());
            }
            for (ClientHooks.Binding delivered : end.delivered()) {
                HostBridge.recordTick(CLIENT_TICK_END, delivered.listener(), delivered.modId());
            }
            collect(start.unresolved(), end.unresolved(), gaps);
            failures.addAll(asRefusals(start.failures()));
            failures.addAll(asRefusals(end.failures()));
        }
        // 客户端生命周期第三档（上游在客户端关闭时触发）：tick 收尾之后、服务端停机之前。
        ClientHooks.LifecycleDispatch clientStopping =
                clientHooks.fireLifecycle(ClientEventAnchors.CLIENT_STOPPING, null);
        collect(clientStopping.unresolved(), List.of(), gaps);
        failures.addAll(asRefusals(clientStopping.failures()));
        out.accept(clientLifecycleLine(ClientEventAnchors.CLIENT_STOPPING, clientStopping));
        collect(dispatch(EventKind.SERVER_STOPPING, "stopping"), gaps, failures);
        collect(dispatch(EventKind.SERVER_STOPPED, "stopped"), gaps, failures);
        // 六个身份里只有四个在这条路径上有派发点：剩下两种凡是有人订阅，都要在这里落一行缺口，
        // 否则「记下了」与「派发过」在报告里长得一样。放在四次派发之后：那时订阅表已经是本次的终态。
        gaps.addAll(subscriptionsWithoutDispatch(events));

        Report report =
                new Report(executed, registered, subscribed, clientHookLines, gaps, ticks, summary,
                        unmeasured, unmeasured, unmeasured);
        if (!failures.isEmpty()) {
            return new Outcome.Refused(List.copyOf(failures), report);
        }
        return new Outcome.Ran(report);
    }

    /**
     * 游戏内路径的**加载期绑定**：与 {@link #run} 用同一批实现（{@code openModLoaders}、{@code bind}、
     * {@code scanRegistrations}、两个 install），扫描只当仪表，不在游戏里跑主循环。
     *
     * <p>为什么要有它：游戏内路径此前只 defer 入口点，**扫描与绑定一个都没做**，于是
     * {@code registered} 恒 0、事件与客户端钩子从来没装上过——那不是口径问题，是执行路径不存在。
     *
     * <p>为什么不去调 {@link #run}：它要打开加载器、跑相位、跑 tick，那是命令行路径的形状；
     * 在游戏里重跑一遍会把主循环跑两次。共享的是判断与接线，不是那段相位序列。
     *
     * @param modLoaders 已经建好的模组类加载器（游戏内路径由接缝先建）
     * @param jarsByFileName 制品文件名 → 制品路径；加载器身份查询要说出模组从哪个 jar 来
     * @param gameDir 启动目录；{@code null} 表示这条路径不是一次游戏进程（{@code FabricLoader.getGameDir()} 于是抛）
     * @return 绑定后的执行体与本次摘要；调用方负责在引导之后调 {@link #landNow}
     */
    static GameBinding bindInGame(
            List<UmIr.Mod> mods,
            Map<String, ModDeclarations> declarations,
            Map<String, ModClassLoader> modLoaders,
            Map<String, Path> jarsByFileName,
            Path gameDir,
            EntrypointArgumentProvider arguments,
            LoadClassSet classes)
            throws IOException {
        HostRunner runner = new HostRunner(arguments, classes);
        runner.loaders.putAll(modLoaders);
        runner.events = new HostEvents(new ModListenerResolver(runner.loaders));
        runner.clientHooks = ClientHooks.headless(new ModListenerResolver(runner.loaders));
        List<String> registered = new ArrayList<>();
        List<String> subscribed = new ArrayList<>();
        List<String> clientHookLines = new ArrayList<>();
        HostBridge.install(runner.registry, runner.events, runner.clientHooks, registered, subscribed, clientHookLines);
        RegistryBridge.install();
        ModByteProjection.resetGaps();
        // 与 CLI execute 路径同一口径：模组表在任何模组类绑定/加载之前装配可查询（install 为同步覆盖，幂等）。
        FabricModIndex.install(mods, jarsByFileName, gameDir);
        List<Gap> gaps = new ArrayList<>();
        List<LoadRefusal> failures = runner.bind(mods, declarations, registered, subscribed, clientHookLines, gaps);
        // 绑定失败不许只装进返回值：这里先逐条打出来（带码 + 制品 + 声明原文），让「模组自己写重了」在日志里可见。
        // 注意用词：这些制品**已经进了运行期**（类加载器已建、入口点已登记），所以这不是「拒绝加载」，
        // 而是「这一项没生效」。判决与落盘由调用方按同一口径处理（HostLauncher → 已交付 + 部分生效）。
        for (LoadRefusal failure : failures) {
            HostJournal.out().println("refusal " + failure);
        }
        if (!failures.isEmpty()) {
            HostJournal.out().println("game-bind failures=" + failures.size()
                    + "：绑定阶段有模组自己写重了的条目；这些制品已进运行期，重复的那几项不生效（判据见上逐条 refusal 行）");
        }
        RegistryScan scan = scanRegistrations(
                mods, declarations, RegistryBridge.Route.GAME, RegistryBridge.Landing.PENDING);
        return new GameBinding(runner, scan, failures, registered, subscribed, scan.summary(List.of()), gaps);
    }

    /**
     * 游戏内绑定之后的一次性句柄：落地要等引导跑过，所以执行体必须交回调用方。
     *
     * <p>{@link #failures()} <b>不是</b>只给日志看的：它是「这批模组里有哪几项没生效」的唯一凭据
     * （重复订阅、重复注册都记 {@code MOD_DEFECT}）。<b>它们不是「没进运行期」</b>——绑定发生在模组类加载器
     * 建好、入口点登记之后，这些制品此刻已经在运行期里。所以调用方不许把它们写成 {@code REFUSED}
     * （那会让写盘前的不变式直接抛、整场启动变成 {@code EXIT=3}），而要走「已交付 + 部分生效」：
     * {@code LoadReportWriter#bindingFailures} 把每条失败挂成 {@code GAP} 明细，结论自然落成
     * {@code PARTIALLY_EFFECTIVE}，玩家在启动摘要的 abandoned 一节与 Mods 屏都能看到少了哪一项。
     * {@code HostLauncher} 是这条路的唯一调用方（跨模组 id 撞名在装配阶段就已经显式拒绝了，
     * 走到这里的是同一个模组自己写重了的条目）。
     */
    record GameBinding(
            HostRunner runner,
            RegistryScan scan,
            List<LoadRefusal> failures,
            List<String> registered,
            List<String> subscribed,
            RegistryBridge.Summary survey,
            List<Gap> gaps) {}

    /**
     * 引导之后的落地：把入口点里登记的延迟项真的塞进原版注册表，并把摘要换成 {@code landing=done}。
     *
     * <p>落不下的逐条带码印出来（点名到注册项）。它们**不进 {@code blocked} 那一栏**：那一栏数的是
     * 静态扫描命中却没有执行路径的站点（{@code matched == executable + blocked} 必须一直成立），
     * 而运行期落不下的条目未必有对应的静态站点，混进去会让静态轴再也验不了。
     * 落地账与静态账是两条轴：{@code pendings == landed + landingGaps}。
     *
     * <p>{@code gaps} 是这些缺口的**唯一出口**：落地缺口、读回快照缺口、以及落地后核对的差异全部收进去，
     * 由调用方并进同一份报告。此前它们只交给 {@code out}：真启动路上报告在这之前就成型了，
     * 于是「延迟项没落进注册表」「记录表有、读回没有」这两类只有真启动路才产生的缺口，
     * {@code unimute-report.json} 与 {@code --strict} 都读不到——玩家开了严格模式，最要紧的那两类没参与判决。
     * 收到 {@code gaps} 之后**仍然照旧打日志**：玩家看日志，不信文件，两条出口不是二选一。
     */
    static RegistryBridge.Summary landNow(GameBinding binding, ClassLoader loader, Consumer<String> out) {
        // 只需要日志的那一侧（用例与不写报告的调用）：缺口交出去也没人读，就交一个不保留的集合，
        // 判定与打印仍是同一个方法——这里不复制一份实现。
        return landNow(binding, loader, new ArrayList<>(), out);
    }

    static RegistryBridge.Summary landNow(
            GameBinding binding, ClassLoader loader, List<Gap> gaps, Consumer<String> out) {
        return landNow(binding, loader, gaps, new ArrayList<>(), out);
    }

    /**
     * 同一趟落地，但把模组间冲突交出去给报表用（{@code HostLauncher} 走这一条）。
     *
     * <p>为什么不能只打印：缺口有记录表，冲突也必须进报告——「印了一行」在落盘报表里读不到，
     * 而报表才是判「这一次加载发生了什么」的地方。
     */
    static RegistryBridge.Summary landNow(
            GameBinding binding,
            ClassLoader loader,
            List<Gap> gaps,
            List<RegistryBridge.Conflict> conflicts,
            Consumer<String> out) {
        // 落地之前的注册表快照：注册读回的唯一基准。拍不成时读回落缺口、核对整段不跑（不静默当空表）。
        List<Gap> readbackGaps = new ArrayList<>();
        Optional<RegistryReadback.Snapshot> before =
                RegistryReadbackWiring.snapshot(loader, readbackGaps::add);
        // 建表事件先于落地（与命令行路径同一口径）：动态注册表建好，延迟项才落得进去。
        RegistryBridge.postNewRegistryEvent(loader);
        RegistryBridge.Result landing = RegistryBridge.land(loader);
        for (RegistryBridge.Landed landed : landing.landed()) {
            out.accept(landed.line());
        }
        for (Gap gap : landing.gaps()) {
            gaps.add(gap);
            out.accept(gap.line());
        }
        // 模组间冲突（同一个 id 两件模组都注册）与缺口是两回事：它必须自己成一行、带上两个来源，
        // 不然读日志的人只会看到「少了注册项」，而真实原因是两个模组装了同一个东西。
        for (RegistryBridge.Conflict conflict : landing.conflicts()) {
            conflicts.add(conflict);
            out.accept(conflict.line());
        }
        // 运行期攒下的冲突（RegisterEvent#register / DeferredRegister#register(bus) 那两条路）：
        // 与落地期冲突走同一个出口——同一份报表里只该有一种「冲突」事实。
        for (RegistryBridge.Conflict conflict : RegistryBridge.drainRuntimeConflicts()) {
            conflicts.add(conflict);
            out.accept(conflict.line());
        }
        for (Gap gap : readbackGaps) {
            gaps.add(gap);
            out.accept(gap.line());
        }
        // 缺口首因的分组计数：逐行只写「（同 #N）」时，读的人靠这一行知道到底有几族、每族几条。
        for (String line : RegistryBridge.rootCauseSummary()) {
            out.accept(line);
        }
        RegistryBridge.Summary summary =
                binding.scan().summary(landing.landed(), RegistryBridge.Landing.DONE);
        RegistryBridge.remember(summary);
        out.accept(summary.line());
        out.accept(registryColumns(summary));
        reconcileReadback(before, loader, landing.landed(), conflicts, gaps, out);
        return summary;
    }

    /**
     * 落地之后的核对：记录表（我们做到的）与读回（表里真的多了的）两个数都印出来，差异逐条带码。
     *
     * <p>为什么两个数都要印：只印 diff 分不出是哪一类差异，而两类归因正好相反——
     * 记录表有、读回没有是<b>静默少做</b>（我们记了却没落地），读回有、记录表没有是<b>覆盖面缺口</b>
     * （模组绕过了我们的桥，是我们的债）。归因方向反了，玩家就会以为是模组坏了。
     */
    private static void reconcileReadback(
            Optional<RegistryReadback.Snapshot> before,
            ClassLoader loader,
            List<RegistryBridge.Landed> ledger,
            List<RegistryBridge.Conflict> conflicts,
            List<Gap> gaps,
            Consumer<String> out) {
        if (before.isEmpty()) {
            out.accept("registry-readback skipped: 落地前的快照没能拍到，本次不拿差集说话");
            return;
        }
        List<Gap> readbackGaps = new ArrayList<>();
        Optional<RegistryReadback.Snapshot> after = RegistryReadbackWiring.snapshot(loader, readbackGaps::add);
        for (Gap gap : readbackGaps) {
            gaps.add(gap);
            out.accept(gap.line());
        }
        if (after.isEmpty()) {
            out.accept("registry-readback skipped: 落地后的快照没能拍到，本次不拿差集说话");
            return;
        }
        RegistryReadback.Diff diff = RegistryReadback.diff(before.get(), after.get());
        // 唯一性那一档的事实源就在这一句之后：**入口点已经跑完**，注册表里真的多了什么、谁声称了什么
        // 都已经是事实。计划期解不出这些 id（注册表只是一个字段引用、id 多在运行期拼），所以判重搬到了这里。
        judgeRegistrationUniqueness(diff, conflicts, out);
        RegistryReadbackWiring.Reconciliation reconciliation =
                RegistryReadbackWiring.reconcile(ledger, diff.added());
        out.accept(reconciliation.line(ledger.size(), diff.added().size()));
        for (String line : reconciliation.lines()) {
            out.accept(line);
        }
        for (Gap gap : reconciliation.gaps()) {
            gaps.add(gap);
            out.accept(gap.line());
        }
        for (String replaced : diff.replaced()) {
            out.accept("registry-readback replaced " + replaced);
        }
        for (String removed : diff.removed()) {
            out.accept("registry-readback removed " + removed);
        }
    }

    /**
     * 注册项唯一性（运行期读回）：这一档判没判过、以及有没有两个单元抢同一格。
     *
     * <p>三件事一次做完、按这个次序印：采集读数 → 逐格记录表 → 重名（带两个来源与完整 id）。
     * 分开印会让「没判过」与「判过了、干净」在日志上长得一样，而那一对正好是最容易读反的。
     *
     * <p>重名交给 {@code conflicts} 这一条既有出口（{@code HostLauncher} 把每条折成带
     * {@code MOD_CONFLICT} 归属的拒绝记录）：同一个事实只该有一个转换点，这里不再自建一条。
     */
    private static void judgeRegistrationUniqueness(
            RegistryReadback.Diff diff,
            List<RegistryBridge.Conflict> conflicts,
            Consumer<String> out) {
        RegistrationUniqueness.Verdict verdict = RegistrationUniqueness.judge(
                "本次加载集",
                RegistryBridge.claims(),
                diff.added(),
                RegistrationUniqueness.slotsOf(conflicts));
        out.accept(verdict.facts().line());
        for (String line : verdict.lines()) {
            out.accept(line);
        }
        for (RegistryBridge.Conflict duplicate : verdict.duplicates()) {
            conflicts.add(duplicate);
            out.accept(duplicate.line());
        }
    }

    /**
     * 本次注册扫描的合计与逐条缺口：四个数同一次取出。
     *
     * <p>分开取会印出「matched=3 且 unmatched=0，却有两条 unmatched 缺口」这种自相矛盾的行——那比没有更糟，
     * 它看起来像个证据。
     */
    private record RegistryScan(RegistryBridge.Summary counted, List<Gap> gaps) {

        RegistryBridge.Summary summary(List<RegistryBridge.Landed> landed) {
            return summary(landed, counted.landing());
        }

        /**
         * 落地之后的那一版：静态轴原样不动，只把落地条目与 {@code landing} 换掉。
         *
         * <p>{@code declarationsWired} 在这里换成「已落地即量过」：落地记录表（{@code landed}）由模组在运行期
         * 真的调过我们的桥写出来，它的长度是运行期证据——包括「一条都没有」这个结论，那也是量出来的。
         * 未落地时（{@code landing=pending}）才保留装配点的口径：那会儿的 0 来自「没有声明输入」，是假零。
         */
        RegistryBridge.Summary summary(List<RegistryBridge.Landed> landed, RegistryBridge.Landing landing) {
            boolean measured = landing == RegistryBridge.Landing.DONE || counted.declarationsWired();
            return new RegistryBridge.Summary(
                    counted.scanned(),
                    counted.matched(),
                    counted.executable(),
                    counted.blocked(),
                    counted.unmatched(),
                    landed,
                    counted.route(),
                    landing,
                    measured);
        }
    }

    private static RegistryScan scanRegistrations(
            List<UmIr.Mod> mods,
            Map<String, ModDeclarations> declarations,
            RegistryBridge.Route route,
            RegistryBridge.Landing landing) {
        List<RegistrySiteScanner.Scan> scans = new ArrayList<>();
        List<Gap> gaps = new ArrayList<>();
        for (UmIr.Mod mod : mods) {
            ModDeclarations declared = declarations.getOrDefault(mod.mod().id(), ModDeclarations.none());
            scans.add(declared.sites());
            gaps.addAll(siteGaps(mod.mod().id(), declared));
        }
        // 计数只有一处实现：与游戏内路径共用 RegistryBridge.survey。
        RegistryBridge.Summary counted = RegistryBridge.survey(scans, List.of(), route, landing);
        // 声明分量没接线时，registered=0 的来处是「没有输入」，不是「没有落地」——摘要必须照这个说。
        return new RegistryScan(
                countsMeasured(declarations) ? counted : counted.withDeclarationsUnwired(), List.copyOf(gaps));
    }

    /**
     * 这批声明是不是都真的量过（{@link ModDeclarations.Source#MOD_DECLARED}）。
     *
     * <p>只要有一个模组的三个列表是占位空表，由它们导出的「0 条注册」就不是结论；摘要与界面因此印
     * {@code UNKNOWN}。空映射返回 {@code true}：没有模组时没有计数要报，与「没量过」不是一件事。
     */
    private static boolean countsMeasured(Map<String, ModDeclarations> declarations) {
        for (ModDeclarations declared : declarations.values()) {
            if (!declared.countsMeasured()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 把「被 {@code @Mod.EventBusSubscriber} 标注的类里的 {@code @SubscribeEvent} 方法」变成事件适配层的订阅与缺口。
     *
     * <p>三种结局，一条事件订阅不能落在两栏里：
     * <ul>
     *   <li>回调的事件类型能投影到规范身份（{@link #FORGE_EVENT_KINDS}）→ 一条 {@link EventSubscription}，
     *       由 {@code EventBinder} 真的挂进 {@link HostEvents}，派发时按事件类构造对象调监听器；</li>
     *   <li>能点名到方法、但那个事件类型我们没有 → 一条 {@link UnmappedEventSubscription}，进缺口记录表
     *       （模组没写错，是我们没承载；判据写在 {@code EventBinder} 类头）；</li>
     *   <li>只认出类级注解、方法一条都没认出来 → 一条类级记录。同一件事只记一次，不与方法级叠加。</li>
     * </ul>
     */
    private static List<EventScanResult> eventScansOf(
            String modId, EventSubscriberScanner.Scan subscribers, FabricEventScanner.Scan fabric) {
        if (!subscribers.scanned() && !fabric.scanned()) {
            return List.of();
        }
        List<EventSubscription> subscriptions = new ArrayList<>();
        List<UnmappedEventSubscription> unmapped = new ArrayList<>();
        // @Mod.EventBusSubscriber 类的内部名集合：用来认出「这条回调所在类是不是上游交给
        // IEventBus#register(Class) 的那一类」（见下面实例方法那一条裁定）。
        java.util.Set<String> subscriberClasses = new java.util.HashSet<>(subscribers.subscriberClasses());
        // 方法级逐条裁定：每条 @SubscribeEvent 回调要么成为订阅、要么记一条有具体理由的缺口。
        for (EventSubscriberScanner.Callback callback : subscribers.callbacks()) {
            // 回调的第一个形参就是订阅的事件类型。这三条客户端外观定制事件我们按裁定永不派发，
            // 与「我们不认识这个事件类型」不是一件事（一个是我们选择不做，一个是我们漏了），所以带自己的码。
            String eventType = UndispatchedClientEvents.firstObjectParam(callback.descriptor());
            Optional<String> undispatched = UndispatchedClientEvents.reason(eventType);
            if (undispatched.isPresent()) {
                unmapped.add(new UnmappedEventSubscription(
                        EventRule.UNDISPATCHED,
                        EventRule.UNDISPATCHED.field(),
                        callback.method() + callback.descriptor(),
                        "回调目标是" + undispatched.get() + " " + eventType
                                + "，加载器按裁定不接管原版渲染，永不派发",
                        callback.className(),
                        UndispatchedClientEvents.CODE));
                continue;
            }
            // 先查「我们真的 post 过它吗」：垫片自己会投递一大批 Forge 事件（tick、living tick、
            // 玩家 clone/startTracking、FMLCommonSetup…）。这类订阅**运行期收得到**，把它记成
            // EVENT_UNMAPPED 是记录表朝悲观方向说谎。表里每一行都带投递点（PostedForgeEvents），
            // 没有投递点的事件不放行——②档（真的没人 post）照旧记缺口。
            if (PostedForgeEvents.isPosted(eventType)) {
                HostJournal.out().println("EVENT_DISPATCHED_BY_SHIM mod=" + modId + " event=" + eventType
                        + " site=" + PostedForgeEvents.siteOf(eventType)
                        + " callback=" + callback.className() + "#" + callback.method());
                continue;
            }
            // 第二张表：投递是真的，但写法不是 `EVENT_BUS.post(new X(…))`（变量形态 / 反射形态）。
            // 判据与证据链写在 `DispatchSites`，可达性由 `DispatchSitesEvidenceTest` 逐行钉。
            DispatchSites.Site dispatchedAt = DispatchSites.siteOf(eventType);
            if (dispatchedAt != null) {
                HostJournal.out().println("EVENT_DISPATCHED_BY_SITE mod=" + modId + " event=" + eventType
                        + " site=" + dispatchedAt.file() + "#" + dispatchedAt.reachedBy()
                        + " call=" + dispatchedAt.call()
                        + " callback=" + callback.className() + "#" + callback.method());
                continue;
            }
            // 模组/第三方自己的事件类：投递由**发起方**决定（谁 post 谁派发），总线按类型派发，
            // 与上游同一套语义。我们不需要（也不应该）替它合成事件，所以这不是缺口——
            // 记一条观测，写明「收到与否取决于有没有人 post 它」，而不是记成「加载器没承载」。
            if (!isForgeEventClass(eventType)) {
                HostJournal.out().println("EVENT_SELF_DISPATCHED mod=" + modId + " event=" + eventType
                        + " callback=" + callback.className() + "#" + callback.method()
                        + " note=事件类不属于 Forge 自有事件族：派发由发起方 post 决定，总线按类型投递（与上游一致），不计缺口");
                continue;
            }
            EventKind kind = FORGE_EVENT_KINDS.get(eventType);
            if (kind == null) {
                // 归因顺序：父类事件 → 「我们暂不代投递」那三条（投递点在、调用方为零）→ 通用说明。
                Optional<String> specific = parentEventReason(eventType);
                if (specific.isEmpty()) {
                    specific = notPostedReason(eventType);
                }
                // 游戏内事件的锚点记录表：把「没承载」换成「缺哪个锚点、为什么缺」——
                // 没有这一句，玩家读到的理由与「我们懒得接」不可分辨。
                if (specific.isEmpty()) {
                    specific = GameEventAnchors.gapReason(eventType);
                }
                String reason = specific.orElse("订阅的 Forge 事件类型 " + eventType
                        + " 不在宿主的规范事件身份表里（只有 " + FORGE_EVENT_KINDS.keySet() + " 这六种）"
                        // 「已投递但没解析」与「真没人投递」是两件事，读日志的人必须当场分得清：
                        // 能走到这一行的是**已投递表里也没有**的那些（在表内的订阅在前一步就打了
                        // EVENT_DISPATCHED_BY_SHIM 并 continue），所以这里把表与它的规模一并写出来，
                        // 让「表里有几条、这条不在其中」是一个可核对的读数，而不是一句「没承载」。
                        + "，且两张投递表里都没有它（PostedForgeEvents 共 " + PostedForgeEvents.posted().size()
                        + " 条、DispatchSites 共 " + DispatchSites.sites().size()
                        + " 条：没有任何代码 post 这个类型）：这条不会被派发，是加载器没承载，不是模组写错了");
                unmapped.add(new UnmappedEventSubscription(
                        EventRule.EVENT_TYPE,
                        EventRule.EVENT_TYPE.field(),
                        callback.method() + callback.descriptor(),
                        reason,
                        callback.className()));
                continue;
            }
            if (!callback.isStatic()
                    && (callback.modClass() || subscriberClasses.contains(callback.className()))) {
                // 上游不派发这两类实例方法，宿主也不许为了调它去 new 一次声明类：
                //   · @Mod.EventBusSubscriber 类：上游 AutomaticEventSubscriber#inject 交给
                //     IEventBus#register(Class)，EventBus 的 registerClass 只登记 static 的 @SubscribeEvent，
                //     实例方法跳过、类不被实例化；
                //   · @Mod 主类：只由 FML 的入口点构造器构造一次，永不因事件扫描被构造。
                // 此前这里照样建了订阅，派发时 ModListenerResolver#bind 会用无参构造 new 一个声明类来调实例方法。
                // 真机形态（journeymap）：JourneymapForge 既是 @Mod 又是 @EventBusSubscriber，构造器里
                // registerConfig(SERVER, ...)；server_starting 提前 new 了一次（登记 journeymap-server.toml），
                // 入口点再 new 一次 → ConfigTracker「Config file conflict ... between journeymap and journeymap」。
                // 要实例方法请模组自己 register(this)（走运行期那条桥）。
                HostJournal.out().println("EVENT_INSTANCE_CALLBACK_SKIPPED mod=" + modId + " callback="
                        + callback.className() + "#" + callback.method() + callback.descriptor()
                        + " detail=" + (callback.modClass() ? "@Mod 主类" : "@Mod.EventBusSubscriber 类")
                        + "里的实例 @SubscribeEvent 方法：上游不登记、不派发，宿主也不为它实例化声明类");
                continue;
            }
            subscriptions.add(new EventSubscription(
                    kind.key(),
                    // 装载器要的是二进制名（Class.forName 的形态），扫描器给的是内部名——
                    // 这两份视图不换算，回调类就永远「不在制品里」，而症状看起来像模组的问题。
                    callback.className().replace('/', '.'),
                    callback.method(),
                    callback.className() + "#" + callback.method() + callback.descriptor(),
                    callback.priority(),
                    callback.receiveCancelled()));
        }
        // 被 @Mod.EventBusSubscriber 标注、但类里一条 @SubscribeEvent 方法都没有的类：上游这里就是
        // 零个监听器（没有方法可调），没有任何一条订阅会丢，不构成加载器能力缺口。
        // 此前对每个「没有回调方法」的订阅者类都记一条 EVENT_UNMAPPED（理由写着「它的监听器不会被调用」），
        // 连模组自带的示例类（geckolib 的 example.GeckoLibMod，只有注解没有监听方法）都被记成缺口——
        // 缺口只有挂在真有回调方法的情况才有意义；带回调方法的类由上方逐方法循环负责（含无法映射的类型）。
        // 一条自证行：扫到几条回调、其中几条真的成了订阅、几条进了缺口。三个数必须是同一次取出的，
        // 分开取会印出「callbacks=7 subscriptions=0 却说全接上了」这种自相矛盾的行。
        // Fabric 那一栏与 Forge 同一行、同一份 Scan（`fabric-*` 两列），两栏分开取就是两份判据。
        HostJournal.out().println("event declarations mod=" + modId + " scanned=" + subscribers.scannedClasses()
                + " subscribers=" + subscribers.subscriberClasses().size()
                + " callbacks=" + subscribers.callbacks().size()
                + " subscriptions=" + subscriptions.size()
                + " unmapped=" + unmapped.size()
                + " fabric-scanned=" + fabric.scannedClasses()
                + " fabric-subscriptions=" + fabric.result().subscriptions().size()
                + " fabric-unmapped=" + fabric.result().unmapped().size());
        List<EventScanResult> results = new ArrayList<>();
        results.add(new EventScanResult(subscriptions, unmapped, true));
        if (fabric.scanned()) {
            results.add(fabric.result());
        }
        return List.copyOf(results);
    }

    /**
     * 同一批类在客户端声明那一栏的形式：客户端注册点（{@link ClientHookScanner}）与模型资源
     * （{@link ClientModelScanner}）的认不出的部分。
     *
     * <p>与 {@link #eventScansOf} 共用一份类扫描结果：两栏各扫一遍就是两份判据，将来必然对不上。
     * 事件订阅者（{@code @Mod.EventBusSubscriber}）**不在这一栏记**：它们的编码结局在事件面
     * （{@code EVENT_UNMAPPED}，由 {@code ModDeclarations#events()} 带出），侧别与总线要到运行期绑定那条
     * （{@code EventBusSubscribers#sideOf}）才判；这里再记一次就是同一个类两个码（依据见本体里的自证行）。
     *
     * <p><b>包内可见仅供同包用例走产品记录路径</b>（{@code ClientDeclarationsReportTest} 用它验
     * 「第二次扫描不残留第一次条目」）；产品调用点只有 {@link HostRunner} 自己。
     */
    static List<ClientScanResult<ClientRegistration>> clientScansOf(
            String modId,
            EventSubscriberScanner.Scan subscribers,
            ClientHookScanner.Scan hooks,
            ClientModelScanner.Scan models) {
        if (!subscribers.scanned() && !hooks.scanned() && !models.scanned() && models.unmapped().isEmpty()) {
            return List.of();
        }
        List<UnmappedClientDeclaration> unmapped = new ArrayList<>();
        List<ClientRegistration> registrations = new ArrayList<>(hooks.mapped());
        unmapped.addAll(hooks.unmapped());
        unmapped.addAll(models.unmapped());
        if (!subscribers.subscriberClasses().isEmpty()) {
            // 这一格从前给每个 @Mod.EventBusSubscriber 类记一条 CLIENT_UNMAPPED。撤掉它有两条依据：
            // ① 同一个类在事件面已经有结局（产出点 {@link #eventScansOf}）：可映射的 @SubscribeEvent
            //    变成 EventSubscription，不可映射的逐条落 EVENT_UNMAPPED，类里没有可映射回调时再补一条
            //    类级证据——同一个类挂两个不同的码，报表按码聚合会把它数两次；
            // ② 注解里的 bus() 是 MOD 的类挂的是 FML 生命周期总线，不是客户端事件订阅；dist() 只写
            //    DEDICATED_SERVER 的类在客户端也不生效。总线与侧别的判定在运行期绑定那条
            //    （EventBusSubscribers#sideOf / EventDispatch.registerStatic），不在这一栏，这里也给不出更准的结论。
            // 所以这里只留一行自证，说明这些类去哪了，而不是静默少一栏。
            HostJournal.out().println("client subscriber-classes mod=" + modId
                    + " count=" + subscribers.subscriberClasses().size()
                    + "（按事件面记：逐条 @SubscribeEvent → EVENT_UNMAPPED，侧别由注解 dist 决定；"
                    + "这里不重复记 CLIENT_UNMAPPED）");
        }
        // 人话行：**缺省 parent 的模型不再是缺口**——原版把它当 null、属于合法形态，我们已按声明收下。
        // 所以这里从「缺口记录表里数」改成「扫描结果自报」，行尾也从 skipped-no-parent 改成 models-without-parent：
        // 同一件事换了记录方向，读数必须跟着换，否则这一格会永远显示 0 而没人知道为什么。
        if (models.modelsWithoutParent() > 0) {
            HostJournal.out().println("client models mod=" + modId + " models-without-parent=" + models.modelsWithoutParent()
                    + "（这些模型没有父模型：原版把缺省 parent 当 null，是合法形态；加载器已按声明收下，不再记缺口）");
        }
        HostJournal.out().println(clientSummary(modId, subscribers.scannedClasses(),
                subscribers.subscriberClasses().size(), hooks.scannedClasses(), registrations.size(),
                models, unmapped.size()));
        // 同一批对象再记一条进记录表：落盘（unimute-report.json）读的就是它，不重算。
        ClientDeclarationLedger.add(ClientDeclarationsReport.entryOf(
                modId, subscribers.scannedClasses(), subscribers.subscriberClasses().size(),
                hooks.scannedClasses(), registrations.size(), models, unmapped.size()));
        return List.of(new ClientScanResult<ClientRegistration>(registrations, unmapped, true));
    }

    /**
     * 客户端声明的**启动摘要行**（一份，唯一产出点）。闭包可见性（{@code closure=}）与未引用模型数
     * （{@code model-unreferenced=}）必须在这同一行里：只打在日志里的信号，报表读不到，等于不存在。
     */
    static String clientSummary(
            String modId,
            int scannedClasses,
            int subscriberClasses,
            int hookClasses,
            int registrations,
            ClientModelScanner.Scan models,
            int unmapped) {
        return "client declarations mod=" + modId + " scanned=" + scannedClasses
                + " subscriber-classes=" + subscriberClasses
                + " hook-classes=" + hookClasses + " registrations=" + registrations
                + " model-files=" + models.scannedFiles() + " simple-models=" + models.mapped().size()
                + " model-unreferenced="
                + (models.scanned() ? String.valueOf(models.unreferencedModels()) : "N/A(unscanned)")
                + " closure=" + models.closure()
                + " unmapped=" + unmapped;
    }

    /**
     * 把类文件扫描的结果变成适配层的声明：真扫过就交一份 {@link RegistryScanResult}，
     * 其中「认出了但没有执行路径」（规则 {@link RegistryRule#KIND}）与「形如注册、规则表没覆盖」
     * （规则 {@link RegistryRule#CALL_SHAPE}）两种各产一条 {@link UnmappedRegistryCall}，由
     * {@code RegistryBinder} 折成 {@code REGISTRY_UNMAPPED} 缺口——认不出是我们适配面不全，
     * 默认继续加载并留痕，不是拒绝。
     *
     * <p><b>为什么 {@code calls} 是空的</b>：类文件里的注册标识符多数是运行期算出来的
     * （局部变量、构造参数），写成「identifier 已知」就是编造。真正的落地记录来自
     * 运行期的注册桥（{@code RegistryBridge}），扫描只回答「这个制品里有几个注册站点、
     * 我们认出几个」。
     *
     * <p><b>因此 {@code registered} 这一栏今天为什么是 0</b>：绑定点还没有接上，而接上之前它也不许用计划数顶替——
     * 静态面只能交出 {@code planned}（{@link RegistryBridge.Summary#matched()}），运行期那条路（模组真的调我们的
     * {@code register}）跑出多少条才算多少条。判据见 {@link #registryColumns}：两栏永不相加。
     *
     * <p><b>没扫过就不交</b>：交一份 {@code notScanned()} 会被 {@code RegistryBinder} 直接抛，
     * 因为把没扫过当成扫过就是它要阻止的那条假绿。
     */
    /**
     * 注册的两栏——{@code planned}（静态计划里解析出的注册点）与 {@code registered}（运行期真的进了注册表的对象）。
     *
     * <p><b>两栏永不相加、永不互相顶替</b>：它们回答的是两个问题——「我们看见了什么」与「真的发生了什么」。
     * 把计划数写进 {@code registered} 会得到一个看起来成功的数，而模组一个对象都没注册；反过来只印
     * {@code registered} 又会让「计划里有 3 条、运行时 0 条」看起来像「这个模组没声明注册」。这与距离表
     * 分「判定分 / 运行分」是同一条规矩。
     *
     * <p>数字一律从 {@link RegistryBridge.Summary} 取，<b>不在这里重算</b>：同一条链上出现两个算法，
     * 报表迟早会说出两个数，而读者只会相信其中一个。{@code planned} 就是 {@code Summary#matched()}——
     * 它是静态计划里被认出来的注册点，不是「注册成功的条目」。
     */
    private static String registryColumns(RegistryBridge.Summary summary) {
        return "registry planned=" + summary.matched() + " registered="
                + (summary.declarationsWired()
                        ? Integer.toString(summary.landed().size())
                        : RegistryBridge.UNKNOWN)
                + " unmatched=" + summary.unmatched()
                + "（planned=静态计划解析出的注册点；registered=运行期真的进了注册表的对象，两者永不相加）";
    }

    private static List<RegistryScanResult> registryScansOf(String modId, RegistrySiteScanner.Scan sites) {
        if (!sites.scanned()) {
            return List.of();
        }
        List<UnmappedRegistryCall> unmapped = new ArrayList<>();
        for (RegistrySiteScanner.Site site : sites.matched()) {
            // 「这个形态没有缺口理由」不是有意跳过，而是它本来就被覆盖了：用 ifPresent 让这条分支不存在，
            // 而不是「取不到就 continue」（那不是同一种事情，写在一起读的人分不清）。
            site.kind().gapReason().ifPresent(reason -> unmapped.add(new UnmappedRegistryCall(
                    RegistryRule.KIND,
                    RegistryRule.KIND.field(),
                    site.shape(),
                    reason,
                    site.sourceRef())));
        }
        for (String shape : sites.unmatched()) {
            unmapped.add(new UnmappedRegistryCall(
                    RegistryRule.CALL_SHAPE,
                    RegistryRule.CALL_SHAPE.field(),
                    shape,
                    "这个调用形如注册，但加载器的规则表没有覆盖它——"
                            + "是加载器的判据不够，不是模组没有注册",
                    "registry-scan"));
        }
        HostJournal.out().println("registry declarations mod=" + modId + " scanned=" + sites.scannedClasses()
                + " matched=" + sites.matched().size() + " unmapped=" + unmapped.size());
        return List.of(new RegistryScanResult(List.of(), unmapped, true));
    }

    /**
     * 制品 → 声明（只带扫描面）。两条路径共用这一份装配，映射规则因此只有一处。
     *
     * <p>为什么只带扫描面、不带源码级调用列表：类文件里的注册标识符多数是运行期算出来的，静态扫描写成
     * 「identifier 已知」就是编造。扫描结果回答的是「这个制品里有几个注册站点、我们认出几个」。
     *
     * @throws IllegalStateException UMIR 声明的制品没有对应 jar（装配与执行两侧的输入对不上，不静默跳过）
     */
    static Map<String, ModDeclarations> declarationsOf(List<UmIr.Mod> mods, Map<String, Path> jarsByFileName)
            throws IOException {
        // 一次扫描开始：清掉上一轮的客户端读数与 Fabric 订阅登记，再逐件记（与 stdout 摘要行同一批对象）。
        ClientDeclarationLedger.begin();
        FabricRegistrationLedger.begin();
        Map<String, ModDeclarations> declarations = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            // 一件制品可能是嵌套的（{@code 外层.jar!/内层.jar}）：用同一个解析器读它里的类，
            // 不按文件名直接 get——那样每一种合法的 JiJ 制品都查不到。
            java.util.Optional<Map<String, byte[]>> resolved = ArtifactSources
                    .resolve(jarsByFileName, mod.artifact().fileName())
                    .map(ArtifactSources.Source::classes);
            if (resolved.isEmpty()) {
                // 读不到制品是「我们的视野没到」，不是「模组没声明」：三个面各落一条 SOURCE_UNPARSABLE，
                // 让报表能把这两件事分开数（此前这里返回空表，等于把「没看见」印成「没有」）。
                HostJournal.out().println(InjectionWiring.ARTIFACT_UNRESOLVED + " mod=" + mod.mod().id()
                        + " artifact=" + mod.artifact().fileName() + "：读不到制品，三个声明面各记一条 SOURCE_UNPARSABLE");
                declarations.put(mod.mod().id(), unreadableDeclarations(mod.mod().id(), mod.artifact().fileName()));
                continue;
            }
            Map<String, byte[]> classBytes = resolved.get();
            RegistrySiteScanner.Scan sites = RegistrySiteScanner.scan(classBytes);
            EventSubscriberScanner.Scan subscribers = EventSubscriberScanner.scan(classBytes);
            FabricEventScanner.Scan fabric = FabricEventScanner.scan(classBytes);
            FabricRegistrationLedger.addAll(fabric.registrations());
            ClientHookScanner.Scan hooks = ClientHookScanner.scan(classBytes);
            ClientModelScanner.Scan models =
                    ClientModelScanner.scan(jarsByFileName.get(mod.artifact().fileName()));
            declarations.put(mod.mod().id(), new ModDeclarations(
                    registryScansOf(mod.mod().id(), sites),
                    eventScansOf(mod.mod().id(), subscribers, fabric),
                    clientScansOf(mod.mod().id(), subscribers, hooks, models),
                    models.mapped(),
                    sites,
                    ModDeclarations.Source.SCANNED_PARTIAL,
                    subscribers.subscribers()));
        }
        return declarations;
    }

    /**
     * 制品读不出来时的三个声明面：每个面各一条 {@code SOURCE_UNPARSABLE}。
     *
     * <p>为什么不是「空表」：空表与「扫过、里面没有声明」在数据上完全一样，而这两件事的归因正好相反——
     * 前者是我们的视野没到（加载器自己的问题），后者是模组确实没声明（正常）。三族的 {@code SOURCE_UNPARSABLE}
     * 规则码此前在产品里没有任何产出点，这条路径就是它们的真实产出点：制品读不出来时逐族落一条。
     *
     * @param modId    模组标识（进报表的 subject）
     * @param artifact 制品文件名（进声明原文，便于复核是哪一个 jar）
     */
    private static ModDeclarations unreadableDeclarations(String modId, String artifact) {
        String reason = "制品 " + artifact + " 读不出来（没有可解析的类字节），这个面加载器看不见——"
                + "是加载器的视野限制，不是模组没声明";
        RegistryScanResult registry = new RegistryScanResult(
                List.of(),
                List.of(new UnmappedRegistryCall(
                        RegistryRule.SOURCE_UNPARSABLE,
                        RegistryRule.SOURCE_UNPARSABLE.field(),
                        artifact,
                        reason,
                        artifact)),
                true);
        EventScanResult events = new EventScanResult(
                List.of(),
                List.of(new UnmappedEventSubscription(
                        EventRule.SOURCE_UNPARSABLE,
                        EventRule.SOURCE_UNPARSABLE.field(),
                        artifact,
                        reason,
                        artifact)),
                true);
        ClientScanResult<ClientRegistration> client = new ClientScanResult<>(
                List.of(),
                List.of(new UnmappedClientDeclaration(
                        ClientRule.SOURCE_UNPARSABLE,
                        ClientRule.SOURCE_UNPARSABLE.field(),
                        artifact,
                        reason,
                        artifact)),
                true);
        HostJournal.out().println("declarations unreadable mod=" + modId + " artifact=" + artifact
                + " registry=1 events=1 client=1 source=SOURCE_UNPARSABLE");
        return new ModDeclarations(
                List.of(registry),
                List.of(events),
                List.of(client),
                RegistrySiteScanner.Scan.notScanned(),
                ModDeclarations.Source.SCANNED_PARTIAL);
    }

    /**
     * 扫描面上只有一类缺口还留在这里：制品顶层一个类字节都没有（类全在嵌套 jar 里）——那时我们连注册面
     * 都没看到。其余两类（认出了但没有执行路径、形如注册但规则表没覆盖）现在由
     * {@link #registryScansOf} 产成 {@link UnmappedRegistryCall}，再由 {@code RegistryBinder} 折成
     * {@code REGISTRY_UNMAPPED} 缺口：**同一个事实只有一个产出点**，两处各产一次就会在启动摘要里数两遍。
     */
    private static List<Gap> siteGaps(String modId, ModDeclarations declared) {
        RegistrySiteScanner.Scan sites = declared.sites();
        if (sites.scannedSites()) {
            // 「认出来了、但我们没有执行路径」的站点必须逐条点名：摘要里那格 blocked 数就是按这些站点算的，
            // 只报 blocked=1 而不点名，读者拿到的只是「有缺口」四个字，复查的人无从下手——那正是
            // 「静默少做」在报表侧的形态（数字说有债，记录表里找不到是哪一笔）。
            //
            // 声明面已经把这批形态交成 UnmappedRegistryCall 时（SCANNED_PARTIAL 那条路），绑定层会逐条记一次；
            // 这里按（形态, 位置）去重，同一个事实不进两栏。
            java.util.Set<String> alreadyNamed = new java.util.HashSet<>();
            for (RegistryScanResult scan : declared.registry()) {
                for (UnmappedRegistryCall call : scan.unmapped()) {
                    alreadyNamed.add(call.shape() + "@" + call.sourceRef());
                }
            }
            List<Gap> named = new ArrayList<>();
            for (RegistrySiteScanner.Site site : sites.matched()) {
                if (alreadyNamed.contains(site.shape() + "@" + site.sourceRef())) {
                    continue;
                }
                site.kind().gapReason().ifPresent(reason -> named.add(RegistryBridge.gap(
                        CapabilityGapCodes.Code.REGISTRY_UNMAPPED.code(),
                        modId,
                        site.shape() + "（" + site.sourceRef() + "）",
                        "registry-scan",
                        reason)));
            }
            return List.copyOf(named);
        }
        // 「没扫过」有两种来处，必须分开：**声明本来就不是从类字节扫出来的**（源码级声明、L2 读回的
        // 声明面）时，没有扫描面是我们的路径选择，不是「类都在嵌套 jar 里」这个事实。把后者盖到前者头上，
        // 就是给一件正常的制品记一条假缺口——而假缺口按「缺口是债」的口径会把它从通过里扣掉。
        if (declared.source() == ModDeclarations.Source.MOD_DECLARED) {
            return List.of();
        }
        // 顶层一个类字节都没有（fabric-api 这类全在嵌套 jar 里的制品）：这不是「没有注册」，是我们
        // 看不到它的注册面。落 NESTED_JAR_UNSUPPORTED——同一个事实在转换层也用它，语义是「内层声明
        // 进不来」，因此不需要再登记一个新码。
        return List.of(RegistryBridge.gap(
                CapabilityGapCodes.Code.NESTED_JAR_UNSUPPORTED.code(),
                modId,
                "registry-scan",
                "top-level-classes",
                "制品顶层没有类字节（类都在嵌套 jar 里），注册面没有扫到——是加载器的视野限制"));
    }

    /** 注册、事件订阅、客户端钩子三个绑定阶段：任一条失败即整体拒绝，失败逐条带上具体码。 */
    private List<LoadRefusal> bind(
            List<UmIr.Mod> mods,
            Map<String, ModDeclarations> declarations,
            List<String> registered,
            List<String> subscribed,
            List<String> clientHookLines,
            List<Gap> gaps) {
        Map<String, List<RegistryScanResult>> registryScans = new LinkedHashMap<>();
        Map<String, List<EventScanResult>> eventScans = new LinkedHashMap<>();
        Map<String, List<ClientScanResult<ClientRegistration>>> clientScans = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            ModDeclarations declared = declarations.getOrDefault(mod.mod().id(), ModDeclarations.none());
            registryScans.put(mod.mod().id(), declared.registry());
            eventScans.put(mod.mod().id(), declared.events());
            clientScans.put(mod.mod().id(), declared.client());
        }

        List<LoadRefusal> failures = new ArrayList<>();
        RegistryBinder.Applied bound = RegistryBinder.bind(registry, registryScans);
        failures.addAll(asRefusals(bound.failures()));
        gaps.addAll(bound.gaps());
        for (HostRegistry.Registration registration : bound.registered()) {
            registered.add(registration.kind().key() + "|" + registration.identifier() + " <- "
                    + registration.valueClass() + " @" + registration.modId());
        }

        EventBinder.Applied wired = EventBinder.bind(events, eventScans);
        failures.addAll(asRefusals(wired.failures()));
        gaps.addAll(wired.gaps());
        for (HostEvents.Subscription subscription : wired.subscribed()) {
            subscribed.add(subscription.kind().key() + " <- " + subscription.callbackClass() + "#"
                    + subscription.callbackMethod() + " @" + subscription.modId());
        }

        ClientBinder.Applied attached = ClientBinder.bind(clientHooks, clientScans);
        failures.addAll(asRefusals(attached.failures()));
        gaps.addAll(attached.gaps());
        for (ClientHooks.Binding binding : attached.bound()) {
            clientHookLines.add(binding.point() + " <- " + binding.listener() + " @" + binding.modId());
        }
        return failures;
    }

    /**
     * 派发一次规范事件：事件对象是**规范身份在 Forge 侧的那个投影类**的实例，监听器拿到的就是它。
     *
     * <p>两条限制写在这里，因为它们是归因的依据：
     * <ol>
     *   <li>事件类从**模组加载器的父层**按名字取，不在这里直接 {@code new}：宿主类加载器对
     *       {@code net/minecraftforge/**} 是 child-first（独占包），直接 new 得到的是另一份 {@code Class}，
     *       与监听器形参解析到的那一份不是同一个，{@code isInstance} 永远为假——症状是「每次都派发失败」，
     *       而失败理由看起来像模组的形参写错了；</li>
     *   <li>协作对象（服务端实例 / 玩家实例）在这条路径上不存在，构造事件时只能传 {@code null}，
     *       所以这次派发的荷载是**不完整**的：监听器因此抛出的异常按我方缺口记，不记模组缺陷。</li>
     * </ol>
     *
     * @param marker 兜底荷载：事件类取不到时交给监听器的标记串（监听器形参须是 {@code String}）
     */
    private HostEvents.Dispatch dispatch(EventKind kind, String marker) {
        return fire(events, modParentLoader(), kind, marker);
    }

    /**
     * 一次派发的**唯一实现**：实例路径与证据探针共用这一段，探针因此验的是产品代码，不是它的复制品。
     *
     * @param modParent 模组加载器的父层：{@code net/minecraftforge/**} 由它定义，监听器形参解析到的就是那一份
     */
    static HostEvents.Dispatch fire(HostEvents events, ClassLoader modParent, EventKind kind, String marker) {
        String eventClass = FORGE_EVENT_KINDS.entrySet().stream()
                .filter(entry -> entry.getValue() == kind)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
        Object event = eventClass == null ? null : newLifecycleEvent(modParent, eventClass);
        // 事件对象构造不出来时**一个监听器都不调**：标记串或占位对象都不是事件，递过去只会让模组按假前提走。
        // 跳过的事实由 HostRunner 的缺口出口落成 EVENT_DISPATCH_INCOMPLETE 一行（已登记的缺口码），
        // detail 里写明「荷载构造不出：哪一类没有对应事件类 / 哪个类构造时抛了什么」。
        // 一次派发只有一个结局码：同一件事挂两枚码，报表按码聚合时就会把它算成两种结局，
        // 读者分不清「根本没派发」与「派发了但监听器没落地」——那是两个不同的排查方向。
        HostEvents.Dispatch dispatch = event == null
                ? events.skip(kind, "荷载构造不出（" + (eventClass == null ? "这一类没有对应事件类" : eventClass)
                        + "）：本次派发全部跳过，不向监听器递占位对象")
                // 荷载不完整：这条路径上的生命周期事件是用 null 协作对象（没有服务端实例）造出来的，
                // 按 HostEvents#fire 的契约，监听器因此抛出的异常进 incomplete（我方缺口），不记模组缺陷。
                : events.fire(kind, event, false);
        // 派发记录表：三种结局各一个数。只印成功那一半，会让「扫到 7 条、派发 0 条」看起来像没事。
        HostJournal.out().println("event dispatch kind=" + kind.key()
                + " delivered=" + dispatch.delivered().size()
                + " unresolved=" + dispatch.unresolved().size()
                + " incomplete=" + dispatch.incomplete().size()
                + " failed=" + dispatch.failures().size()
                + " payload=" + (event == null ? "skipped-payload-unavailable" : event.getClass().getName()));
        for (HostEvents.Subscription delivered : dispatch.delivered()) {
            // 「事件真的到监听者」的唯一凭据：这一行是调用成功之后写的，不是声明的回声。
            HostJournal.out().println("event delivered " + delivered.kind().key() + " <- "
                    + delivered.callbackClass() + "#" + delivered.callbackMethod() + " @" + delivered.modId());
        }
        return dispatch;
    }

    /** 模组加载器的父层：`net/minecraftforge/**` 由它定义，监听器形参解析到的就是那一份。 */
    private ClassLoader modParentLoader() {
        for (ModClassLoader loader : loaders.values()) {
            return loader.getParent() == null ? loader : loader.getParent();
        }
        return HostRunner.class.getClassLoader();
    }

    /**
     * 按名字在给定加载器里造一个生命周期事件实例（唯一的构造参数是服务端，这里传 {@code null}）。
     *
     * <p>{@code name} 是**内部名**（{@code net/minecraftforge/...}，与扫描器读到的形参描述符同一种写法）；
     * {@link Class#forName} 要的是点分二进制名。这两份视图不换算，查出来永远是 ClassNotFound——
     * 而症状看起来像「我们没有这个事件类」，会把人引到垫片面上去查。
     *
     * @return 事件类取不到或造不出来时 {@code null}，由调用方退回标记串并把荷载标成不完整
     */
    private static Object newLifecycleEvent(ClassLoader parent, String name) {
        String binaryName = name.replace('/', '.');
        try {
            Class<?> type = Class.forName(binaryName, false, parent);
            for (java.lang.reflect.Constructor<?> constructor : type.getConstructors()) {
                if (constructor.getParameterCount() == 1) {
                    return constructor.newInstance(new Object[] {null});
                }
            }
            return null;
        } catch (ReflectiveOperationException | LinkageError absent) {
            return refuseEventPayload(binaryName, absent);
        }
    }

    /**
     * 事件类型取不到时的唯一出口：打一行「为什么取不到」，返回 {@code null} 由调用方记进缺口自证行。
     *
     * <p>取不到事件类型是「我们的视野/垫片面不全」，不是模组的问题，所以不抛——一次派发失败不该把整次加载
     * 打断。但**为什么取不到**必须打出来：「查不到」与「不存在」要能区分，否则下一个人只会看到一句
     * 「事件类取不到」而无从下手。
     *
     * <p>叫 {@code refuse*} 是因为闸门按名字认「提出路」：这一行进的是缺口自证面（调用方把
     * {@code event-payload-unavailable} 记进 {@code Gap}），不是被吞掉。
     */
    private static Object refuseEventPayload(String binaryName, Throwable absent) {
        HostJournal.out().println("event-payload-unavailable class=" + binaryName + " reason="
                + absent.getClass().getName() + ": " + absent.getMessage()
                + "（这一派的荷载退回标记串）");
        return null;
    }

    /** 客户端生命周期一次派发的自证行：三个数同一次取出，分开取就会印出彼此矛盾的行。 */
    private static String clientLifecycleLine(String point, ClientHooks.LifecycleDispatch dispatch) {
        return "client-lifecycle point=" + point
                + " delivered=" + dispatch.delivered().size()
                + " unresolved=" + dispatch.unresolved().size()
                + " failures=" + dispatch.failures().size();
    }

    /** 一次派发：模组缺陷进拒绝列表，接不到监听器的、以及荷载不全时抛异常的进缺口列表（同一条只记一次）。 */
    /**
     * Fabric 竖切：{ SERVER_STARTED} 这一处发火点（与 Forge 那栏同一时刻，不新造判定）。
     *
     * <p>派发形态是「反射读模组类上的事件字段 → 调事件对象的 { invoker()}」：listener 数组与派发语义
     * 都在 fabric-api 里，我们只负责点着那一个对象。点不着的一律单独一行打出来（`skipped` 的原因是
     * 一次性的、最需要被看见的信息，不许只留在对象里）。
     */
    private static void fireFabricServerStarted(Consumer<String> out) {
        FabricEventDispatch.Outcome fabric = FabricEventDispatch.fire(
                FabricRegistrationLedger.snapshot(), EventKind.SERVER_STARTED.key(), HostRunner::resolveModClass);
        out.accept("fabric-dispatched=" + fabric.fired().size()
                + " event=" + EventKind.SERVER_STARTED.key()
                + " candidates=" + FabricRegistrationLedger.snapshot().size());
        if (!fabric.skipped().isEmpty()) {
            out.accept("fabric-dispatch skipped=" + fabric.skipped().size() + " " + fabric.skipped());
        }
    }

    /** 按当前线程的上下文类加载器解析模组类；解析不到时打一行说清是谁，不静默返回 null。 */
    private static Class<?> resolveModClass(String name) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException absent) {
            // 抛出而不是返回 null：上层那一个 catch 会带码记记录表，这里再记一次就是双份。
            throw new IllegalStateException("fabric-dispatch class-absent name=" + name, absent);
        } catch (LinkageError broken) {
            throw new IllegalStateException("fabric-dispatch class-linkage-error name=" + name, broken);
        }
    }

    private static void collect(HostEvents.Dispatch dispatch, List<Gap> gaps, List<LoadRefusal> failures) {
        failures.addAll(asRefusals(dispatch.failures()));
        for (HostEvents.Subscription subscription : dispatch.unresolved()) {
            Gap gap = new Gap(
                    CapabilityGapCodes.Code.EVENT_LISTENER_UNRESOLVED.code(),
                    subscription.modId(),
                    subscription.kind().key() + " <- " + subscription.callbackClass() + "#"
                            + subscription.callbackMethod());
            if (!gaps.contains(gap)) {
                gaps.add(gap);
            }
        }
        for (HostEvents.Incomplete incomplete : dispatch.incomplete()) {
            HostEvents.Subscription subscription = incomplete.subscription();
            Gap gap = new Gap(
                    HostEvents.GAP_DISPATCH_INCOMPLETE,
                    subscription.modId(),
                    subscription.kind().key() + " <- " + subscription.callbackClass() + "#"
                            + subscription.callbackMethod() + "：" + incomplete.detail());
            if (!gaps.contains(gap)) {
                gaps.add(gap);
            }
        }
    }

    private static void collect(List<ClientHooks.Binding> start, List<ClientHooks.Binding> end, List<Gap> gaps) {
        for (List<ClientHooks.Binding> unresolved : List.of(start, end)) {
            for (ClientHooks.Binding binding : unresolved) {
                Gap gap = new Gap(
                        CapabilityGapCodes.Code.CLIENT_HOOK_UNRESOLVED.code(), binding.modId(), binding.point() + " <- " + binding.listener());
                if (!gaps.contains(gap)) {
                    gaps.add(gap);
                }
            }
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("HostRunner 字段不得为空: " + field);
        }
    }

    /** 关闭失败只保留第一条：后续的关闭失败不改变已经做出的执行结论，也不吞掉第一条。 */
    private static IOException refuseClose(IOException first, IOException failure) {
        return first == null ? failure : first;
    }

    private static List<LoadRefusal> asRefusals(List<HostFailure> failures) {
        List<LoadRefusal> refusals = new ArrayList<>();
        for (HostFailure failure : failures) {
            refusals.add(failure.asRefusal());
        }
        return refusals;
    }

    private static Outcome refused(
            List<LoadRefusal> failures,
            List<String> registered,
            List<String> subscribed,
            List<String> clientHookLines,
            List<Gap> gaps,
            RegistryBridge.Summary registry,
            Set<String> countUnmeasured) {
        return new Outcome.Refused(
                List.copyOf(failures),
                new Report(
                        List.of(), registered, subscribed, clientHookLines, gaps, 0, registry,
                        countUnmeasured, countUnmeasured, countUnmeasured));
    }

    /** 这批声明里，哪些模组的三个计数是「没量过」。装配点写 {@code NOT_WIRED} 的都在这里，逐条可查。 */
    private static Set<String> unmeasured(Map<String, ModDeclarations> declarations) {
        Set<String> unmeasured = new LinkedHashSet<>();
        for (Map.Entry<String, ModDeclarations> declared : declarations.entrySet()) {
            if (!declared.getValue().countsMeasured()) {
                unmeasured.add(declared.getKey());
            }
        }
        return Set.copyOf(unmeasured);
    }

    /**
     * 模组处理顺序：modId 字典序（升序）。
     *
     * <p>登记、入口点延迟执行、内核三条路必须用同一份顺序，否则同一批模组在两条路上得到不同的先后，
     * 而「同一输入两次运行结果逐字节相同」就是靠这个成立的。三条路各写一遍排序，就是三份规格。
     */
    static List<UmIr.Mod> byModId(List<UmIr.Mod> mods) {
        List<UmIr.Mod> sorted = new ArrayList<>(mods);
        sorted.sort(Comparator.comparing(mod -> mod.mod().id()));
        return sorted;
    }

    /** 入口点执行顺序：插槽序 → 类名 → 方法名，与 umir 转换器排序一致。 */
    static List<UmIr.Entrypoint> orderedEntrypoints(UmIr.Mod mod) {
        List<UmIr.Entrypoint> entrypoints = new ArrayList<>(mod.entrypoints());
        entrypoints.sort(Comparator.comparingInt(
                        (UmIr.Entrypoint entrypoint) -> EXECUTION_SLOTS.indexOf(entrypoint.slot()))
                .thenComparing(UmIr.Entrypoint::className)
                .thenComparing(UmIr.Entrypoint::methodName)
                .thenComparing(UmIr.Entrypoint::descriptor));
        return entrypoints;
    }

    @Override
    public void close() throws IOException {
        // 无头客户端锚点只属于这一次运行：静态单例写回安装前的值，不让合成实例漏给下一次运行/测试。
        HeadlessClientAnchor.reset();
        // 登记簿只属于这一次加载：入口点已在本次相位触发过，下一次加载不能读到上一次的登记项。
        PendingEntrypoints.reset();
        HostBridge.reset();
        RegistryBridge.reset();
        FabricModIndex.reset();
        // 容器身份与上面四个同属「一次加载」：装载开始时清一次（openModLoaders），结束时再清一次，
        // 于是同一 JVM 里同 id 装载两次不会撞「元数据已经声明过了」；两处调的是同一个函数，不各写一份。
        // 必须经 hostView 清宿主那一份表：清应用副本等于没清（模组下一次仍撞「已经声明过了」）。
        HostShimAccess.resetForgeContainers(hostView);
        IOException first = null;
        for (ModClassLoader loader : loaders.values()) {
            try {
                loader.close();
            } catch (IOException failure) {
                first = refuseClose(first, failure);
            }
        }
        loaders.clear();
        if (first != null) {
            throw first;
        }
    }
}
