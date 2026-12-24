package net.minecraftforge.fml;

import java.util.concurrent.Executor;
import java.util.function.BinaryOperator;

/**
 * 加载阶段的线程选择器（对标 Forge 1.20.1 / 47.4.28 的 {@code net.minecraftforge.fml.ThreadSelector}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是一个带 {@code BinaryOperator<Executor>} 的枚举：{@code SYNC} 选第一个执行器、{@code PARALLEL} 选第二个。
 * 两个常量都由本类自己的 {@code apply} 实现，语义与上游一致。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public enum ThreadSelector implements BinaryOperator<Executor> {
    SYNC((sync, parallel) -> sync),
    PARALLEL((sync, parallel) -> parallel);

    private final BinaryOperator<Executor> selector;

    ThreadSelector(BinaryOperator<Executor> selector) {
        this.selector = selector;
    }

    @Override
    public Executor apply(Executor sync, Executor parallel) {
        return selector.apply(sync, parallel);
    }
}
