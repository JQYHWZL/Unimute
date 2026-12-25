package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.HostCodes;
import dev.unimute.failure.Refusals;
import io.netty.buffer.Unpooled;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.class_2540;
import net.minecraft.class_2960;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.junit.jupiter.api.Test;

/**
 * SimpleChannel 的发送 / 编码路径：注册、真编解码往返、本地即时投递、同名通道冲突。
 */
class SimpleChannelNetworkTest {

    /** 一条只用来过编解码器的消息。 */
    record ProbePacket(String label, int number) {}

    /**
     * 直接构造通道，不经过 {@code NetworkRegistry}：测试源里的 {@code class_2960} 是影子桩（只有
     * {@code (String)} 构造器），走 {@code NetworkRegistry.<clinit>} 会因它缺 {@code field_25139} 而失败。
     * 通道名冲突那条走 {@link NetworkBridge#claimChannel}，与 {@code newSimpleChannel} 里是同一个判据。
     */
    private static SimpleChannel newChannel(String path) {
        return new SimpleChannel(
                new class_2960("unimute:" + path),
                () -> "1",
                "1"::equals,
                "1"::equals);
    }

    private static void encode(ProbePacket packet, class_2540 buffer) {
        buffer.method_10814(packet.label());
        buffer.method_10804(packet.number());
    }

    private static ProbePacket decode(class_2540 buffer) {
        return new ProbePacket(buffer.method_19772(), buffer.method_10816());
    }

    /** 原样取出缓冲区里已写出的全部字节（不是读走，也不带长度前缀）。 */
    private static byte[] writtenBytes(class_2540 buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }

    @Test
    void registeredMessageRoundTripsThroughFriendlyByteBufBytes() {
        SimpleChannel channel = newChannel("roundtrip-" + System.nanoTime());
        AtomicReference<ProbePacket> delivered = new AtomicReference<>();
        channel.registerMessage(
                7,
                ProbePacket.class,
                SimpleChannelNetworkTest::encode,
                SimpleChannelNetworkTest::decode,
                (message, context) -> delivered.set(message));

        assertTrue(channel.registeredIndexes().contains(7), "注册后编号 7 在表里");

        ProbePacket original = new ProbePacket("unimute-probe", 4242);
        class_2540 first = new class_2540(Unpooled.buffer());
        int index = channel.encodeMessage(original, first);
        byte[] firstBytes = writtenBytes(first);

        class_2540 second = new class_2540(Unpooled.buffer());
        int indexAgain = channel.encodeMessage(original, second);
        byte[] secondBytes = writtenBytes(second);

        assertEquals(7, index, "encodeMessage 返回消息编号");
        assertEquals(index, indexAgain, "同一消息第二次编码编号相同");
        assertArrayEquals(firstBytes, secondBytes, "同一消息编码两次必须得到一致的字节");
        assertTrue(firstBytes.length > 0, "编码器真的往缓冲区写了负载");

        channel.sendToServer(original);
        ProbePacket decoded = delivered.get();
        assertNotNull(decoded, "本地即时投递必须到达处理函数");
        assertEquals(original, decoded, "解码出来的消息与原始消息一致");

        class_2540 reencoded = new class_2540(Unpooled.buffer());
        channel.encodeMessage(decoded, reencoded);
        assertArrayEquals(firstBytes, writtenBytes(reencoded), "解码后再编码的字节必须与原始编码一致");
    }

