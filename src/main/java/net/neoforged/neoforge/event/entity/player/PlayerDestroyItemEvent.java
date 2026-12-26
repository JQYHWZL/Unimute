// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/PlayerDestroyItemEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class PlayerDestroyItemEvent extends PlayerEvent {
    private final net.minecraft.class_1799 original;
    
    private final net.minecraft.class_1268 hand; 

    public PlayerDestroyItemEvent(net.minecraft.class_1657 player, net.minecraft.class_1799 original,  net.minecraft.class_1268 hand) {
        super(player);
        this.original = original;
        this.hand = hand;
    }

    public net.minecraft.class_1799 getOriginal() {
        return this.original;
    }

    
    public net.minecraft.class_1268 getHand() {
        return this.hand;
    }
}
