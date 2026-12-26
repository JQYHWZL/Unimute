// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/tick/PlayerTickEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.tick;

import net.neoforged.neoforge.event.entity.player.PlayerEvent;
public abstract class PlayerTickEvent extends PlayerEvent {
    protected PlayerTickEvent(net.minecraft.class_1657 player) {
        super(player);
    }

    
    public static class Pre extends PlayerTickEvent {
        public Pre(net.minecraft.class_1657 player) {
            super(player);
        }
    }

    
    public static class Post extends PlayerTickEvent {
        public Post(net.minecraft.class_1657 player) {
            super(player);
        }
    }
}
