package dev.unimute.host.early;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 早期窗口：游戏窗口建立之前就能拿到「窗口是谁建的、什么时候交给游戏」的那个位置。
 *
 * <p><b>Provenance</b>：{@code MinecraftForge-1.20.x@732411cb
 * fmlloader/src/main/java/net/minecraftforge/fml/loading/ImmediateWindowHandler.java:25-52}
 * （按配置选 provider、`provider.initialize(args)`、返回的 `Runnable` 由主线程周期 tick）、
 * {@code :54-56}（`setupMinecraftWindow`）、同目录 {@code ImmediateWindowProvider.java:28-80}
 * （provider 契约）、{@code patches/minecraft/com/mojang/blaze3d/platform/Window.java.patch:8-9}
 * （交接点在**原版 `Window` 构造器**里）、{@code fmlloader/.../ModDirTransformerDiscoverer.java:39-48}
 * （`earlyInitialization` 在扫描之前调 `ImmediateWindowHandler.load`）。
 *
 * <h2>我们做到哪一步</h2>
 * <ul>
 *   <li><b>做到</b>：provider 选择、`initialize` 的时机（模组扫描之前）、空实现的语义（启动目标不是 client
 *       时用 Dummy，**不是错误**）、以及「交接不可用」这件事本身带码说出来；</li>
 *   <li><b>做不到</b>：把窗口交给原版 {@code Window}。交接点在被 Forge 打补丁的原版构造器里，
 *       而原版补丁的应用器归 UNIM-313。在此之前任何 provider 都只能停在「已初始化、未交接」，
 *       于是给出 {@link #HANDOFF_UNAVAILABLE} 的码，而不是假装交接成功、让玩家看到一个第二窗口。</li>
 * </ul>
 */
public final class EarlyWindow {

    /** 早期窗口已经起来了，但「交给游戏」那一步要改原版构造器（313 的补丁面），我们做不到。 */
    public static final String HANDOFF_UNAVAILABLE = "EARLY_WINDOW_HANDOFF_UNAVAILABLE";

    /** provider 契约：只声明我们真的会调到的那两个成员（其余上游成员在交接之后才用，声明了也没处调）。 */
    public interface Provider {
        String name();

        /** 建窗口与 GL 资源，返回由主线程周期 tick 的动作（上游语义一致的唯一必需项）。 */
        Runnable initialize(String[] arguments);

        /** 把窗口交给游戏：返回窗口 id（上游 {@code setupMinecraftWindow}）。 */
        long setupMinecraftWindow(
                IntSupplier width, IntSupplier height, Supplier<String> title, LongSupplier monitor);
    }

    /** 三种状态：没装 / 空实现 / 真 provider 已初始化。分开报，不许都写成「没有窗口」。 */
    public enum State {
        NOT_LOADED,
        DUMMY,
        READY
    }

    private static final List<String> EVIDENCE = new ArrayList<>();
    private static State state = State.NOT_LOADED;
    private static Provider provider;
    private static Runnable ticker = () -> {};

    private EarlyWindow() {}

    /**
     * 在模组扫描之前装载 provider（上游由 `earlyInitialization` 在发现阶段最前面调）。
     *
     * @param launchTarget 启动目标（上游判据：不含 {@code client} 就用空实现）
     * @param arguments    JVM 参数（provider 可按需读，原样传）
     * @param candidates   候选 provider（本次加载从制品里找到的那些）；空表 = 没有 provider
     */
    public static void load(String launchTarget, String[] arguments, List<Provider> candidates) {
        Objects.requireNonNull(arguments, "arguments");
        Objects.requireNonNull(candidates, "candidates");
        EVIDENCE.add("early-window target=" + launchTarget + " candidates=" + candidates.size());
        if (launchTarget == null || !launchTarget.contains("client")) {
            // 上游同样处置：不是客户端目标就没有早期窗口，这不是缺陷。
            state = State.DUMMY;
            EVIDENCE.add("early-window state=DUMMY reason=launch-target 不是客户端目标 provider=-");
            return;
        }
        if (candidates.isEmpty()) {
            state = State.DUMMY;
            EVIDENCE.add("early-window state=DUMMY reason=没有 provider（上游同样落到 DummyProvider） provider=-");
            return;
        }
        Provider chosen = candidates.get(0);
        try {
            Runnable started = chosen.initialize(arguments);
            provider = chosen;
            ticker = started == null ? () -> {} : started;
            state = State.READY;
            EVIDENCE.add("early-window state=READY provider=" + chosen.name()
                    + " handoff=" + (handoffCode() == null ? "available" : "unavailable:" + handoffCode()));
        } catch (RuntimeException | LinkageError failed) {
            reportDefect(chosen.name(), failed);
        }
    }

    /**
     * 失败汇：退回空实现 + 记一行带原因的记录表（唯一的失败汇，SC008）。
     *
     * <p>起不来不把启动打死：上游此时会让整次启动失败，我们这边窗口是锦上添花；
     * 但「没有启动画面」与「provider 起来了又死了」必须能分开，靠的就是这一行。
     */
    private static void reportDefect(String providerName, Throwable failed) {
        provider = null;
        state = State.DUMMY;
        EVIDENCE.add("early-window state=FAILED provider=" + providerName + " detail="
                + failed.getClass().getName() + (failed.getMessage() == null ? "" : ": " + failed.getMessage()));
    }

    /** 当前状态。 */
    public static State state() {
        return state;
    }

    /**
     * 「把窗口交给游戏」这一步可不可用。
     *
     * @return 永远是 {@link #HANDOFF_UNAVAILABLE}：交接点在原版 {@code Window} 构造器里，属 313 的补丁面。
     *         返回码而不是布尔，是为了让调用方必须处理「不可用」这一档，不能靠一个 {@code false} 静默跳过。
     */
    public static String handoffCode() {
        return HANDOFF_UNAVAILABLE;
    }

    /** 主线程周期 tick：状态不是 READY 时是空动作（不是 null，调用方不用判空）。 */
    public static Runnable ticker() {
        return ticker;
    }

    /** 已选中的 provider；空实现态为 {@code null}。 */
    public static Provider provider() {
        return provider;
    }

    /** 本次启动的记录行（装载 / 状态 / 失败），顺序即发生顺序。 */
    public static List<String> evidenceLines() {
        return List.copyOf(EVIDENCE);
    }

    /** 装配最开始调：回到「没装」。 */
    public static void reset() {
        EVIDENCE.clear();
        state = State.NOT_LOADED;
        provider = null;
        ticker = () -> {};
    }
}