    @Test
    void localDeliveryReachesHandlerWithDirectionAndInlineWork() {
        SimpleChannel channel = newChannel("local-delivery-" + System.nanoTime());
        AtomicReference<ProbePacket> received = new AtomicReference<>();
        AtomicReference<NetworkDirection> direction = new AtomicReference<>();
        AtomicBoolean worked = new AtomicBoolean(false);
        AtomicBoolean handled = new AtomicBoolean(false);
        channel.registerMessage(
                9,
                ProbePacket.class,
                SimpleChannelNetworkTest::encode,
                SimpleChannelNetworkTest::decode,
                (message, context) -> {
                    received.set(message);
                    direction.set(context.get().getDirection());
                    context.get().enqueueWork(() -> worked.set(true));
                    context.get().setPacketHandled(true);
                    handled.set(context.get().getPacketHandled());
                });

        ProbePacket fromClient = new ProbePacket("client-to-server", 11);
        channel.sendToServer(fromClient);
        assertEquals(fromClient, received.get(), "sendToServer 立即到达处理函数");
        assertEquals(NetworkDirection.PLAY_TO_SERVER, direction.get());
        assertTrue(worked.get(), "本地投递的 enqueueWork 就地执行，无需等待线程池");
        assertTrue(handled.get(), "setPacketHandled 真的被记住");

        received.set(null);
        ProbePacket toClient = new ProbePacket("server-to-client", 22);
        channel.send(PacketDistributor.PLAYER.with(() -> null), toClient);
        assertEquals(toClient, received.get(), "发往客户端的目标在本地也能到达处理函数");
        assertEquals(NetworkDirection.PLAY_TO_CLIENT, direction.get(), "方向取自分发目标");
    }

    @Test
    void unsupportedShapesFailWithCodesInsteadOfStayingSilent() {
        SimpleChannel channel = newChannel("coded-failures-" + System.nanoTime());
        AtomicReference<ProbePacket> received = new AtomicReference<>();
        channel.registerMessage(
                3,
                ProbePacket.class,
                SimpleChannelNetworkTest::encode,
                SimpleChannelNetworkTest::decode,
                (message, context) -> received.set(message),
                java.util.Optional.of(NetworkDirection.PLAY_TO_SERVER));

        IllegalArgumentException wrongDirection = assertThrows(
                IllegalArgumentException.class,
                () -> channel.send(PacketDistributor.ALL.noArg(), new ProbePacket("wrong-way", 1)),
                "方向不符的发送必须带码拒绝");
        assertTrue(wrongDirection.getMessage().contains(HostCodes.NETWORK_DIRECTION_UNSUPPORTED),
                "报文里带码：" + wrongDirection.getMessage());
        assertNull(received.get(), "方向不符的包不得被投递");

        IllegalArgumentException unregistered = assertThrows(
                IllegalArgumentException.class,
                () -> channel.encodeMessage(new UnregisteredPacket(), new class_2540(Unpooled.buffer())),
                "未登记的消息类型不得静默编码");
        assertTrue(unregistered.getMessage().contains(UnregisteredPacket.class.getName()),
                "拒发消息必须指名未登记的类型：" + unregistered.getMessage());
    }

    @Test
    void sameChannelNameFromTwoModsReportsMinimalWitness() {
        String name = "unimute:conflict-" + System.nanoTime();
        assertTrue(NetworkBridge.claimChannel(name, "alpha", "test-a").isEmpty(), "第一个模组可以正常声称通道");
        java.util.Optional<NetworkBridge.ChannelConflict> conflict =
                NetworkBridge.claimChannel(name, "beta", "test-b");
        assertTrue(conflict.isPresent(), "同名通道必须显式拒绝");
        assertTrue(conflict.get().finding() != null && conflict.get().finding().witnessed(),
                "冲突必须带合并层最小见证（两个不同模组、各自单独放行）");
        String line = conflict.get().line();
        assertTrue(line.startsWith(Refusals.NETWORK_CHANNEL_DUPLICATE + ":"), "报文以拒绝码开头：" + line);
        assertTrue(line.contains("alpha") && line.contains("beta"), "报文点名两个来源：" + line);
        assertTrue(line.contains("最小冲突集") && line.contains("alpha=true") && line.contains("beta=true"),
                "冲突带可重算的最小见证（两侧各自单独放行）：" + line);
        assertTrue(conflict.get().line().contains("MOD_CONFLICT/NETWORK_CHANNEL_DUPLICATE")
                        || line.contains("MOD_CONFLICT"),
                "归因走合并层的 FailureClassifier（MOD_CONFLICT）：" + line);
    }

    /** 未登记的消息类型。 */
    private static final class UnregisteredPacket {}
}
