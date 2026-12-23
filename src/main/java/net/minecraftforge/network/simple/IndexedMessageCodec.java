package net.minecraftforge.network.simple;

import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.class_2540;

/**
 * 一条通道上的「编号 → 消息类型」编解码表（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.network.simple.IndexedMessageCodec}）。
 *
 * <p>模组的字节码只引用两样东西：{@code registerMessage(...)} 的返回值类型
 * （{@code IndexedMessageCodec$MessageHandler}）与本类名本身。返回值通常被丢掉，
 * 但**类型必须存在**：模组若写 {@code var h = channel.registerMessage(...)}，缺类就是链接期失败。
 *
 * <p><b>已实现</b>：{@link MessageHandler} 的构造与四个只读属性（编号、类型、编码器、解码器）。
 * <b>未实现</b>：字节级编解码与派发（{@code build} / {@code consume} / {@code findIndex}）——
 * 它们要真的有一条连接，而那正是我们还没有的东西（见 {@code SimpleChannel} 的发送面注释）。
 * 这里不声明那些方法，而不是声明成空壳：声明了就会有模组真的调到它。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class IndexedMessageCodec {

    public IndexedMessageCodec() {}

    /**
     * 一条已登记的消息。上游是包内可见的；我们声明成 {@code public}——返回值类型是公开 API 的一部分，
     * 包内可见会让「模组把它赋给一个可推断的变量」在链接期变成 {@code IllegalAccessError}。
     */
    public static class MessageHandler<MSG> {

        private final int index;

        private final Class<MSG> messageType;

        private final BiConsumer<MSG, class_2540> encoder;

        private final Function<class_2540, MSG> decoder;

        public MessageHandler(
                int index,
                Class<MSG> messageType,
                BiConsumer<MSG, class_2540> encoder,
                Function<class_2540, MSG> decoder) {
            this.index = index;
            this.messageType = messageType;
            this.encoder = encoder;
            this.decoder = decoder;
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
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code findMessageType(Ljava/lang/Object;)Lnet/minecraftforge/network/simple/IndexedMessageCodec$MessageHandler;}；未实现，调用即抛。 */
    public net.minecraftforge.network.simple.IndexedMessageCodec.MessageHandler findMessageType(java.lang.Object a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.simple.IndexedMessageCodec member=findMessageType capability=stub");
    }
}
