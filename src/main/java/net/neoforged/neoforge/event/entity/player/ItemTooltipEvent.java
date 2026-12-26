// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/player/ItemTooltipEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.player;

import java.util.List;
public class ItemTooltipEvent extends PlayerEvent {
    private final net.minecraft.class_1836 flags;
    private final net.minecraft.class_1799 itemStack;
    private final List<net.minecraft.class_2561> toolTip;

    
    public ItemTooltipEvent(net.minecraft.class_1799 itemStack,  net.minecraft.class_1657 player, List<net.minecraft.class_2561> list, net.minecraft.class_1836 flags) {
        super(player);
        this.itemStack = itemStack;
        this.toolTip = list;
        this.flags = flags;
    }

    
    public net.minecraft.class_1836 getFlags() {
        return flags;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return itemStack;
    }

    
    public List<net.minecraft.class_2561> getToolTip() {
        return toolTip;
    }

    
    @Override
    
    public net.minecraft.class_1657 getEntity() {
        return super.getEntity();
    }

    
}
