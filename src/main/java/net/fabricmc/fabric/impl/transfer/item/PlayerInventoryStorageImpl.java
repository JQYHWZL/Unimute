package net.fabricmc.fabric.impl.transfer.item;

public abstract class PlayerInventoryStorageImpl extends net.fabricmc.fabric.impl.transfer.item.InventoryStorageImpl implements net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage {
    public abstract class DroppedStacks extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant {
        public abstract class Entry {
        }
    }
    public net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage getHandSlot(net.minecraft.class_1268 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#getHandSlot(Lnet/minecraft/class_1268;)Lnet/fabricmc/fabric/api/transfer/v1/storage/base/SingleSlotStorage;");
    }

    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#toString()Ljava/lang/String;");
    }
}
