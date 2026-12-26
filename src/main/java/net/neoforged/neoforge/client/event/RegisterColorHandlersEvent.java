// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterColorHandlersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.collect.ImmutableList;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
public abstract class RegisterColorHandlersEvent extends Event implements IModBusEvent {
    
    protected RegisterColorHandlersEvent() {}

    
    public static class Block extends RegisterColorHandlersEvent {
        private final net.minecraft.class_324 blockColors;

        
        public Block(net.minecraft.class_324 blockColors) {
            this.blockColors = blockColors;
        }

        
        public net.minecraft.class_324 getBlockColors() {
            return blockColors;
        }

        
        public void register(net.minecraft.class_322 blockColor, net.minecraft.class_2248... blocks) {
            blockColors.method_1690(blockColor, blocks);
        }
    }

    
    public static class Item extends RegisterColorHandlersEvent {
        private final net.minecraft.class_325 itemColors;
        private final net.minecraft.class_324 blockColors;

        
        public Item(net.minecraft.class_325 itemColors, net.minecraft.class_324 blockColors) {
            this.itemColors = itemColors;
            this.blockColors = blockColors;
        }

        
        public net.minecraft.class_325 getItemColors() {
            return itemColors;
        }

        
        public net.minecraft.class_324 getBlockColors() {
            return blockColors;
        }

        
        public void register(net.minecraft.class_326 itemColor, net.minecraft.class_1935... items) {
            itemColors.method_1708(itemColor, items);
        }
    }

    
    public static class ColorResolvers extends RegisterColorHandlersEvent {
        private final ImmutableList.Builder<net.minecraft.class_6539> builder;

        
        public ColorResolvers(ImmutableList.Builder<net.minecraft.class_6539> builder) {
            this.builder = builder;
        }

        public void register(net.minecraft.class_6539 resolver) {
            this.builder.add(resolver);
        }
    }
}
