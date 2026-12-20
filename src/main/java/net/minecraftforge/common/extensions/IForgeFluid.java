package net.minecraftforge.common.extensions;

import net.minecraft.class_2338;
import net.minecraft.class_3610;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeFluid}：接口注入到 {@code class_3611}（Fluid）上。
 *
 * <h2>成员级对齐（本轮）</h2>
 *
 * <p>上游 9 个 default，全部把行为交回 {@code FluidType} 的同名方法。**本轮声明 7 个、全部抛带码异常**：
 * 我们的 {@code FluidType} 是窄面，没有这七条对应的实现，转发不了；答 {@code false}/{@code 0} 会让模组
 * 按错误状态分支（例如「这个流体不推动实体」）。
 *
 * <p><b>另 2 个不声明</b>（{@code getBlockPathType}/{@code getAdjacentBlockPathType}）：返回类型 {@code PathType}
 * 不在我们的视图里（{@code javap} 查不到对应类），声明不出来。
 */
public interface IForgeFluid {

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default float getExplosionResistance(class_3610 state, net.minecraft.class_1922 level, class_2338 pos,
            net.minecraft.class_1927 explosion) {
        throw unsupported("getExplosionResistance");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean move(class_3610 state, net.minecraft.class_1309 entity, net.minecraft.class_243 movementVector,
            double gravity) {
        throw unsupported("move");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean canConvertToSource(class_3610 state, net.minecraft.class_1937 level, class_2338 pos) {
        throw unsupported("canConvertToSource");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean supportsBoating(class_3610 state, net.minecraft.class_1690 boat) {
        throw unsupported("supportsBoating");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean shouldUpdateWhileBoating(class_3610 state, net.minecraft.class_1690 boat,
            net.minecraft.class_1297 rider) {
        throw unsupported("shouldUpdateWhileBoating");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean canHydrate(class_3610 state, net.minecraft.class_1922 getter, class_2338 pos,
            net.minecraft.class_2680 source, class_2338 sourcePos) {
        throw unsupported("canHydrate");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有该方法
     */
    default boolean canExtinguish(class_3610 state, net.minecraft.class_1922 getter, class_2338 pos) {
        throw unsupported("canExtinguish");
    }

    private static UnsupportedOperationException unsupported(String member) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IForgeFluid#" + member + "：本仓 FluidType 是窄面，没有对应实现；返回 false 会让模组按错误状态分支");
    }
}
