package net.minecraftforge.network.simple;

import dev.unimute.failure.HostCodes;
import dev.unimute.failure.Refusals;
import dev.unimute.host.NetworkBridge;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.class_2535;
import net.minecraft.class_2540;
import net.minecraft.class_2596;
import net.minecraft.class_2960;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * 一条命名通道（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.network.simple.SimpleChannel}，
 * 逐条按 {@code forge-1.20.1-47.4.28-universal.jar} 的 {@code javap -p} 原文对齐）。
 *
 * <p>它在模组生命里的位置：{@code <clinit>} 里由 {@code NetworkRegistry.newSimpleChannel(...)} 造出来，
 * {@code FMLCommonSetupEvent} 里一串 {@code registerMessage(...)}，运行期 {@code sendToServer(...)} /
 * {@code send(PacketDistributor.PLAYER.with(...), msg)}。
 *
 * <h2>发送与编码怎么落地（本地即时投递）</h2>
 *
 * <p>单机 / 局域网里客户端与服务端住在同一进程。这里不真的开网络：发送路径先在真的
 * {@code FriendlyByteBuf} 上走一遍模组的编码器（{@link #encodeMessage}），把编号写成包的首字节
 * 连同负载组成一段字节，再交给 {@link NetworkBridge} 投给本进程里的同通道接收端；接收端用同一个
 * 编号找回处理器、解码、构造带真实方向的 {@code NetworkEvent.Context}，最后调模组的处理器。
 * <b>编解码必须真跑一遍</b>：模组的编解码器会断言字节，跳过这一趟等于替它伪造结果。
 *
 * <p>做不到的形态一律带码出声，不静默、不回假值：
 * <ul>
 *   <li>模组自建分发目标带着自己的发包函数 → 我们造不出打过 Forge 补丁的原版 CustomPayloadPacket
 *       （{@code NetworkDirection.buildPacket} 未承载），按 {@code NETWORK_TRANSPORT_UNSUPPORTED} 拒绝；</li>
 *   <li>登录期方向（{@code LOGIN_TO_*}）没有同进程对端 → 同码拒绝；</li>
 *   <li>{@link #isRemotePresent} 要问握手数据，回 {@code false} 等于替对端断言「没装」→ 同码拒绝。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class SimpleChannel {

    private final class_2960 channelName;

    private final Supplier<String> protocolVersion;

    private final Predicate<String> clientAcceptedVersions;

    private final Predicate<String> serverAcceptedVersions;

    /** 编号 ↔ 消息类型的编解码表（与上游同一个角色）。 */
    private final IndexedMessageCodec codec;

    public SimpleChannel(
            class_2960 channelName,
            Supplier<String> protocolVersion,
            Predicate<String> clientAcceptedVersions,
            Predicate<String> serverAcceptedVersions) {
        this.channelName = Objects.requireNonNull(channelName, "通道名");
        this.protocolVersion = Objects.requireNonNull(protocolVersion, "版本供应者");
        this.clientAcceptedVersions = Objects.requireNonNull(clientAcceptedVersions, "客户端接受判据");
        this.serverAcceptedVersions = Objects.requireNonNull(serverAcceptedVersions, "服务端接受判据");
        this.codec = new IndexedMessageCodec(channelName.toString());
        NetworkBridge.registerReceiver(channelName.toString(), this::receiveLocal);
    }

    /** 通道名（我们的诊断与注册台账读它；上游没有这个方法，加它不改变模组看到的面）。 */
    public class_2960 channelName() {
        return channelName;
    }

    /** 本端声明的协议版本。 */
    public String protocolVersion() {
        return protocolVersion.get();
    }

    /** 客户端能接受的对端版本吗（上游用它做握手判定，我们先把判据留着，握手还没接）。 */
    public boolean clientAccepts(String remoteVersion) {
        return clientAcceptedVersions.test(remoteVersion);
    }

    /** 服务端能接受的对端版本吗。 */
    public boolean serverAccepts(String remoteVersion) {
        return serverAcceptedVersions.test(remoteVersion);
    }

    /** 上游的 5 参档：没有方向要求。 */
    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(
            int id,
            Class<MSG> messageType,
            BiConsumer<MSG, class_2540> encoder,
            Function<class_2540, MSG> decoder,
            BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer) {
        return registerMessage(id, messageType, encoder, decoder, messageConsumer, Optional.empty());
    }

    /** 上游的 6 参档：多一个「这条消息允许的方向」。 */
    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(
            int id,
            Class<MSG> messageType,
            BiConsumer<MSG, class_2540> encoder,
            Function<class_2540, MSG> decoder,
            BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer,
            Optional<NetworkDirection> networkDirection) {
        Objects.requireNonNull(messageType, "消息类型");
        Objects.requireNonNull(encoder, "编码器");
        Objects.requireNonNull(decoder, "解码器");
        Objects.requireNonNull(messageConsumer, "处理器");
        Objects.requireNonNull(networkDirection, "方向（上游用 Optional.empty() 表示不限）");
        if (id < 0 || id > 255) {
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_INDEX_INVALID + ": 通道 " + channelName
                    + " 的消息编号必须在 0..255 之间（线上判别字节是一个无符号字节，超出会静默截断成另一条消息）："
                    + id);
        }
        return codec.addCodec(id, messageType, encoder, decoder, messageConsumer, networkDirection);
    }

    /** 已登记的编号（诊断用；模组看不到这一面）。 */
    public Set<Integer> registeredIndexes() {
        return codec.registeredIndexes();
    }

    /** 上游：编号 + 负载经消息自己的编码器写进 buffer，返回编号（编号由发送侧放进包的首字节）。 */
    public <MSG> int encodeMessage(MSG message, class_2540 buffer) {
        return codec.build(message, buffer);
    }

    public <MSG> void sendToServer(MSG message) {
        deliverLocally(message, NetworkDirection.PLAY_TO_SERVER, "sendToServer");
    }

    public <MSG> void sendTo(MSG message, class_2535 connection, NetworkDirection direction) {
        Objects.requireNonNull(connection, "连接");
        deliverLocally(message, requirePlayDirection(direction, "sendTo"), "sendTo");
    }

    public <MSG> void send(PacketDistributor.PacketTarget target, MSG message) {
        Objects.requireNonNull(target, "分发目标");
        if (target.hasCustomSender()) {
            throw new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED + ": 通道 " + channelName
                    + " 的 send(…) 目标是模组自建分发目标，它带着自己的发包函数；我们造不出打过 Forge 补丁的"
                    + "原版 CustomPayloadPacket，这条发送路径落不到本地投递（这一条是能力缺口，不是模组的问题）");
        }
        deliverLocally(message, requirePlayDirection(target.getDirection(), "send"), "send");
    }

    public <MSG> void reply(MSG message, NetworkEvent.Context context) {
        Objects.requireNonNull(context, "上下文");
        NetworkDirection direction = context.getDirection();
        if (direction == null) {
            throw new UnsupportedOperationException(HostCodes.NETWORK_CONTEXT_UNSUPPORTED + ": 通道 " + channelName
                    + " 的 reply(…) 上下文没有方向，无法决定回复往哪发");
        }
        deliverLocally(message, requirePlayDirection(direction.reply(), "reply"), "reply");
    }

    public <MSG> class_2596 toVanillaPacket(MSG message, NetworkDirection direction) {
        Objects.requireNonNull(direction, "方向");
        class_2540 buffer = new class_2540(Unpooled.buffer());
        int index = encodeMessage(message, buffer);
        return direction
                .buildPacket(org.apache.commons.lang3.tuple.Pair.of(buffer, index), channelName)
                .getThis();
    }

    public boolean isRemotePresent(class_2535 connection) {
        Objects.requireNonNull(connection, "连接");
        throw new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED + ": 通道 " + channelName
                + " 还无法回答「对端装没装这个通道」（没有握手）；返回 false 会让模组以为对端没装而跳过自己的流程");
    }

    /** 上游的消息构造器（链式）：{@code messageBuilder(Type.class, id).encoder(...).decoder(...).consumerMainThread(...).add()}。 */
    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id) {
        return new MessageBuilder<>(this, type, id, Optional.empty());
    }

    /** 上游的 3 参档：带方向要求。 */
    public <MSG> MessageBuilder<MSG> messageBuilder(Class<MSG> type, int id, NetworkDirection direction) {
        return new MessageBuilder<>(this, type, id, Optional.of(Objects.requireNonNull(direction, "方向")));
    }

    /**
     * 走完「编码 → 线上字节 → 本地投递」。
     *
     * <p>字节布局与上游一致：首字节是无符号消息编号，其后是编码器写出的负载。编号由
     * {@link #encodeMessage} 返回；负载在真的 {@code FriendlyByteBuf} 上写出来，再原样抄进这段字节。
     */
    private <MSG> void deliverLocally(MSG message, NetworkDirection direction, String what) {
        Objects.requireNonNull(message, "消息");
        class_2540 outbound = new class_2540(Unpooled.buffer());
        int index = encodeMessage(message, outbound);
        byte[] payload = new byte[outbound.readableBytes()];
        outbound.getBytes(outbound.readerIndex(), payload);
        ByteBuf wire = Unpooled.buffer(1 + payload.length);
        wire.writeByte(index);
        wire.writeBytes(payload);
        byte[] bytes = new byte[wire.readableBytes()];
        wire.getBytes(wire.readerIndex(), bytes);
        NetworkBridge.LocalPacket packet =
                new NetworkBridge.LocalPacket(channelName.toString(), bytes, direction.name());
        if (!NetworkBridge.deliver(packet)) {
            throw new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED + ": 通道 " + channelName
                    + " 的 " + what + "(…) 没有本地接收端（本进程里没有同通道的端点）；这一条是能力缺口，不是模组的问题");
        }
    }

    /** 同进程接收端：读编号、解码、构造带真实方向的上下文，再交给模组的处理器。 */
    private void receiveLocal(NetworkBridge.LocalPacket packet) {
        NetworkDirection direction = NetworkDirection.valueOf(packet.direction());
        class_2540 inbound = new class_2540(Unpooled.wrappedBuffer(packet.bytes()));
        if (!inbound.isReadable()) {
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_INDEX_INVALID + ": 通道 " + channelName
                    + " 收到空的本地包，读不出消息编号");
        }
        int index = inbound.readUnsignedByte();
        NetworkEvent.Context context = NetworkEvent.Context.localDelivery(direction);
        codec.consume(inbound, index, () -> context);
    }

    private NetworkDirection requirePlayDirection(NetworkDirection direction, String what) {
        Objects.requireNonNull(direction, "方向");
        if (direction != NetworkDirection.PLAY_TO_SERVER && direction != NetworkDirection.PLAY_TO_CLIENT) {
            throw new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED + ": 通道 " + channelName
                    + " 的 " + what + "(…) 方向是 " + direction
                    + "（登录握手）；我们只有同进程本地投递，没有登录期通道。这一条是能力缺口，不是模组的问题");
        }
        return direction;
    }

    /**
     * 链式注册消息（上游的 {@code SimpleChannel.MessageBuilder}）。
     *
     * <p>代号为「先攒参数、{@code add()} 才真的登记」：{@code add()} 之前不动通道的登记表，
     * 这样半截的链式调用（忘了 {@code add()}）不会留下一条指向空编解码器的登记项。
     */
    public static class MessageBuilder<MSG> {

        private SimpleChannel channel;

        private Class<MSG> type;

        private int id;

        private Optional<NetworkDirection> direction = Optional.empty();

        private BiConsumer<MSG, class_2540> encoder;

        private Function<class_2540, MSG> decoder;

        private BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer;

        private Function<MSG, Integer> loginIndexGetter;

        private BiConsumer<MSG, Integer> loginIndexSetter;

        private Function<Boolean, java.util.List<org.apache.commons.lang3.tuple.Pair<String, MSG>>> loginPacketGenerators;

        private boolean needsResponse = true;

        MessageBuilder(SimpleChannel channel, Class<MSG> type, int id, Optional<NetworkDirection> direction) {
            this.channel = channel;
            this.type = type;
            this.id = id;
            this.direction = direction;
        }

        public MessageBuilder<MSG> encoder(BiConsumer<MSG, class_2540> value) {
            this.encoder = Objects.requireNonNull(value, "编码器");
            return this;
        }

        public MessageBuilder<MSG> decoder(Function<class_2540, MSG> value) {
            this.decoder = Objects.requireNonNull(value, "解码器");
            return this;
        }

        /** 处理器在主线程跑。上游把「主线程」与「网络线程」都归一到同一个处理器，差别只在线程约束。 */
        public MessageBuilder<MSG> consumerMainThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> value) {
            this.consumer = Objects.requireNonNull(value, "处理器");
            return this;
        }

        /** 处理器在网络线程跑（同上：线程约束还没接，处理器本身是同一份）。 */
        public MessageBuilder<MSG> consumerNetworkThread(BiConsumer<MSG, Supplier<NetworkEvent.Context>> value) {
            this.consumer = Objects.requireNonNull(value, "处理器");
            return this;
        }

        /** 上游编译器生成的默认构造器（供 {@code markAsLoginPacket} 的反射 newInstance 用）。 */
        public MessageBuilder() {
        }

        public MessageBuilder<MSG> loginIndex(Function<MSG, Integer> getter, BiConsumer<MSG, Integer> setter) {
            this.loginIndexGetter = getter;
            this.loginIndexSetter = setter;
            return this;
        }

        public MessageBuilder<MSG> buildLoginPacketList(
                Function<Boolean, java.util.List<org.apache.commons.lang3.tuple.Pair<String, MSG>>> generators) {
            this.loginPacketGenerators = generators;
            return this;
        }

        public MessageBuilder<MSG> markAsLoginPacket() {
            this.loginPacketGenerators = isLocal -> {
                try {
                    return java.util.Collections.singletonList(org.apache.commons.lang3.tuple.Pair.of(this.type.getName(),
                            this.type.getDeclaredConstructor().newInstance()));
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException("Inaccessible no-arg constructor for message " + this.type.getName(), e);
                }
            };
            return this;
        }

        public MessageBuilder<MSG> noResponse() {
            this.needsResponse = false;
            return this;
        }

        public MessageBuilder<MSG> consumerNetworkThread(ToBooleanBiFunction<MSG, Supplier<NetworkEvent.Context>> handler) {
            this.consumer = (msg, ctx) -> {
                boolean handled = handler.applyAsBool(msg, ctx);
                ctx.get().setPacketHandled(handled);
            };
            return this;
        }

        /** 真的登记。缺编解码器或处理器时拒绝——半截的链式调用不该留下一条空登记项。 */
        public void add() {
            if (encoder == null || decoder == null || consumer == null) {
                throw new IllegalStateException(Refusals.NETWORK_BUILDER_INCOMPLETE + ": 消息 " + type.getName() + "（编号 " + id
                        + "）的链式注册少了 encoder/decoder/consumer 中的一段；add() 前必须都设好");
            }
            channel.registerMessage(id, type, encoder, decoder, consumer, direction);
        }
        public static interface ToBooleanBiFunction<T, U> {
            boolean applyAsBool(T first, U second);
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public SimpleChannel(net.minecraftforge.network.NetworkInstance a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.network.simple.SimpleChannel#<init>(Lnet/minecraftforge/network/NetworkInstance;)V");
    }
    public SimpleChannel(net.minecraftforge.network.NetworkInstance a0, java.util.function.Consumer a1) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.network.simple.SimpleChannel#<init>(Lnet/minecraftforge/network/NetworkInstance;Ljava/util/function/Consumer;)V");
    }
    // endregion generated by tools/shim-gen
}
