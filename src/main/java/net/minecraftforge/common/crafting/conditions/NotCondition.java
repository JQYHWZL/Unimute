package net.minecraftforge.common.crafting.conditions;

import net.minecraft.class_2960;

/**
 * 条件取反（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；id 常量
 * {@code forge:not} 与 {@code test} 的实现按 {@code javap -p -c} 对齐）。
 *
 * <p>语义只有一条：{@code !child.test(context)}。上游构造器不校验 {@code child}，
 * 空子条件会在求值时 NPE——那是数据写错，显式崩比「静默当成立」好。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class NotCondition implements ICondition {

    private static final class_2960 NAME = new class_2960("forge", "not");
    private final ICondition child;

    public NotCondition(ICondition child) {
        this.child = child;
    }

    @Override
    public class_2960 getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return !child.test(context);
    }

    @Override
    public String toString() {
        return "not(" + child + ")";
    }
}
