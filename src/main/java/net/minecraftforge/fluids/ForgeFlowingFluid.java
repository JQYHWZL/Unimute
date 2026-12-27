package net.minecraftforge.fluids;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_3414;
import net.minecraft.class_1792;
import net.minecraft.class_1802;
import net.minecraft.class_1922;
import net.minecraft.class_1937;
import net.minecraft.class_1936;
import net.minecraft.class_4538;
import net.minecraft.class_2248;
import net.minecraft.class_2246;
import net.minecraft.class_2404;
import net.minecraft.class_2586;
import net.minecraft.class_2680;
import net.minecraft.class_2689;
import net.minecraft.class_2769;
import net.minecraft.class_3609;
import net.minecraft.class_3611;
import net.minecraft.class_3610;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class ForgeFlowingFluid
extends class_3609 {
    private final Supplier<? extends FluidType> fluidType;
    private final Supplier<? extends class_3611> flowing;
    private final Supplier<? extends class_3611> still;
    @Nullable
    private final Supplier<? extends class_1792> bucket;
    @Nullable
    private final Supplier<? extends class_2404> block;
    private final int slopeFindDistance;
    private final int levelDecreasePerBlock;
    private final float explosionResistance;
    private final int tickRate;

    protected ForgeFlowingFluid(Properties properties) {
        this.fluidType = properties.fluidType;
        this.flowing = properties.flowing;
        this.still = properties.still;
        this.bucket = properties.bucket;
        this.block = properties.block;
        this.slopeFindDistance = properties.slopeFindDistance;
        this.levelDecreasePerBlock = properties.levelDecreasePerBlock;
        this.explosionResistance = properties.explosionResistance;
        this.tickRate = properties.tickRate;
    }

    public FluidType getFluidType() {
        return this.fluidType.get();
    }

    public class_3611 method_15750() {
        return this.flowing.get();
    }

    public class_3611 method_15751() {
        return this.still.get();
    }

    protected boolean method_15737(class_1937 level) {
        return false;
    }

    public boolean canConvertToSource(class_3610 state, class_1937 level, class_2338 pos) {
        return this.getFluidType().canConvertToSource(state, (class_4538)level, pos);
    }

    protected void method_15730(class_1936 worldIn, class_2338 pos, class_2680 state) {
        class_2586 blockEntity = state.method_31709() ? worldIn.method_8321(pos) : null;
        class_2248.method_9610((class_2680)state, (class_1936)worldIn, (class_2338)pos, (class_2586)blockEntity);
    }

    protected int method_15733(class_4538 worldIn) {
        return this.slopeFindDistance;
    }

    protected int method_15739(class_4538 worldIn) {
        return this.levelDecreasePerBlock;
    }

    public class_1792 method_15774() {
        return this.bucket != null ? this.bucket.get() : class_1802.field_8162;
    }

    protected boolean method_15777(class_3610 state, class_1922 level, class_2338 pos, class_3611 fluidIn, class_2350 direction) {
        return direction == class_2350.field_11033 && !this.method_15780(fluidIn);
    }

    public int method_15789(class_4538 level) {
        return this.tickRate;
    }

    protected float method_15784() {
        return this.explosionResistance;
    }

    protected class_2680 method_15790(class_3610 state) {
        if (this.block != null) {
            return (class_2680)this.block.get().method_9564().method_11657((class_2769)class_2404.field_11278, (Comparable)Integer.valueOf(ForgeFlowingFluid.method_15741((class_3610)state)));
        }
        return class_2246.field_10124.method_9564();
    }

    public boolean method_15780(class_3611 fluidIn) {
        return fluidIn == this.still.get() || fluidIn == this.flowing.get();
    }

    @NotNull
    public Optional<class_3414> method_32359() {
        return Optional.ofNullable(this.getFluidType().getSound(SoundActions.BUCKET_FILL));
    }

    public static class Properties {
        private Supplier<? extends FluidType> fluidType;
        private Supplier<? extends class_3611> still;
        private Supplier<? extends class_3611> flowing;
        private Supplier<? extends class_1792> bucket;
        private Supplier<? extends class_2404> block;
        private int slopeFindDistance = 4;
        private int levelDecreasePerBlock = 1;
        private float explosionResistance = 1.0f;
        private int tickRate = 5;

        public Properties(Supplier<? extends FluidType> fluidType, Supplier<? extends class_3611> still, Supplier<? extends class_3611> flowing) {
            this.fluidType = fluidType;
            this.still = still;
            this.flowing = flowing;
        }

        public Properties bucket(Supplier<? extends class_1792> bucket) {
            this.bucket = bucket;
            return this;
        }

        public Properties block(Supplier<? extends class_2404> block) {
            this.block = block;
            return this;
        }

        public Properties slopeFindDistance(int slopeFindDistance) {
            this.slopeFindDistance = slopeFindDistance;
            return this;
        }

        public Properties levelDecreasePerBlock(int levelDecreasePerBlock) {
            this.levelDecreasePerBlock = levelDecreasePerBlock;
            return this;
        }

        public Properties explosionResistance(float explosionResistance) {
            this.explosionResistance = explosionResistance;
            return this;
        }

        public Properties tickRate(int tickRate) {
            this.tickRate = tickRate;
            return this;
        }
    }

    public static class Source
    extends ForgeFlowingFluid {
        public Source(Properties properties) {
            super(properties);
        }

        public int method_15779(class_3610 state) {
            return 8;
        }

        public boolean method_15793(class_3610 state) {
            return true;
        }
            // region forge1211gen net/minecraftforge/fluids/ForgeFlowingFluid$Source
        public int getAmount(net.minecraft.class_3610 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid.Source#getAmount(Lnet/minecraft/class_3610;)I");
        }
        public boolean isSource(net.minecraft.class_3610 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid.Source#isSource(Lnet/minecraft/class_3610;)Z");
        }
        // endregion forge1211gen
    }

    public static class Flowing
    extends ForgeFlowingFluid {
        public Flowing(Properties properties) {
            super(properties);
            this.method_15781((class_3610)((class_3610)this.method_15783().method_11664()).method_11657((class_2769)field_15900, (Comparable)Integer.valueOf(7)));
        }

        protected void method_15775(class_2689.class_2690<class_3611, class_3610> builder) {
            super.method_15775(builder);
            builder.method_11667(new class_2769[]{field_15900});
        }

        public int method_15779(class_3610 state) {
            return (Integer)state.method_11654((class_2769)field_15900);
        }

        public boolean method_15793(class_3610 state) {
            return false;
        }
            // region forge1211gen net/minecraftforge/fluids/ForgeFlowingFluid$Flowing
        public int getAmount(net.minecraft.class_3610 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid.Flowing#getAmount(Lnet/minecraft/class_3610;)I");
        }
        public boolean isSource(net.minecraft.class_3610 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid.Flowing#isSource(Lnet/minecraft/class_3610;)Z");
        }
        // endregion forge1211gen
    }
    // region forge1211gen net/minecraftforge/fluids/ForgeFlowingFluid
    public int getTickDelay(net.minecraft.class_4538 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#getTickDelay(Lnet/minecraft/class_4538;)I");
    }
    public boolean isSame(net.minecraft.class_3611 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#isSame(Lnet/minecraft/class_3611;)Z");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/fluids/ForgeFlowingFluid
    public net.minecraft.class_1792 getBucket() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#getBucket()Lnet/minecraft/class_1792;");
    }
    public net.minecraft.class_3611 getFlowing() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#getFlowing()Lnet/minecraft/class_3611;");
    }
    public java.util.Optional getPickupSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#getPickupSound()Ljava/util/Optional;");
    }
    public net.minecraft.class_3611 getSource() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.ForgeFlowingFluid#getSource()Lnet/minecraft/class_3611;");
    }
    // endregion forge1211gen2
}
