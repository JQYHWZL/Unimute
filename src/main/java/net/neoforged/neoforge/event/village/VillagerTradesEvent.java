// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/village/VillagerTradesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.village;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
public class VillagerTradesEvent extends Event {
    protected Int2ObjectMap<List<ItemListing>> trades;
    protected net.minecraft.class_3852 type;
    private final net.minecraft.class_5455 registryAccess;

    
    @Deprecated(forRemoval = true, since = "1.21.1")
    public VillagerTradesEvent(Int2ObjectMap<List<ItemListing>> trades, net.minecraft.class_3852 type) {
        this(trades, type, net.minecraft.class_5455.EMPTY);
    }

    
    public VillagerTradesEvent(Int2ObjectMap<List<ItemListing>> trades, net.minecraft.class_3852 type, net.minecraft.class_5455 registryAccess) {
        this.trades = trades;
        this.type = type;
        this.registryAccess = registryAccess;
    }

    public Int2ObjectMap<List<ItemListing>> getTrades() {
        return trades;
    }

    public net.minecraft.class_3852 getType() {
        return type;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
