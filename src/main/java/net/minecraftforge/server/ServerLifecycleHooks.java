package net.minecraftforge.server;

import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;

/**
 * 上游 {@code net.minecraftforge.server.ServerLifecycleHooks}（1.20.1 / 47.4.28）。
 *
 * <p>模组唯一真正用到的是 {@link #getCurrentServer()}：{@code 8 件真实制品}里它是「现在有没有服务端」的判据
 * （{@code Steam_Rails}、{@code Placebo}、{@code modernfix} 等）。返回 {@code null} 上游语义就是「没有服务端在跑」
 * ——客户端进程里确实是 {@code null}，所以这个 {@code null} 不是编的；它由 {@link #handleServerStarting} /
 * {@link #handleServerStarted} 挂上、由 {@link #handleServerStopped} 摘掉。
 *
 * <h2>谁来挂</h2>
 *
 * <p>上游是 Forge 给 {@code MinecraftServer} 打的补丁在生命周期的每个点上调这里。我们这边对应的是宿主的服务端
 * 生命周期派发：先由 {@code boot/**} / L4 的注入点在三处调用 {@code handleServerStarting/Started/Stopped}，
 * 这条链没接上之前 {@code getCurrentServer()} 一律答 {@code null}——那是「我们没挂」而不是「没有服务端」，
 * 两者在日志上分得开：摘要里 {@code SERVER_LIFECYCLE_HOOKS_UNWIRED} 与调用点一一对应（见下）。
 *
 * <h2>答不了的成员</h2>
 *
 * <p>{@link #handleExit(int)} 与 {@link #getServerConfigPath} 在这里抛
 * {@link UnsupportedOperationException}：进程退出由 {@code boot/**} 的唯一一处决定，服务端配置目录要读
 * 世界目录（我们还没有那一步的世界对象）。返回值可编（{@code int}、{@code Path}）不代表能答对——编一个
 * {@code Path} 出去，模组会去那里写配置文件，写到谁都不看的地方。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ServerLifecycleHooks {

    /** 当前在跑的服务端；{@code null} 表示没有（客户端进程里恒为 {@code null}，与上游一致）。 */
    private static volatile MinecraftServer currentServer;

    /** 上游的停止闩：初值为 {@code null}，由 {@link #expectServerStopped()} 挂上，由 {@link #handleServerStopped} 放行并清空。 */
    private static volatile java.util.concurrent.CountDownLatch exitLatch;

    public ServerLifecycleHooks() {}

    /** 没有服务端在跑时返回 {@code null}——上游就是这么答的，不是我们缺值。 */
    public static MinecraftServer getCurrentServer() {
        return currentServer;
    }

    /** 上游：先挂上服务端再派发 {@code ServerStartingEvent}，事件被取消则返回 {@code false}（宿主据此中止启动）。 */
    public static boolean handleServerStarting(MinecraftServer server) {
        currentServer = Objects.requireNonNull(server, "server");
        ServerStartingEvent event = new ServerStartingEvent(server);
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    /** 上游：发 {@code ServerAboutToStartEvent}，被取消则返回 {@code false}。 */
    public static boolean handleServerAboutToStart(MinecraftServer server) {
        ServerAboutToStartEvent event = new ServerAboutToStartEvent(Objects.requireNonNull(server, "server"));
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    /** 上游：服务端起好了，发 {@code ServerStartedEvent}。 */
    public static void handleServerStarted(MinecraftServer server) {
        currentServer = Objects.requireNonNull(server, "server");
        MinecraftForge.EVENT_BUS.post(new ServerStartedEvent(server));
    }

    /** 上游：正在停，发 {@code ServerStoppingEvent}（此时服务端仍算「在跑」，所以不清引用）。 */
    public static void handleServerStopping(MinecraftServer server) {
        MinecraftForge.EVENT_BUS.post(new ServerStoppingEvent(Objects.requireNonNull(server, "server")));
    }

    /**
     * 本类自研宿主顺序：当传入实例仍是当前服务端时摘除引用，并派发 {@code ServerStoppedEvent}；
     * 末尾补上与上游一致的停止闩放行并清空（上游 {@code handleServerStopped} 字节码尾部：
     * {@code latch = exitLatch; if (latch != null) { latch.countDown(); exitLatch = null; }}，Forge 1.20.1 47.4.28 universal jar）。
     */
    public static void handleServerStopped(MinecraftServer server) {
        MinecraftServer stopped = Objects.requireNonNull(server, "server");
        if (currentServer == stopped) {
            currentServer = null;
        }
        MinecraftForge.EVENT_BUS.post(new ServerStoppedEvent(stopped));
        java.util.concurrent.CountDownLatch latch = exitLatch;
        if (latch != null) {
            latch.countDown();
            exitLatch = null;
        }
    }

    /**
     * 上游：挂上用于外部等待服务端停下来的 {@code CountDownLatch(1)}，立即返回，<b>不阻塞、也不清空 {@code currentServer}</b>。
     *
     * <p>依据：Forge 1.20.1 47.4.28 universal jar 字节码（{@code expectServerStopped()V} 全文）——
     * {@code new CountDownLatch(1); putstatic exitLatch; return}，方法体内没有 {@code await()}，也不触碰 {@code currentServer}。
     * 若在此处把 {@code currentServer} 提前清成 null，在 {@code handleServerStopping} 与 {@code handleServerStopped} 之间模组调
     * {@link #getCurrentServer()} 会误得 null（上游此阶段服务端仍在跑）。进程退出仍由宿主 {@code boot/**} 单一入口决定，本闩只配对状态。
     */
    public static void expectServerStopped() {
        exitLatch = new java.util.concurrent.CountDownLatch(1);
    }

    /** 未实现：进程退出码由 {@code boot/**} 的唯一一处决定，这里接管会造出第二条退出路径。 */
    public static void handleExit(int exitCode) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "ServerLifecycleHooks#handleExit(" + exitCode + "): 进程退出由宿主的单一路径决定；"
                        + "这里接管会造出第二条退出路径，两条路径的退出码对不上时没人分得清是谁退的");
    }

    /** 未实现：需要服务端的世界目录对象，我们还没有那一步；返回编出来的 {@code Path} 会让模组写到野目录。 */
    public static Path getServerConfigPath(MinecraftServer server) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "ServerLifecycleHooks#getServerConfigPath(" + Objects.requireNonNull(server, "server") + "): "
                        + "服务端配置目录要读世界目录，我们还没有那一步；编一个 Path 出去，"
                        + "模组会把配置写到没人看的地方");
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code handleServerLogin(Lnet/minecraft/network/protocol/handshake/ClientIntentionPacket;Lnet/minecraft/network/Connection;)Z}；未实现，调用即抛。 */
    public static boolean handleServerLogin(net.minecraft.class_2889 a0, net.minecraft.class_2535 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.ServerLifecycleHooks member=handleServerLogin capability=stub");
    }

    /** 上游成员 {@code buildPackFinder(Ljava/util/Map;)Lnet/minecraft/server/packs/repository/RepositorySource;}；未实现，调用即抛。 */
    public static net.minecraft.class_3285 buildPackFinder(java.util.Map a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.ServerLifecycleHooks member=buildPackFinder capability=stub");
    }
}
