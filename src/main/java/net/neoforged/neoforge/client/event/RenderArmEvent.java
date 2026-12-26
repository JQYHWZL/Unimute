// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderArmEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class RenderArmEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;
    private final net.minecraft.class_742 player;
    private final net.minecraft.class_1306 arm;

    
    public RenderArmEvent(net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight, net.minecraft.class_742 player, net.minecraft.class_1306 arm) {
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
        this.player = player;
        this.arm = arm;
    }

    
    public net.minecraft.class_1306 getArm() {
        return arm;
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

    
    public net.minecraft.class_742 getPlayer() {
        return player;
    }
}
