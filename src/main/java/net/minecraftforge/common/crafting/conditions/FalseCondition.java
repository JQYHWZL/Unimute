package net.minecraftforge.common.crafting.conditions;

import net.minecraft.class_2960;

/**
 * 恒不成立的条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:false}、单例 {@code INSTANCE}、私有构造器、
 * {@code test} 恒 {@code false}、{@code toString} 是字面量 {@code false}）。
 *
 * <p><b>已实现</b>：{@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}、
 * 单例 {@link #INSTANCE} 与私有构造器。
 *
 * <p><b>未实现</b>：嵌套的 {@code FalseCondition.Serializer}（JSON 读写），与 {@link TrueCondition} 同理。
 */
public final class FalseCondition implements ICondition {

    public static final FalseCondition INSTANCE = new FalseCondition();

    private static final class_2960 NAME = new class_2960("forge", "false");

    private FalseCondition() {
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return false;
    }

    @Override
    public String toString() {
        return "false";
    }
}
