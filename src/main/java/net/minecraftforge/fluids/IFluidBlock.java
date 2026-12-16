package net.minecraftforge.fluids;

import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_3611;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * 「这个方块自己就是一种流体」的声明（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.fluids.IFluidBlock}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…IFluidBlock'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：五个抽象成员，<b>全部声明</b>。模组 implements 它之后，
 * Forge 的流体桶逻辑就能把这一格方块当流体源处理：
 * {@code place} 放进去并返回剩余量、{@code drain} 抽出来、{@code canDrain} 与 {@code getFilledPercentage}
 * 决定「能不能抽」和「有多满」（{@code 1.0} = 满，{@code 0.0} = 空）。
 *
 * <p>{@code FluidAction} 用嵌套类型 {@code IFluidHandler.FluidAction}——上游描述符就是
 * {@code Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;}，写成 import 的嵌套形式与之一致。
 */
public interface IFluidBlock {

    class_3611 getFluid();

    int place(class_1937 world, class_2338 pos, FluidStack stack, FluidAction action);

    FluidStack drain(class_1937 world, class_2338 pos, FluidAction action);

    boolean canDrain(class_1937 world, class_2338 pos);

    float getFilledPercentage(class_1937 world, class_2338 pos);
}
