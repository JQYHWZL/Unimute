package net.minecraftforge.network.simple;

import dev.unimute.failure.HostCodes;
import dev.unimute.failure.Refusals;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.class_2540;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/**
 * 一条通道上的「编号 → 消息类型」编解码表（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.network.simple.IndexedMessageCodec}）。
 *
 * <p><b>已实现</b>：
 * <ul>
 *   <li>按编号 / 类型双向登记（重复编号与重复类型立刻拒绝）；</li>
 *   <li>{@link #build(Object, class_2540)}：按消息类型找到处理器，调它自己的编码器把负载写进
 *       {@code FriendlyByteBuf}，返回消息编号；</li>
 *   <li>{@link #consume(class_2540, int, Supplier)}：按编号找回处理器、校验方向、调它自己的解码器，
 *       再把还原出来的消息交给模组的处理器——与上游 {@code tryEncode}/{@code tryDecode} 同一条路。</li>
 * </ul>
 *
 * <p><b>线上字节格式与上游一致</b>：编号是一个无符号字节（上游 {@code consume} 用
 * {@code readUnsignedByte} 读它），其后是编码器写出的负载；{@code build} 只写负载并返回编号，
 * 编号由发送侧放进包的首字节。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class IndexedMessageCodec {

    private final String channelName;

    private final Map<Integer, MessageHandler<?>> byIndex = new ConcurrentHashMap<>();

    private final Map<Class<?>, MessageHandler<?>> byType = new ConcurrentHashMap<>();

    public IndexedMessageCodec() {
        this("<未命名通道>");
    }

    IndexedMessageCodec(String channelName) {
        this.channelName = Objects.requireNonNull(channelName, "channelName");
    }

    /** 上游：按消息实例的类型找处理器；没登记过返回 {@code null}（上游同样如此，由调用方拒绝）。 */
    public <MSG> MessageHandler<MSG> findMessageType(MSG message) {
        Objects.requireNonNull(message, "消息");
        @SuppressWarnings("unchecked")
        MessageHandler<MSG> handler = (MessageHandler<MSG>) byType.get(message.getClass());
        return handler;
    }

    /** 上游：把消息的负载写进 buffer 并返回它的编号。 */
    public <MSG> int build(MSG message, class_2540 to) {
        Objects.requireNonNull(message, "消息");
        Objects.requireNonNull(to, "缓冲区");
        MessageHandler<MSG> handler = findMessageType(message);
        if (handler == null) {
            throw new IllegalArgumentException("消息类型 " + message.getClass().getName() + " 没有在通道 " + channelName
                    + " 上登记：发未登记的消息没有对方能解的编号（上游同样拒发）");
        }
        handler.getEncoder().accept(message, to);
        return handler.getIndex();
    }

    /**
     * 上游：收一条消息——编号已经在外面读好，这里按编号找处理器、校验方向、解码并交给模组的处理器。
     */
    void consume(class_2540 from, int index, Supplier<NetworkEvent.Context> source) {
        Objects.requireNonNull(from, "入站缓冲区");
        Objects.requireNonNull(source, "上下文供应者");
        if (!from.isReadable()) {
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_INDEX_INVALID + ": 通道 " + channelName
                    + " 收到空负载（编号 " + index + "），读不出消息内容");
        }
        MessageHandler<?> handler = byIndex.get(index);
        if (handler == null) {
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_INDEX_INVALID + ": 通道 " + channelName
                    + " 收到编号 " + index + "，但该编号没有登记任何消息（上游对无效判别字节同样拒收）");
        }
        NetworkEvent.Context context = source.get();
        Optional<NetworkDirection> allowed = handler.getDirection();
        if (allowed.isPresent() && allowed.get() != context.getDirection()) {
            throw new IllegalArgumentException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED + ": 通道 " + channelName
                    + " 的消息 " + handler.getMessageType().getName() + " 只允许方向 " + allowed.get()
                    + "，但这次投递的方向是 " + context.getDirection());
        }
        handler.dispatch(from, source);
    }

    /** 登记一条消息；编号或类型重复即拒。 */
    <MSG> MessageHandler<MSG> addCodec(
            int id,
            Class<MSG> messageType,
            BiConsumer<MSG, class_2540> encoder,
            Function<class_2540, MSG> decoder,
            BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer,
            Optional<NetworkDirection> networkDirection) {
        MessageHandler<MSG> handler =
                new MessageHandler<>(id, messageType, encoder, decoder, messageConsumer, networkDirection);
        MessageHandler<?> sameIndex = byIndex.putIfAbsent(id, handler);
        if (sameIndex != null) {
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_INDEX_DUPLICATE + ": 通道 " + channelName
                    + " 的编号 " + id + " 已经被 " + sameIndex.getMessageType().getName()
                    + " 占用，再登记 " + messageType.getName() + " 会让其中一条永远收不到");
        }
        MessageHandler<?> sameType = byType.putIfAbsent(messageType, handler);
        if (sameType != null) {
            byIndex.remove(id, handler);
            throw new IllegalArgumentException(Refusals.NETWORK_MESSAGE_TYPE_DUPLICATE + ": 通道 " + channelName
                    + " 的消息类型 " + messageType.getName() + " 已经用编号 " + sameType.getIndex()
                    + " 登记过，重复登记会让两条编号指向同一个类型");
        }
        return handler;
    }

    Set<Integer> registeredIndexes() {
        return Set.copyOf(byIndex.keySet());
    }

    /**
     * 一条已登记的消息。上游是包内可见的；我们声明成 {@code public}——返回值类型是公开 API 的一部分，
     * 包内可见会让「模组把它赋给一个可推断的变量」在链接期变成 {@code IllegalAccessError}。
     */
    public static class MessageHandler<MSG> {

        private final int index;

        private final Class<MSG> messageType;

        private final BiConsumer<MSG, class_2540> encoder;

        private final Function<class_2540, MSG> decoder;

        private final BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer;

        private final Optional<NetworkDirection> networkDirection;

        private Optional<BiConsumer<MSG, Integer>> loginIndexSetter = Optional.empty();

        private Optional<Function<MSG, Integer>> loginIndexGetter = Optional.empty();

        /** 上游（内部类）构造器在字节码里带外部实例：参数表与上游一致。 */
        public MessageHandler(
                IndexedMessageCodec outer,
                int index,
                Class<MSG> messageType,
                BiConsumer<MSG, class_2540> encoder,
                Function<class_2540, MSG> decoder,
                BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer,
                Optional<NetworkDirection> networkDirection) {
            this(index, messageType, encoder, decoder, messageConsumer, networkDirection);
        }

        /** 上游构造器把消费者与方向一起收。 */
        public MessageHandler(
                int index,
                Class<MSG> messageType,
                BiConsumer<MSG, class_2540> encoder,
                Function<class_2540, MSG> decoder,
                BiConsumer<MSG, Supplier<NetworkEvent.Context>> messageConsumer,
                Optional<NetworkDirection> networkDirection) {
            this.index = index;
            this.messageType = Objects.requireNonNull(messageType, "消息类型");
            this.encoder = Objects.requireNonNull(encoder, "编码器");
            this.decoder = Objects.requireNonNull(decoder, "解码器");
            this.messageConsumer = messageConsumer;
            this.networkDirection = Objects.requireNonNull(networkDirection, "方向");
        }

        /** 这个处理器登记的编号。 */
        public int getIndex() {
            return index;
        }

        /** 这个消息的类型。 */
        public Class<MSG> getMessageType() {
            return messageType;
        }

        /** 编码器（上游可为空，我们的 {@code registerMessage} 要求非空）。 */
        public BiConsumer<MSG, class_2540> getEncoder() {
            return encoder;
        }

        /** 解码器（同上）。 */
        public Function<class_2540, MSG> getDecoder() {
            return decoder;
        }

        Optional<NetworkDirection> getDirection() {
            return networkDirection;
        }

        /** 上游 {@code getLoginIndexGetter()}：登录序号读取器。 */
        public Optional<Function<MSG, Integer>> getLoginIndexGetter() {
            return this.loginIndexGetter;
        }

        void setLoginIndexGetter(Function<MSG, Integer> getter) {
            this.loginIndexGetter = Optional.of(getter);
        }

        Optional<BiConsumer<MSG, Integer>> getLoginIndexSetter() {
            return this.loginIndexSetter;
        }

        void setLoginIndexSetter(BiConsumer<MSG, Integer> setter) {
            this.loginIndexSetter = Optional.of(setter);
        }

        /** 解码并把消息交给模组的处理器（入站路径的唯一出口）。 */
        void dispatch(class_2540 from, Supplier<NetworkEvent.Context> source) {
            if (messageConsumer == null) {
                throw new IllegalStateException(HostCodes.NETWORK_CONTEXT_UNSUPPORTED + ": 通道消息 "
                        + messageType.getName() + "（编号 " + index + "）只有编解码器、没有登记处理器，无法派发");
            }
            MSG message = decoder.apply(from);
            messageConsumer.accept(message, source);
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public IndexedMessageCodec(net.minecraftforge.network.NetworkInstance a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.network.simple.IndexedMessageCodec#<init>(Lnet/minecraftforge/network/NetworkInstance;)V");
    }
    // endregion generated by tools/shim-gen
}
