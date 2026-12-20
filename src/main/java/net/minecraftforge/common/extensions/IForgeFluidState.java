package net.minecraftforge.common.extensions;

import net.minecraft.class_1297;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1690;
import net.minecraft.class_1922;
import net.minecraft.class_1927;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_243;
import net.minecraft.class_2680;
import net.minecraft.class_3610;
import net.minecraft.class_7;
import net.minecraftforge.fluids.FluidType;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeFluidState}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>上游九个成员逐个照抄（{@code libs/shim-surface/shim-surface-gaps.tsv} 里那九行已消）。这一族整体是
 * {@link IForgeFluid} 的「去掉 {@code FluidState} 参数」镜像：上游每条都先
 * {@code getFluidType()} 再落到同一个 {@code FluidType} 物理钩子。所以：
 *
 * <ul>
 *   <li>{@link #getFluidType()} 上游是 {@code default}，实现是 {@code this.getType().getFluidType()}；本仓的
 *       {@code Fluid}({@code class_3611}) 没有 {@code getFluidType}，这条链断在第一跳，抛
 *       {@link UnsupportedOperationException}（不是返回一个「默认流体类型」——那会让所有流体看起来是水）。</li>
 *   <li>其余八条同 {@link IForgeFluid}：都缺 {@code FluidType} 的物理钩子，一条都没实现。上游正文见
 *       Forge 47.4.28 的 {@code IForgeFluidState}，逐条缺口在下面每个方法的异常消息里点名。</li>
 * </ul>
 */
public interface IForgeFluidState {

    /** 上游：{@code this.getType().getFluidType()}。 */
    default FluidType getFluidType() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#getFluidType: 上游是 "
                        + "getType().getFluidType()，而原版 Fluid(class_3611) 在本仓的视图里没有 getFluidType 这一跳");
    }

    /** 上游：这份流体状态能否从源头无限取用。 */
    default boolean canConvertToSource(class_1937 level, class_2338 pos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#canConvertToSource: 上游转给 "
                        + "IForgeFluid#canConvertToSource，那条依赖 FluidType 的物理钩子（本仓没有）");
    }

    /** 上游：这份流体状态能否灭火。 */
    default boolean canExtinguish(class_1922 level, class_2338 pos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#canExtinguish: 同 IForgeFluid#canExtinguish，"
                        + "本仓 FluidType 没有 canExtinguish");
    }

    /** 上游：这份流体状态能否浸润相邻方块。 */
    default boolean canHydrate(class_1922 level, class_2338 pos, class_2680 sourceBlock, class_2338 sourcePos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#canHydrate: 同 IForgeFluid#canHydrate，"
                        + "缺 FluidState → FluidStack 的桥");
    }

    /** 上游：相邻方块的寻路类型。 */
    default class_7 getAdjacentBlockPathType(class_1922 level, class_2338 pos, class_1308 mob, class_7 original) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#getAdjacentBlockPathType: 缺 "
                        + "FluidType.Properties 的相邻格寻路类型项");
    }

    /** 上游：这一格方块的寻路类型；{@code null} 表示不改变。 */
    default class_7 getBlockPathType(class_1922 level, class_2338 pos, class_1308 mob, boolean canBreak) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#getBlockPathType: 同 "
                        + "IForgeFluid#getBlockPathType，缺 FluidType.Properties 的寻路类型项");
    }

    /** 上游：爆炸抗性。 */
    default float getExplosionResistance(class_1922 level, class_2338 pos, class_1927 explosion) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#getExplosionResistance: 本仓 FluidType 没有爆炸抗性");
    }

    /** 上游：实体在这份流体里移动时是否已被流体接管。 */
    default boolean move(class_1309 entity, class_243 movement, double fallDistance) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#move: 同 IForgeFluid#move，缺 FluidType 的移动物理");
    }

    /** 上游：骑船时是否要持续更新。 */
    default boolean shouldUpdateWhileBoating(class_1690 boat, class_1297 rider) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#shouldUpdateWhileBoating: 缺 "
                        + "FluidType#supportsBoating");
    }

    /** 上游：是否支持行船。 */
    default boolean supportsBoating(class_1690 boat) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluidState#supportsBoating: 缺 FluidType#supportsBoating");
    }
}
