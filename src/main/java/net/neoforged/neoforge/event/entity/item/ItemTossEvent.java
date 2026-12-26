// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/item/ItemTossEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.item;

import net.neoforged.bus.api.ICancellableEvent;
public class ItemTossEvent extends ItemEvent implements ICancellableEvent {
    private final net.minecraft.class_1657 player;

    
    public ItemTossEvent(net.minecraft.class_1542 entityItem, net.minecraft.class_1657 player) {
        super(entityItem);
        this.player = player;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }
}
