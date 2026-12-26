// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderGuiLayerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class RenderGuiLayerEvent extends Event {
    private final net.minecraft.class_332 guiGraphics;
    private final DeltaTracker partialTick;
    private final net.minecraft.class_2960 name;
    private final LayeredDraw.Layer layer;

    
    protected RenderGuiLayerEvent(net.minecraft.class_332 guiGraphics, DeltaTracker partialTick, net.minecraft.class_2960 name, LayeredDraw.Layer layer) {
        this.guiGraphics = guiGraphics;
        this.partialTick = partialTick;
        this.name = name;
        this.layer = layer;
    }

    public net.minecraft.class_332 getGuiGraphics() {
        return guiGraphics;
    }

    public DeltaTracker getPartialTick() {
        return partialTick;
    }

    public net.minecraft.class_2960 getName() {
        return name;
    }

    public LayeredDraw.Layer getLayer() {
        return layer;
    }

    
    public static class Pre extends RenderGuiLayerEvent implements ICancellableEvent {
        
        public Pre(net.minecraft.class_332 guiGraphics, DeltaTracker partialTick, net.minecraft.class_2960 name, LayeredDraw.Layer layer) {
            super(guiGraphics, partialTick, name, layer);
        }
    }

    
    public static class Post extends RenderGuiLayerEvent {
        
        public Post(net.minecraft.class_332 guiGraphics, DeltaTracker partialTick, net.minecraft.class_2960 name, LayeredDraw.Layer layer) {
            super(guiGraphics, partialTick, name, layer);
        }
    }
}
