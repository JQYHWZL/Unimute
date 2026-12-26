// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderBlockScreenEffectEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class RenderBlockScreenEffectEvent extends Event implements ICancellableEvent {
    
    public enum OverlayType {
        
        FIRE,
        
        BLOCK,
        
        WATER
    }

    private final net.minecraft.class_1657 player;
    private final net.minecraft.class_4587 poseStack;
    private final OverlayType overlayType;
    private final net.minecraft.class_2680 blockState;
    private final net.minecraft.class_2338 blockPos;

    
    public RenderBlockScreenEffectEvent(net.minecraft.class_1657 player, net.minecraft.class_4587 poseStack, OverlayType type, net.minecraft.class_2680 block, net.minecraft.class_2338 blockPos) {
        this.player = player;
        this.poseStack = poseStack;
        this.overlayType = type;
        this.blockState = block;
        this.blockPos = blockPos;
    }

    
    public net.minecraft.class_1657 getPlayer() {
        return player;
    }

    
    public net.minecraft.class_4587 getPoseStack() {
        return poseStack;
    }

    
    public OverlayType getOverlayType() {
        return overlayType;
    }

    
    public net.minecraft.class_2680 getBlockState() {
        return blockState;
    }

    
    public net.minecraft.class_2338 getBlockPos() {
        return blockPos;
    }
}
