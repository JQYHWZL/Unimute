package org.apache.logging.log4j.core;

import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

/**
 * 机械移植自 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.AbstractLifeCycle}：
 * 组件的生命周期状态机，{@code Filter}/{@code Appender}/{@code LoggerContext} 一族共同的父类。
 *
 * <h2>为什么必须存在</h2>
 *
 * <p>上游有十七个类直接继承它，其中 {@code LoggerContext}/{@code AbstractFilter}/{@code AbstractFilterable}
 * 是模组强转的三条主路径。少这一层，模组写 {@code ((AbstractLifeCycle) filter).isStarted()} 或
 * {@code instanceof AbstractLifeCycle} 都落空；更要紧的是 {@code Filter extends LifeCycle} 之后，
 * 每个 {@code AbstractFilter} 的匿名子类都被迫自己实现六个生命周期方法——上游不是这样，
 * 上游把这一步放在这里做了。
 *
 * <h2>状态机（逐条按上游语义）</h2>
 *
 * <p>{@code INITIALIZING → INITIALIZED → STARTING → STARTED → STOPPING → STOPPED}；
 * {@code stop(long, TimeUnit)} 带超时语义，我们的实现是同步清状态，所以超时参数不改变结果（返回 {@code true}：
 * 停完了），给 {@code false} 会让调用方以为还有组件没停。
 *
 * <p><b>没实现</b>：{@code equalsImpl}/{@code hashCodeImpl} 的身份比较用的是「类 + 状态」，与上游一致；
 * 上游另有 {@code getStatusLogger()} 转状态日志器，这里返回同一个 {@link StatusLogger}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public class AbstractLifeCycle implements LifeCycle2 {

    /** 上游: 默认停止超时（毫秒）。 */
    public static final int DEFAULT_STOP_TIMEOUT = 0;

    /** 上游: 默认停止超时单位。 */
    public static final TimeUnit DEFAULT_STOP_TIMEUNIT = TimeUnit.MILLISECONDS;

    /** 上游: 组件自己的状态日志器。 */
    protected static final Logger LOGGER = LogManager.getLogger("org.apache.logging.log4j.core");

    private volatile LifeCycle.State state = LifeCycle.State.INITIALIZED;

    public AbstractLifeCycle() {
    }

    /** 上游: 状态日志器（给子类用）。 */
    protected static Logger getStatusLogger() {
        return LOGGER;
    }

    @Override
    public LifeCycle.State getState() {
        return this.state;
    }

    /** 上游: 已经历过初始化（本实现建出来就是 INITIALIZED，没有 INITIALIZING 阶段）。 */
    public boolean isInitialized() {
        return this.state != LifeCycle.State.INITIALIZING;
    }

    @Override
    public boolean isStarted() {
        return this.state == LifeCycle.State.STARTED;
    }

    /** 上游: 正在启动。 */
    public boolean isStarting() {
        return this.state == LifeCycle.State.STARTING;
    }

    @Override
    public boolean isStopped() {
        return this.state == LifeCycle.State.STOPPED;
    }

    /** 上游: 正在停止。 */
    public boolean isStopping() {
        return this.state == LifeCycle.State.STOPPING;
    }

    protected void setStarting() {
        this.state = LifeCycle.State.STARTING;
    }

    protected void setStarted() {
        this.state = LifeCycle.State.STARTED;
    }

    protected void setStopping() {
        this.state = LifeCycle.State.STOPPING;
    }

    protected void setStopped() {
        this.state = LifeCycle.State.STOPPED;
    }

    protected void setState(LifeCycle.State state) {
        this.state = state;
    }

    /** 上游: 初始化阶段什么都不做（子类要建资源时覆写）。 */
    @Override
    public void initialize() {
        // 上游同形：基类没有可初始化的资源，状态已经是 INITIALIZED。
    }

    /** 上游: 启动 = 置 STARTING 再 STARTED。 */
    @Override
    public void start() {
        setStarting();
        setStarted();
    }

    /** 上游: 停止 = 置 STOPPING 再 STOPPED。 */
    @Override
    public void stop() {
        setStopping();
        setStopped();
    }

    /**
     * 上游: 超时停止。我们的组件没有异步线程要等，所以同步停完并返回 {@code true}。
     */
    @Override
    public boolean stop(long timeout, TimeUnit timeUnit) {
        stop();
        return true;
    }

    /** 上游: 停止一个正在跑的后续任务；本实现只关心它有没有在期限内结束。 */
    protected boolean stop(java.util.concurrent.Future<?> future) {
        return future == null || future.isDone();
    }

    /** 上游: 身份比较 = 同一个类 + 同一个状态。 */
    protected boolean equalsImpl(Object other) {
        return other != null && this.getClass() == other.getClass()
                && this.state == ((AbstractLifeCycle) other).state;
    }

    /** 上游: 身份的哈希 = 类 + 状态。 */
    protected int hashCodeImpl() {
        return this.getClass().hashCode() ^ this.state.hashCode();
    }

    @Override
    public String toString() {
        return this.getClass().getSimpleName() + "[state=" + this.state + "]";
    }
}
