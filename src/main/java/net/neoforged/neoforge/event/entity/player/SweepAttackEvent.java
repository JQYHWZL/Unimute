// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/SweepAttackEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.ItemAbilities;
public class SweepAttackEvent extends PlayerEvent implements ICancellableEvent {
    private final net.minecraft.class_1297 target;
    private final boolean isVanillaSweep;

    private boolean isSweeping;

    public SweepAttackEvent(net.minecraft.class_1657 player, net.minecraft.class_1297 target, boolean isVanillaSweep) {
        super(player);
        this.target = target;
        this.isSweeping = this.isVanillaSweep = isVanillaSweep;
    }

    
    public net.minecraft.class_1297 getTarget() {
        return this.target;
    }

    
    public boolean isVanillaSweep() {
        return this.isVanillaSweep;
    }

    
    public boolean isSweeping() {
        return this.isSweeping;
    }

    
    public void setSweeping(boolean sweep) {
        this.isSweeping = sweep;
    }
}
