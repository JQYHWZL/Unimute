package dev.unimute.boot;

/**
 * 无头宿主**真能触发**的客户端生命周期事件面锚点（{@code ClientLifecycleEvents} 的三档）。
 *
 * <p>为什么这三档与其它客户端面不同：上游 Fabric API 在客户端进程里有明确的触发时刻——
 * {@code CLIENT_STARTING} 在客户端初始化开始、{@code CLIENT_STARTED} 在客户端启动完成、
 * {@code CLIENT_STOPPING} 在客户端关闭时。无头宿主（{@code ClientHooks.headless()=true}）同样有
 * 「初始化 → 入口点执行 → tick → 收尾」这条相位序列，所以这三档<b>可以按上游语义真的触发</b>，
 * 不需要屏幕、视窗、渲染循环或网络连接。它们因此走 {@code ClientHook.LIFECYCLE} 真派发，
 * 而不是像渲染/网络/屏幕那几族按「无头不触发」核销。
 *
 * <p>派发出口是 {@code dev.unimute.host.ClientHooks#fireLifecycle(String, Object)}；锚点常量的
 * 唯一出处仍是本类，{@code ClientHook.LIFECYCLE} 的 points 直接引用这里，不另抄一份字符串。
 */
public final class ClientEventAnchors {

    private ClientEventAnchors() {}

    /** 客户端初始化开始（上游在客户端构造/初始化阶段触发；宿主在入口点执行之前触发）。 */
    public static final String CLIENT_STARTING = "CLIENT_STARTING";

    /** 客户端启动完成（上游在客户端资源加载/初始化收尾时触发；宿主在入口点执行并落地之后触发）。 */
    public static final String CLIENT_STARTED = "CLIENT_STARTED";

    /** 客户端正在关闭（上游在客户端 stop/close 时触发；宿主在本次运行收尾时触发）。 */
    public static final String CLIENT_STOPPING = "CLIENT_STOPPING";

    /** 事件容器类（Fabric API 的客户端生命周期事件持有者）：三个静态字段名即上面的锚点常量。 */
    public static final String CLIENT_LIFECYCLE_EVENTS_CLASS =
            "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents";

    /** 宿主派发出口：{@code ClientHooks#fireLifecycle(String, Object)}。 */
    public static final String FIRE_METHOD = "fireLifecycle";
}
