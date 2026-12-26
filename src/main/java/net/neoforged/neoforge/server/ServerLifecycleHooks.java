package net.neoforged.neoforge.server;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.server.ServerLifecycleHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/server/ServerLifecycleHooks.java}。
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.server.ServerLifecycleHooks —— expectServerStopped 等待 exitLatch.await() 收到 InterruptedException 时恢复线程中断标志（Thread.currentThread().interrupt()）后正常返回，符合 Java 中断处理规范，不是吞掉异常继续执行。
 * <p>本类承载注入点面引用的 8 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class ServerLifecycleHooks {
    private ServerLifecycleHooks() {
    }

    private static volatile net.minecraft.server.MinecraftServer currentServer;
    private static volatile java.util.concurrent.CountDownLatch exitLatch;

    /** 等服务器停下来（上游的 {@code exitLatch} 语义）：没有在跑的服务器就立刻返回。 */
    public static void expectServerStopped() {
        java.util.concurrent.CountDownLatch latch = exitLatch;
        if (latch != null) {
            try {
                latch.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** 上游成员 {@code getCurrentServer()Lnet/minecraft/server/MinecraftServer;}；语义未实现，调用即抛。 */
    public static net.minecraft.server.MinecraftServer getCurrentServer() {
        return currentServer;
    }

    /** 上游 {@code handleExit(int)}：直接退出 JVM。 */
    public static void handleExit(int retVal) {
        System.exit(retVal);
    }

    /** 上游成员 {@code handleServerAboutToStart(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerAboutToStart(net.minecraft.server.MinecraftServer p0) {
        currentServer = p0;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerAboutToStartEvent(p0));
    }

    /** 上游成员 {@code handleServerStarted(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerStarted(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStartedEvent(p0));
    }

    /** 上游成员 {@code handleServerStarting(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerStarting(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStartingEvent(p0));
    }

    /** 上游成员 {@code handleServerStopped(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerStopped(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStoppedEvent(p0));
        currentServer = null;
        java.util.concurrent.CountDownLatch latch = exitLatch;
        if (latch != null) {
            latch.countDown();
            exitLatch = null;
        }
    }

    /** 上游成员 {@code handleServerStopping(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerStopping(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStoppingEvent(p0));
    }
}
