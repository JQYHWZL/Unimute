package net.minecraftforge.fluids.capability.wrappers;

import net.minecraft.class_2350;
import net.minecraft.class_1755;
import net.minecraft.class_3611;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraft.class_1805;
import net.minecraft.class_1935;
import net.minecraft.class_3612;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.extensions.IForgeFluid;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FluidBucketWrapper
implements IFluidHandlerItem,
ICapabilityProvider {
    private final LazyOptional<IFluidHandlerItem> holder = LazyOptional.of(() -> this);
    @NotNull
    protected class_1799 container;

    public FluidBucketWrapper(@NotNull class_1799 container) {
        this.container = container;
    }

    @Override
    @NotNull
    public class_1799 getContainer() {
        return this.container;
    }

    public boolean canFillFluidType(FluidStack fluid) {
        if (fluid.getFluid() == class_3612.field_15910 || fluid.getFluid() == class_3612.field_15908) {
            return true;
        }
        return !((IForgeFluid) (Object) fluid.getFluid()).getFluidType().getBucket(fluid).method_7960();
    }

    @NotNull
    public FluidStack getFluid() {
        class_1792 item = this.container.method_7909();
        if (item instanceof class_1755) {
            return new FluidStack(bucketFluid((class_1755)item), 1000);
        }
        if (item instanceof class_1805 && ForgeMod.MILK.isPresent()) {
            return new FluidStack((class_3611) ForgeMod.MILK.get(), 1000);
        }
        return FluidStack.EMPTY;
    }

    protected void setFluid(@NotNull FluidStack fluidStack) {
        this.container = fluidStack.isEmpty() ? new class_1799((class_1935)class_1802.field_8550) : FluidUtil.getFilledBucket(fluidStack);
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    @NotNull


    public FluidStack getFluidInTank(int tank) {
        return this.getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        return 1000;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
        return true;
    }

    @Override
    public int fill(FluidStack resource, IFluidHandler.FluidAction action) {
        if (this.container.method_7947() != 1 || resource.getAmount() < 1000 || this.container.method_7909() instanceof class_1805 || !this.getFluid().isEmpty() || !this.canFillFluidType(resource)) {
            return 0;
        }
        if (action.execute()) {
            this.setFluid(resource);
        }
        return 1000;
    }

    @Override
    @NotNull
    public FluidStack drain(FluidStack resource, IFluidHandler.FluidAction action) {
        if (this.container.method_7947() != 1 || resource.getAmount() < 1000) {
            return FluidStack.EMPTY;
        }
        FluidStack fluidStack = this.getFluid();
        if (!fluidStack.isEmpty() && fluidStack.isFluidEqual(resource)) {
            if (action.execute()) {
                this.setFluid(FluidStack.EMPTY);
            }
            return fluidStack;
        }
        return FluidStack.EMPTY;
    }

    @Override
    @NotNull
    public FluidStack drain(int maxDrain, IFluidHandler.FluidAction action) {
        if (this.container.method_7947() != 1 || maxDrain < 1000) {
            return FluidStack.EMPTY;
        }
        FluidStack fluidStack = this.getFluid();
        if (!fluidStack.isEmpty()) {
            if (action.execute()) {
                this.setFluid(FluidStack.EMPTY);
            }
            return fluidStack;
        }
        return FluidStack.EMPTY;
    }

    @Override
    @NotNull
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable class_2350 facing) {
        return ForgeCapabilities.FLUID_HANDLER_ITEM.orEmpty(capability, this.holder);
    }

    private static class_3611 bucketFluid(class_1755 bucket) {
        try {
            java.lang.reflect.Field field = class_1755.class.getDeclaredField("field_7905");
            field.setAccessible(true);
            return (class_3611) field.get(bucket);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BucketItem 的 fluid 字段不可读", e);
        }
    }
}
