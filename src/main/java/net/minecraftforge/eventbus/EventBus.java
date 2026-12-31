package net.minecraftforge.eventbus;

import dev.unimute.failure.HostCodes;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.GenericEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.IEventBusInvokeDispatcher;
import net.minecraftforge.eventbus.api.IEventExceptionHandler;
import net.minecraftforge.eventbus.api.IEventListener;

/**
 * 显式的 Forge 事件总线对象（对标 Forge 1.20.1 / eventbus-6.2.33 的
 * {@code net.minecraftforge.eventbus.EventBus}）。
 *
 * <p><b>上游版本与形状</b>：{@code javap -p -s -cp eventbus-6.2.33.jar}——
 * {@code public class EventBus implements IEventExceptionHandler, IEventBus}，公开面就是
 * {@code register}/{@code unregister}/{@code post}×2、{@code addListener}×4、{@code addGenericListener}×4、
 * {@code handleException}、{@code start}/{@code shutdown}，外加构造器 {@code (BusBuilderImpl)}。
 *
 * <h2>我们怎么做：转发，不另立一套</h2>
 *
 * <p><b>不在这里再存一份订阅表，也不在这里重排优先级</b>。派发机只有一个：
 * {@code dev.unimute.host.EventDispatch}（{@code register}/{@code post}/{@code subscribers}），
 * {@code FMLJavaModLoadingContext.get().getModEventBus()} 与 {@code MinecraftForge.EVENT_BUS} 拿到的也都是它。
 * 若本类再写一份优先级数组，模组的 {@code @SubscribeEvent(priority = …)} 就会在两条路上给出不同顺序——
 * 而这种错只在特定监听器组合下才现形，日志里什么都没有。
 *
 * <p>所以 {@link #register}/{@link #unregister}/{@link #post} 与全部 {@code addListener}/
 * {@code addGenericListener} 一律<b>转发</b>到同一台派发机（{@code ForgeEventBus.INSTANCE}）。
 * {@code Consumer} 形态的事件类型仍由派发机探测（lambda 的合成方法形参 / 匿名类泛型父接口），
 * 探不出来就按能力缺口进台账——这条语义与本类无关，是那台派发机自己的事。
 *
 * <h2>如实反映「我们没有的语义」</h2>
 *
 * <ul>
 *   <li>{@code start()} / {@code shutdown()}：上游用来开关这条总线的接受状态。我们的派发机没有「关掉接受」
 *       这个概念（{@code shutdown} 之后上游 {@code register} 会抛），所以这两个方法是<b>空实现</b>——
 *       但我们不假装它生效：方法 javadoc 与类注释都写明「本宿主没有这个状态」。
 *       这一条<b>不抛</b>：{@code start/shutdown} 在 FML 的正常生命周期里会被调，抛出去会让整条启动链挂掉，
 *       而它本来没有任何可观测后果。</li>
 *   <li>异常处理：{@link #handleException} 打印带监听器下标与类名的行，再交回派发机决定
 *       （上游同样是把「哪一档监听器抛的」报出来，不让一个监听器把整条派发链打断）。</li>
 * </ul>
 *
 * <p><b>没声明</b>：上游构造器 {@code (BusBuilderImpl)}。那个类型是 bus 的构建器实现，我们没有对应实体；
 * 模组几乎不直接 {@code new EventBus(...)}（它们拿 {@code MinecraftForge.EVENT_BUS} 或 modEventBus），
 * 声明一个假构造器只会诱使调用方走到一条我们不支持的路径上。这里提供的是无参构造器（上游私有），
 * 只为让「需要一个独立 bus 实例」的路径能跑起来——它指向的仍是同一台派发机。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class EventBus implements IEventExceptionHandler, IEventBus {

    /** 上游 {@code private static final AtomicInteger maxID = new AtomicInteger();}（初值 0），给每条总线分配 id。 */
    private static final java.util.concurrent.atomic.AtomicInteger maxID = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * 上游 {@code private final int busID = maxID.getAndIncrement();}（eventbus-6.2.33.jar 反汇编核对）。
     *
     * <p>模组库会按上游字段名反射读这个字段识别总线身份——实证：Create 内嵌 Registrate 的
     * {@code com.tterrag.registrate.util.OneTimeEventReceiver.<clinit>} 调
     * {@code ObfuscationReflectionHelper.findField(EventBus.class, "busID")} 后做
     * {@code MethodHandles.lookup().unreflectGetter(field)}，且只 catch 了 {@code IllegalAccessException}
     * （unreflectGetter 对非 public 字段抛该异常时，调用方按既有降级分支把反射句柄置 null 并继续运行）。
     * 缺少这个字段时 findField 抛的是 RuntimeException 系的 {@code UnableToFindFieldException}，
     * 不在调用方的 catch 范围内，直接炸穿 {@code OneTimeEventReceiver.<clinit>}。
     */
    private final int busID = maxID.getAndIncrement();

    /** 转发目标：全进程唯一那台派发机。 */
    private final IEventBus delegate;

    /**
     * 上游语义：{@code new EventBus()} 是**一条全新的空总线**，与游戏总线无关。
     *
     * <p>此前这里绑到游戏总线上，理由是「注册在 A、投递在 B 会错位」——但那个理由把上下游弄反了：
     * 库模组 {@code new EventBus()} 是为了做**自己的内部派发**，绑到游戏总线会让游戏每 tick 的事件灌进它，
     * 而它对自己的 {@code unregister} 会摘掉游戏总线上别人的监听（见 {@code ForgeBusBridge#removeListener}）。
     * 现在给一条独立总线（{@code ForgeEventBus#independentBus()}）：两条总线互不投递，注销也只作用于自己。
     *
     * <p>要拿游戏总线仍然走 {@code MinecraftForge.EVENT_BUS}；{@code forInstance(...)} 那条入口也照旧。
     */
    /** 上游 {@code EventBus(BusBuilderImpl)}：本类仍是转发到宿主独立总线的门面。 */
    public EventBus(BusBuilderImpl busBuilder) {
        this.delegate = dev.unimute.host.shims.ForgeEventBus.independentBus();
    }

    public EventBus() {
        record Key(String name, Class<?>[] args) {
        }
        Objects.requireNonNull(new Key("eventbus", new Class<?>[0]));
        this.delegate = dev.unimute.host.shims.ForgeEventBus.independentBus();
    }

    @Override
    public void register(Object target) {
        delegate.register(target);
    }

    @Override
    public void unregister(Object target) {
        delegate.unregister(target);
    }

    @Override
    public <T extends Event> void addListener(Consumer<T> listener) {
        delegate.addListener(listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> listener) {
        delegate.addListener(priority, listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Consumer<T> listener) {
        delegate.addListener(priority, receiveCancelled, listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Class<T> eventType,
            Consumer<T> listener) {
        delegate.addListener(priority, receiveCancelled, eventType, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
            Consumer<T> listener) {
        delegate.addGenericListener(genericClassFilter, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
            EventPriority priority, Consumer<T> listener) {
        delegate.addGenericListener(genericClassFilter, priority, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
            EventPriority priority, boolean receiveCancelled, Consumer<T> listener) {
        delegate.addGenericListener(genericClassFilter, priority, receiveCancelled, listener);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
            EventPriority priority, boolean receiveCancelled, Class<T> eventType, Consumer<T> listener) {
        delegate.addGenericListener(genericClassFilter, priority, receiveCancelled, eventType, listener);
    }

    @Override
    public boolean post(Event event) {
        return delegate.post(event);
    }

    @Override
    public boolean post(Event event, IEventBusInvokeDispatcher dispatcher) {
        return delegate.post(event, dispatcher);
    }

    /** 本宿主没有「关掉接受」这个状态：空实现，且写明（见类注释）。 */
    @Override
    public void start() {
    }

    /** 同 {@link #start()}：空实现。上游 {@code shutdown} 之后 {@code register} 会抛，我们没有那个状态。 */
    @Override
    public void shutdown() {
    }

    /**
     * 某个监听器在派发中抛了异常。
     *
     * <p>先按「哪一档、哪个监听器」打一行，再交回派发机——上游同样不在这里吞掉异常，
     * 而是让调用方按自己的策略处理（{@code EventBus} 默认就是把它转成 {@code RuntimeException} 抛出）。
     */
    @Override
    public void handleException(IEventBus bus, Event event, IEventListener[] listeners, int index,
            Throwable throwable) {
        IEventListener failed = index >= 0 && index < listeners.length ? listeners[index] : null;
        System.out.println(HostCodes.EVENT_LISTENER_THREW + " index=" + index
                + " listener=" + (failed == null ? "<unknown>" : failed.getClass().getName())
                + " event=" + event.getClass().getName()
                + " error=" + throwable.getClass().getName() + ": " + throwable.getMessage());
        throw new RuntimeException(throwable);
    }
}
