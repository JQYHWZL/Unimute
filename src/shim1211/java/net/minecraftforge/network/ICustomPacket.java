package net.minecraftforge.network;

import dev.unimute.failure.HostCodes;
import net.minecraft.class_2540;
import net.minecraft.class_2596;
import net.minecraft.class_2658;
import net.minecraft.class_2817;
import net.minecraft.class_2899;
import net.minecraft.class_2913;
import net.minecraft.class_2960;

/**
 * 自定义包的通用接口（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.network.ICustomPacket}）。
 *
 * <p>它是模组「自己的包就是原版 {@code CustomPayloadPacket} 的子类」这条老路的声明面：
 * 模组实现它、我们的 {@code NetworkHooks.onCustomPayload} 消费它。实现者只写两个 getter，
 * 其余走 {@code default}——所以这些 default 的语义必须与上游一致，不能「为了能加载」随便给。
 *
 * <p><b>已实现</b>：{@code getThis()}（上游就是 {@code (T) this}）。
 * {@code getInternalData()}/{@code getName()}/{@code getIndex()} 上游由 Forge 补丁写在四个原版包类上
 * （{@code Clientbound/ServerboundCustomPayloadPacket}、{@code Clientbound/ServerboundCustomQueryPacket}），
 * 本宿主不做成员注入，所以这里给 {@code default} 按运行期类型转发到四个类各自已有的读取口：
 * <ul>
 *   <li>{@code ClientboundCustomPayloadPacket}（{@code class_2658}）：{@code getInternalData()} 上游抄一份
 *       新 buffer（{@code Unpooled.buffer(readableBytes) + writeBytes(slice())}），不是直接给原字段；其余两个
 *       转调它的 {@code method_11456}/{@code method_11458}（{@code getIdentifier/getData}）；{@code getIndex} 恒
 *       {@code Integer.MAX_VALUE}（不是 -1，javap 原文 {@code ldc 2147483647}）。</li>
 *   <li>{@code ServerboundCustomPayloadPacket}（{@code class_2817}）：转调 {@code method_36169}/{@code method_36170}，
 *       {@code getIndex} 同样 {@code Integer.MAX_VALUE}。</li>
 *   <li>{@code ClientboundCustomQueryPacket}（{@code class_2899}）：{@code method_36176}/{@code method_36177}，
 *       序号 {@code method_12592}（{@code getTransactionId}）。</li>
 *   <li>{@code ServerboundCustomQueryPacket}（{@code class_2913}）：{@code getInternalData} 转调
 *       {@code method_36179}；{@code getIndex} 转调 {@code method_36178}；{@code getName} 上游恒返回
 *       {@code LoginWrapper.WRAPPER} = {@code fml:loginwrapper}（jar 里 {@code <clinit>} 的常量值）。</li>
 * </ul>
 * 范型之外的类（模组自己实现的 {@code ICustomPacket}）在三个 default 里都抛带码异常，不返回猜的值。
 *
 * <p><b>仍未实现</b>：{@code getDirection()}——上游靠 {@code NetworkDirection.directionFor(getClass())}，
 * 我们的 {@code NetworkDirection} 还没有那张类表；返回一个恒定方向比抛更糟（模组会按错方向分支）。
 */
public interface ICustomPacket<T extends class_2596> {

    /** 包体（原版包里的那个 buffer）。 */
    default class_2540 getInternalData() {
        if (this instanceof class_2658 packet) {
            class_2540 source = packet.method_11458();
            io.netty.buffer.ByteBuf copy = io.netty.buffer.Unpooled.buffer(source.readableBytes());
            copy.writeBytes(source.slice());
            return new class_2540(copy);
        }
        if (this instanceof class_2817 packet) {
            return packet.method_36170();
        }
        if (this instanceof class_2899 packet) {
            return packet.method_36177();
        }
        if (this instanceof class_2913 packet) {
            return packet.method_36179();
        }
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getInternalData() —— 宿主只认四个原版自定义包类，当前类型 "
                + getClass().getName());
    }

    /** 通道名。 */
    default class_2960 getName() {
        if (this instanceof class_2658 packet) {
            return packet.method_11456();
        }
        if (this instanceof class_2817 packet) {
            return packet.method_36169();
        }
        if (this instanceof class_2899 packet) {
            return packet.method_36176();
        }
        if (this instanceof class_2913) {
            return class_2960.method_60655("fml", "loginwrapper");
        }
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getName() —— 宿主只认四个原版自定义包类，当前类型 " + getClass().getName());
    }

    /**
     * 登录阶段的包序号；非登录包上游给 {@code Integer.MAX_VALUE}（{@code javap -c} 的 {@code ldc 2147483647}）。
     */
    default int getIndex() {
        if (this instanceof class_2899 packet) {
            return packet.method_12592();
        }
        if (this instanceof class_2913 packet) {
            return packet.method_36178();
        }
        if (this instanceof class_2658 || this instanceof class_2817) {
            return Integer.MAX_VALUE;
        }
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getIndex() —— 宿主只认四个原版自定义包类，当前类型 " + getClass().getName());
    }

    /**
     * 这个包的方向。
     *
     * <p>未实现：见类注释。上游的打法要认两个原版包类型，我们先不带猜测。
     */
    default NetworkDirection getDirection() {
        throw new UnsupportedOperationException(
                HostCodes.NETWORK_DIRECTION_UNSUPPORTED + ": ICustomPacket.getDirection() 需要按原版包类型判方向，"
                        + "我们还没有把两个 CustomPayloadPacket 的 intermediary 名核进索引；"
                        + "返回一个恒定方向比抛更糟（模组会按错方向分支）");
    }

    /** 上游的 {@code (T) this}：把这个接口当泛型包用。 */
    @SuppressWarnings("unchecked")
    default T getThis() {
        return (T) this;
    }
}
