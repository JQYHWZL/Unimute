// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/village/WandererTradesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.village;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
public class WandererTradesEvent extends Event {
    protected List<ItemListing> generic;
    protected List<ItemListing> rare;
    private final net.minecraft.class_5455 registryAccess;

    
    @Deprecated(forRemoval = true, since = "1.21.1")
    public WandererTradesEvent(List<ItemListing> generic, List<ItemListing> rare) {
        this(generic, rare, net.minecraft.class_5455.EMPTY);
    }

    
    public WandererTradesEvent(List<ItemListing> generic, List<ItemListing> rare, net.minecraft.class_5455 registryAccess) {
        this.generic = generic;
        this.rare = rare;
        this.registryAccess = registryAccess;
    }

    public List<ItemListing> getGenericTrades() {
        return generic;
    }

    public List<ItemListing> getRareTrades() {
        return rare;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
