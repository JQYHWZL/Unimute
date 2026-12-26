// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderGuiLayerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class RenderGuiLayerEvent extends Event {
    private final net.minecraft.class_332 guiGraphics;
    private final net.minecraft.class_9779 partialTick;
    private final net.minecraft.class_2960 name;
    private final net.minecraft.class_9080.class_9081 layer;

    
    protected RenderGuiLayerEvent(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick, net.minecraft.class_2960 name, net.minecraft.class_9080.class_9081 layer) {
        this.guiGraphics = guiGraphics;
        this.partialTick = partialTick;
        this.name = name;
        this.layer = layer;
    }

    public net.minecraft.class_332 getGuiGraphics() {
        return guiGraphics;
    }

    public net.minecraft.class_9779 getPartialTick() {
        return partialTick;
    }

    public net.minecraft.class_2960 getName() {
        return name;
    }

    public net.minecraft.class_9080.class_9081 getLayer() {
        return layer;
    }

    
    public static class Pre extends RenderGuiLayerEvent implements ICancellableEvent {
        
        public Pre(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick, net.minecraft.class_2960 name, net.minecraft.class_9080.class_9081 layer) {
            super(guiGraphics, partialTick, name, layer);
        }
    }

    
    public static class Post extends RenderGuiLayerEvent {
        
        public Post(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick, net.minecraft.class_2960 name, net.minecraft.class_9080.class_9081 layer) {
            super(guiGraphics, partialTick, name, layer);
        }
    }
}
