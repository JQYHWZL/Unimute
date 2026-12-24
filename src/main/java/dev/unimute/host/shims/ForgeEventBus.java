package dev.unimute.host.shims;

import dev.unimute.host.EventDispatch;
import dev.unimute.host.ForgeBusBridge;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.GenericEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.IEventBusInvokeDispatcher;

/**
 * Forge 事件总线的实现：**一条游戏总线 + 每模组一条 mod 总线**，不是一个全局单例。
 *
 * <h2>上游形状（这是本条最重要的事实）</h2>
 *
 * <p>Forge 1.20.1 里有两条互不投递的总线：
 *
 * <ul>
 *   <li>{@code MinecraftForge.EVENT_BUS}——<b>一条</b>游戏事件总线（tick、渲染、玩家交互、方块、实体）；</li>
 *   <li>{@code FMLJavaModLoadingContext.get().getModEventBus()}——<b>每个模组一条</b>（construct、
 *       {@code FMLCommonSetupEvent}、IMC 收发）。注册到 A 模组 mod bus 上的监听器，B 模组的 mod bus 事件
 *       永远不会派给它，游戏总线的事件也永远不会派给它。</li>
 * </ul>
 *
 * <p>此前本类只有一个 {@code INSTANCE}，两条总线拿到的是同一个对象：注释写着「两个不同的总线」，
 * 代码返回同一份订阅表——**注释与行为相反**。2026-12-20 主导者按「基础语义错误」派了这条修正。
 *
 * <h2>我们怎么做到「每模组一条」</h2>
 *
 * <p>上游的 mod bus 是每模组一个对象，由 FML 在装载该模组时创建。我们没有 FML，但每个模组自己的入口点
 * 执行期间，宿主线程上下文里带着它自己的 id（{@code HostBridge.currentMod()}）。
 * 因此 {@link #modBus} 在这个上下文里返回<b>按 id 缓存</b>的那一份实例：同一个模组在整个生命周期里
 * 拿到同一个对象（模组常见写法是构造器里存下来、之后再 register），不同模组拿到不同对象。
 *
 * <p><b>上下文里没有模组 id 时</b>（宿主自己的代码、或集成方在模组之外登记）返回那条「无归属」的 mod 总线，
 * 它的 {@code owner} 是空串：它收不到任何按模组投递的事件，条数由
 * {@code EventDispatch#ownerless()} 在启动摘要里报出来——**不静默**。
 *
 * <h2>派发</h2>
 *
 * <p>登记与派发都还在同一台派发机（{@link EventDispatch}）里，但每条登记项带着「登记在哪条总线上」这个事实，
 * 派发时按它过滤：{@code post(Event)} 只投游戏总线，{@code postModBus(modId, …)} 只投那个模组的 mod 总线。
 * 所以「两张表」是语义上的两张，物理上仍是一份登记表——避免两份表之间漂移，而漂移正是
 * 「模组的 setup 在别的加载器上跑、在我们这里不跑」这类问题的来源。
 */
public final class ForgeEventBus implements IEventBus {

    /** 游戏事件总线（上游 {@code MinecraftForge.EVENT_BUS}）。全进程只有这一条。 */
    private static final IEventBus GAME = new ForgeEventBus(EventDispatch.BUS_FORGE, "");

    /** 每模组一条 mod 总线：按模组 id 缓存，同一模组整个生命周期拿到同一个对象。 */
    private static final Map<String, IEventBus> MOD_BUSES = new ConcurrentHashMap<>();

    /** 没有模组上下文时用的那条：owner 为空串，收不到按模组投递的事件（条数进 ownerless）。 */
    private static final IEventBus OWNERLESS_MOD_BUS = new ForgeEventBus(EventDispatch.BUS_MOD, "");

    /** 独立总线的序号：同一个进程里每条 {@code new EventBus()} 都有一份自己的身份。 */
    private static final java.util.concurrent.atomic.AtomicLong INDEPENDENT = new java.util.concurrent.atomic.AtomicLong();

    private final String bus;

    private final String modId;

    private ForgeEventBus(String bus, String modId) {
        this.bus = bus;
        this.modId = modId;
    }

    /**
     * 一条**独立空总线**：{@code new EventBus()} 拿到的就是它。
     *
     * <p>上游 {@code new EventBus()} 是「一条全新的、什么监听都没有的总线」——库模组拿它做内部派发，
     * 与游戏总线毫不相干。我们此前把它绑到游戏总线上：于是游戏每 tick 的事件灌进模组的内部总线，
     * 而模组对它的 {@code unregister} 会摘掉游戏总线上别人的监听。两条都不是「少个功能」，
     * 是**改坏别人的语义**。
     *
     * <p>落法：{@code BUS_MOD} 这一档与游戏总线**互不投递**（见 {@code EventDispatch} 的类注释），
     * owner 用一个不可能来自模组的名字（{@code @independent:n}），所以既不会被按模组投递命中，
     * 也不会与任何模组的 mod 总线共用实例。
     */
    public static IEventBus independentBus() {
        return new ForgeEventBus(EventDispatch.BUS_MOD, "@independent:" + INDEPENDENT.incrementAndGet());
    }

