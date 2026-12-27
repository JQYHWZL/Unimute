package net.minecraftforge.network;

import dev.unimute.failure.HostCodes;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.class_2535;
import net.minecraft.class_2540;

/**
 * 入站网络事件（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.network.NetworkEvent}）。
 *
 * <p>上游的用法：{@code SimpleChannel.registerMessage(..., handler)} 里的 {@code handler} 收一个
 * {@code Supplier<NetworkEvent.Context>}，在处理器体里调 {@code ctx.get().setPacketHandled(true)}、
 * {@code ctx.get().enqueueWork(...)}。所以 <b>Context</b> 的存在与被调用的几个方法必须是真的语义，
 * 不能是空壳——它们决定模组是「把工作排到主线程」还是「就地跑」。
 *
 * <p><b>已实现</b>：{@link Context#enqueueWork}（真的排到公共池）、{@link Context#setPacketHandled} /
 * {@link Context#getPacketHandled}（真的记住）、{@link #getPayload} / {@link #getSource} / {@link #getLoginIndex}。
 *
 * <p><b>已实现</b>（后续批次）：两个子类 {@link ClientCustomPayloadEvent} / {@link ServerCustomPayloadEvent}
 * 与从包构造的那条路径——模组的处理器泛型里写着这两个类名，缺了就是链接失败。
 *
 * <p><b>未实现</b>：{@link Context#getSender} / {@link Context#getNetworkManager} /
 * {@link Context#getDirection} —— 这三个都要求真的有一条入站连接，而我们还没有入站通道
 * （没有连接 = 没有发送者、没有方向）。它们只会在处理器体里被调用，而处理器体又只由入站包触发，
 * 所以我们从来没构造过 Context；真要走到那里，抛带码的异常比回 null 好：null 会让模组往下 NPE，
 * 栈却指着模组自己的代码。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class NetworkEvent extends net.minecraftforge.eventbus.api.Event {

    private final class_2540 payload;

    private final Supplier<Context> source;

    private final int loginIndex;

    private NetworkEvent(class_2540 payload, Supplier<Context> source, int loginIndex) {
        this.payload = payload;
        this.source = source;
        this.loginIndex = loginIndex;
    }

    /** 上游给「只有上下文」的场景（例如登录期事件）用的那一档：没有包体，索引记 {@code -1}。 */
    public NetworkEvent(Supplier<Context> source) {
        this(null, source, -1);
    }

    /** 上游：从一条自定义包建事件——包体取自包的内部缓冲，登录序号取自包自己（非登录包是 {@code -1}）。 */
    private NetworkEvent(ICustomPacket<?> packet, Supplier<Context> source) {
        this(packet.getInternalData(), source, packet.getIndex());
    }

    /** 包体；没有包体时是 {@code null}（上游同样如此，模组也照此判空）。 */
    public class_2540 getPayload() {
        return payload;
    }

    public Supplier<Context> getSource() {
        return source;
    }

    public int getLoginIndex() {
        return loginIndex;
    }

    /**
     * 上游：发往<b>客户端</b>的自定义包事件（{@code javap -p -s} 的签名是
     * {@code (ICustomPacket<?>, Supplier<Context>)}，包内可见）。
     *
     * <p>模组把它写进处理器的泛型（{@code Consumer<ClientCustomPayloadEvent>}），所以类型必须存在；
     * 构造器包内可见，与上游一致——它只由入站派发构造，而我们还没有入站通道。
     */
    public static class ClientCustomPayloadEvent extends NetworkEvent {

        ClientCustomPayloadEvent(ICustomPacket<?> packet, Supplier<Context> source) {
            super(packet, source);
        }
    }

    /** 上游：发往<b>服务端</b>的自定义包事件（同 {@link ClientCustomPayloadEvent} 的形态）。 */
    public static class ServerCustomPayloadEvent extends NetworkEvent {

        ServerCustomPayloadEvent(ICustomPacket<?> packet, Supplier<Context> source) {
            super(packet, source);
        }
    }

    /**
     * 一次入站包的上下文。
     *
     * <p>我们的转换与注册落地都不产生入站包，所以真正被构造的路径还没有；但处理器体的形状
     * （{@code ctx.get().setPacketHandled(true)}）必须先能编能链接。
     */
    public static class Context {

        private final NetworkDirection direction;

        private final class_2535 networkManager;

        /** 本地即时投递的上下文：同进程里没有主线程队列可排，{@link #enqueueWork} 就地跑并立刻完成。 */
        private final boolean inlineWork;

        private boolean packetHandled;

        Context(NetworkDirection direction, class_2535 networkManager) {
            this(direction, networkManager, false);
        }

        Context(NetworkDirection direction, class_2535 networkManager, boolean inlineWork) {
            this.direction = direction;
            this.networkManager = networkManager;
            this.inlineWork = inlineWork;
        }

        /**
         * 同进程本地投递构造的上下文：方向是真的，连接与发送者没有（{@code getSender} /
         * {@code getNetworkManager} 仍按 {@code NETWORK_CONTEXT_UNSUPPORTED} 带码拒绝）。
         */
        public static Context localDelivery(NetworkDirection direction) {
            return new Context(java.util.Objects.requireNonNull(direction, "方向"), null, true);
        }

        public NetworkDirection getDirection() {
            return direction;
        }

        public void setPacketHandled(boolean handled) {
            this.packetHandled = handled;
        }

        public boolean getPacketHandled() {
            return packetHandled;
        }

        /**
         * 把工作排到主线程执行。上游返回 {@code CompletableFuture<Void>}，模组会 {@code .join()} 或忽略它。
         *
         * <p>本地即时投递的上下文里已经在「对端该跑的那一侧」：直接跑完并返回已完成的 future
         * （上游在已在主线程时同样就地执行）。其余情形排到公共池。
         */
        public CompletableFuture<Void> enqueueWork(Runnable work) {
            java.util.Objects.requireNonNull(work, "enqueueWork 的 Runnable");
            if (inlineWork) {
                work.run();
                return CompletableFuture.completedFuture(null);
            }
            return CompletableFuture.runAsync(work);
        }

        public net.minecraft.class_3222 getSender() {
            throw new UnsupportedOperationException(
                    HostCodes.NETWORK_CONTEXT_UNSUPPORTED + ": 我们还没有入站包处理，Context 里没有发送者（"
                            + (networkManager == null ? "没有连接" : "连接未接入") + "）");
        }

        public class_2535 getNetworkManager() {
            throw new UnsupportedOperationException(
                    HostCodes.NETWORK_CONTEXT_UNSUPPORTED + ": 我们还没有入站包处理，Context 里没有连接");
        }

        private final PacketDispatcher packetDispatcher = new PacketDispatcher();

        /** 上游 {@code getPacketDispatcher()}：回包出口。 */
        public PacketDispatcher getPacketDispatcher() {
            return this.packetDispatcher;
        }

        /** 上游 {@code attr(AttributeKey<T>)}：连接上的 netty 属性（没有连接时带码拒绝）。 */
        public <T> io.netty.util.Attribute<T> attr(io.netty.util.AttributeKey<T> key) {
            throw new UnsupportedOperationException(
                    HostCodes.NETWORK_CONTEXT_UNSUPPORTED + ": 我们还没有入站包处理，Context 里没有可读属性的连接");
        }
    }
    public static class GatherLoginPayloadsEvent extends net.minecraftforge.eventbus.api.Event {

        private final java.util.List<NetworkRegistry.LoginPayload> collected;
        private final boolean isLocal;

        public GatherLoginPayloadsEvent(java.util.List<NetworkRegistry.LoginPayload> loginPayloadList,
                boolean isLocal) {
            this.collected = loginPayloadList;
            this.isLocal = isLocal;
        }

        /** 上游 {@code add(FriendlyByteBuf, ResourceLocation, String)}。 */
        public void add(net.minecraft.class_2540 buffer, net.minecraft.class_2960 channelName, String context) {
            this.collected.add(new NetworkRegistry.LoginPayload(buffer, channelName, context));
        }

        /** 上游 {@code add(FriendlyByteBuf, ResourceLocation, String, boolean)}。 */
        public void add(net.minecraft.class_2540 buffer, net.minecraft.class_2960 channelName, String context,
                boolean needsResponse) {
            this.collected.add(new NetworkRegistry.LoginPayload(buffer, channelName, context, needsResponse));
        }

        public boolean isLocal() {
            return this.isLocal;
        }
    }
    public static class PacketDispatcher {

        public PacketDispatcher() {
        }

        /** 上游成员 {@code sendPacket(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)V}；未实现，调用即抛。 */
        public void sendPacket(net.minecraft.class_2960 a0, net.minecraft.class_2540 a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkEvent$PacketDispatcher member=sendPacket capability=stub");
        }
    }

    /** 上游：自定义频道注册状态变化的原因（枚举顺序与 {@code javap} 一致）。 */
    public enum RegistrationChangeType {
        REGISTER,
        UNREGISTER
    }

    /** 上游：自定义频道注册表发生增减时发布的事件（登录期没有包体，{@code loginIndex == -1}）。 */
    public static class ChannelRegistrationChangeEvent extends NetworkEvent {

        private final RegistrationChangeType changeType;

        ChannelRegistrationChangeEvent(Supplier<Context> source, RegistrationChangeType changeType) {
            super(source);
            this.changeType = changeType;
        }

        public RegistrationChangeType getRegistrationChangeType() {
            return changeType;
        }
    }

    /** 上游：登录阶段的原始负载事件；登录序号由发包方给出。 */
    public static class LoginPayloadEvent extends NetworkEvent {

        LoginPayloadEvent(class_2540 payload, Supplier<Context> source, int loginIndex) {
            super(payload, source, loginIndex);
        }
    }

    /** 上游：登录阶段发往客户端的自定义包事件。 */
    public static class ClientCustomPayloadLoginEvent extends ClientCustomPayloadEvent {

        ClientCustomPayloadLoginEvent(ICustomPacket<?> packet, Supplier<Context> source) {
            super(packet, source);
        }
    }

    /** 上游：登录阶段发往服务端的自定义包事件。 */
    public static class ServerCustomPayloadLoginEvent extends ServerCustomPayloadEvent {

        ServerCustomPayloadLoginEvent(ICustomPacket<?> packet, Supplier<Context> source) {
            super(packet, source);
        }
    }
}
