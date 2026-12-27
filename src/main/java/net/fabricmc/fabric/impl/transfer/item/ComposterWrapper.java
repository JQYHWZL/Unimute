package net.fabricmc.fabric.impl.transfer.item;

public abstract class ComposterWrapper extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant {
    public abstract class BottomStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.ExtractionOnlyStorage, net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage {
    }
    public abstract class TopStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage {
    }
    public abstract class WorldLocation {
    }
    public net.fabricmc.fabric.api.transfer.v1.storage.Storage get(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper#get(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;)Lnet/fabricmc/fabric/api/transfer/v1/storage/Storage;");
    }
}