    /** 游戏事件总线（{@code MinecraftForge.EVENT_BUS} 用的就是它）。 */
    public static IEventBus forgeBus() {
        return GAME;
    }

    /**
     * 某个模组的 mod 总线。
     *
     * @param modId 模组 id；{@code null} 或空串表示「当前没有模组上下文」，返回无归属那条（不抛：
     *              宿主自己的代码也会取它，而「谁登记在什么上下文里」由 owner 表达，不靠异常表达）
     */
    public static IEventBus modBus(String modId) {
        if (modId == null || modId.isBlank()) {
            return OWNERLESS_MOD_BUS;
        }
        // computeIfAbsent：同一个模组并发取总线时只造一个对象；两个对象各自登记会让同一模组的监听器
        // 分家，而症状是「模组的一部分回调跑、另一部分不跑」。
        IEventBus created = MOD_BUSES.computeIfAbsent(modId, id -> new ForgeEventBus(EventDispatch.BUS_MOD, id));
        return created;
    }

    /** 一次性清空（一次加载开始前；与 {@code ForgeBusBridge#reset} 同步调用）。 */
    public static void resetBuses() {
        MOD_BUSES.clear();
    }

    @Override
    public void register(Object target) {
        ForgeBusBridge.addListener(target, bus);
    }

    @Override
    public void unregister(Object target) {
        // 只摘**这条总线**上的登记：上游的 unregister 是本总线的事，跨总线摘会把别人的监听一起摘掉
        // （独立总线那个场景：模组对自己内部总线 unregister，结果游戏总线上的同对象登记也没了）。
        ForgeBusBridge.removeListener(target, bus);
    }

    @Override
    public <T extends Event> void addListener(Consumer<T> listener) {
        ForgeBusBridge.addListenerConsumer(listener, EventPriority.NORMAL.name(), bus);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> listener) {
        ForgeBusBridge.addListener(priority.name(), listener, bus);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Consumer<T> listener) {
        ForgeBusBridge.addListener("consumer@" + priority + cancelPolicy(receiveCancelled), listener, bus);
    }

    @Override
    public <T extends Event> void addListener(
            EventPriority priority, boolean receiveCancelled, Class<T> eventType, Consumer<T> listener) {
        ForgeBusBridge.addListener("consumer@" + priority + cancelPolicy(receiveCancelled)
                + " type=" + eventType.getName(), listener, bus);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(
            Class<F> genericClassFilter, Consumer<T> listener) {
        addGenericListener(genericClassFilter, EventPriority.NORMAL, false, null, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(
            Class<F> genericClassFilter, EventPriority priority, Consumer<T> listener) {
        addGenericListener(genericClassFilter, priority, false, null, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(
            Class<F> genericClassFilter, EventPriority priority, boolean receiveCancelled, Consumer<T> listener) {
        addGenericListener(genericClassFilter, priority, receiveCancelled, null, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(
            Class<F> genericClassFilter, EventPriority priority, boolean receiveCancelled, Class<T> eventType,
            Consumer<T> listener) {
        // 四件事实分开传（泛型过滤类、优先级、receiveCancelled、显式事件类型），不拼成给人看的字符串：
        // 拼进字符串之后派发机只能反解析，而反解析的默认值就是「过滤类丢了、优先级回落 NORMAL」。
        ForgeBusBridge.addGenericListener(listener, priority.name(), receiveCancelled,
                genericClassFilter.getName(), eventType == null ? null : eventType.getName(), bus);
    }

    @Override
    public boolean post(Event event) {
        // 在 mod 总线上 post 的是「这个模组自己的」事件：只投给它自己那条总线上的监听器。
        // 上游同样如此——{@code getModEventBus().post(...)} 不会打到游戏总线上去。
        if (EventDispatch.BUS_MOD.equals(bus)) {
            return EventDispatch.postModBus(modId.isEmpty() ? "" : modId, event);
        }
        return EventDispatch.post(event);
    }

    @Override
    public boolean post(Event event, IEventBusInvokeDispatcher dispatcher) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "带调度器的 post(Event, IEventBusInvokeDispatcher) 未实现：上游按调用方给的调度器逐条包装调用，"
                        + "而加载器的派发机持有的是反射方法与 Consumer，不是 IEventListener 实例。"
                        + "忽略传入的调度器去派发会让调用方的包装逻辑静默失效，所以这里明确拒绝："
                        + "post(" + event + ", " + dispatcher + ")");
    }

    /** 空实现：我们没有派发线程与事件队列，没有可启的东西。 */
    @Override
    public void start() {}

    /** 空实现：同上，没有可停的东西。 */
    @Override
    public void shutdown() {}

    /** 这条总线是游戏总线还是某模组的 mod 总线（记录表与自证行用）。 */
    public String busName() {
        return bus + (modId.isEmpty() ? "" : ":" + modId);
    }

    private static String cancelPolicy(boolean receiveCancelled) {
        return receiveCancelled ? "+cancelled" : "";
    }
}
