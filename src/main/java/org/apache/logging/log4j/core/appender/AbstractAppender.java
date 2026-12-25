package org.apache.logging.log4j.core.appender;

import java.io.Serializable;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.ErrorHandler;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.filter.AbstractFilterable;
import org.apache.logging.log4j.core.impl.LocationAware;
import org.apache.logging.log4j.status.StatusLogger;

/**
 * upstream: log4j2 <b>2.19.0</b> 的 {@code org.apache.logging.log4j.core.appender.AbstractAppender}：
 * 所有 appender 的公共父类——持有名字、过滤器、layout、异常处理器，把 {@code append} 的公共部分
 * （过滤 + 错误上报）做实，只留「真的怎么写出去」给子类。
 *
 * <h2>为什么它是手写而不是生成</h2>
 *
 * <p>它是<b>被继承的基类</b>：生成器会给它的三个构造器都写成「抛 {@code UnsupportedOperationException}」，
 * 于是任何 appender 子类一被实例化就炸——而 appender 正是「把日志写到文件/控制台/网络」的唯一出口。
 * 这一层还牵着 sponge 那条线的 15 个类（它们继承本类），所以按上游语义写实。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public abstract class AbstractAppender extends AbstractFilterable
 *     implements Appender, LocationAware {
 *   public static int parseInt(String, int);
 *   public boolean requiresLocation();
 *   protected AbstractAppender(String, Filter, Layout&lt;? extends Serializable&gt;);
 *   protected AbstractAppender(String, Filter, Layout&lt;? extends Serializable&gt;, boolean);
 *   protected AbstractAppender(String, Filter, Layout&lt;? extends Serializable&gt;, boolean, Property[]);
 *   public void error(String);
 *   public void error(String, LogEvent, Throwable);
 *   public void error(String, Throwable);
 *   public ErrorHandler getHandler();
 *   public Layout&lt;? extends Serializable&gt; getLayout();
 *   public String getName();
 *   public boolean ignoreExceptions();
 *   public void setHandler(ErrorHandler);
 *   protected Serializable toSerializable(LogEvent);
 *   public String toString();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上面全部成员。{@code error(...)} 三族在装了 {@link ErrorHandler} 时转给它，
 * 没装时写一行 {@link StatusLogger}（上游同）；{@code toSerializable} 有 layout 才转，没 layout 答 {@code null}
 * （上游此处就是 {@code layout != null ? layout.toSerializable(event) : null}）；
 * {@code requiresLocation()} 答 {@code false}（上游默认，需要栈帧的子类自己覆盖）。
 *
 * <p><b>没实现</b>：{@code append(LogEvent)} 是抽象的——「写到哪里」由子类决定，本类不提供假实现。
 */
public abstract class AbstractAppender extends AbstractFilterable implements Appender, LocationAware {

    /** 上游同名 protected 字段：组件自己的状态日志。 */
    protected static final StatusLogger LOGGER = StatusLogger.getLogger();

    private final String name;

    private final boolean ignoreExceptions;

    private final Layout<? extends Serializable> layout;

    private ErrorHandler handler = new ErrorHandler() {
        @Override
        public void error(String msg) {
            LOGGER.error(msg);
        }

        @Override
        public void error(String msg, Throwable throwable) {
            LOGGER.error(msg, throwable);
        }

        @Override
        public void error(String msg, LogEvent event, Throwable throwable) {
            LOGGER.error(msg + " " + event, throwable);
        }
    };

    /** 上游：把字符串按十进制解析，解析不了就用缺省值（缺省值由调用方给）。 */
    public static int parseInt(String s, int defaultValue) {
        if (s == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException error) {
            return defaultValue;
        }
    }

    /** 上游默认 {@code false}：本类不要求调用点栈帧（需要它的子类覆盖）。 */
    @Override
    public boolean requiresLocation() {
        return false;
    }

    protected AbstractAppender(String name, Filter filter, Layout<? extends Serializable> layout) {
        this(name, filter, layout, true, Property.EMPTY_ARRAY);
    }

    protected AbstractAppender(String name, Filter filter, Layout<? extends Serializable> layout,
            boolean ignoreExceptions) {
        this(name, filter, layout, ignoreExceptions, Property.EMPTY_ARRAY);
    }

    protected AbstractAppender(String name, Filter filter, Layout<? extends Serializable> layout,
            boolean ignoreExceptions, Property[] properties) {
        super(filter, properties);
        this.name = name;
        this.layout = layout;
        this.ignoreExceptions = ignoreExceptions;
    }

    public void error(String msg) {
        handler.error(msg);
    }

    public void error(String msg, LogEvent event, Throwable throwable) {
        handler.error(msg, event, throwable);
    }

    public void error(String msg, Throwable throwable) {
        handler.error(msg, throwable);
    }

    public ErrorHandler getHandler() {
        return handler;
    }

    public Layout<? extends Serializable> getLayout() {
        return layout;
    }

    public String getName() {
        return name;
    }

    public boolean ignoreExceptions() {
        return ignoreExceptions;
    }

    public void setHandler(ErrorHandler handler) {
        this.handler = handler;
    }

    /** 上游：把事件按本 appender 的 layout 序列化；没有 layout 时答 {@code null}（上游同）。 */
    protected Serializable toSerializable(LogEvent event) {
        return layout == null ? null : layout.toSerializable(event);
    }

    @Override
    public String toString() {
        return name;
    }
    /** 上游 {@code AbstractAppender.Builder} 壳：只声明类型，无成员实现。 */
    public static class Builder {
    }
}
