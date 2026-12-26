package net.neoforged.neoforge.client.gui;

/**
 * NeoForge 1.21.1 的 {@code GuiLayerManager}（只承载事件面引用到的 {@code NamedLayer}）。
 */
public final class GuiLayerManager {

    private GuiLayerManager() {
    }

    public record NamedLayer(net.minecraft.class_2960 name, net.minecraft.class_9080.class_9081 layer) {
    }
}
