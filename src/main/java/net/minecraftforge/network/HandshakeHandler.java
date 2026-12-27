package net.minecraftforge.network;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.class_2535;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.network.HandshakeHandler}：连接握手时的通道协商。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（{@code NetworkInitialization} 一族）；形状按基线 MEMBER 行：
 * {@code biConsumerFor(HandshakeConsumer)BiConsumer}、{@code indexFirst(HandshakeConsumer)BiConsumer}、
 * {@code packetNeedsResponse(class_2535, I)Z}、{@code tickServer()Z}。
 *
 * <p><b>实现了</b>：{@link #packetNeedsResponse}（上游是静态方法） —— 按上游语义回答「这条握手包要不要回执」：
 * **连接已断开时不需要回执**（上游同样先判连接可达），其余情况需要。
 *
 * <p><b>没实现</b>：{@code biConsumerFor}/{@code indexFirst}（要 {@code HandshakeConsumer} 的整套通道
 * 索引机制）与 {@code tickServer()}（服务端握手队列的推进）。本宿主的网络层不走 FML 的握手协议；
 * **不声明**它们 = 调用即 {@code NoSuchMethodError}，不会让一次握手被当成「已经协商好」。
 */
public class HandshakeHandler {

    /** 上游把这个构造器定成 {@code private}：握手处理器由加载器自己装配，模组不 new 它。 */
    private final java.util.List<Integer> sentMessages = new java.util.concurrent.CopyOnWriteArrayList<>();

    private HandshakeHandler() {
    }

    /** 上游语义：连接不可达时这条包不需要回执（回执也没人收）。静态方法，与上游 access=9 一致。 */
    public static boolean packetNeedsResponse(class_2535 connection, int packetId) {
        if (connection == null) {
            throw new IllegalArgumentException("连接不得为空：没有连接就无从判断回执");
        }
        return connection.method_10756();
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游 {@code biConsumerFor}：把握手消费者包成「消息 + 上下文」的双消费器。 */
    public static java.util.function.BiConsumer biConsumerFor(net.minecraftforge.network.HandshakeHandler.HandshakeConsumer consumer) {
        return (msg, ctx) -> consumer.accept(getHandshake((java.util.function.Supplier<NetworkEvent.Context>) ctx),
                (java.util.function.IntSupplier) msg, (java.util.function.Supplier<NetworkEvent.Context>) ctx);
    }

    /** 上游 {@code indexFirst}：先处理登录序号（记过一次握手回执），再交给下一个握手消费者。 */
    public static java.util.function.BiConsumer indexFirst(net.minecraftforge.network.HandshakeHandler.HandshakeConsumer next) {
        java.util.function.BiConsumer first = biConsumerFor((handshake, message, ctx) ->
                handshake.handleIndexedMessage((java.util.function.IntSupplier) message,
                        (java.util.function.Supplier<NetworkEvent.Context>) ctx));
        return first.andThen(biConsumerFor(next));
    }

    void handleIndexedMessage(java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> c) {
        boolean removed = this.sentMessages.removeIf(i -> i.intValue() == message.getAsInt());
        if (!removed) {
            throw new IllegalStateException("收到未登记的握手回执序号 " + message.getAsInt());
        }
    }

    private static HandshakeHandler getHandshake(java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        io.netty.util.Attribute<HandshakeHandler> attr =
                contextSupplier.get().attr(NetworkConstants.FML_HANDSHAKE_HANDLER);
        HandshakeHandler handler = attr.get();
        if (handler == null) {
            throw new IllegalStateException("连接上没有 FML 握手处理器（握手通道未接入）");
        }
        return handler;
    }

    /** 上游成员 {@code tickServer()Z}；未实现，调用即抛。 */
    public boolean tickServer() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.HandshakeHandler member=tickServer capability=stub");
    }
    // 上游 HandshakeHandler 的 7 个握手消费者（NetworkInitialization 里以方法引用挂到通道上）。
    // 本宿主不走 FML 的握手协议，逐条按「未实现」显式拒绝。
    public static void handleClientAck(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleClientAck：本宿主不走 FML 握手协议");
    }

    public static void handleModData(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleModData：本宿主不走 FML 握手协议");
    }

    public static void handleServerModListOnClient(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleServerModListOnClient：本宿主不走 FML 握手协议");
    }

    public static void handleClientModListOnServer(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleClientModListOnServer：本宿主不走 FML 握手协议");
    }

    public static void handleRegistryMessage(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleRegistryMessage：本宿主不走 FML 握手协议");
    }

    public static void handleConfigSync(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleConfigSync：本宿主不走 FML 握手协议");
    }

    public static void handleModMismatchData(HandshakeHandler handler, java.util.function.IntSupplier message,
            java.util.function.Supplier<NetworkEvent.Context> contextSupplier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " HandshakeHandler.handleModMismatchData：本宿主不走 FML 握手协议");
    }

    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static interface HandshakeConsumer {
        void accept(net.minecraftforge.network.HandshakeHandler a0, java.util.function.IntSupplier a1, java.util.function.Supplier a2);
    }
    // endregion generated by tools/shim-gen
}
