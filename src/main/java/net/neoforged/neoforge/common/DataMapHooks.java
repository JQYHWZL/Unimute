package net.neoforged.neoforge.common;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.common.DataMapHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/common/DataMapHooks.java}。
 * <p>1.20.1 编译视图没有 NeoForge 的 DataMap 子系统（{@code NeoForgeDataMaps.WAXABLES/OXIDIZABLES}），
 * 这里按上游「数据表没有条目时回退到原版映射」的分支实现：蜡化/氧化映射取自 1.20.1 原版的
 * {@code HoneycombItem.WAXABLES} 与 {@code WeatheringCopper.NEXT_BY_BLOCK/PREVIOUS_BY_BLOCK}。
 */
public final class DataMapHooks {
    private DataMapHooks() {
    }

    /** 上游 {@code getBlockWaxed}：数据表缺省分支，取原版 {@code HoneycombItem.WAXABLES}；非蜡化方块返回 {@code null}。 */
    public static net.minecraft.class_2248 getBlockWaxed(net.minecraft.class_2248 p0) {
        return net.minecraft.class_5953.field_29560.get().get(p0);
    }

    /** 上游 {@code getNextOxidizedStage}：数据表缺省分支，取原版 {@code WeatheringCopper.NEXT_BY_BLOCK}；非氧化方块返回 {@code null}。 */
    public static net.minecraft.class_2248 getNextOxidizedStage(net.minecraft.class_2248 p0) {
        return net.minecraft.class_5955.field_29564.get().get(p0);
    }

    /** 上游 {@code getPreviousOxidizedStage}：数据表缺省分支，取原版 {@code WeatheringCopper.PREVIOUS_BY_BLOCK}；非氧化方块返回 {@code null}。 */
    public static net.minecraft.class_2248 getPreviousOxidizedStage(net.minecraft.class_2248 p0) {
        return net.minecraft.class_5955.field_29565.get().get(p0);
    }
}
