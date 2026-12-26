// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PermissionsChangedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
public class PermissionsChangedEvent extends PlayerEvent implements ICancellableEvent {
    private final int newLevel;
    private final int oldLevel;

    public PermissionsChangedEvent(net.minecraft.class_3222 player, int newLevel, int oldLevel) {
        super(player);
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
    }

    
    public int getNewLevel() {
        return newLevel;
    }

    
    public int getOldLevel() {
        return oldLevel;
    }
}
