package net.minecraftforge.fluids;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.class_3610;
import net.minecraft.class_3611;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fluids.FluidTypeRegistry}：
 * 「原版流体 → 它的 {@link FluidType}」的登记表。
 *
 * <h2>为什么需要它（本轮的直接动机）</h2>
 *
 * <p>{@code IForgeFluidState#getFluidType()} 的语义是「这个流体状态属于哪个 FluidType」，而
 * {@code FluidState} 上并没有这个信息——上游是从这张登记表查的。没有它，
 * {@code IForgeFluidState#getFluidType()} 与 {@code FluidInteractionRegistry#canInteract} 都只能抛「不支持」。
 *
 * <h2>实现了什么</h2>
 *
 * <p>{@link #register(FluidType, class_3611)}、{@link #get(class_3611)}、{@link #typeOf(class_3610)}：
 * 真表。同一条流体重复登记抛（后到者覆盖会让先登记的流体类型静默消失，而玩家只看到「这个流体没特性」）。
 *
 * <p><b>没实现</b>：上游的 {@code initialize()}（把原版水/岩浆的默认类型一次性登记进去）——那份默认表
 * 属 Forge 自己的初始化，本仓没有那条装配路径；mod 通过 {@link #register} 登记后即可查。
 */
public final class FluidTypeRegistry {

    private static final Map<class_3611, FluidType> BY_FLUID = new ConcurrentHashMap<>();

    private FluidTypeRegistry() {
    }

    /** 上游语义：把一种原版流体绑到它的类型上（同一流体只能登记一次）。 */
    public static void register(FluidType type, class_3611 fluid) {
        if (type == null || fluid == null) {
            throw new IllegalArgumentException("流体类型与流体都要给：缺一件这条登记就无法被查到");
        }
        FluidType previous = BY_FLUID.putIfAbsent(fluid, type);
        if (previous != null) {
            throw new IllegalStateException("流体重复登记：" + fluid + " 已经有类型 " + previous
                    + "（后到者覆盖会让先登记的类型静默消失）");
        }
    }

    /** 按流体查它的类型；没有登记时答空（「没登记」是事实，不是缺省值）。 */
    public static Optional<FluidType> get(class_3611 fluid) {
        if (fluid == null) {
            throw new IllegalArgumentException("流体不得为空：空流体查表只会永远落空");
        }
        return Optional.ofNullable(BY_FLUID.get(fluid));
    }

    /**
     * 按流体状态查类型：内部取 {@code FluidState.getFluid()}（{@code class_3610#method_15772}）再查表。
     *
     * @throws UnsupportedOperationException 该流体没有登记类型时——调用方要区分「没登记」与「类型为空」
     */
    public static FluidType typeOf(class_3610 state) {
        if (state == null) {
            throw new IllegalArgumentException("流体状态不得为空：空状态查不到任何流体");
        }
        return get(state.method_15772()).orElseThrow(() -> new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " 流体 " + state.method_15772() + " 没有登记 FluidType（FluidTypeRegistry 里查不到）"));
    }

    /** 已登记的流体数（宿主/用例自证）。 */
    public static int size() {
        return BY_FLUID.size();
    }

    /** 一次装载开始：丢掉上一次的登记（与容器表同一条纪律）。 */
    public static void reset() {
        BY_FLUID.clear();
    }
}
