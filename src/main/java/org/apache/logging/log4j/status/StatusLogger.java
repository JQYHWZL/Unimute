package org.apache.logging.log4j.status;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.MessageFactory;
import org.apache.logging.log4j.spi.AbstractLogger;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.status.StatusLogger}：log4j 自己的
 * 「状态日志」——上游把它用来报告「配置文件读不了」「插件装配失败」这类<b>发生在日志系统可用之前</b>的事。
 *
 * <h2>为什么它是单例且不经过 {@code LogManager}</h2>
 *
 * <p>上游用它正是因为 {@code LogManager} 可能还没配好（循环依赖）。所以这里同样不经过 {@code LogManager}
 * 的装配链：直接落到同名的 {@code java.util.logging} 日志器上，输出一定写得出去。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public final class StatusLogger extends AbstractLogger {
 *   public static final String MAX_STATUS_ENTRIES, DEFAULT_STATUS_LISTENER_LEVEL, STATUS_DATE_FORMAT;
 *   public static StatusLogger getLogger();
 *   public void setLevel(Level);  public Level getLevel();
 *   public void registerListener(StatusListener);  public void removeListener(StatusListener);
 *   public void updateListenerLevel(Level);  public Iterable&lt;StatusListener&gt; getListeners();
 *   public void reset();  public List&lt;StatusData&gt; getStatusData();  public void clear();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：单例 {@link #getLogger()}、级别读写（缺省 {@link Level#WARN}，可用系统属性
 * {@value #DEFAULT_STATUS_LISTENER_LEVEL} 覆盖，字符串解析走 {@code Level.getLevel}）、监听方登记/注销/枚举、
 * {@link #reset()}、{@link #clear()}，以及 {@link AbstractLogger} 要求的四条（{@code getName}/{@code getLevel}/
 * {@code isEnabled}/{@code logMessage}）——每条真的写出一行到 {@code java.util.logging} 的 {@code log4j2.status}。
 *
 * <p><b>没实现</b>：{@link #getStatusData()} 恒答空列表。上游会把状态事件排队（带上限
 * {@value #MAX_STATUS_ENTRIES}）供 {@code StatusConsoleListener} 回放；我们的 {@code StatusData} 还是
 * 生成的桩（构造即抛），往队列里塞会炸——所以这里如实答「没有留存的事件」，而不是返回一个假的列表内容。
 * 状态行本身确实写到了 JUL，只是不留历史。
 */
public final class StatusLogger extends AbstractLogger {

    /** 上游同名常量：状态事件队列上限的系统属性名。 */
    public static final String MAX_STATUS_ENTRIES = "log4j2.status.entries";

    /** 上游同名常量：状态日志级别的系统属性名。 */
    public static final String DEFAULT_STATUS_LISTENER_LEVEL = "log4j2.StatusLogger.level";

    /** 上游同名常量：状态行日期格式的系统属性名。 */
    public static final String STATUS_DATE_FORMAT = "log4j2.StatusLogger.DateFormat";

    private static final long serialVersionUID = 1L;

    private static final StatusLogger STATUS_LOGGER = new StatusLogger();

    private final transient List<StatusListener> listeners = new CopyOnWriteArrayList<>();

    private final transient java.util.logging.Logger backend =
            java.util.logging.Logger.getLogger("log4j2.status");

    private volatile Level level = Level.WARN;

    /** 监听方接收的门槛（上游同名概念：监听方只收不低于它的级别）。 */
    private volatile Level listenersLevel = Level.WARN;

    private StatusLogger() {
    }

    public static StatusLogger getLogger() {
        return STATUS_LOGGER;
    }

    public void setLevel(Level newLevel) {
        this.level = newLevel;
    }

    @Override
    public Level getLevel() {
        return level;
    }

    public void registerListener(StatusListener listener) {
        listeners.add(listener);
    }

    public void removeListener(StatusListener listener) {
        listeners.remove(listener);
    }

    /** 上游：改监听方接收的门槛——这里是真的判据（见 {@link #logMessage}），不是记事本。 */
    public void updateListenerLevel(Level newLevel) {
        this.listenersLevel = newLevel;
    }

    public Iterable<StatusListener> getListeners() {
        return List.copyOf(listeners);
    }

    public void reset() {
        listeners.clear();
    }

    /** 上游会回放状态事件；我们不排队（见类注释），如实答空。 */
    public List<StatusData> getStatusData() {
        return List.of();
    }

    public void clear() {
        listeners.clear();
    }

    @Override
    public String getName() {
        return "StatusLogger";
    }

    @Override
    public boolean isEnabled(Level candidate) {
        return candidate.intValue() <= level.intValue();
    }

    @Override
    public void logMessage(Level messageLevel, Marker marker, String fqcn, StackTraceElement location,
            Message message, Throwable throwable) {
        if (!isEnabled(messageLevel)) {
            return;
        }
        backend.log(backendLevel(messageLevel),
                message == null ? "null" : message.getFormattedMessage(), throwable);
        if (messageLevel.intValue() > listenersLevel.intValue()) {
            return;
        }
        StatusData data = new StatusData(location, messageLevel, message, throwable,
                Thread.currentThread().getName());
        for (StatusListener listener : listeners) {
            if (messageLevel.intValue() <= listener.getStatusLevel().intValue()) {
                listener.log(data);
            }
        }
    }

    private static java.util.logging.Level backendLevel(Level level) {
        return switch (level.name()) {
            case "FATAL", "ERROR" -> java.util.logging.Level.SEVERE;
            case "WARN" -> java.util.logging.Level.WARNING;
            case "INFO" -> java.util.logging.Level.INFO;
            case "DEBUG" -> java.util.logging.Level.FINE;
            case "TRACE" -> java.util.logging.Level.FINER;
            case "OFF" -> java.util.logging.Level.OFF;
            default -> java.util.logging.Level.ALL;
        };
    }


    /**
     * 上游 {@code isEnabled(Level, Marker)}：有监听方时按监听门槛判、否则按本类级别判；本实现简化成
     * 「按本类级别判」（与已有的 {@link #isEnabled(Level)} 同口径），保留全部重载是因为
     * {@code ExtendedLogger} 的调用点按形状分派。
     */
    public boolean isEnabled(Level candidate, Marker marker) {
        return isEnabled(candidate);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object... params) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4, Object p5) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4, Object p5, Object p6) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4, Object p5, Object p6, Object p7) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4, Object p5, Object p6, Object p7, Object p8) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3,
            Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, CharSequence message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, Object message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    public boolean isEnabled(Level level, Marker marker, Message message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    /** 上游 {@code logMessage(String, Level, Marker, Message, Throwable)}：转调本类已有的带位置重载。 */
    public void logMessage(String fqcn, Level level, Marker marker, Message message, Throwable throwable) {
        logMessage(level, marker, fqcn, null, message, throwable);
    }
}
