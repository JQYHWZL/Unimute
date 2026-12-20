package net.minecraftforge.common.extensions;

import net.minecraft.class_1297;
import net.minecraft.class_1690;
import net.minecraft.class_3610;
import net.minecraftforge.fluids.FluidType;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeBoat}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>三条都是上游的 {@code default}，签名逐个照抄（{@code libs/shim-surface/shim-surface-gaps.tsv} 里那三行已消）。
 * <b>方法体一条都没实现</b>，全部抛 {@link UnsupportedOperationException}：
 *
 * <ul>
 *   <li>{@link #canBoatInFluid(class_3610)} / {@link #canBoatInFluid(FluidType)}：上游是
 *       {@code getFluidType(state).canBoat()}；本仓的 {@link FluidType} 没有 {@code canBoat}（见
 *       {@code fluids/FluidType} 类注释里「没实现的一族」，{@code move}/{@code supportsBoating}/{@code canBoat}
 *       同批）。补它要先有 {@code FluidType} 的那一组物理钩子，否则只能编一个默认值——返回假值比抛更糟。</li>
 *   <li>{@link #shouldUpdateFluidWhileRiding(class_3610, class_1297)}：上游比较「实体正在骑的船」与流体类型
 *       给出的 boating 判定，两段语义都落在上面那条缺口里。</li>
 * </ul>
 *
 * <p>为什么不是「不声明」：不声明时模组调用得到 {@code NoSuchMethodError}，它分不清「我们没做」与「模组链接错」；
 * 声明后抛 UOE，首帧指向我们，日志能说清缺的是哪一档能力。
 */
public interface IForgeBoat {

    /** 上游：这条船能否在给定流体状态里行驶。 */
    default boolean canBoatInFluid(class_3610 state) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeBoat#canBoatInFluid(FluidState): 上游是 "
                        + "getFluidType(state).canBoat()，而本仓的 net.minecraftforge.fluids.FluidType 还没有 canBoat "
                        + "（与 move/supportsBoating 同一族未实现的物理钩子）");
    }

    /** 上游：给定流体类型是否允许行船。 */
    default boolean canBoatInFluid(FluidType type) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeBoat#canBoatInFluid(FluidType): 上游是 type.canBoat()，"
                        + "本仓的 FluidType 没有这个成员（见 fluids/FluidType 类注释「没实现的一族」）");
    }

    /** 上游：骑在船上时这条流体是否要更新。 */
    default boolean shouldUpdateFluidWhileRiding(class_3610 state, class_1297 rider) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeBoat#shouldUpdateFluidWhileRiding: 上游判据由 "
                        + "FluidType#supportsBoating 与船的姿态共同决定，两者在本仓都还没有实现");
    }
}
