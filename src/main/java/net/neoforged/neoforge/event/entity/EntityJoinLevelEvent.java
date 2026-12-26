// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityJoinLevelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class EntityJoinLevelEvent extends EntityEvent implements ICancellableEvent {
    private final net.minecraft.class_1937 level;
    private final boolean loadedFromDisk;

    public EntityJoinLevelEvent(net.minecraft.class_1297 entity, net.minecraft.class_1937 level) {
        this(entity, level, false);
    }

    public EntityJoinLevelEvent(net.minecraft.class_1297 entity, net.minecraft.class_1937 level, boolean loadedFromDisk) {
        super(entity);
        this.level = level;
        this.loadedFromDisk = loadedFromDisk;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }

    
    public boolean loadedFromDisk() {
        return loadedFromDisk;
    }
}
