package net.minecraftforge.common.util;

import java.util.function.Supplier;
import net.minecraft.class_2498;
import net.minecraft.class_3414;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.ForgeSoundType}。
 *
 * <p>用途只有一个：模组要造一个「声音事件还没注册好、先给个 {@code Supplier}」的 {@code SoundType}。
 * 原版 {@code SoundType} 的构造器要的是现成的 {@code SoundEvent}，而 {@code SoundEvent} 在注册完成前
 * 拿不到——所以上游让五个声音都用 {@code Supplier} 装进来，取的时候才 {@code get()}。
 *
 * <p>按 {@code javap -p -c} 逐行照抄：构造器把 {@code volume}/{@code pitch} 原样交给超类，五个
 * {@code SoundEvent} 位置**全部传 {@code null}**（注意是 {@code (SoundEvent) null} 的强转形态，
 * 上游字节里就是这样，为的是消歧重载），随后把五个 {@code Supplier} 存进字段。五个 getter 直接
 * {@code supplier.get()}，不做缓存、不做空判断——上游没做，做了会让「先取到旧值」变成新的语义差异。
 *
 * <p>成员表与上游一致：5 个 {@code Supplier} 字段 + 1 个构造器 + 5 个 getter。上游没有别的东西。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ForgeSoundType extends class_2498 {

    private final Supplier<class_3414> breakSound;
    private final Supplier<class_3414> stepSound;
    private final Supplier<class_3414> placeSound;
    private final Supplier<class_3414> hitSound;
    private final Supplier<class_3414> fallSound;

    public ForgeSoundType(float volume, float pitch,
                          Supplier<class_3414> breakSound,
                          Supplier<class_3414> stepSound,
                          Supplier<class_3414> placeSound,
                          Supplier<class_3414> hitSound,
                          Supplier<class_3414> fallSound) {
        super(volume, pitch,
                (class_3414) null, (class_3414) null, (class_3414) null, (class_3414) null, (class_3414) null);
        this.breakSound = breakSound;
        this.stepSound = stepSound;
        this.placeSound = placeSound;
        this.hitSound = hitSound;
        this.fallSound = fallSound;
    }

    @Override
    public class_3414 method_10595() {
        return breakSound.get();
    }

    @Override
    public class_3414 method_10594() {
        return stepSound.get();
    }

    @Override
    public class_3414 method_10598() {
        return placeSound.get();
    }

    @Override
    public class_3414 method_10596() {
        return hitSound.get();
    }

    @Override
    public class_3414 method_10593() {
        return fallSound.get();
    }
    // region forge1211gen net/minecraftforge/common/util/ForgeSoundType
    public net.minecraft.class_3414 getBreakSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.ForgeSoundType#getBreakSound()Lnet/minecraft/class_3414;");
    }
    public net.minecraft.class_3414 getFallSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.ForgeSoundType#getFallSound()Lnet/minecraft/class_3414;");
    }
    public net.minecraft.class_3414 getHitSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.ForgeSoundType#getHitSound()Lnet/minecraft/class_3414;");
    }
    public net.minecraft.class_3414 getPlaceSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.ForgeSoundType#getPlaceSound()Lnet/minecraft/class_3414;");
    }
    public net.minecraft.class_3414 getStepSound() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.ForgeSoundType#getStepSound()Lnet/minecraft/class_3414;");
    }
    // endregion forge1211gen
}
