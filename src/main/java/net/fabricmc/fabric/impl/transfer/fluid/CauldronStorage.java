package net.fabricmc.fabric.impl.transfer.fluid;

public abstract class CauldronStorage extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant implements net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage {
    public abstract class WorldLocation {
        public final boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage$WorldLocation#equals(Ljava/lang/Object;)Z");
        }
        public final int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage$WorldLocation#hashCode()I");
        }
        public net.minecraft.class_2338 pos() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage$WorldLocation#pos()Lnet/minecraft/class_2338;");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage$WorldLocation#toString()Ljava/lang/String;");
        }
        public net.minecraft.class_1937 world() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage$WorldLocation#world()Lnet/minecraft/class_1937;");
        }
    }
    public net.minecraft.class_2680 createSnapshot() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#createSnapshot()Lnet/minecraft/class_2680;");
    }

    public static net.fabricmc.fabric.impl.transfer.fluid.CauldronStorage get(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#get(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;)Lnet/fabricmc/fabric/impl/transfer/fluid/CauldronStorage;");
    }

    public net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant getResource() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#getResource()Lnet/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant;");
    }

    public void onFinalCommit() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#onFinalCommit()V");
    }

    public void readSnapshot(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#readSnapshot(Lnet/minecraft/class_2680;)V");
    }

    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#toString()Ljava/lang/String;");
    }
    public long extract(net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#extract(Lnet/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
    }
    public long getAmount() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#getAmount()J");
    }
    public long getCapacity() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#getCapacity()J");
    }
    public long insert(net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant a0, long a1, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#insert(Lnet/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant;JLnet/fabricmc/fabric/api/transfer/v1/transaction/TransactionContext;)J");
    }
    public boolean isResourceBlank() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/transfer/fluid/CauldronStorage#isResourceBlank()Z");
    }
}
