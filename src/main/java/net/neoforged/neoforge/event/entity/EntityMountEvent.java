// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityMountEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class EntityMountEvent extends EntityEvent implements ICancellableEvent {
    private final net.minecraft.class_1297 entityMounting;
    private final net.minecraft.class_1297 entityBeingMounted;
    private final net.minecraft.class_1937 level;

    private final boolean isMounting;

    public EntityMountEvent(net.minecraft.class_1297 entityMounting, net.minecraft.class_1297 entityBeingMounted, net.minecraft.class_1937 level, boolean isMounting) {
        super(entityMounting);
        this.entityMounting = entityMounting;
        this.entityBeingMounted = entityBeingMounted;
        this.level = level;
        this.isMounting = isMounting;
    }

    public boolean isMounting() {
        return isMounting;
    }

    public boolean isDismounting() {
        return !isMounting;
    }

    public net.minecraft.class_1297 getEntityMounting() {
        return entityMounting;
    }

    public net.minecraft.class_1297 getEntityBeingMounted() {
        return entityBeingMounted;
    }

    public net.minecraft.class_1937 getLevel() {
        return level;
    }
}
