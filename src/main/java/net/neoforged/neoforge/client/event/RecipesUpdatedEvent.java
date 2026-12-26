// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RecipesUpdatedEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class RecipesUpdatedEvent extends Event {
    private final net.minecraft.class_1863 recipeManager;

    
    public RecipesUpdatedEvent(net.minecraft.class_1863 recipeManager) {
        this.recipeManager = recipeManager;
    }

    
    public net.minecraft.class_1863 getRecipeManager() {
        return recipeManager;
    }
}
