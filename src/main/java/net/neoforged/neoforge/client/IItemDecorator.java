package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 的 {@code IItemDecorator}（物品格子上的额外绘制，签名与上游一致）。
 */
public interface IItemDecorator {

    boolean render(net.minecraft.class_332 guiGraphics, net.minecraft.class_327 font,
            net.minecraft.class_1799 stack, int xOffset, int yOffset);
}
