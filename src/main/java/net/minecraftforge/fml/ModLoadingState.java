package net.minecraftforge.fml;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraftforge.fml.loading.progress.ProgressMeter;

/**
 * 一个加载状态（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.fml.ModLoadingState}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code record ModLoadingState(String name, String previous, Function<ModList, String> message,
 * ToIntFunction<ModList> size, ModLoadingPhase phase, Optional<Consumer<ModList>> inlineRunnable,
 * Optional<IModStateTransition> transition) implements IModLoadingState}。四个静态工厂的语义逐条照字节码：
 * <ul>
 *   <li>{@code empty(n, p, phase)}：{@code message} 恒为 {@code ""}，{@code size} 恒 0，两个 Optional 皆空；</li>
 *   <li>{@code withTransition(n, p, phase, t)}：{@code message} 为 {@code "Processing transition " + n}，
 *       {@code size} 为 {@code ModList::size}；</li>
 *   <li>{@code withTransition(n, p, message, phase, t)}：{@code message} 用传入的那个，{@code size} 同上；</li>
 *   <li>{@code withInline(n, p, phase, runnable)}：{@code message} 为 {@code "Processing work " + n}，
 *       {@code size} 恒 0。</li>
 * </ul>
 *
 * <p><b>实现了</b>：记录组件、四个静态工厂、{@code buildTransition} 的形态与转调。
 * <b>没实现</b>：{@code buildTransition} 真正跑起来的那一步——它转调 {@code IModStateTransition#build}，
 * 而该成员在仓里生成的 {@link IModStateTransition} 上还不存在（属于生成器线的 GENERABLE 行）。
 * 这里按「没实现就带码抛」的口径抛 {@code SHIM_MEMBER_UNIMPLEMENTED}，不返回假的空 Future。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public record ModLoadingState(String name, String previous, Function<ModList, String> message,
        ToIntFunction<ModList> size, ModLoadingPhase phase, Optional<Consumer<ModList>> inlineRunnable,
        Optional<IModStateTransition> transition) implements IModLoadingState {

    public static ModLoadingState empty(String name, String previous, ModLoadingPhase phase) {
        return new ModLoadingState(name, previous, modList -> "", modList -> 0, phase, Optional.empty(),
                Optional.empty());
    }

    public static ModLoadingState withTransition(String name, String previous, ModLoadingPhase phase,
            IModStateTransition transition) {
        return new ModLoadingState(name, previous, modList -> "Processing transition " + name, ModList::size,
                phase, Optional.empty(), Optional.of(transition));
    }

    public static ModLoadingState withTransition(String name, String previous, Function<ModList, String> message,
            ModLoadingPhase phase, IModStateTransition transition) {
        return new ModLoadingState(name, previous, message, ModList::size, phase, Optional.empty(),
                Optional.of(transition));
    }

    public static ModLoadingState withInline(String name, String previous, ModLoadingPhase phase,
            Consumer<ModList> inlineRunnable) {
        return new ModLoadingState(name, previous, modList -> "Processing work " + name, modList -> 0, phase,
                Optional.of(inlineRunnable), Optional.empty());
    }

    @Override
    public Optional buildTransition(Executor sync, Executor parallel, ProgressMeter progress, Function before,
            Function after) {
        if (transition.isPresent()) {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " ModLoadingState#buildTransition 转调 IModStateTransition#build，该成员尚未在生成的接口上落地");
        }
        return Optional.empty();
    }
}
