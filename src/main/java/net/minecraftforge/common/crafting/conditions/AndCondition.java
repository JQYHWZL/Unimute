package net.minecraftforge.common.crafting.conditions;

import net.minecraft.class_2960;

/**
 * 「全部成立」的复合条件（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：id 常量 {@code forge:and}、变长构造器、{@code test} 是
 * 「遇到第一个假就返回假，全真返回真」、{@code toString} 用 {@code " && "} 串起来）。
 *
 * <p><b>已实现</b>：{@link #AndCondition(ICondition...)} 的空表校验（上游原文
 * {@code IllegalArgumentException("Values must not be empty")}，{@code null} 与零长度都算）、
 * {@link #getID()}、{@link #test(ICondition.IContext)}、{@link #toString()}。
 *
 * <p>上游的 {@code toString} 用 guava 的 {@code Joiner.on(" && ")}；这里用同样的分隔符手工拼，
 * 输出逐字相同，但垫片不引入一个只为拼字符串的依赖。
 *
 * <p><b>未实现</b>：嵌套的 {@code AndCondition.Serializer}（JSON 读写，缺口表里独立一条）。
 */
public class AndCondition implements ICondition {

    private static final class_2960 NAME = new class_2960("forge", "and");

    private final ICondition[] children;

    public AndCondition(ICondition... values) {
        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("Values must not be empty");
        }
        this.children = values;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        for (ICondition child : children) {
            if (!child.test(context)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < children.length; i++) {
            if (i > 0) {
                out.append(" && ");
            }
            out.append(children[i]);
        }
        return out.toString();
    }
}
