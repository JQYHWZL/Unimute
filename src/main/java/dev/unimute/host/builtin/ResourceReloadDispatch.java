package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

import dev.unimute.adapt.client.ClientHook;
import dev.unimute.host.ClientHooks;
import dev.unimute.host.HostBridge;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端资源重载的产品派发点：{@link ResourceReloadHook} 每次重载调这里一次，这里调宿主真正装上的钩子表。
 *
 * <p><b>为什么需要它</b>：{@code ClientHook.RESOURCE_RELOAD} 一直是「登记得住、扫描器认得、永远不被调用」
 * ——{@code ClientHooks} 里只有 {@code fireTick}，全仓没有一个资源重载派发点，于是模组的重载器
 * 既不生效也不留缺口行（G-31）。派发点落在原版重载管线入口
 * {@code ReloadableResourceManager#createReload}（intermediary {@code class_3304#method_18232}）的头上：
 * 那是**每一次**重载的入口，初次装载与 F3+T 都走它。
 *
 * <p><b>并入重载列表</b>：同一个入口在派发之前先把 {@link ReloadListeners} 里登记的重载监听器并进
 * {@code createReload} 的监听器列表（那是原版这次真的会逐个准备的列表）。并进去的是**一个** fanout，
 * 由 {@link ReloadListenerFanout} 按上游签名转发给每条监听器，所以我们自己不再调它们第二遍。
 * 自证行的 {@code listeners=}（登记了几条）与 {@code merged=}（并进去几个）把「没模组登记」与
 * 「登记了没并进去」分成两个值。
 *
 * <p><b>只说做了的事</b>：这一行写的是「重载开始时我们把模组登记的重载器调了几条」，**不是**
 * 「模组的资源被并进了原版重载结果」。后者要等垫片把监听器接进 reload 列表（
 * {@code ResourceManagerHelperImpl#registerReloadListener} 今天按缺口码拒绝），两件事不许混成一句话。
 *
 * <p><b>自证行</b>：每次重载打一行 {@code resource-reload …}，把装了几条、调到几条、没接上几条、
 * 抛了几条写在同一行上。重载是低频事件（一个会话通常个位数），不节流——节流它等于让「这次没派发」与
 * 「这次派发了但没打」在日志上长得一样。
 */
public final class ResourceReloadDispatch {

    /** 派发锚点：与 {@code ClientHook.RESOURCE_RELOAD.points()} 同一套常量，不另写一份。 */
    static final String POINT = ClientHook.RESOURCE_RELOAD.points().get(0);

    /**
     * 派发点所在的原版锚点（{@code ReloadableResourceManager#createReload}）。
     *
     * <p>这是**摘要行里唯一可 grep 到的接线证据**：判据是「派发行存在」，不是「重载能用」。
     */
    static final String ANCHOR = "net.minecraft.class_3304#method_18232";

    private static final AtomicLong DISPATCHES = new AtomicLong();

    private ResourceReloadDispatch() {
    }

    /**
     * 一次重载开始：把模组登记的重载器全部调一遍，并打一行自证。
     *
     * <p>参数收 {@code Object} 而不是 {@code class_3300}：注入处理器由引擎按 public 成员解析，
     * 而那个解析面看不到 {@code net.minecraft}；上下文对象原样交给监听器（上游语义就是它）。
     */
    public static void begin(Object resourceManager, List<?> reloadListeners, java.util.Optional<Object> fanout) {
        ReloadListeners.Merge merge = mergeInto(reloadListeners, fanout);
        ClientHooks.ReloadDispatch dispatched = HostBridge.fireResourceReload(resourceManager);
        long dispatchNumber = DISPATCHES.incrementAndGet();
        HostJournal.out().println(line(dispatched, dispatchNumber, merge));
        for (dev.unimute.host.HostFailure failure : dispatched.failures()) {
            HostJournal.out().println("resource-reload failure code=" + failure.code() + " detail=" + failure.detail());
        }
    }

    /**
     * 把登记的重载监听器并进本次重载的监听器列表。
     *
     * <p>列表不可写是**加载器侧**的接线问题（上游给的是一张不可变表），必须带码记录：那一次模组加的资源
     * 不会被加载，而「没有模组登记」在结果上一样、原因完全不同，两件事不许在日志里长得一样。
     */
    private static ReloadListeners.Merge mergeInto(List<?> reloadListeners, java.util.Optional<Object> fanout) {
        try {
            return ReloadListeners.addTo(reloadListeners, fanout);
        } catch (UnsupportedOperationException immutable) {
            return ReloadListeners.refuseImmutable(
                    reloadListeners.getClass().getName() + "(" + immutable.getMessage() + ")", reloadListeners);
        }
    }

    /**
     * 自证行的唯一形态：装了几条、调到几条、没接上几条、抛了几条，以及本次并进了几个监听器。
     *
     * <p>{@code hooks=0} 是结论而不是缺省：它说明本次加载没有任何模组登记资源重载器，
     * 这条线因此没有可派发的对象——与「派发点没接上」在数据里是两个值。
     * {@code listeners=0} 同理：没有模组登记重载监听器，与「登记了没并进去」是两个值。
     */
    private static String line(ClientHooks.ReloadDispatch dispatched, long dispatchNumber, ReloadListeners.Merge merge) {
        // kind=client 是这一行的身份：服务端数据重载那条线（G-37）将来会打 kind=server，两条不许并成一个数。
        return "resource-reload kind=client point=" + POINT
                + " dispatched=" + dispatched.delivered().size()
                + " hooks=" + HostBridge.clientHookCount()
                + " unresolved=" + dispatched.unresolved().size()
                + " failures=" + dispatched.failures().size()
                + " listeners=" + merge.registered()
                + " merged=" + merge.inserted()
                + " n=" + dispatchNumber;
    }

    /**
     * 启动摘要里的那一行：派发点接在哪、本次已经派发过几次。
     *
     * <p>{@code dispatches=0} 在「只做判决、不启动游戏」的那条路上是事实（这次运行没有重载），
     * 在游戏里重载过一次之后就会 ≥1。**只印这个计数，不印「已生效」**：生效要以真调用为准。
     */
    public static String summaryLine() {
        boolean wired = dev.unimute.host.InjectionWiring.hostsBuiltinHook(ResourceReloadHook.class.getName());
        return "client-hook resource-reload point=" + POINT
                + " anchor=" + ANCHOR
                + " dispatch=" + (wired ? "wired" : "unwired")
                + " dispatches=" + DISPATCHES.get()
                + " listeners=" + ReloadListeners.size();
    }

    /**
     * 丢掉派发计数（下一次重载从 1 重新数）。
     *
     * <p>调用点是 {@code HostBridge.reset()}——一次运行结束时清掉钩子表的同一刻。不清的后果很具体：
     * 同一进程里第二次启动的摘要会带着上一次的 {@code dispatches}，读的人会以为这次已经派发过。
     */
    public static void resetEvidence() {
        DISPATCHES.set(0);
    }
}
