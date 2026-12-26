package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 的 {@code DimensionTransitionScreenManager}（只承载事件面引用到的嵌套接口）。
 */
public final class DimensionTransitionScreenManager {

    private DimensionTransitionScreenManager() {
    }

    /** 上游 {@code ReceivingLevelScreenFactory}：按来源/目标维度创建切换界面。 */
    @FunctionalInterface
    public interface ReceivingLevelScreenFactory {

        net.minecraft.class_437 create(net.minecraft.class_310 minecraft);
    }
}
