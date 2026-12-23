package org.apache.logging.log4j.core.impl;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.message.Message;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.impl.Log4jLogEvent}：
 * {@link LogEvent} 的缺省实现（一条已经展开的日志记录）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.impl.Log4jLogEvent implements org.apache.logging.log4j.core.LogEvent {
 *   public org.apache.logging.log4j.core.impl.Log4jLogEvent();
 *   public org.apache.logging.log4j.core.impl.Log4jLogEvent(long);
 *   public org.apache.logging.log4j.core.impl.Log4jLogEvent(java.lang.String, org.apache.logging.log4j.Marker,
 *       java.lang.String, org.apache.logging.log4j.Level, org.apache.logging.log4j.message.Message,
 *       java.lang.Throwable);
 *   public org.apache.logging.log4j.core.impl.Log4jLogEvent(java.lang.String, org.apache.logging.log4j.Marker,
 *       java.lang.String, java.lang.StackTraceElement, org.apache.logging.log4j.Level,
 *       org.apache.logging.log4j.message.Message, java.lang.Throwable);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：四个构造器与 {@link LogEvent} 的**全部**已声明成员（见 {@code core/LogEvent}），
 * 都是纯数据：{@link #toImmutable()} 返回 {@code this}（本类不可变），
 * {@code isEndOfBatch}/{@code isIncludeLocation} 是可写标志（上游同样可写）。
 *
 * <p><b>没实现</b>：{@code newBuilder()}（要 {@code Log4jLogEvent$Builder} 一整族）、带
 * {@code List<config.Property>} 的构造器、{@code (String, Marker, String, StackTraceElement, Level, Message,
 * List<Property>, Throwable)} 与 {@code getInstant()}/{@code getThrownProxy()}/{@code getContextMap()} 一族——
 * 依赖的类型在语料里零引用。缺了就是 {@code NoSuchMethodError}，不返回假值。
 */
public class Log4jLogEvent implements LogEvent {

    private static final long serialVersionUID = 1L;

    private final String loggerFqcn;

    private final Marker marker;

    private final String loggerName;

    private final StackTraceElement source;

    private final Level level;

    private final Message message;

    private final Throwable thrown;

    private final long timeMillis;

    private final long nanoTime;

    private final String threadName;

    private final long threadId;

    private final int threadPriority;

    private boolean endOfBatch;

    private boolean includeLocation;

    public Log4jLogEvent() {
        this(null, null, null, null, null, null, null, System.currentTimeMillis(), System.nanoTime());
    }

    public Log4jLogEvent(long nanoTime) {
        this(null, null, null, null, null, null, null, System.currentTimeMillis(), nanoTime);
    }

    public Log4jLogEvent(String loggerFqcn, Marker marker, String loggerName, Level level, Message message,
            Throwable thrown) {
        this(loggerFqcn, marker, loggerName, null, level, message, thrown, System.currentTimeMillis(),
                System.nanoTime());
    }

    public Log4jLogEvent(String loggerFqcn, Marker marker, String loggerName, StackTraceElement source, Level level,
            Message message, Throwable thrown) {
        this(loggerFqcn, marker, loggerName, source, level, message, thrown, System.currentTimeMillis(),
                System.nanoTime());
    }

    private Log4jLogEvent(String loggerFqcn, Marker marker, String loggerName, StackTraceElement source, Level level,
            Message message, Throwable thrown, long timeMillis, long nanoTime) {
        Thread current = Thread.currentThread();
        this.loggerFqcn = loggerFqcn;
        this.marker = marker;
        this.loggerName = loggerName;
        this.source = source;
        this.level = level;
        this.message = message;
        this.thrown = thrown;
        this.timeMillis = timeMillis;
        this.nanoTime = nanoTime;
        this.threadName = current.getName();
        this.threadId = current.threadId();
        this.threadPriority = current.getPriority();
    }

    @Override
    public LogEvent toImmutable() {
        return this;
    }

    @Override
    public String getLoggerFqcn() {
        return loggerFqcn;
    }

    @Override
    public Level getLevel() {
        return level;
    }

    @Override
    public String getLoggerName() {
        return loggerName;
    }

    @Override
    public Marker getMarker() {
        return marker;
    }

    @Override
    public Message getMessage() {
        return message;
    }

    @Override
    public long getTimeMillis() {
        return timeMillis;
    }

    @Override
    public StackTraceElement getSource() {
        return source;
    }

    @Override
    public String getThreadName() {
        return threadName;
    }

    @Override
    public long getThreadId() {
        return threadId;
    }

    @Override
    public int getThreadPriority() {
        return threadPriority;
    }

    @Override
    public Throwable getThrown() {
        return thrown;
    }

    @Override
    public boolean isEndOfBatch() {
        return endOfBatch;
    }

    @Override
    public boolean isIncludeLocation() {
        return includeLocation;
    }

    @Override
    public void setEndOfBatch(boolean endOfBatch) {
        this.endOfBatch = endOfBatch;
    }

    @Override
    public void setIncludeLocation(boolean includeLocation) {
        this.includeLocation = includeLocation;
    }

    @Override
    public long getNanoTime() {
        return nanoTime;
    }

    /** 上游的 {@code toString()} 形状：{@code 名字 + 级别 + 消息}。 */
    @Override
    public String toString() {
        return "Log4jLogEvent[name=" + loggerName + ", level=" + level + ", message="
                + (message == null ? "null" : message.getFormattedMessage()) + "]";
    }
}
