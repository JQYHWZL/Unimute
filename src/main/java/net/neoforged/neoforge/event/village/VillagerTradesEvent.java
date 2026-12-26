// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/village/VillagerTradesEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.village;

import java.util.List;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
// fastutil 的顶层接口，上游有 import，移植时漏了。它在 `libs/fastutil-8.5.9.jar` 里真实存在，
// 所以这不是版本问题——`compile_view_gaps.py` 把它归到「能在依赖里找到同名类」那一档。
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
public class VillagerTradesEvent extends Event {
    protected Int2ObjectMap<List<net.minecraft.class_3853.class_1652>> trades;
    protected net.minecraft.class_3852 type;
    private final net.minecraft.class_5455 registryAccess;

    
    @Deprecated(forRemoval = true, since = "1.21.1")
    public VillagerTradesEvent(Int2ObjectMap<List<net.minecraft.class_3853.class_1652>> trades, net.minecraft.class_3852 type) {
        this(trades, type, net.minecraft.class_5455.field_40585);
    }

    
    public VillagerTradesEvent(Int2ObjectMap<List<net.minecraft.class_3853.class_1652>> trades, net.minecraft.class_3852 type, net.minecraft.class_5455 registryAccess) {
        this.trades = trades;
        this.type = type;
        this.registryAccess = registryAccess;
    }

    public Int2ObjectMap<List<net.minecraft.class_3853.class_1652>> getTrades() {
        return trades;
    }

    public net.minecraft.class_3852 getType() {
        return type;
    }

    public net.minecraft.class_5455 getRegistryAccess() {
        return registryAccess;
    }
}
