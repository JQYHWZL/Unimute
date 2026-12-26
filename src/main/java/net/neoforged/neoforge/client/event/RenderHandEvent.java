// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderHandEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class RenderHandEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1268 hand;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;
    private final float partialTick;
    private final float interpolatedPitch;
    private final float swingProgress;
    private final float equipProgress;
    private final net.minecraft.class_1799 stack;

    
    public RenderHandEvent(net.minecraft.class_1268 hand, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight,
            float partialTick, float interpolatedPitch,
            float swingProgress, float equipProgress, net.minecraft.class_1799 stack) {
        this.hand = hand;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
        this.partialTick = partialTick;
        this.interpolatedPitch = interpolatedPitch;
        this.swingProgress = swingProgress;
        this.equipProgress = equipProgress;
        this.stack = stack;
    }

    
    public net.minecraft.class_1268 getHand() {
        return hand;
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

    
    public float getPartialTick() {
        return partialTick;
    }

    
    public float getInterpolatedPitch() {
        return interpolatedPitch;
    }

    
    public float getSwingProgress() {
        return swingProgress;
    }

    
    public float getEquipProgress() {
        return equipProgress;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return stack;
    }
}
