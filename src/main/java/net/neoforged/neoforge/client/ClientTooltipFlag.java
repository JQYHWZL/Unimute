package net.neoforged.neoforge.client;

import net.minecraft.class_1836;

/**
 * NeoForge 1.21.1 的 {@code ClientTooltipFlag}：客户端侧的 {@code TooltipFlag} 实现（带上 Shift/Ctrl/Alt 状态）。
 *
 * <p>1.20.1 的 {@code TooltipFlag} 只有 {@code isAdvanced()} 与 {@code isCreative()} 两个方法（没有 1.21.1 的
 * {@code hasShiftDown}/{@code hasControlDown}/{@code hasAltDown}）；后者保留给模组按 1.21.1 形状调用。
 */
public record ClientTooltipFlag(boolean advanced, boolean creative, boolean shiftDown, boolean controlDown,
        boolean altDown) implements class_1836 {

    public ClientTooltipFlag {
    }

    @Override
    public boolean method_8035() {
        return this.advanced;
    }

    @Override
    public boolean method_47370() {
        return this.creative;
    }

    public boolean hasControlDown() {
        return controlDown;
    }

    public boolean hasShiftDown() {
        return shiftDown;
    }

    public boolean hasAltDown() {
        return altDown;
    }

    public static class_1836 of(class_1836 other) {
        return new ClientTooltipFlag(other.method_8035(), other.method_47370(),
                net.minecraft.class_437.method_25442(), net.minecraft.class_437.method_25441(),
                net.minecraft.class_437.method_25443());
    }
}
