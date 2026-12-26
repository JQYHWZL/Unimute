// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterRecipeBookCategoriesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.collect.ImmutableList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterRecipeBookCategoriesEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_314, ImmutableList<net.minecraft.class_314>> aggregateCategories;
    private final Map<net.minecraft.class_5421, ImmutableList<net.minecraft.class_314>> typeCategories;
    private final Map<net.minecraft.class_3956<?>, Function<net.minecraft.class_8786<?>, net.minecraft.class_314>> recipeCategoryLookups;

    
    public RegisterRecipeBookCategoriesEvent(
            Map<net.minecraft.class_314, ImmutableList<net.minecraft.class_314>> aggregateCategories,
            Map<net.minecraft.class_5421, ImmutableList<net.minecraft.class_314>> typeCategories,
            Map<net.minecraft.class_3956<?>, Function<net.minecraft.class_8786<?>, net.minecraft.class_314>> recipeCategoryLookups) {
        this.aggregateCategories = aggregateCategories;
        this.typeCategories = typeCategories;
        this.recipeCategoryLookups = recipeCategoryLookups;
    }

    
    public void registerAggregateCategory(net.minecraft.class_314 category, List<net.minecraft.class_314> others) {
        aggregateCategories.put(category, ImmutableList.copyOf(others));
    }

    
    public void registerBookCategories(net.minecraft.class_5421 type, List<net.minecraft.class_314> categories) {
        typeCategories.put(type, ImmutableList.copyOf(categories));
    }

    
    public void registerRecipeCategoryFinder(net.minecraft.class_3956<?> type, Function<net.minecraft.class_8786<?>, net.minecraft.class_314> lookup) {
        recipeCategoryLookups.put(type, lookup);
    }
}
