package net.minecraftforge.common;

import java.util.function.Supplier;
import net.minecraft.class_1856;
import net.minecraft.class_6862;

/**
 * 上游 Forge 47.4.28 的 {@code ForgeTier}：可自定义挖掘等级（{@code Tier} 接口的实现）。
 * 七个字段与七个访问器按上游字节逐个对齐；{@code toString} 的文本也照上游原样拼。
 */
public final class ForgeTier implements net.minecraft.class_1832 {

    private final int level;
    private final int uses;
    private final float speed;
    private final float attackDamageBonus;
    private final int enchantmentValue;
    private final class_6862 tag;
    private final Supplier<class_1856> repairIngredient;

    public ForgeTier(int level, int uses, float speed, float attackDamageBonus, int enchantmentValue,
            class_6862 tag, Supplier<class_1856> repairIngredient) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.attackDamageBonus = attackDamageBonus;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
        this.repairIngredient = repairIngredient;
    }

    @Override
    public int method_8025() {
        return uses;
    }

    @Override
    public float method_8027() {
        return speed;
    }

    @Override
    public float method_8028() {
        return attackDamageBonus;
    }

    @Override
    public int method_8026() {
        return enchantmentValue;
    }

    public class_6862 getTag() {
        return tag;
    }

    @Override
    public class_1856 method_8023() {
        return repairIngredient.get();
    }

    @Override
    public String toString() {
        return "ForgeTier[level=" + level
                + ", uses=" + uses
                + ", speed=" + speed
                + ", attackDamageBonus=" + attackDamageBonus
                + ", enchantmentValue=" + enchantmentValue
                + ", tag=" + tag
                + ", repairIngredient=" + repairIngredient + "]";
    }
    // region forge1211gen net/minecraftforge/common/ForgeTier
    public final net.minecraft.class_6862 incorrectBlocks = null;
    public float getAttackDamageBonus() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getAttackDamageBonus()F");
    }
    public int getEnchantmentValue() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getEnchantmentValue()I");
    }
    public net.minecraft.class_6862 getIncorrectBlocksForDrops() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getIncorrectBlocksForDrops()Lnet/minecraft/class_6862;");
    }
    public net.minecraft.class_1856 getRepairIngredient() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getRepairIngredient()Lnet/minecraft/class_1856;");
    }
    public float getSpeed() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getSpeed()F");
    }
    public int getUses() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#getUses()I");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/ForgeTier
    public ForgeTier(int a0, float a1, float a2, int a3, net.minecraft.class_6862 a4, java.util.function.Supplier a5, net.minecraft.class_6862 a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeTier#<init>(IFFILnet/minecraft/class_6862;Ljava/util/function/Supplier;Lnet/minecraft/class_6862;)V");
    }
    // endregion forge1211gen2
    public net.minecraft.class_6862<net.minecraft.class_2248> method_58419() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 Tier#getTag()，语义未实现");
    }
}
