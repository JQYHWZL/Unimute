// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderPlayerEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
public abstract class RenderPlayerEvent extends PlayerEvent {
    private final net.minecraft.class_1007 renderer;
    private final float partialTick;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;

    
    protected RenderPlayerEvent(net.minecraft.class_1657 player, net.minecraft.class_1007 renderer, float partialTick, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight) {
        super(player);
        this.renderer = renderer;
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
    }

    
    public net.minecraft.class_1007 getRenderer() {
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

    
    public static class Pre extends RenderPlayerEvent implements ICancellableEvent {
        
        public Pre(net.minecraft.class_1657 player, net.minecraft.class_1007 renderer, float partialTick, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight) {
            super(player, renderer, partialTick, poseStack, multiBufferSource, packedLight);
        }
    }

    
    public static class Post extends RenderPlayerEvent {
        
        public Post(net.minecraft.class_1657 player, net.minecraft.class_1007 renderer, float partialTick, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight) {
            super(player, renderer, partialTick, poseStack, multiBufferSource, packedLight);
        }
    }
}
