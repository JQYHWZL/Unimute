// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/StatAwardEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
public class StatAwardEvent extends PlayerEvent implements ICancellableEvent {
    private net.minecraft.class_3445<?> stat;
    private int value;

    
    public StatAwardEvent(net.minecraft.class_1657 player, net.minecraft.class_3445<?> stat, int value) {
        super(player);
        this.stat = stat;
        this.value = value;
    }

    
    public net.minecraft.class_3445<?> getStat() {
        return stat;
    }

    
    public void setStat(net.minecraft.class_3445<?> stat) {
        this.stat = stat;
    }

    
    public int getValue() {
        return value;
    }

    
    public void setValue(int value) {
        this.value = value;
    }
}
