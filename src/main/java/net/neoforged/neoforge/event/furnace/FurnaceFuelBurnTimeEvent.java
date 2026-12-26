// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/furnace/FurnaceFuelBurnTimeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.furnace;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
public class FurnaceFuelBurnTimeEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1799 itemStack;
    
    private final net.minecraft.class_3956<?> recipeType;
    private int burnTime;

    public FurnaceFuelBurnTimeEvent(net.minecraft.class_1799 itemStack, int burnTime,  net.minecraft.class_3956<?> recipeType) {
        this.itemStack = itemStack;
        this.burnTime = burnTime;
        this.recipeType = recipeType;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return itemStack;
    }

    
    
    public net.minecraft.class_3956<?> getRecipeType() {
        return recipeType;
    }

    
    public void setBurnTime(int burnTime) {
        if (burnTime >= 0) {
            this.burnTime = burnTime;
            setCanceled(true);
        }
    }

    
    public int getBurnTime() {
        return burnTime;
    }
}
