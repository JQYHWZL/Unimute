package net.minecraftforge.common.extensions;

import net.minecraft.class_3610;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidTypeRegistry;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeBoat}：接口注入到 {@code class_1690}（Boat）上。
 *
 * <h2>成员级对齐（本轮）</h2>
 *
 * <p>上游三个 default：{@code canBoatInFluid(FluidState)}、{@code canBoatInFluid(FluidType)}、
 * {@code shouldUpdateFluidWhileRiding(FluidState, Entity)}。
 *
 * <p><b>实现了</b>：{@link #canBoatInFluid(class_3610)} —— 真按 {@link FluidTypeRegistry} 查类型再转发；
 * 没登记类型的流体答 {@code false}（这条流体没有登记过的划船许可）。
 *
 * <p><b>未实现</b>：另两个要 {@code FluidType} 上的 {@code supportsBoating}/{@code shouldUpdateWhileBoating}，
 * 我们的 {@code FluidType} 是窄面、没有它们——抛带码异常，而不是答「不能划船」。
 */
public interface IForgeBoat {

    default boolean canBoatInFluid(class_3610 state) {
        if (state == null) {
            throw new IllegalArgumentException("流体状态不得为空：空状态没有可查的流体");
        }
        return FluidTypeRegistry.get(state.method_15772()).map(this::canBoatInFluid).orElse(false);
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有 {@code supportsBoating}
     */
    default boolean canBoatInFluid(FluidType type) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IForgeBoat#canBoatInFluid(FluidType)：本仓 FluidType 是窄面，没有 supportsBoating");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：{@code FluidType} 窄面没有 {@code shouldUpdateWhileBoating}
     */
    default boolean shouldUpdateFluidWhileRiding(class_3610 state, net.minecraft.class_1297 rider) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IForgeBoat#shouldUpdateFluidWhileRiding：本仓 FluidType 是窄面，没有 shouldUpdateWhileBoating");
    }
}
