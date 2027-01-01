package dev.unimute.host;

import dev.unimute.failure.HostCodes;
import dev.unimute.adapt.client.ClientHook;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 客户端钩子骨架：注册点登记得住、tick 打得出去、渲染线程有一个明确的入口。
 *
 * <p>本轮刻意只做骨架，因为「没有图形环境」不是拒绝模组的理由：
 * <ul>
 *   <li>{@link #headless()} 为真时（当前一律为真：宿主还没有窗口），渲染线程上的动作按调用点内联执行，
 *       而不是排队等一个永远不会到来的渲染线程；</li>
 *   <li>没有客户端钩子的模组完全合法，空实现是允许的——「模组不需要客户端钩子」与「模组要求了宿主
 *       支持不了的东西」是两件事，前者不产生任何记录；</li>
 *   <li>只有「登记了钩子但宿主没有对应注册点」才带码拒绝，缺口写成
 *       {@code CLIENT_HOOK_UNSUPPORTED} / {@code CLIENT_HOOK_UNRESOLVED}，不静默吞掉。</li>
 *   <li>三族钩子各有独立派发出口：{@link #fireTick}（tick 头尾）、{@link #fireResourceReload}
 *       （资源重载）、{@link #fireLifecycle}（客户端生命周期三档——无头宿主也真触发，
 *       不靠屏幕/渲染循环/网络）。</li>
 * </ul>
 *
 * <p>登记与派发顺序固定为 (注册点, 锚点, 模组标识, 监听器描述)，与登记顺序无关。
 */
public final class ClientHooks {

    /** 一条已登记的客户端钩子。 */
    public record Binding(ClientHook hook, String point, String listener, String modId) {

        public Binding {
            Objects.requireNonNull(hook, "binding.hook");
            requireText(point, "binding.point");
            requireText(listener, "binding.listener");
            requireText(modId, "binding.modId");
        }

        public String key() {
            return hook.key() + "|" + point + "|" + modId + "|" + listener;
        }
    }

    public sealed interface Result {
        record Bound(Binding binding) implements Result {}

        record Duplicate(Binding existing) implements Result {}

        record Rejected(HostFailure failure) implements Result {}

        /**
         * 宿主没有这个注册点/锚点：**能力缺口**，不是拒绝。
         *
         * <p>为什么单独一格而不是复用 {@link Rejected}：缺口默认继续加载并在摘要里逐条列出来，
         * 拒绝会让整件制品消失。两者混在一格里，调用方只能二选一，问题就会被推给下游去猜。
         */
        record Gap(HostRunner.Gap gap) implements Result {}
    }

    /** 与 {@link HostEvents.ListenerResolver} 同一形状：要么接上，要么给一条明确的缺口理由。 */
    @FunctionalInterface
    public interface ListenerResolver {
        HostEvents.Resolution resolve(String modId, String listener);
    }

    private final Set<Binding> bindings = new LinkedHashSet<>();
    /** live 通道：运行期交进来的 tick 监听器对象本身，键是 {@link Binding#key()}。 */
    private final Map<String, Object> live = new java.util.LinkedHashMap<>();
    private final ListenerResolver resolver;
    private final boolean headless;

    public ClientHooks(ListenerResolver resolver, boolean headless) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.headless = headless;
    }

    /** 没有图形环境的默认宿主：渲染线程动作内联执行，钩子照常登记。 */
    public static ClientHooks headless(ListenerResolver resolver) {
        return new ClientHooks(resolver, true);
    }

    public boolean headless() {
        return headless;
    }

    public Result bind(String modId, ClientHook hook, String point, String listener) {
        Objects.requireNonNull(modId, "modId");
        if (hook == null) {
            return new Result.Gap(new HostRunner.Gap(
                    HostCodes.CLIENT_HOOK_UNSUPPORTED,
                    modId,
                    "模组 " + modId + " 登记的客户端注册点宿主没有：宿主只有 " + ClientHook.byKey().keySet()));
        }
        if (point == null || !hook.supportsPoint(point)) {
            return new Result.Gap(new HostRunner.Gap(
                    HostCodes.CLIENT_HOOK_UNSUPPORTED,
                    modId,
                    "注册点 " + hook.key() + " 上宿主没有锚点 " + point + "（允许: " + hook.points() + "）"));
        }
        Binding binding = new Binding(hook, point, listener, modId);
        for (Binding existing : bindings) {
            if (existing.key().equals(binding.key())) {
                return new Result.Duplicate(existing);
            }
        }
        bindings.add(binding);
        return new Result.Bound(binding);
    }

    /**
     * 运行期绑定一条 tick 钩子：监听器对象本身留在表上，派发时直接调用。
     *
     * @param listener 模组交进来的对象；描述用它的类名，供日志与记录定位
     */

    /** 一次 tick 派发的三栏结果：调用成功、声明了但接不到监听器、监听器抛异常。 */
    public record TickDispatch(List<Binding> delivered, List<Binding> unresolved, List<HostFailure> failures) {

        public TickDispatch {
            delivered = List.copyOf(delivered);
            unresolved = List.copyOf(unresolved);
            failures = List.copyOf(failures);
        }

        public boolean clean() {
            return failures.isEmpty();
        }
    }

    /**
     * 派发一次客户端 tick 的钩子（{@code START_CLIENT_TICK} 或 {@code END_CLIENT_TICK}）。
     *
     * <p>一个订阅都没有时三栏都是空的——空实现是合法的，不是缺口。
     * 「宿主还没接上监听器」与「监听器抛异常」分栏：前者是能力缺口，后者才是模组缺陷。
     */
    public TickDispatch fireTick(String point, Object tickContext) {
        Objects.requireNonNull(point, "point");
        Firing fired = fire(ClientHook.TICK, point, tickContext);
        return new TickDispatch(fired.delivered(), fired.unresolved(), fired.failures());
    }

    /**
     * 一次资源重载派发的三栏结果：调用成功、声明了但接不到监听器、监听器抛异常。
     *
     * <p>与 {@link TickDispatch} 同形，但**不是一个类型**：混成一个「通用派发结果」会让调用方
     * 分不出这一行说的是 tick 还是重载，而两者的频率、证据口径与玩家可见性都不同
     * （tick 20 次/秒要节流，重载一次一行）。
     */
    public record ReloadDispatch(List<Binding> delivered, List<Binding> unresolved, List<HostFailure> failures) {

        public ReloadDispatch {
            delivered = List.copyOf(delivered);
            unresolved = List.copyOf(unresolved);
            failures = List.copyOf(failures);
        }

        public boolean clean() {
            return failures.isEmpty();
        }
    }

    /**
     * 派发一次资源重载的钩子（{@code RESOURCE_RELOAD} / 锚点 {@code CLIENT_RESOURCES}）。
     *
     * <p><b>为什么要有这个方法</b>：{@code RESOURCE_RELOAD} 从登记到扫描一路都在，唯独没有派发出口——
     * 模组把重载器登记上了，运行期永远不会被调用，日志里连一行缺口都没有（G-31）。派发点由一个真注入
     * （{@code ResourceReloadHook} 打在 {@code class_3304#method_18232} 的头）触发，这里只负责调监听器。
     *
     * <p>上下文原样交给监听器（就是那个资源管理器）。{@code headless} 与 tick 一样不影响重载语义：
     * 资源管理器在没有窗口的宿主上也真实存在。
     */
    public ReloadDispatch fireResourceReload(Object resourceManager) {
        Firing fired = fire(ClientHook.RESOURCE_RELOAD, ClientHook.RESOURCE_RELOAD.points().get(0), resourceManager);
        return new ReloadDispatch(fired.delivered(), fired.unresolved(), fired.failures());
    }

    /**
     * 一次客户端生命周期相位派发的三栏结果：调用成功、声明了但接不到监听器、监听器抛异常。
     *
     * <p>与 {@link TickDispatch} / {@link ReloadDispatch} 同形但**不是一个类型**：三者的频率、
     * 证据口径与玩家可见性都不同（tick 20 次/秒、重载一次一行、生命周期整个进程各一次），
     * 混成一个「通用派发结果」会让读数分不清是哪一个面。
     */
    public record LifecycleDispatch(List<Binding> delivered, List<Binding> unresolved, List<HostFailure> failures) {

        public LifecycleDispatch {
            delivered = List.copyOf(delivered);
            unresolved = List.copyOf(unresolved);
            failures = List.copyOf(failures);
        }

        public boolean clean() {
            return failures.isEmpty();
        }
    }

    /**
     * 派发一次客户端生命周期相位（{@code CLIENT_STARTING} / {@code CLIENT_STARTED} / {@code CLIENT_STOPPING}）。
     *
     * <p><b>为什么这三档可以真派发</b>：它们是上游 {@code ClientLifecycleEvents} 的三档，
     * 触发时刻是「客户端初始化开始 / 启动完成 / 正在关闭」。无头宿主同样有这条相位序列
     * （绑定 → 入口点 → tick → 收尾），不依赖屏幕、视窗、渲染循环或网络连接——所以按上游语义
     * 真的调用监听器，而不是按「无头不触发」核销。锚点常量出自
     * {@code dev.unimute.boot.ClientEventAnchors}，{@link ClientHook#LIFECYCLE} 的 points 同一出处。
     *
     * <p>上下文原样交给监听器（客户端实例；无头路径下是最小实例，可以为 {@code null}）。
     * 锚点不在 {@link ClientHook#LIFECYCLE} 的白名单里直接抛 {@link IllegalArgumentException}：
     * 那是调用方的编程错误，不是模组的声明问题，不该折成缺口或拒绝。
     */
    public LifecycleDispatch fireLifecycle(String point, Object client) {
        Objects.requireNonNull(point, "point");
        if (!ClientHook.LIFECYCLE.supportsPoint(point)) {
            throw new IllegalArgumentException(
                    "客户端生命周期锚点 " + point + " 不在 " + ClientHook.LIFECYCLE.key()
                            + " 的白名单里（允许 " + ClientHook.LIFECYCLE.points() + "）");
        }
        Firing fired = fire(ClientHook.LIFECYCLE, point, client);
        return new LifecycleDispatch(fired.delivered(), fired.unresolved(), fired.failures());
    }

    /** 两族钩子共用的派发本体：按 (注册点, 锚点) 选绑定、解析监听器、调用并分三栏。 */
    private Firing fire(ClientHook hook, String point, Object context) {
        List<Binding> delivered = new ArrayList<>();
        List<Binding> unresolved = new ArrayList<>();
        List<HostFailure> failures = new ArrayList<>();
        for (Binding binding : ordered()) {
            if (binding.hook() != hook || !binding.point().equals(point)) {
                continue;
            }
            HostEvents.Resolution resolution = resolver.resolve(binding.modId(), binding.listener());
            if (resolution instanceof HostEvents.Resolution.Unresolved) {
                unresolved.add(binding);
                continue;
            }
            HostEvents.Listener listener = ((HostEvents.Resolution.Bound) resolution).listener();
            try {
                listener.onEvent(context);
                delivered.add(binding);
            } catch (Exception | LinkageError thrown) {
                failures.add(HostFailure.refuseModDefect(
                        binding.modId(),
                        HostCodes.CLIENT_HOOK_FAILED,
                        "CLS-022",
                        "客户端钩子 " + binding.point() + " 的监听器 " + binding.listener() + " 抛出 "
                                + thrown.getClass().getName() + ": " + thrown.getMessage(),
                        List.of("client/" + binding.point())));
            }
        }
        return new Firing(List.copyOf(delivered), List.copyOf(unresolved), List.copyOf(failures));
    }

    /** 派发本体的一次结果；两个公开记录类型都由它一次复制出来，判定只写这一份。 */
    private record Firing(List<Binding> delivered, List<Binding> unresolved, List<HostFailure> failures) {}

    /**
     * 渲染线程入口的骨架：宿主没有渲染线程时内联执行，有渲染线程时由它负责排队。
     *
     * <p>这一轮不排队、也不拒绝：渲染相关的动作在没有窗口的宿主上内联执行仍然是正确的语义
     * （它们只在真正需要绘制时才依赖窗口），把模组挡在这个入口外面才是错的。
     */
    public void onRenderThread(Runnable action) {
        Objects.requireNonNull(action, "action").run();
    }

    /** 已登记的客户端钩子，按固定顺序。 */
    public List<Binding> bindings() {
        return ordered();
    }

    public int size() {
        return bindings.size();
    }

    private List<Binding> ordered() {
        List<Binding> sorted = new ArrayList<>(bindings);
        sorted.sort(Comparator.comparing((Binding binding) -> binding.hook().key())
                .thenComparing(Binding::point)
                .thenComparing(Binding::modId)
                .thenComparing(Binding::listener));
        return List.copyOf(sorted);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Binding 字段不得为空: " + field);
        }
    }
}
