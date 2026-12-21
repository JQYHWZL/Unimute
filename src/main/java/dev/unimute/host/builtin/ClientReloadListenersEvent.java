package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

import dev.unimute.failure.HostCodes;
import dev.unimute.host.HostBridge;
import dev.unimute.host.RegistryBridge;

/**
 * 客户端重载监听器的<b>登记入口</b>：第一次重载时投一次 {@code RegisterClientReloadListenersEvent}，且只投一次。
 *
 * <h2>为什么投递点在这里</h2>
 *
 * <p>上游在客户端 setup 阶段投这个事件，模组响应它把重载监听器交出来。我们没有独立的一步「客户端 setup」，
 * 而客户端资源管理器第一次真正可用是 {@code ReloadableResourceManager#createReload} 的入口。
 * 投在第一次重载的 {@code HEAD} 上，投完立刻把登记到的监听器并进<b>同一次</b>重载的列表——
 * 与上游「setup 登记、首次重载生效」等价，不需要第二次重载才生效。
 *
 * <h2>为什么先置位再投</h2>
 *
 * <p>投递会跑模组的事件处理器。若它失败后不置位，每次重载都会再跑一遍并再失败一遍：日志每秒都在说同一句话，
 * 而玩家看到的是一次接一次的重载。置位后再失败就只留那一行缺口与那一行日志。
 */
public final class ClientReloadListenersEvent {

    /** 一次运行里只投一次（上游同样只在客户端 setup 投一次）。 */
    private static boolean fired;

    private ClientReloadListenersEvent() {
    }

    /**
     * 投递一次（已经投过就什么都不做）。
     *
     * @param resourceManager 本次重载的资源管理器；它就是要放进事件构造器的那一个
     */
    public static void fireOnce(Object resourceManager) {
        if (!fired) {
            fired = true;
            try {
                HostJournal.out().println(RegistryBridge.postClientReloadListeners(resourceManager));
            } catch (RuntimeException unavailable) {
                HostBridge.recordGap(
                        HostCodes.CLIENT_HOOK_FAILED,
                        "client-reload-listeners",
                        "RegisterClientReloadListenersEvent 没能投递（" + unavailable.getMessage()
                                + "）：本次没有任何模组登记上资源重载监听器。这是加载器侧接线问题，不是模组的问题",
                        HostBridge.ATTRIBUTION_OURS);
                HostJournal.out().println("reload-listeners event=unavailable reason=" + unavailable.getMessage());
            }
        }
    }

    /** 丢掉「已投过」标记（一次运行结束时清掉，与钩子表同一刻）。 */
    public static void reset() {
        fired = false;
    }
}
