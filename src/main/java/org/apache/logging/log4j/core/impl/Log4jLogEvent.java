/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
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
    // region generated by tools/shim-gen from org.apache.logging.log4j:log4j-core:2.19.0 sha256=b4a1796fab7bfc36df015c1b4052459147997e8d215a7199d71d05f9e747e4f4；不要手改，改请改生成器
    public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder asBuilder() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#asBuilder()Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
    }
    public static boolean canDeserialize(java.io.Serializable a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#canDeserialize(Ljava/io/Serializable;)Z");
    }
    public static org.apache.logging.log4j.core.impl.Log4jLogEvent createEvent(java.lang.String a0, org.apache.logging.log4j.Marker a1, java.lang.String a2, org.apache.logging.log4j.Level a3, org.apache.logging.log4j.message.Message a4, java.lang.Throwable a5, org.apache.logging.log4j.core.impl.ThrowableProxy a6, java.util.Map a7, org.apache.logging.log4j.ThreadContext.ContextStack a8, java.lang.String a9, java.lang.StackTraceElement a10, long a11) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#createEvent(Ljava/lang/String;Lorg/apache/logging/log4j/Marker;Ljava/lang/String;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/message/Message;Ljava/lang/Throwable;Lorg/apache/logging/log4j/core/impl/ThrowableProxy;Ljava/util/Map;Lorg/apache/logging/log4j/ThreadContext$ContextStack;Ljava/lang/String;Ljava/lang/StackTraceElement;J)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent;");
    }
    public org.apache.logging.log4j.util.ReadOnlyStringMap getContextData() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getContextData()Lorg/apache/logging/log4j/util/ReadOnlyStringMap;");
    }
    public java.util.Map getContextMap() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getContextMap()Ljava/util/Map;");
    }
    public org.apache.logging.log4j.ThreadContext.ContextStack getContextStack() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getContextStack()Lorg/apache/logging/log4j/ThreadContext$ContextStack;");
    }
    public org.apache.logging.log4j.core.time.Instant getInstant() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getInstant()Lorg/apache/logging/log4j/core/time/Instant;");
    }
    public static org.apache.logging.log4j.core.util.NanoClock getNanoClock() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getNanoClock()Lorg/apache/logging/log4j/core/util/NanoClock;");
    }
    public org.apache.logging.log4j.core.impl.ThrowableProxy getThrownProxy() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#getThrownProxy()Lorg/apache/logging/log4j/core/impl/ThrowableProxy;");
    }
    protected java.lang.Object writeReplace() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#writeReplace()Ljava/lang/Object;");
    }
    public Log4jLogEvent(java.lang.String a0, org.apache.logging.log4j.Marker a1, java.lang.String a2, java.lang.StackTraceElement a3, org.apache.logging.log4j.Level a4, org.apache.logging.log4j.message.Message a5, java.util.List a6, java.lang.Throwable a7) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#<init>(Ljava/lang/String;Lorg/apache/logging/log4j/Marker;Ljava/lang/String;Ljava/lang/StackTraceElement;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/message/Message;Ljava/util/List;Ljava/lang/Throwable;)V");
    }
    public Log4jLogEvent(java.lang.String a0, org.apache.logging.log4j.Marker a1, java.lang.String a2, org.apache.logging.log4j.Level a3, org.apache.logging.log4j.message.Message a4, java.lang.Throwable a5, java.util.Map a6, org.apache.logging.log4j.ThreadContext.ContextStack a7, java.lang.String a8, java.lang.StackTraceElement a9, long a10) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent#<init>(Ljava/lang/String;Lorg/apache/logging/log4j/Marker;Ljava/lang/String;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/message/Message;Ljava/lang/Throwable;Ljava/util/Map;Lorg/apache/logging/log4j/ThreadContext$ContextStack;Ljava/lang/String;Ljava/lang/StackTraceElement;J)V");
    }
    public static class Builder implements org.apache.logging.log4j.core.util.Builder {
        public java.lang.Object build() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#build()Ljava/lang/Object;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setContextData(org.apache.logging.log4j.util.StringMap a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setContextData(Lorg/apache/logging/log4j/util/StringMap;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setContextMap(java.util.Map a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setContextMap(Ljava/util/Map;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setContextStack(org.apache.logging.log4j.ThreadContext.ContextStack a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setContextStack(Lorg/apache/logging/log4j/ThreadContext$ContextStack;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setInstant(org.apache.logging.log4j.core.time.Instant a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setInstant(Lorg/apache/logging/log4j/core/time/Instant;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setLevel(org.apache.logging.log4j.Level a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setLevel(Lorg/apache/logging/log4j/Level;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setLoggerFqcn(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setLoggerFqcn(Ljava/lang/String;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setLoggerName(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setLoggerName(Ljava/lang/String;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setMarker(org.apache.logging.log4j.Marker a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setMarker(Lorg/apache/logging/log4j/Marker;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setMessage(org.apache.logging.log4j.message.Message a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setMessage(Lorg/apache/logging/log4j/message/Message;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setNanoTime(long a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setNanoTime(J)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setSource(java.lang.StackTraceElement a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setSource(Ljava/lang/StackTraceElement;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setThreadId(long a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setThreadId(J)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setThreadName(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setThreadName(Ljava/lang/String;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setThreadPriority(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setThreadPriority(I)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setThrown(java.lang.Throwable a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setThrown(Ljava/lang/Throwable;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder setThrownProxy(org.apache.logging.log4j.core.impl.ThrowableProxy a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#setThrownProxy(Lorg/apache/logging/log4j/core/impl/ThrowableProxy;)Lorg/apache/logging/log4j/core/impl/Log4jLogEvent$Builder;");
        }
        public Builder() {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#<init>()V");
        }
        public Builder(org.apache.logging.log4j.core.LogEvent a0) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.Builder#<init>(Lorg/apache/logging/log4j/core/LogEvent;)V");
        }
    }
    public static class LogEventProxy implements java.io.Serializable {
        protected java.lang.Object readResolve() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.LogEventProxy#readResolve()Ljava/lang/Object;");
        }
        public LogEventProxy(org.apache.logging.log4j.core.LogEvent a0, boolean a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.LogEventProxy#<init>(Lorg/apache/logging/log4j/core/LogEvent;Z)V");
        }
        public LogEventProxy(org.apache.logging.log4j.core.impl.Log4jLogEvent a0, boolean a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.impl.Log4jLogEvent.LogEventProxy#<init>(Lorg/apache/logging/log4j/core/impl/Log4jLogEvent;Z)V");
        }
    }
    // endregion generated by tools/shim-gen
}
