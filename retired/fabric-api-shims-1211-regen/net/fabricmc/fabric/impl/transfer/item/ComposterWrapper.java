package net.fabricmc.fabric.impl.transfer.item;

public abstract class ComposterWrapper extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant {
    public abstract class BottomStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.ExtractionOnlyStorage, net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage {
        public long extract(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#extract(Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
        }
        public long getAmount() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#getAmount()J");
        }
        public long getCapacity() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#getCapacity()J");
        }
        public net.fabricmc.fabric.api.transfer.v1.item.ItemVariant getResource() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#getResource()Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;");
        }
        public boolean isResourceBlank() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#isResourceBlank()Z");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$BottomStorage#toString()Ljava/lang/String;");
        }
    }
    public abstract class TopStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage {
        public long insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$TopStorage#insert(Lnet/fabricmc/fabric/api/transfer/v1/item/ItemVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$TopStorage#toString()Ljava/lang/String;");
        }
    }
    public abstract class WorldLocation {
        public final boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$WorldLocation#equals(Ljava/lang/Object;)Z");
        }
        public final int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$WorldLocation#hashCode()I");
        }
        public net.minecraft.class_2338 pos() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$WorldLocation#pos()Lnet/minecraft/class_2338;");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$WorldLocation#toString()Ljava/lang/String;");
        }
        public net.minecraft.class_1937 world() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper$WorldLocation#world()Lnet/minecraft/class_1937;");
        }
    }
    public static net.fabricmc.fabric.api.transfer.v1.storage.Storage get(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/item/ComposterWrapper#get(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;)Lnet/fabricmc/fabric/api/transfer/v1/storage/Storage;");
    }
}
