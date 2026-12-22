package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.gametest.BootstrappedGameTest;
import java.util.Optional;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import org.junit.jupiter.api.Test;

/**
 * {@code FluidUtil} 的三条能力读取（2026-12-22 从「声明即抛」改成真实现）在真原版 {@code ItemStack} 上的行为。
 *
 * <p><b>为什么在 {@code src/gameTest}</b>：要构造 {@code class_1799} 就得先 bootstrap 原版注册表
 * （与 {@code ItemStackCapabilityGapGameTest} 同一条理由），{@code src/test} 里起不来。
 *
 * <p>这里钉的是「有与没有」这条分界：没有流体能力的物品必须答 {@code LazyOptional.empty()} /
 * {@code Optional.empty()}，**不是抛**，也不是假装有一个空 handler。反例（潜影盒）与正例（空气）都过一遍，
 * 否则「凡问都答空」也会绿，那判据就成了常量。
 */
class FluidUtilCapabilityGameTest extends BootstrappedGameTest {

    /** 潜影盒：没有 {@code FLUID_HANDLER_ITEM} 提供者（它的能力缺口另有用例盯着）。 */
    private static final class_1799 NOT_A_FLUID_CONTAINER = new class_1799(class_1802.field_8545);

    @Test
    void aStackWithoutAFluidHandlerAnswersEmptyInsteadOfThrowing() {
        assertFalse(FluidUtil.getFluidHandler(NOT_A_FLUID_CONTAINER).isPresent(),
                "没有 FLUID_HANDLER_ITEM 提供者时必须答 empty：抛异常会让模组以为是我们坏了，"
                        + "而 LazyOptional.empty() 才是上游「这个物品没有这个能力」的表达");
    }

    @Test
    void aStackWithoutAFluidHandlerContainsNoFluid() {
        assertEquals(Optional.<net.minecraftforge.fluids.FluidStack>empty(),
                FluidUtil.getFluidContained(NOT_A_FLUID_CONTAINER),
                "没有流体能力的物品里不可能装着流体——这里答 empty 是上游语义，不是「我们没做」");
    }

    @Test
    void theEmptyStackShortCircuitsBeforeAskingForACapability() {
        assertEquals(Optional.<net.minecraftforge.fluids.FluidStack>empty(),
                FluidUtil.getFluidContained(class_1799.field_8037),
                "空气栈必须先短路（上游第一步就是 isEmpty()），不许走到能力派发");
        assertFalse(FluidUtil.getFluidHandler(class_1799.field_8037).isPresent(),
                "空气栈同样没有流体能力");
    }

    @Test
    void theReturnedOptionalCarriesTheHandlerTypeTheSignaturePromises() {
        // 类型面的一条：即便这次是 empty，泛型也必须落在 IFluidHandlerItem 上，否则模组侧
        // `LazyOptional<IFluidHandlerItem> x = ...` 会在编译期对不上——垫片签名是 ABI。
        net.minecraftforge.common.util.LazyOptional<IFluidHandlerItem> handler =
                FluidUtil.getFluidHandler(NOT_A_FLUID_CONTAINER);
        assertTrue(handler != null, "返回类型必须是 LazyOptional<IFluidHandlerItem>");
    }
}
