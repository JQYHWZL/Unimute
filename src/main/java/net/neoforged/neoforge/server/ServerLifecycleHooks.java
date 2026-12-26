package net.neoforged.neoforge.server;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.server.ServerLifecycleHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/server/ServerLifecycleHooks.java}。
 * <p>本类承载注入点面引用的 8 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class ServerLifecycleHooks {
    private ServerLifecycleHooks() {
    }

    private static volatile net.minecraft.server.MinecraftServer currentServer;

    /** 上游成员 {@code expectServerStopped()V}；语义未实现，调用即抛。 */
    public static void expectServerStopped() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.server.ServerLifecycleHooks member=expectServerStopped()V capability=stub");
    }

    /** 上游成员 {@code getCurrentServer()Lnet/minecraft/server/MinecraftServer;}；语义未实现，调用即抛。 */
    public static net.minecraft.server.MinecraftServer getCurrentServer() {
        return currentServer;
    }

    /** 上游成员 {@code handleExit(I)V}；语义未实现，调用即抛。 */
    public static void handleExit(int p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.server.ServerLifecycleHooks member=handleExit(I)V capability=stub");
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
    }

    /** 上游成员 {@code handleServerStopping(Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void handleServerStopping(net.minecraft.server.MinecraftServer p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.server.ServerStoppingEvent(p0));
    }
}
