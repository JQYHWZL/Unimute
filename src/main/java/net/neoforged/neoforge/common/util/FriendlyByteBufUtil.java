package net.neoforged.neoforge.common.util;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.common.util.FriendlyByteBufUtil}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/common/util/FriendlyByteBufUtil.java}。
 * <p>本类承载注入点面引用的 1 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class FriendlyByteBufUtil {
    private FriendlyByteBufUtil() {
    }

    /** 上游成员 {@code writeCustomData(Ljava/util/function/Consumer;Lnet/minecraft/class_5455;)[B}；语义未实现，调用即抛。 */
    public static byte[] writeCustomData(java.util.function.Consumer p0, net.minecraft.class_5455 p1) {
        io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
        net.minecraft.class_2540 buf = new net.minecraft.class_2540(raw);
        p0.accept(buf);
        byte[] data = new byte[raw.readableBytes()];
        raw.readBytes(data);
        raw.release();
        return data;
    }
}
