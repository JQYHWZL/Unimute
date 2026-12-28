// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.common.extensions;

import net.minecraft.class_1309;
import net.minecraft.class_243;
import net.minecraft.class_3610;

public interface IForgeLivingEntity extends net.minecraftforge.common.extensions.IForgeEntity {

    default net.minecraft.class_1309 self() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#self，语义未实现");
    }
    default boolean canSwimInFluidType(net.minecraftforge.fluids.FluidType a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#canSwimInFluidType，语义未实现");
    }
    default void jumpInFluid(net.minecraftforge.fluids.FluidType a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#jumpInFluid，语义未实现");
    }
    default void sinkInFluid(net.minecraftforge.fluids.FluidType a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#sinkInFluid，语义未实现");
    }
    default boolean canDrownInFluidType(net.minecraftforge.fluids.FluidType a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#canDrownInFluidType，语义未实现");
    }
    default boolean moveInFluid(net.minecraft.class_3610 a0, net.minecraft.class_243 a1, double a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeLivingEntity#moveInFluid，语义未实现");
    }
}
