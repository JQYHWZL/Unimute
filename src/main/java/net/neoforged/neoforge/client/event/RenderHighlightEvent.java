// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderHighlightEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class RenderHighlightEvent extends Event {
    private final net.minecraft.class_761 levelRenderer;
    private final net.minecraft.class_4184 camera;
    private final net.minecraft.class_239 target;
    private final net.minecraft.class_9779 deltaTracker;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;

    
    protected RenderHighlightEvent(net.minecraft.class_761 levelRenderer, net.minecraft.class_4184 camera, net.minecraft.class_239 target, net.minecraft.class_9779 deltaTracker, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource) {
        this.levelRenderer = levelRenderer;
        this.camera = camera;
        this.target = target;
        this.deltaTracker = deltaTracker;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
    }

    
    public net.minecraft.class_761 getLevelRenderer() {
        return levelRenderer;
    }

    
    public net.minecraft.class_4184 getCamera() {
        return camera;
    }

    
    public net.minecraft.class_239 getTarget() {
        return target;
    }

    
    public net.minecraft.class_9779 getDeltaTracker() {
        return deltaTracker;
    }

    
    public net.minecraft.class_4587 getPoseStack() {
        return poseStack;
    }

    
    public net.minecraft.class_4597 getMultiBufferSource() {
        return multiBufferSource;
    }

    
    public static class Block extends RenderHighlightEvent implements ICancellableEvent {
        
        public Block(net.minecraft.class_761 levelRenderer, net.minecraft.class_4184 camera, net.minecraft.class_3965 target, net.minecraft.class_9779 deltaTracker, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 bufferSource) {
            super(levelRenderer, camera, target, deltaTracker, poseStack, bufferSource);
        }

        
        @Override
        public net.minecraft.class_3965 getTarget() {
            return (net.minecraft.class_3965) super.target;
        }
    }

    
    public static class Entity extends RenderHighlightEvent {
        
        public Entity(net.minecraft.class_761 levelRenderer, net.minecraft.class_4184 camera, net.minecraft.class_3966 target, net.minecraft.class_9779 deltaTracker, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 bufferSource) {
            super(levelRenderer, camera, target, deltaTracker, poseStack, bufferSource);
        }

        
        @Override
        public net.minecraft.class_3966 getTarget() {
            return (net.minecraft.class_3966) super.target;
        }
    }
}
