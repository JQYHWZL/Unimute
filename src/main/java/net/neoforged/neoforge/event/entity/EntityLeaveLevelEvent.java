// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/EntityLeaveLevelEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import net.neoforged.neoforge.common.NeoForge;
public class EntityLeaveLevelEvent extends EntityEvent {
    private final net.minecraft.class_1937 level;

    public EntityLeaveLevelEvent(net.minecraft.class_1297 entity, net.minecraft.class_1937 level) {
        super(entity);
        this.level = level;
    }

    
    public net.minecraft.class_1937 getLevel() {
        return level;
    }
}
