package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

import dev.unimute.failure.HostCodes;
import dev.unimute.host.HostBridge;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 模组登记的资源重载监听器：登记进来、并进原版重载列表、重载时按上游语义逐个调用。
 *
 * <h2>修的是什么</h2>
 *
 * <p>{@code RegisterClientReloadListenersEvent#registerReloadListener} 此前只把对象收进事件自己的字段并打一行
 * {@code reload-listeners collected=N}——收了、看见了、<b>从不并进任何一张会被调用的列表</b>。玩家的资源包列表里
 * 因此看不到模组加的东西，而日志里那句话读起来像「已登记」。这正是本项目最贵的一类静默：
 * 注册返回成功、运行期永不调用。
 *
 * <h2>并入的是哪张表</h2>
 *
 * <p>原版 {@code ReloadableResourceManager#createReload}（{@code class_3304#method_18232}）的第四个参数就是
 * <b>本次重载会被逐个准备的监听器列表</b>（初次装载与 F3+T 都走它）。上游 fabric-resource-loader 的手法也是这一个：
 * 在 {@code HEAD} 往那张列表里追加。追加之后由原版管线自己调用——我们不再自己调一遍，
 * 否则同一次重载里模组的重载器会跑两次。
 *
 * <h2>为什么中间还隔一个 fanout</h2>
 *
 * <p>本类不引用任何客户端类型（{@code class_3302} / {@code class_3300} / {@code class_3695}）：测试运行期没有客户端 jar，
 * 引用一次就是 {@code NoClassDefFoundError}，「登记 → 被调用 → 查到模组条目」这条判据就只能靠读代码。
 * 因此真正的 {@code class_3302} 对象由 {@link ReloadListenerFanout} 在宿主边界上包成 {@link Listener}，
 * 参数按上游签名（barrier / 资源管理器 / 两个 profiler / 两个执行器）原样交进来。本类只做三件事：
 * 记登记、并列表、把上下文交回给每个监听器并汇总它们的将来。
 *
 * <p><b>失败不吞</b>：某个监听器同步抛出或返回 null，记一条带码缺口并让本次重载以异常结束（上游同样是「一个监听器炸了整次重载失败」），
 * 不把「模组的重载器炸了」降级成「这一条静默跳过」。
 */
public final class ReloadListeners {

    /**
     * 一次重载交给监听器的全部上下文，与 {@code class_3302#method_25931} 的六个参数一一对应。
     *
     * <p>字段是 {@code Object}：本类不引用客户端类型，取值方（fanout 那一侧）自己按上游签名转型。
     */
    public record Call(
            Object barrier,
            Object resourceManager,
            Object preparationProfiler,
            Object reloadProfiler,
            Executor backgroundExecutor,
            Executor gameExecutor) {}

    /**
     * 宿主眼中的一条重载监听器：产品里由 fanout 把真正的 {@code class_3302} 包成这个形状。
     *
     * <p>返回的将来与上游同义：它完成即「这条监听器的准备与落地都做完了」。
     */
    @FunctionalInterface
    public interface Listener {

        CompletableFuture<Void> reload(Call call);
    }

    /**
     * 一条登记：谁交来的、叫什么、原始对象（按<b>同一性</b>去重）、以及宿主侧的调用形状。
     *
     * @param original 模组交进来的那个对象；同一个对象登记两次不会再并第二次
     */
    public record Registration(String modId, String listenerName, Object original, Listener listener) {

        public Registration {
            Objects.requireNonNull(modId, "modId");
            Objects.requireNonNull(listenerName, "listenerName");
            Objects.requireNonNull(original, "original");
            Objects.requireNonNull(listener, "listener");
        }
    }

    /**
     * 一次并入的结局。
     *
     * @param inserted 真正追加进重载列表的条数（0 或 1：并进去的是那一个 fanout）
     * @param registered 本次登记表里的监听器条数
     * @param note 没并进去的原因；并进去了就是空串
     */
    public record Merge(int inserted, int registered, String note) {}

    /** 一次重载的调用结局：还挂着的将来，以及当场就失败的那些行的描述。 */
    public record Result(List<CompletableFuture<Void>> pending, List<String> failures) {

        public Result {
            pending = List.copyOf(pending);
            failures = List.copyOf(failures);
        }

        /**
         * 汇总成一条将来交回原版管线。
         *
         * <p>有失败就让它异常完成：原版会据此把这次重载判为失败（与上游一致），
         * 而不是让玩家以为重载成功了、只是少了些资源。
         */
        public CompletableFuture<Void> completed() {
            CompletableFuture<Void> all = CompletableFuture.allOf(pending.toArray(new CompletableFuture<?>[0]));
            if (failures.isEmpty()) {
                return all;
            }
            return all.thenCompose(ignored -> CompletableFuture.failedFuture(
                    new IllegalStateException(String.join("; ", failures))));
        }
    }

    private static final Object LOCK = new Object();

    /** 登记顺序即调用顺序（与模组登记顺序一致，不重排）。 */
    private static List<Registration> registrations = List.of();

    private ReloadListeners() {
    }

    /**
     * 登记一条重载监听器，返回这条登记。
     *
     * <p><b>同一个对象再登记一次返回原来那条</b>：模组重复登记不该让我们把它的重载器并两次——
     * 那会让它的准备工作在一次重载里跑两遍，而症状是「偶发的重复加载」。
     *
     * @param modId 交来这条监听器的模组；无归属时由调用方写清来源，不猜
     * @param listener 被登记的原始对象（{@code class_3302} 实例）；按同一性去重
     * @param adapter 宿主侧的调用形状
     */
    public static Registration register(String modId, String listenerName, Object original, Listener adapter) {
        Registration fresh = new Registration(modId, listenerName, original, adapter);
        synchronized (LOCK) {
            for (Registration existing : registrations) {
                if (existing.original() == original) {
                    return existing;
                }
            }
            List<Registration> next = new ArrayList<>(registrations);
            next.add(fresh);
            registrations = List.copyOf(next);
            HostJournal.out().println("reload-listeners registered=" + registrations.size()
                    + " listener=" + listenerName
                    + " mod=" + modId
                    + " detail=这条监听器会在下一次重载时被并进原版重载列表并被调用");
            return fresh;
        }
    }

    /**
     * 把登记表并进原版这次重载会逐个调用的那张列表。
     *
     * <p>并进去的是<b>一个</b> fanout，不是每个监听器一个条目：调用顺序、参数与失败归属都由本类一张表管，
     * 而且原版日志里不会出现一堆我们看不懂名字的条目。
     *
     * @param reloadListeners 原版 {@code createReload} 的第四个参数（可变列表）
     * @param fanout 宿主侧的 fanout 对象；已在列表里就不再并第二次
     */
    public static Merge addTo(List<?> reloadListeners, Optional<Object> fanout) {
        Objects.requireNonNull(reloadListeners, "reloadListeners");
        Objects.requireNonNull(fanout, "fanout");
        return fanout.map(proxy -> merge(reloadListeners, proxy))
                .orElseGet(() -> new Merge(0, size(), "客户端重载监听器接口解析不到（已带码记账）"));
    }

    /** 并进去本体：登记表为空时一个都不并，已有同一个 fanout 时不追加第二次。 */
    private static Merge merge(List<?> reloadListeners, Object fanout) {
        List<Registration> current = snapshot();
        if (current.isEmpty()) {
            return new Merge(0, 0, "本次没有任何模组登记重载监听器");
        }
        if (reloadListeners.contains(fanout)) {
            return new Merge(0, current.size(), "这张列表里已经有加载器的 fanout，不重复追加");
        }
        // 上游那张表的元素类型是 class_3302，本类不引用客户端类型，所以按裸 List 追加一个运行期代理。
        List target = reloadListeners;
        target.add(fanout);
        return new Merge(1, current.size(), "");
    }

    /** 登记表的一份快照（同一把锁里取，调用方拿到后可以自由遍历）。 */
    private static List<Registration> snapshot() {
        synchronized (LOCK) {
            return registrations;
        }
    }

    /**
     * 列表不可写（上游给了不可变表）时的唯一出路：记一条带码缺口，说明这一次没有并进去。
     *
     * <p>不许静默：不并进去与「没有模组登记」在结果上一样（玩家看不到模组资源），
     * 但原因完全不同，日志里必须分得开。
     */
    public static Merge refuseImmutable(String listType, List<?> reloadListeners) {
        int registered = size();
        HostBridge.recordGap(
                HostCodes.CLIENT_HOOK_FAILED,
                "client-resource-reload",
                "本次重载交给加载器的监听器列表不可写（" + listType + " 里 " + reloadListeners.size()
                        + " 条），" + registered + " 条模组登记的重载监听器没有并进去，"
                        + "模组加的资源这次不会被加载。这是加载器侧接线问题，不是模组的问题",
                dev.unimute.host.HostBridge.ATTRIBUTION_OURS);
        HostJournal.out().println("reload-listeners merged=0 registered=" + registered
                + " reason=重载列表不可写 type=" + listType);
        return new Merge(0, registered, "重载列表不可写");
    }

    /**
     * 重载开始：把上下文交给每条登记过的监听器，汇总它们的将来。
     *
     * <p>这就是 fanout 在重载里的全部实现——测试与产品走的是同一段代码，差别只在参数由谁转型。
     */
    public static Result fire(Call call) {
        Objects.requireNonNull(call, "call");
        List<CompletableFuture<Void>> pending = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (Registration registration : snapshot()) {
            try {
                CompletableFuture<Void> future = registration.listener().reload(call);
                if (future == null) {
                    failures.add(refuseMissingFuture(registration));
                    continue;
                }
                pending.add(future);
            } catch (RuntimeException | LinkageError thrown) {
                failures.add(refuseThrew(registration, thrown));
            }
        }
        return new Result(pending, failures);
    }

    /** 监听器交回 null：它没有告诉我们「什么时候算做完」，这次重载不能当它成功。 */
    private static String refuseMissingFuture(Registration registration) {
        String detail = "重载监听器返回 null（没有交给宿主任何将来）："
                + registration.listenerName() + "，mod=" + registration.modId()
                + "——这条不能算作已完成";
        HostBridge.recordGap(HostCodes.CLIENT_HOOK_FAILED, "client-resource-reload:" + registration.listenerName(),
                detail, dev.unimute.host.HostBridge.ATTRIBUTION_OURS);
        HostJournal.out().println("reload-listeners refused listener=" + registration.listenerName()
                + " mod=" + registration.modId() + " detail=" + detail);
        return detail;
    }

    /** 监听器在重载里抛出：模组缺陷，带码记一条并让本次重载失败（不吞、不跳过）。 */
    private static String refuseThrew(Registration registration, Throwable thrown) {
        String detail = "重载监听器 " + registration.listenerName() + "（mod=" + registration.modId()
                + "）抛出 " + thrown.getClass().getName() + ": " + thrown.getMessage();
        HostBridge.recordGap(HostCodes.CLIENT_HOOK_FAILED, "client-resource-reload:" + registration.listenerName(),
                detail, "模组缺陷：重载监听器自己抛出");
        HostJournal.out().println("reload-listeners refused listener=" + registration.listenerName()
                + " mod=" + registration.modId() + " detail=" + detail);
        return detail;
    }

    /** 本次登记的监听器条数；自证行要用它区分「没有模组登记」与「登记了没并进去」。 */
    public static int size() {
        synchronized (LOCK) {
            return registrations.size();
        }
    }

    /** 丢掉全部登记（一次运行结束时清掉，与钩子表同一刻）。 */
    public static void reset() {
        synchronized (LOCK) {
            registrations = List.of();
        }
    }
}
