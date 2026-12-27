package net.minecraftforge.common.util;

import net.minecraft.class_2520;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.INBTSerializable}。
 *
 * <p>形参上界是 {@code class_2520}（{@code net.minecraft.nbt.Tag}）——上游就是这个上界，
 * 写成 {@code Object} 会让实现了它的模组类在链接期找不到同一方法签名。
 */
public interface INBTSerializable<T extends class_2520> {

    /** 把状态写成 NBT。 */
    T serializeNBT();

    /** 从 NBT 读回状态（上游不要求深拷贝，读方要自己 copy 的情况由调用方处理）。 */
    void deserializeNBT(T tag);
    // region forge1211gen2 net/minecraftforge/common/util/INBTSerializable
    default void deserializeNBT(net.minecraft.class_7225.class_7874 a0, net.minecraft.class_2520 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.INBTSerializable#deserializeNBT(Lnet/minecraft/class_7225$class_7874;Lnet/minecraft/class_2520;)V");
    }
    default net.minecraft.class_2520 serializeNBT(net.minecraft.class_7225.class_7874 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.INBTSerializable#serializeNBT(Lnet/minecraft/class_7225$class_7874;)Lnet/minecraft/class_2520;");
    }
    // endregion forge1211gen2
}
