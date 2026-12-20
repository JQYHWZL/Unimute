package net.minecraftforge.common.extensions;

import net.minecraft.class_3610;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidTypeRegistry;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.extensions.IForgeFluidState}：
 * 接口注入到 {@code class_3610}（FluidState）上的扩展面。
 *
 * <h2>本轮做到哪一步</h2>
 *
 * <p>**{@link #getFluidType()} 已实现**：它按 {@code FluidTypeRegistry} 查「这条流体属于哪个 FluidType」——
 * 这正是上游那条路径（FluidState 自己没有类型信息，类型在登记表里）。登记过的模组流体现在能被正确答出类型。
 *
 * <p>其余成员（`getExplosionResistance`/`move`/`canConvertToSource`/`supportsBoating`/
 * `shouldUpdateWhileBoating`/`getBlockPathType`）**未声明**：它们都要把行为交回 {@link FluidType} 的同名方法，
 * 而 {@link FluidType} 在我们仓里是窄面（没有那几条方法）。声明一个空体等于替模组决定「这个流体不推动实体」，
 * 那是假值；不声明 = 调用即 {@code NoSuchMethodError}。
 */
public interface IForgeFluidState {

    /**
     * 上游语义：这个流体状态的 {@link FluidType}，由实现方给出。
     *
     * <p><b>为什么不写成 default 方法</b>：上游的默认体是 {@code ((FluidState) this).…}，能编过是因为
     * Forge 的补丁把 {@code FluidState} 变非 final 了；我们的**编译视图**里 {@code class_3610} 仍是 final，
     * javac 直接拒绝「把接口转成 final 类」的写法。写在接口上是**声明**而不是默认实现——注入后面实现方
     * （补丁层给出的 FluidState）负责答，查表入口是 {@link FluidTypeRegistry#typeOf(net.minecraft.class_3610)}。
     */
    FluidType getFluidType();
}
