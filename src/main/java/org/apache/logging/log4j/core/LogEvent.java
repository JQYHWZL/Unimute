package org.apache.logging.log4j.core;

import java.io.Serializable;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.message.Message;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.LogEvent}：一条已经展开的日志记录。
 *
 * <h2>语料里被调的是这四条</h2>
 *
 * <pre>
 * Interface org/apache/logging/log4j/core/LogEvent.getLoggerName()Ljava/lang/String;
 * Interface org/apache/logging/log4j/core/LogEvent.getMessage()Lorg/apache/logging/log4j/message/Message;
 * Interface org/apache/logging/log4j/core/LogEvent.getThreadName()Ljava/lang/String;
 * Interface org/apache/logging/log4j/core/LogEvent.getThrown()Ljava/lang/Throwable;
 * </pre>
 *
 * <p><b>实现了</b>：上面四条，加上同为「类型都在我们的面里」的 {@code getLevel}/{@code getMarker}/
 * {@code getTimeMillis}/{@code getNanoTime}/{@code getSource}/{@code getThreadId}/{@code getThreadPriority}/
 * {@code isEndOfBatch}/{@code setEndOfBatch}/{@code isIncludeLocation}/{@code setIncludeLocation}/
 * {@code getLoggerFqcn}/{@code toImmutable}。
 *
 * <p><b>没实现</b>（上游有、这里不声明，理由逐条）：
 * <ul>
 *   <li>{@code getContextMap()} / {@code getContextData()} / {@code getContextStack()}：要
 *       {@code util.ReadOnlyStringMap} 与 {@code ThreadContext$ContextStack}，语料零引用；</li>
 *   <li>{@code getInstant()}：要 {@code core.time.Instant}（log4j 自己的时间类型，不是 {@code java.time}）；</li>
 *   <li>{@code getThrownProxy()}：要 {@code impl.ThrowableProxy}。</li>
 * </ul>
 * 这三族都由 appender 在写出时消费，而本宿主不跑 log4j-core 的写出链（见
 * {@code org.apache.logging.log4j.core.Appender}），声明它们只会引出三层空壳。
 */
public interface LogEvent extends Serializable {

    LogEvent toImmutable();

    String getLoggerFqcn();

    Level getLevel();

    String getLoggerName();

    Marker getMarker();

    Message getMessage();

    long getTimeMillis();

    StackTraceElement getSource();

    String getThreadName();

    long getThreadId();

    int getThreadPriority();

    Throwable getThrown();

    boolean isEndOfBatch();

    boolean isIncludeLocation();

    void setEndOfBatch(boolean endOfBatch);

    void setIncludeLocation(boolean includeLocation);

    long getNanoTime();
}
