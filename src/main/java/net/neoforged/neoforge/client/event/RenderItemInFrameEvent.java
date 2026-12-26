// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderItemInFrameEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class RenderItemInFrameEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_1799 itemStack;
    private final net.minecraft.class_1533 itemFrameEntity;
    private final net.minecraft.class_915<?> renderer;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;

    
    public RenderItemInFrameEvent(net.minecraft.class_1533 itemFrame, net.minecraft.class_915<?> renderItemFrame, net.minecraft.class_4587 poseStack,
            net.minecraft.class_4597 multiBufferSource, int packedLight) {
        itemStack = itemFrame.method_6940();
        itemFrameEntity = itemFrame;
        renderer = renderItemFrame;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return itemStack;
    }

    
    public net.minecraft.class_1533 getItemFrameEntity() {
        return itemFrameEntity;
    }

    
    public net.minecraft.class_915<?> getRenderer() {
        return renderer;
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
}
