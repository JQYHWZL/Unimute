// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityTravelToDimensionEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
public class EntityTravelToDimensionEvent extends EntityEvent implements ICancellableEvent {
    private final net.minecraft.class_5321<net.minecraft.class_1937> dimension;

    public EntityTravelToDimensionEvent(net.minecraft.class_1297 entity, net.minecraft.class_5321<net.minecraft.class_1937> dimension) {
        super(entity);
        this.dimension = dimension;
    }

    public net.minecraft.class_5321<net.minecraft.class_1937> getDimension() {
        return dimension;
    }
}
