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
 * 上游 Forge 47.4.28 的 {@code IForgeFluid}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>上游九个成员逐个照抄（{@code libs/shim-surface/shim-surface-gaps.tsv} 里那九行已消）。分工：
 *
 * <ul>
 *   <li>{@link #getFluidType()} 上游是 {@code abstract}（由 {@code Fluid} 的实现给出）。这里同样声明成抽象
 *       成员——模组若要实现本接口，本来就得给出它，这不是我们放宽或收紧。</li>
 *   <li>其余八条是上游 {@code default}，<b>方法体未实现，抛 {@link UnsupportedOperationException}</b>：
 *       上游的每一条都把参数交给 {@link FluidType} 的物理钩子（{@code canConvertToSource}/{@code canHydrate}/
 *       {@code move}/{@code supportsBoating}/{@code getBlockPathType}…），而本仓的 {@code FluidType} 只实现了
 *       温度/密度/稀有度那一组读取口（见 {@code fluids/FluidType} 类注释的「没实现的一族」）。
 *       补这一族需要先按上游正文实现 {@code FluidType} 的物理语义，否则每个 {@code default} 都只能返回一个
 *       编出来的默认值——那比抛更糟：模组会按它分支。</li>
 * </ul>
 *
 * <p>{@link #getBlockPathType} 返回 {@code class_7}（{@code BlockPathTypes}）本身可以是 {@code null}（上游语义：
 * 「不改变寻路」），所以这一条哪怕将来只做到「返回 null」也必须先把「null 表示不改」这条语义写进判据，
 * 而不是现在顺手写上。
 */
public interface IForgeFluid {

    /**
     * 上游：这份流体对应的类型。上游接口把它声明成抽象，实现在补丁后的 {@code Fluid} 上
     * （{@code javap -c net.minecraft.world.level.material.Fluid} 偏移 0–19：读 {@code forgeFluidType} 字段，
     * 为空则取 {@code ForgeHooks.getVanillaFluidType(self())} 并缓存）。
     *
     * <p>本宿主没有那个字段，{@code ForgeHooks.getVanillaFluidType} 也还没承载（它是 shim-gen 的带码抛桩），
     * 所以这里带码拒绝，而不是返回一个编出来的 {@code FluidType}。
     */
    default FluidType getFluidType() {
        throw new UnsupportedOperationException(
                dev.unimute.failure.HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeFluid#getFluidType —— "
                        + "上游由补丁后的 Fluid 读 forgeFluidType / ForgeHooks.getVanillaFluidType，本宿主两者都没有");
    }

    /** 上游：这份流体能否从源头无限取用。 */
    default boolean canConvertToSource(class_3610 state, class_1937 level, class_2338 pos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#canConvertToSource: 上游转给 "
                        + "FluidType#canConvertToSource(FluidStack)，本仓的 FluidType 只有 FluidStack 版而没有 "
                        + "FluidState 那条链（Fluid 没有 getFluidType 的可核实句柄）");
    }

    /** 上游：这份流体能否灭火。 */
    default boolean canExtinguish(class_3610 state, class_1922 level, class_2338 pos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#canExtinguish: 上游语义在 FluidType 的物理钩子里，"
                        + "本仓 FluidType 没有 canExtinguish");
    }

    /** 上游：这份流体能否浸润（例如水让耕地变湿）。 */
    default boolean canHydrate(
            class_3610 state, class_1922 level, class_2338 pos, class_2680 sourceBlock, class_2338 sourcePos) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#canHydrate: 上游转给 FluidType#canHydrate"
                        + "（FluidStack 版存在，FluidState → FluidStack 的桥在本仓没有核实到）");
    }

    /** 上游：相邻方块的寻路类型。 */
    default class_7 getAdjacentBlockPathType(
            class_3610 state, class_1922 level, class_2338 pos, class_1308 mob, class_7 original) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#getAdjacentBlockPathType: 上游由 FluidType 的 "
                        + "Properties 提供相邻格寻路类型，本仓 FluidType.Properties 没有这一项");
    }

    /** 上游：这一格方块的寻路类型；返回 {@code null} 表示不改变。 */
    default class_7 getBlockPathType(
            class_3610 state, class_1922 level, class_2338 pos, class_1308 mob, boolean canBreak) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#getBlockPathType: 与 getAdjacentBlockPathType "
                        + "同一处缺口（FluidType.Properties 没有寻路类型项）");
    }

    /** 上游：这份流体的爆炸抗性。 */
    default float getExplosionResistance(class_3610 state, class_1922 level, class_2338 pos, class_1927 explosion) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#getExplosionResistance: 上游取 FluidType 的爆炸抗性，"
                        + "本仓 FluidType 没有该成员");
    }

    /** 上游：实体在这份流体里移动时是否已被流体接管（返回 true 表示原版不再自行处理）。 */
    default boolean move(class_3610 state, class_1309 entity, class_243 movement, double fallDistance) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#move: 上游把移动完全交给 FluidType#move 的物理实现，"
                        + "本仓没有这一族（这是「没实现的一族」里最核心的一条，返回 false 会被读成「原版照常移动」）");
    }

    /** 上游：骑船时这份流体是否要持续更新。 */
    default boolean shouldUpdateWhileBoating(class_3610 state, class_1690 boat, class_1297 rider) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#shouldUpdateWhileBoating: 依赖 "
                        + "FluidType#supportsBoating，本仓 FluidType 没有它");
    }

    /** 上游：这份流体是否支持行船。 */
    default boolean supportsBoating(class_3610 state, class_1690 boat) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeFluid#supportsBoating: 依赖 FluidType#supportsBoating，"
                        + "本仓 FluidType 没有它");
    }
}
