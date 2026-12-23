package org.apache.logging.log4j.core;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.message.Message;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.Logger}：log4j-core 版 logger
 * （比 {@code org.apache.logging.log4j.Logger} 多了 {@code getContext()} 与可改级别）。
 *
 * <h2>{@code extends spi.AbstractLogger}：用接口代替那层壳</h2>
 *
 * <p>上游本类继承 {@code spi.AbstractLogger}（一个上百条方法的抽象类），把 {@code info/debug/error}
 * 的全部重载放在那里。我们<b>不造</b>那层抽象类，而是直接实现 {@code spi.ExtendedLogger}
 * ——那个接口在我们的树里已经有默认实现（每条重载都落在 {@code org.apache.logging.log4j.Logger}
 * 的唯一写出点 {@code logMessage(...)} 上）。两者对调用方是同一件事：模组拿到的 core logger
 * 上 {@code info("x {}", a)} 这类调用<b>真的会写出</b>，不再只是「声明齐、调用即抛」。
 *
 * <h2>写出点落在哪里</h2>
 *
 * <p>{@link #logMessage} 与 {@link #isEnabled} 转给我们自己的 {@code LogManager} 日志器
 * （{@code java.util.logging} 后端）——名字相同，所以从 core 侧和从 api 侧取到的日志器写进同一行。
 * {@link #getLevel()} 先答本实例 {@link #setLevel} 设过的值，没设过则答后端生效值。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.Logger extends org.apache.logging.log4j.spi.AbstractLogger {
 *   public org.apache.logging.log4j.core.Logger getParent();
 *   public org.apache.logging.log4j.core.LoggerContext getContext();
 *   public synchronized void setLevel(org.apache.logging.log4j.Level);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@code getContext()}、{@code getName()}、{@code setLevel(Level)}、{@code getLevel()}，
 * 以及 {@code spi.ExtendedLogger} 的全部抽象面（{@code isEnabled(Level)}、{@code logMessage(...)}）——
 * 其余重载继承接口默认实现。
 *
 * <p><b>没实现</b>：{@code getParent()}（要父子 logger 树，我们没有配置树）。缺了它就是
 * {@code NoSuchMethodError}，不静默。
 */
public class Logger implements org.apache.logging.log4j.spi.ExtendedLogger {

    private final LoggerContext context;

    private final String name;

    private volatile Level level;

    /** 真正的写出点：同名的 {@code LogManager} 日志器（{@code java.util.logging} 后端）。 */
    private final org.apache.logging.log4j.Logger delegate;

    /**
     * 上游本类的构造器是 {@code protected}（只给自己人与子类），这里保持同样的可见性——
     * 公开化会让人以为可以自己造一个 core logger，而它没有配置树可依附。
     */
    protected Logger(LoggerContext context, String name, org.apache.logging.log4j.message.MessageFactory messageFactory) {
        this.context = context;
        this.name = name == null ? "" : name;
        this.delegate = org.apache.logging.log4j.LogManager.getLogger(this.name, messageFactory);
    }

    public LoggerContext getContext() {
        return context;
    }

    public String getName() {
        return name;
    }

    /** 上游语义：改这个 logger 自己的级别门槛（{@code null} = 继承父级；我们没有父级，所以 null 就是「不过滤」）。 */
    public synchronized void setLevel(Level level) {
        this.level = level;
    }

    /** 当前的级别门槛；没设过就答后端生效值（上游对「没有自己的级别」答的是继承来的那个）。 */
    public Level getLevel() {
        Level own = level;
        return own == null ? delegate.getLevel() : own;
    }

    /** 该级别是否会真的写出：本实例设过级别就先看它，否则交给后端。 */
    @Override
    public boolean isEnabled(Level candidate) {
        Level own = level;
        if (own != null && candidate.intValue() > own.intValue()) {
            return false;
        }
        return delegate.isEnabled(candidate);
    }

    /** 唯一写出点：转给同名后端日志器（消息、异常、级别都照原样过去）。 */
    @Override
    public void logMessage(Level level, Marker marker, String fqcn, StackTraceElement location, Message message,
            Throwable throwable) {
        delegate.logMessage(level, marker, fqcn, location, message, throwable);
    }

    @Override
    public org.apache.logging.log4j.message.MessageFactory getMessageFactory() {
        return delegate.getMessageFactory();
    }

    @Override
    public String toString() {
        return name;
    }
}
