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

    /** 上游成员 {@code biConsumerFor(Lnet/minecraftforge/network/HandshakeHandler$HandshakeConsumer;)Ljava/util/function/BiConsumer;}；未实现，调用即抛。 */
    public static java.util.function.BiConsumer biConsumerFor(net.minecraftforge.network.HandshakeHandler$HandshakeConsumer a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.HandshakeHandler member=biConsumerFor capability=stub");
    }

    /** 上游成员 {@code tickServer()Z}；未实现，调用即抛。 */
    public boolean tickServer() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.HandshakeHandler member=tickServer capability=stub");
    }
}
