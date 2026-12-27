package net.neoforged.neoforge.server;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.server.ServerLifecycleHooks}。
 *
 * <p>本类承载注入点面引用的 8 个成员，当前实现维护 {@code currentServer} 与停止闩 {@code exitLatch} 并派发对应
 * 生命周期事件（{@code handleExit} 直接调用 {@code System.exit}）。上游同方法里的宿主设施副作用
 * （{@code LogicalSidedProvider.setServer}、{@code ConfigTracker} 配置装卸、{@code runModifiers}、
 * {@code LogicalSidedProvider} 清理等）属 1.20.1 自研桥接边界，未在此层实现，但不影响下方已声明方法的返回与事件行为。
 *
 * upstream: NeoForge 1.21.1 net/neoforged/neoforge/server/ServerLifecycleHooks.java（官方 1.21.1 分支源码 120-133 行，与 Forge 47.4.28 universal jar 字节码一致）——expectServerStopped() 方法体仅为 exitLatch = new CountDownLatch(1)，立即返回（不 await、不清 currentServer）；handleServerStopped 在 post(ServerStoppedEvent) 与 currentServer = null 之后执行 CountDownLatch latch = exitLatch; if (latch != null) { latch.countDown(); exitLatch = null; }。本类严格按此实现，无 catch 块也无提前返回。
 */
public final class ServerLifecycleHooks {
    private ServerLifecycleHooks() {
    }

    private static volatile net.minecraft.server.MinecraftServer currentServer;
    private static volatile java.util.concurrent.CountDownLatch exitLatch;

    /** 上游 {@code expectServerStopped()}：挂上供外部等待停服完成的 {@code CountDownLatch(1)} 并立即返回（服务端此时仍在关闭过程中）。 */
    public static void expectServerStopped() {
        exitLatch = new java.util.concurrent.CountDownLatch(1);
    }

    /** 上游 {@code getCurrentServer()}：返回当前服务端引用；没有服务端在跑（或尚未挂载）时为 {@code null}。 */
    public static net.minecraft.server.MinecraftServer getCurrentServer() {
        return currentServer;
    }

    /** 上游 {@code handleExit(int)}：直接退出 JVM。 */
    public static void handleExit(int retVal) {
        System.exit(retVal);
    }

    /** 上游 {@code handleServerAboutToStart}：记录 {@code currentServer} 并派发 {@code ServerAboutToStartEvent}（上游的配置加载/数据修复副作用见类说明，属宿主桥接边界）。 */
    public static void handleServerAboutToStart(net.minecraft.server.MinecraftServer p0) {
        currentServer = p0;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(p0));
    }

    /** 上游 {@code handleServerStarted}：派发 {@code ServerStartedEvent}。 */
    public static void handleServerStarted(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStartedEvent(p0));
    }

    /** 上游 {@code handleServerStarting}：派发 {@code ServerStartingEvent}（上游权限 API 初始化等宿主副作用见类说明，不在此桥接层）。 */
    public static void handleServerStarting(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStartingEvent(p0));
    }

    /** 上游 {@code handleServerStopped}：派发 {@code ServerStoppedEvent}、清空 {@code currentServer}，并放行和清空停止闩 {@code exitLatch}。 */
    public static void handleServerStopped(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStoppedEvent(p0));
        currentServer = null;
        java.util.concurrent.CountDownLatch latch = exitLatch;
        if (latch != null) {
            latch.countDown();
            exitLatch = null;
        }
    }

    /** 上游 {@code handleServerStopping}：派发 {@code ServerStoppingEvent}（此时服务端仍在跑，不清 {@code currentServer}）。 */
    public static void handleServerStopping(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStoppingEvent(p0));
    }
}
