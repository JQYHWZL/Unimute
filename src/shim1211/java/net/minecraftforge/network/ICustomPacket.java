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
 * 自定义包的通用接口（1.21.1 线覆盖层）。
 *
 * <p>1.21.1 的四个原版自定义包类（{@code class_2658}/{@code class_2817}/{@code class_2899}/{@code class_2913}）
 * 都改成了 {@code final} 的 record（payload 形态），原版包不再能被模组继承成「自己的包」，
 * 四个类上的读取口（{@code method_11456}/{@code method_11458}/{@code method_36169} 等）也一并消失。
 * 所以这里不再做 1.20.1 那套「按原版类型分派」的转发，而是：**声明面保留 + 语义未实现即抛**
 * （码见 {@link HostCodes#NETWORK_DIRECTION_UNSUPPORTED}），不返回猜的值。
 */
public interface ICustomPacket<T extends class_2596> {

    /** 包体（1.21.1 的 payload API 未接，恒抛带码异常）。 */
    default class_2540 getInternalData() {
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getInternalData() —— 1.21.1 的自定义包改成了 CustomPacketPayload 记录，"
                + "本宿主尚未接入该读取口；当前类型 " + getClass().getName());
    }

    /** 通道名（同 {@link #getInternalData()}）。 */
    default class_2960 getName() {
        if ((Object) this instanceof class_2913) {
            return class_2960.method_60655("fml", "loginwrapper");
        }
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getName() —— 1.21.1 的自定义包改成了 CustomPacketPayload 记录，"
                + "本宿主尚未接入该读取口；当前类型 " + getClass().getName());
    }

    /** 登录阶段的包序号；非登录包上游给 {@code Integer.MAX_VALUE}。 */
    default int getIndex() {
        if ((Object) this instanceof class_2899 || (Object) this instanceof class_2913) {
            throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                    + ": ICustomPacket.getIndex() —— 1.21.1 的登录包记录组件读取口未接入；当前类型 "
                    + getClass().getName());
        }
        if ((Object) this instanceof class_2658 || (Object) this instanceof class_2817) {
            return Integer.MAX_VALUE;
        }
        throw new UnsupportedOperationException(HostCodes.NETWORK_DIRECTION_UNSUPPORTED
                + ": ICustomPacket.getIndex() —— 宿主只认四个原版自定义包类，当前类型 " + getClass().getName());
    }

    /** 这个包的方向（未实现：见类注释）。 */
    default NetworkDirection getDirection() {
        throw new UnsupportedOperationException(
                HostCodes.NETWORK_DIRECTION_UNSUPPORTED + ": ICustomPacket.getDirection() 需要按原版包类型判方向，"
                        + "1.21.1 的 payload 记录形态尚未接入；返回一个恒定方向比抛更糟（模组会按错方向分支）");
    }

    /** 上游的 {@code (T) this}：把这个接口当泛型包用。 */
    @SuppressWarnings("unchecked")
    default T getThis() {
        return (T) this;
    }
}
