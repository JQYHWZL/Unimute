package net.fabricmc.fabric.impl.transfer.item;

public abstract class PlayerInventoryStorageImpl extends net.fabricmc.fabric.impl.transfer.item.InventoryStorageImpl implements net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage {
    public abstract class DroppedStacks extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant {
        public abstract class Entry {
            public long amount() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#amount()J");
            }
            public final boolean equals(java.lang.Object a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#equals(Ljava/lang/Object;)Z");
            }
            public final int hashCode() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#hashCode()I");
            }
            public net.fabricmc.fabric.api.transfer.v1.item.ItemVariant key() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#key()Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;");
            }
            public boolean retainOwnership() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#retainOwnership()Z");
            }
            public boolean throwRandomly() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#throwRandomly()Z");
            }
            public final java.lang.String toString() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl$DroppedStacks$Entry#toString()Ljava/lang/String;");
            }
        }
    }
    public net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage getHandSlot(net.minecraft.class_1268 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#getHandSlot(Lnet/minecraft/class_1268;)Lnet/fabricmc/fabric/api/transfer/v1/storage/base/SingleSlotStorage;");
    }

    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#toString()Ljava/lang/String;");
    }
    public void drop(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant a0, long a1, boolean a2, boolean a3, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#drop(Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;JZZLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)V");
    }
    public long insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#insert(Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
    }
    public long offer(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/PlayerInventoryStorageImpl#offer(Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
    }
}
