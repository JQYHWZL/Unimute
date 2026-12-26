// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderLivingEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class RenderLivingEvent<T extends net.minecraft.class_1309, M extends net.minecraft.class_583<T>> extends Event {
    private final net.minecraft.class_1309 entity;
    private final net.minecraft.class_922<T, M> renderer;
    private final float partialTick;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;

    
    protected RenderLivingEvent(net.minecraft.class_1309 entity, net.minecraft.class_922<T, M> renderer, float partialTick, net.minecraft.class_4587 poseStack,
            net.minecraft.class_4597 multiBufferSource, int packedLight) {
        this.entity = entity;
        this.renderer = renderer;
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
    }

    
    public net.minecraft.class_1309 getEntity() {
        return entity;
    }

    
    public net.minecraft.class_922<T, M> getRenderer() {
        return renderer;
    }

    
    public float getPartialTick() {
        return partialTick;
    }

    
    public net.minecraft.class_4587 getPoseStack() {
        return poseStack;
    }

    
    public net.minecraft.class_4597 getMultiBufferSource() {
        return multiBufferSource;
    }

    
    public int getPackedLight() {
        return packedLight;
    }

    
    public static class Pre<T extends net.minecraft.class_1309, M extends net.minecraft.class_583<T>> extends RenderLivingEvent<T, M> implements ICancellableEvent {
        
        public Pre(net.minecraft.class_1309 entity, net.minecraft.class_922<T, M> renderer, float partialTick, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight) {
            super(entity, renderer, partialTick, poseStack, multiBufferSource, packedLight);
        }
    }

    
    public static class Post<T extends net.minecraft.class_1309, M extends net.minecraft.class_583<T>> extends RenderLivingEvent<T, M> {
        
        public Post(net.minecraft.class_1309 entity, net.minecraft.class_922<T, M> renderer, float partialTick, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight) {
            super(entity, renderer, partialTick, poseStack, multiBufferSource, packedLight);
        }
    }
}
