package net.fabricmc.fabric.impl.transfer.item;

public abstract class ComposterWrapper extends net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant {
    public abstract class BottomStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.ExtractionOnlyStorage, net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage {
    }
    public abstract class TopStorage extends java.lang.Object implements net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage {
    }
    public abstract class WorldLocation {
    }
}
