// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/MovementInputUpdateEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
public class MovementInputUpdateEvent extends PlayerEvent {
    private final net.minecraft.class_744 input;

    
    public MovementInputUpdateEvent(net.minecraft.class_1657 player, net.minecraft.class_744 input) {
        super(player);
        this.input = input;
    }

    
    public net.minecraft.class_744 getInput() {
        return input;
    }
}
