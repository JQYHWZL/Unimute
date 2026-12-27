/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.spi;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.message.MessageFactory;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContext}：一个「日志上下文」
 * （名字 + 一组 logger + 外部上下文对象 + 一组按名字挂的对象）。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.spi.LoggerContext {
 *   public static final org.apache.logging.log4j.spi.LoggerContext[] EMPTY_ARRAY;
 *   public abstract java.lang.Object getExternalContext();
 *   public default org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.Class&lt;?&gt;);
 *   public default org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.Class&lt;?&gt;,
 *       org.apache.logging.log4j.message.MessageFactory);
 *   public abstract org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.String);
 *   public abstract org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.String,
 *       org.apache.logging.log4j.message.MessageFactory);
 *   public default org.apache.logging.log4j.spi.LoggerRegistry&lt;? extends org.apache.logging.log4j.Logger&gt;
 *       getLoggerRegistry();
 *   public default java.lang.Object getObject(java.lang.String);
 *   public abstract boolean hasLogger(java.lang.String);
 *   public abstract boolean hasLogger(java.lang.String,
 *       java.lang.Class&lt;? extends org.apache.logging.log4j.message.MessageFactory&gt;);
 *   public abstract boolean hasLogger(java.lang.String,
 *       org.apache.logging.log4j.message.MessageFactory);
 *   public default java.lang.Object putObject(java.lang.String, java.lang.Object);
 *   public default java.lang.Object putObjectIfAbsent(java.lang.String, java.lang.Object);
 *   public default java.lang.Object removeObject(java.lang.String);
 *   public default boolean removeObject(java.lang.String, java.lang.Object);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上面十四条全部声明，两个 {@code getLogger(Class...)} 与五个「按名字挂对象」的方法按上游
 * default 体给出（{@code getObject}/{@code putObject}/{@code putObjectIfAbsent}/{@code removeObject}
 * 答 {@code null}、{@code removeObject(String, Object)} 答 {@code false}、{@code getLoggerRegistry()} 答
 * {@code null}——这是上游对「本上下文不支持外部对象表」的<b>正式答案</b>，不是我们偷懒；
 * 我们的实现方 {@code core.LoggerContext} 覆盖了这几条，给出<b>真的</b>表）。
 *
 * <p><b>没实现</b>：本接口没有缺成员；实现方缺的部分写在 {@code org.apache.logging.log4j.core.LoggerContext}
 * 的 javadoc 里（配置链 {@code getConfiguration()} 恒抛）。
 */
public interface LoggerContext {

    LoggerContext[] EMPTY_ARRAY = new LoggerContext[0];

    Object getExternalContext();

    /** 上游 default：按类名取日志器。 */
    default ExtendedLogger getLogger(Class<?> clazz) {
        return getLogger(clazz.getName());
    }

    /** 上游 default：按类名 + 消息工厂取日志器。 */
    default ExtendedLogger getLogger(Class<?> clazz, MessageFactory messageFactory) {
        return getLogger(clazz.getName(), messageFactory);
    }

    ExtendedLogger getLogger(String name);

    ExtendedLogger getLogger(String name, MessageFactory messageFactory);

    /**
     * 本上下文的日志器登记表。上游 default 答 {@code null}（表示本上下文不对外暴露登记表）。
     *
     * <p>返回类型是 {@code LoggerRegistry<? extends Logger>}——协变参数在 Java 里不能写成
     * {@code LoggerRegistry<ExtendedLogger>}，所以这里照上游用通配符。
     */
    default LoggerRegistry<? extends Logger> getLoggerRegistry() {
        return null;
    }

    /** 上游 default：本上下文不支持按名字挂对象时答 {@code null}。 */
    default Object getObject(String key) {
        return null;
    }

    boolean hasLogger(String name);

    boolean hasLogger(String name, Class<? extends MessageFactory> messageFactoryClass);

    boolean hasLogger(String name, MessageFactory messageFactory);

    /** 上游 default：不支持时答 {@code null}（没有旧值）。 */
    default Object putObject(String key, Object value) {
        return null;
    }

    /** 上游 default：不支持时答 {@code null}（没有旧值）。 */
    default Object putObjectIfAbsent(String key, Object value) {
        return null;
    }

    /** 上游 default：不支持时答 {@code null}（没有旧值）。 */
    default Object removeObject(String key) {
        return null;
    }

    /** 上游 default：不支持时答 {@code false}（没有摘到）。 */
    default boolean removeObject(String key, Object value) {
        return false;
    }
}
