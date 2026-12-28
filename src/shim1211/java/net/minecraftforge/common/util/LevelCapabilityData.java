package net.minecraftforge.common.util;

import net.minecraft.class_18;
import net.minecraft.class_2487;
import org.jetbrains.annotations.Nullable;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.LevelCapabilityData}：
 * 把整个世界的能力数据（{@code INBTSerializable}）挂到 {@code SavedData} 上存盘。
 *
 * <p>语义：{@code load(tag, serializable)} 建对象并读入；{@code read(tag)} 在 serializable 已就位时
 * 立刻反序列化，否则暂存待 {@code setCapabilities} 再套用；{@code save(tag)} 用 serializable 的
 * {@code serializeNBT()} 覆盖传入 tag；{@code isDirty()} 恒为 true（上游同：世界能力随时可能变）。
 */
public class LevelCapabilityData extends class_18 {

    public static final String ID = "capabilities";

    private INBTSerializable<class_2487> serializable;
    private class_2487 capNBT;

    public LevelCapabilityData(@Nullable INBTSerializable<class_2487> serializable) {
        this.serializable = serializable;
    }

    public static LevelCapabilityData load(class_2487 tag, @Nullable INBTSerializable<class_2487> serializable) {
        LevelCapabilityData data = new LevelCapabilityData(serializable);
        data.read(tag);
        return data;
    }

    public void read(class_2487 nbt) {
        this.capNBT = nbt;
        if (this.serializable != null) {
            this.serializable.deserializeNBT(this.capNBT);
            this.capNBT = null;
        }
    }

    @Override
    public class_2487 method_75(class_2487 nbt) {
        if (this.serializable != null) {
            nbt = this.serializable.serializeNBT();
        }
        return nbt;
    }

    @Override
    public boolean method_79() {
        return true;
    }

    public void setCapabilities(INBTSerializable<class_2487> capabilities) {
        this.serializable = capabilities;
        if (this.capNBT != null && this.serializable != null) {
            this.serializable.deserializeNBT(this.capNBT);
            this.capNBT = null;
        }
    }
    // region forge1211gen net/minecraftforge/common/util/LevelCapabilityData
    public  static net.minecraftforge.common.util.LevelCapabilityData compute(net.minecraft.class_26 a0, net.minecraftforge.common.util.INBTSerializable a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.LevelCapabilityData#compute(Lnet/minecraft/class_26;Lnet/minecraftforge/common/util/INBTSerializable;)Lnet/minecraftforge/common/util/LevelCapabilityData;");
    }
    public boolean isDirty() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.LevelCapabilityData#isDirty()Z");
    }
    public net.minecraft.class_2487 save(net.minecraft.class_2487 a0, net.minecraft.class_7225.class_7874 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.LevelCapabilityData#save(Lnet/minecraft/class_2487;Lnet/minecraft/class_7225.class_7874;)Lnet/minecraft/class_2487;");
    }
    // endregion forge1211gen
    public net.minecraft.class_2487 method_75(net.minecraft.class_2487 a0, net.minecraft.class_7225.class_7874 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 SavedData.save 签名改了，语义未实现");
    }
}
