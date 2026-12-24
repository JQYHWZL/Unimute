package net.minecraftforge.fml;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * 空的状态迁移（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.fml.NoopTransition}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是包内 record {@code NoopTransition()}，实现 {@link IModStateTransition}：事件流是空流、
 * 线程选择 {@code SYNC}、最终活动是「把上一步的结果原样交给执行器」、前后置钩子都立刻完成。
 * 这里逐条按字节码实现。
 *
 * <p><b>实现了</b>：{@code eventFunctionStream}、{@code threadSelector}、{@code finalActivityGenerator}、
 * {@code preDispatchHook}、{@code postDispatchHook}。
 * <b>没实现</b>：无（本类不依赖任何未落地的上游成员）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
record NoopTransition() implements IModStateTransition {

    @Override
    public Supplier<Stream<?>> eventFunctionStream() {
        return () -> Stream.of();
    }

    public ThreadSelector threadSelector() {
        return ThreadSelector.SYNC;
    }

    @Override
    public BiFunction<Executor, CompletableFuture<Void>, CompletableFuture<Void>> finalActivityGenerator() {
        return (executor, future) -> future.thenApplyAsync(Function.identity(), executor);
    }

    @Override
    public BiFunction<Executor, Object, CompletableFuture<Void>> preDispatchHook() {
        return (executor, generator) -> CompletableFuture.completedFuture(null);
    }

    @Override
    public BiFunction<Executor, Object, CompletableFuture<Void>> postDispatchHook() {
        return (executor, generator) -> CompletableFuture.completedFuture(null);
    }
}
