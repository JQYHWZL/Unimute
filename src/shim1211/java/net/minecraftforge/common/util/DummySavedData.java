package net.minecraftforge.common.util;

import net.minecraft.class_18;
import net.minecraft.class_2487;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.DummySavedData}：
 * 一个「不写盘」的 {@code SavedData} 占位实例（上游单例 {@code DUMMY}，{@code save} 返回 null，
 * 表示没有内容要落到 {@code data/} 里）。
 */
public class DummySavedData extends class_18 {

    public static final DummySavedData DUMMY = new DummySavedData();

    private DummySavedData() {
    }

    // region forge1211gen net/minecraftforge/common/util/DummySavedData
    public net.minecraft.class_2487 save(net.minecraft.class_2487 a0, net.minecraft.class_7225.class_7874 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.DummySavedData#save(Lnet/minecraft/class_2487;Lnet/minecraft/class_7225.class_7874;)Lnet/minecraft/class_2487;");
    }
    // endregion forge1211gen
    public net.minecraft.class_2487 method_75(net.minecraft.class_2487 a0, net.minecraft.class_7225.class_7874 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 SavedData.save 签名改了，语义未实现");
    }
}
