// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/village/WandererTradesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.village;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
public class WandererTradesEvent extends Event {
    protected List<net.minecraft.class_3853.class_1652> generic;
    protected List<net.minecraft.class_3853.class_1652> rare;
    private final net.minecraft.class_5455 registryAccess;

    
    @Deprecated(forRemoval = true, since = "1.21.1")
    public WandererTradesEvent(List<net.minecraft.class_3853.class_1652> generic, List<net.minecraft.class_3853.class_1652> rare) {
        this(generic, rare, net.minecraft.class_5455.field_40585);
    }

    
    public WandererTradesEvent(List<net.minecraft.class_3853.class_1652> generic, List<net.minecraft.class_3853.class_1652> rare, net.minecraft.class_5455 registryAccess) {
        this.generic = generic;
        this.rare = rare;
        this.registryAccess = registryAccess;
    }

    public List<net.minecraft.class_3853.class_1652> getGenericTrades() {
        return generic;
    }

    public List<net.minecraft.class_3853.class_1652> getRareTrades() {
        return rare;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
