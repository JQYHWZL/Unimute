package org.apache.logging.log4j.core.util;

import java.util.ArrayList;
import java.util.List;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.util.DefaultShutdownCallbackRegistry}：
 * 真正的「关停回调」登记处。
 *
 * <h2>语料证据</h2>
 *
 * <pre>
 * Method org/apache/logging/log4j/core/util/DefaultShutdownCallbackRegistry.stop()V
 *   @ 语料里被真实调用（那一轮的逐条扫描记录不入仓）
 * </pre>
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.util.DefaultShutdownCallbackRegistry
 *     implements org.apache.logging.log4j.core.util.ShutdownCallbackRegistry,
 *                org.apache.logging.log4j.core.LifeCycle2, java.lang.Runnable {
 *   public org.apache.logging.log4j.core.util.DefaultShutdownCallbackRegistry();
 *   public void run();
 *   public void stop();
 *   protected void scheduleShutdownHook();
 *   public Cancellable addShutdownCallback(Runnable);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #addShutdownCallback}、{@link #run()}、{@link #stop()}，语义按上游：
 * 回调先登记、{@code run()} 时按登记顺序跑一遍并清空，{@code stop()} 之后**不再接受**新回调、
 * 也不再跑旧的（上游的 {@code stop()} 就是「把它关掉」）；返回的 {@link Cancellable} 能撤掉那一条，
 * 已撤销的回调不会被跑。
 *
 * <p><b>没实现</b>：{@code org.apache.logging.log4j.core.LifeCycle2} 与 {@code scheduleShutdownHook()}。
 * 前者是「带超时的生命周期」（语料零引用），后者会把 {@code Runtime#addShutdownHook} 装上——
 * **本宿主不注册 JVM 关停钩子**：那会把我们的关停顺序绑到 log4j 的假定上，而这里的职责是给模组一个
 * 可用的登记处，不是接管进程退出。
 *
 * <p>线程安全：登记与撤销都在本对象上同步，{@code run()} 取快照后跑——上游同样避免在回调执行期持锁。
 */
public class DefaultShutdownCallbackRegistry implements ShutdownCallbackRegistry, Runnable, org.apache.logging.log4j.core.LifeCycle2 {

    private final List<Entry> callbacks = new ArrayList<>();

    private boolean stopped;

    public DefaultShutdownCallbackRegistry() {
    }

    @Override
    public Cancellable addShutdownCallback(Runnable callback) {
        if (callback == null) {
            throw new IllegalArgumentException("回调不得为空：登记一个 null 会在关停时 NPE，且没人知道是谁登记的");
        }
        Entry entry = new Entry(callback);
        synchronized (this) {
            if (stopped) {
                throw new IllegalStateException("关停回调登记处已停止：上游在 stop() 之后同样拒绝再登记");
            }
            callbacks.add(entry);
        }
        return entry;
    }

    /** 跑一遍已登记的回调（按登记顺序），跑完清空。 */
    @Override
    public void run() {
        List<Entry> snapshot;
        synchronized (this) {
            snapshot = List.copyOf(callbacks);
            callbacks.clear();
        }
        for (Entry entry : snapshot) {
            if (!entry.isCancelled()) {
                entry.callback.run();
            }
        }
    }

    /** 停止登记处：之后既不接受新回调，也不会再由 {@link #run()} 执行旧的。 */
    @Override
    public void stop() {
        synchronized (this) {
            stopped = true;
            callbacks.clear();
        }
    }

    @Override
    public org.apache.logging.log4j.core.LifeCycle.State getState() {
        synchronized (this) {
            return stopped ? org.apache.logging.log4j.core.LifeCycle.State.STOPPED
                    : org.apache.logging.log4j.core.LifeCycle.State.STARTED;
        }
    }

    @Override
    public void initialize() {
        // 上游同形：登记处在构造时就是「可用」的，initialize 不改变状态。
    }

    @Override
    public void start() {
        // 上游同形：没有需要启动的子组件。
    }

    /**
     * 上游: 超时停止。我们的实现是同步清表（回调本身由 {@code run()} 跑），所以超时参数对结果是
     * 「没用到」，但语义上仍是「停完了返回 true」——给 {@code false} 会让调用方以为有回调没停。
     */
    @Override
    public boolean stop(long timeout, java.util.concurrent.TimeUnit timeUnit) {
        stop();
        return true;
    }

    @Override
    public boolean isStarted() {
        synchronized (this) {
            return !stopped;
        }
    }

    @Override
    public boolean isStopped() {
        synchronized (this) {
            return stopped;
        }
    }

    private static final class Entry implements Cancellable {

        private final Runnable callback;

        private boolean cancelled;

        private Entry(Runnable callback) {
            this.callback = callback;
        }

        @Override
        public synchronized boolean cancel() {
            boolean wasCancelled = cancelled;
            cancelled = true;
            return !wasCancelled;
        }

        @Override
        public synchronized boolean isCancelled() {
            return cancelled;
        }

        /** 上游: 一条已登记的回调本身是可运行的（撤销过的不再跑）。 */
        @Override
        public void run() {
            this.callback.run();
        }
    }
}
