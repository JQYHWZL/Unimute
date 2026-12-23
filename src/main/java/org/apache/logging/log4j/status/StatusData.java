package org.apache.logging.log4j.status;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.message.Message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.status.StatusData}：一条「状态事件」
 * （发生在日志系统可用之前的消息、它的级别、调用点、线程与异常）。
 *
 * <h2>为什么这一版是手写而不是生成</h2>
 *
 * <p>它是个数据载体，语义就是「存五个字段、按上游格式拼一行」；生成器会给它一个抛异常的构造器，
 * 而 {@code StatusLogger} 每写一行状态都要造一个实例——那等于状态日志整个不可用。手写的成本比桩还低。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public class StatusData implements Serializable {
 *   public StatusData(StackTraceElement, Level, Message, Throwable, String);
 *   public long getTimestamp();  public StackTraceElement getStackTraceElement();  public Level getLevel();
 *   public Message getMessage();  public String getThreadName();  public Throwable getThrowable();
 *   public String getFormattedStatus();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上面全部成员。{@code getFormattedStatus()} 按上游形态回答：
 * {@code <时间戳> <级别> <消息>（调用点）}，异常存在时附一行类型与消息。
 *
 * <p><b>没实现</b>：无。
 */
public class StatusData implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    private final long timestamp;

    private final StackTraceElement caller;

    private final Level level;

    private final Message msg;

    private final String threadName;

    private final Throwable throwable;

    public StatusData(StackTraceElement caller, Level level, Message msg, Throwable throwable, String threadName) {
        this.timestamp = System.currentTimeMillis();
        this.caller = caller;
        this.level = level;
        this.msg = msg;
        this.throwable = throwable;
        this.threadName = threadName;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public StackTraceElement getStackTraceElement() {
        return caller;
    }

    public Level getLevel() {
        return level;
    }

    public Message getMessage() {
        return msg;
    }

    public String getThreadName() {
        return threadName;
    }

    public Throwable getThrowable() {
        return throwable;
    }

    /** 上游形态：{@code <毫秒时间戳> <级别> <消息> [<调用点>]}，有异常再附一段。 */
    public String getFormattedStatus() {
        StringBuilder text = new StringBuilder();
        text.append(timestamp).append(' ').append(level == null ? "?" : level.name()).append(' ');
        text.append(msg == null ? "" : msg.getFormattedMessage());
        if (caller != null) {
            text.append(" [").append(caller).append(']');
        }
        if (throwable != null) {
            text.append(' ').append(throwable.getClass().getName());
            if (throwable.getMessage() != null) {
                text.append(": ").append(throwable.getMessage());
            }
        }
        return text.toString();
    }
}
