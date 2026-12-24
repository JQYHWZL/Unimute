package net.minecraftforge.fml.core;

import cpw.mods.modlauncher.api.LamdbaExceptionUtils;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraftforge.fml.IModStateTransition;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingStage;
import net.minecraftforge.fml.ThreadSelector;
import net.minecraftforge.fml.event.lifecycle.ParallelDispatchEvent;

/**
 * 并行派发的状态迁移（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.fml.core.ParallelTransition}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是包内 record {@code ParallelTransition(ModLoadingStage stage,
 * Class<? extends ParallelDispatchEvent> event)}，实现 {@link IModStateTransition}：
 * 每个模组按反射构造一个事件（构造器 {@code (ModContainer, ModLoadingStage)}）、线程选择
 * {@code PARALLEL}、最终活动先跑本阶段的 {@code getDeferredWorkQueue().runTasks()} 再交回结果、前后置钩子立刻完成。
 * 这里逐条按字节码实现。
 *
 * <p><b>实现了</b>：{@code eventFunctionStream}（反射构造事件）、{@code threadSelector}、
 * {@code finalActivityGenerator}（含延迟工作队列的 {@code runTasks()}）、前后置钩子。
 * <b>没实现</b>：无。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
record ParallelTransition(ModLoadingStage stage, Class<? extends ParallelDispatchEvent> event)
        implements IModStateTransition {

    @Override
    public Supplier<Stream<?>> eventFunctionStream() {
        return () -> Stream.of(
                LamdbaExceptionUtils.rethrowFunction(this::createEvent));
    }

    private ParallelDispatchEvent createEvent(ModContainer container) throws ReflectiveOperationException {
        return event.getConstructor(ModContainer.class, ModLoadingStage.class).newInstance(container, stage);
    }

    public ThreadSelector threadSelector() {
        return ThreadSelector.PARALLEL;
    }

    @Override
    public BiFunction<Executor, CompletableFuture<Void>, CompletableFuture<Void>> finalActivityGenerator() {
        return (executor, future) -> future.thenApplyAsync(result -> {
            stage.getDeferredWorkQueue().runTasks();
            return result;
        }, executor);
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
