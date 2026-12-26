// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/brewing/PlayerBrewedPotionEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.brewing;

import net.neoforged.neoforge.event.entity.player.PlayerEvent;
public class PlayerBrewedPotionEvent extends PlayerEvent {
    private final net.minecraft.class_1799 stack;

    public PlayerBrewedPotionEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 stack) {
        super(player);
        this.stack = stack;
    }

    
    public net.minecraft.class_1799 getStack() {
        return stack;
    }
}
