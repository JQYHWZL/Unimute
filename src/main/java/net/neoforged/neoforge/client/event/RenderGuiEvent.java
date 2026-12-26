// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderGuiEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class RenderGuiEvent extends Event {
    private final net.minecraft.class_332 guiGraphics;
    private final net.minecraft.class_9779 partialTick;

    
    protected RenderGuiEvent(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick) {
        this.guiGraphics = guiGraphics;
        this.partialTick = partialTick;
    }

    public net.minecraft.class_332 getGuiGraphics() {
        return guiGraphics;
    }

    public net.minecraft.class_9779 getPartialTick() {
        return partialTick;
    }

    
    public static class Pre extends RenderGuiEvent implements ICancellableEvent {
        
        public Pre(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick) {
            super(guiGraphics, partialTick);
        }
    }

    
    public static class Post extends RenderGuiEvent {
        
        public Post(net.minecraft.class_332 guiGraphics, net.minecraft.class_9779 partialTick) {
            super(guiGraphics, partialTick);
        }
    }
}
