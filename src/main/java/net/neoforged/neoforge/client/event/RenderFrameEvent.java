// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderFrameEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
public abstract class RenderFrameEvent extends Event {
    protected final net.minecraft.class_9779 partialTick;

    protected RenderFrameEvent(net.minecraft.class_9779 partialTick) {
        this.partialTick = partialTick;
    }

    
    public net.minecraft.class_9779 getPartialTick() {
        return this.partialTick;
    }

    
    public static class Pre extends RenderFrameEvent {
        public Pre(net.minecraft.class_9779 partialTick) {
            super(partialTick);
        }
    }

    
    public static class Post extends RenderFrameEvent {
        public Post(net.minecraft.class_9779 partialTick) {
            super(partialTick);
        }
    }
}
