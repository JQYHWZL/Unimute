// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderNameTagEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityEvent;
public class RenderNameTagEvent extends EntityEvent {
    private final net.minecraft.class_2561 originalContent;
    private final net.minecraft.class_897<?> entityRenderer;
    private final net.minecraft.class_4587 poseStack;
    private final net.minecraft.class_4597 multiBufferSource;
    private final int packedLight;
    private final float partialTick;

    private net.minecraft.class_2561 content;
    private TriState canRender = TriState.DEFAULT;

    
    public RenderNameTagEvent(net.minecraft.class_1297 entity, net.minecraft.class_2561 content, net.minecraft.class_897<?> entityRenderer, net.minecraft.class_4587 poseStack, net.minecraft.class_4597 multiBufferSource, int packedLight, float partialTick) {
        super(entity);
        this.originalContent = content;
        this.setContent(this.originalContent);
        this.entityRenderer = entityRenderer;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
        this.partialTick = partialTick;
    }

    
    public void setCanRender(TriState canRender) {
        this.canRender = canRender;
    }

    
    public TriState canRender() {
        return canRender;
    }

    
    public void setContent(net.minecraft.class_2561 contents) {
        this.content = contents;
    }

    
    public net.minecraft.class_2561 getContent() {
        return this.content;
    }

    
    public net.minecraft.class_2561 getOriginalContent() {
        return this.originalContent;
    }

    
    public net.minecraft.class_897<?> getEntityRenderer() {
        return this.entityRenderer;
    }

    
    public net.minecraft.class_4587 getPoseStack() {
        return this.poseStack;
    }

    
    public net.minecraft.class_4597 getMultiBufferSource() {
        return this.multiBufferSource;
    }

    
    public int getPackedLight() {
        return this.packedLight;
    }

    
    public float getPartialTick() {
        return this.partialTick;
    }
}
