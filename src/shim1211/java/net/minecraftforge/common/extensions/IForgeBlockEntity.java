// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.common.extensions;

import net.minecraft.class_1657;
import net.minecraft.class_238;
import net.minecraft.class_2487;
import net.minecraft.class_2535;
import net.minecraft.class_2622;
import net.minecraft.class_7225.class_7874;

public interface IForgeBlockEntity extends net.minecraftforge.common.capabilities.ICapabilityProvider {

    net.minecraft.class_238 INFINITE_EXTENT_AABB = null;

    default void onDataPacket(net.minecraft.class_2535 a0, net.minecraft.class_2622 a1, net.minecraft.class_7225.class_7874 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#onDataPacket，语义未实现");
    }
    default void handleUpdateTag(net.minecraft.class_2487 a0, net.minecraft.class_7225.class_7874 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#handleUpdateTag，语义未实现");
    }
    default void onChunkUnloaded() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#onChunkUnloaded，语义未实现");
    }
    default void onLoad() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#onLoad，语义未实现");
    }
    default net.minecraft.class_238 getRenderBoundingBox() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#getRenderBoundingBox，语义未实现");
    }
    default void requestModelDataUpdate() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#requestModelDataUpdate，语义未实现");
    }
    default net.minecraftforge.client.model.data.ModelData getModelData() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#getModelData，语义未实现");
    }
    default boolean hasCustomOutlineRendering(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockEntity#hasCustomOutlineRendering，语义未实现");
    }
}
