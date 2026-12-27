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
    public int method_8024() {
        return level;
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
}
