// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/ItemStackedOnOtherEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
public class ItemStackedOnOtherEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1799 carriedItem;
    private final net.minecraft.class_1799 stackedOnItem;
    private final net.minecraft.class_1735 slot;
    private final net.minecraft.class_5536 action;
    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_5630 carriedSlotAccess;

    
    public ItemStackedOnOtherEvent(net.minecraft.class_1799 carriedItem, net.minecraft.class_1799 stackedOnItem, net.minecraft.class_1735 slot, net.minecraft.class_5536 action, net.minecraft.class_1657 player, net.minecraft.class_5630 carriedSlotAccess) {
        this.carriedItem = carriedItem;
        this.stackedOnItem = stackedOnItem;
        this.slot = slot;
        this.action = action;
        this.player = player;
        this.carriedSlotAccess = carriedSlotAccess;
    }

    
    public net.minecraft.class_1799 getCarriedItem() {
        return carriedItem;
    }

    
    public net.minecraft.class_1799 getStackedOnItem() {
        return stackedOnItem;
    }

    
    public net.minecraft.class_1735 getSlot() {
        return slot;
    }

    
    public net.minecraft.class_5536 getClickAction() {
        return action;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    
    public net.minecraft.class_5630 getCarriedSlotAccess() {
        return carriedSlotAccess;
    }
}
