package org.apache.logging.log4j.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.LoggerContext}：log4j-core 的上下文
 * （配置 + logger 表）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.LoggerContext extends org.apache.logging.log4j.core.AbstractLifeCycle
 *     implements org.apache.logging.log4j.spi.LoggerContext, java.lang.AutoCloseable, ... {
 *   public org.apache.logging.log4j.core.LoggerContext(java.lang.String);
 *   public java.lang.String getName();
 *   public org.apache.logging.log4j.core.Logger getRootLogger();
 *   public org.apache.logging.log4j.core.Logger getLogger(java.lang.String);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器、{@link #getName()}、{@link #getLogger(String)}、
 * {@link #getRootLogger()}（名字按上游缺省 {@code ""}），以及 {@link #getConfiguration()} 的**声明**。
 *
 * <p>实现是真的：同一个名字**拿回同一个** logger（上游的 logger 表就是「同名同实例」），
 * 不是每次造一个新的——后者会让模组的 {@code logger == otherLogger} 判断失效。
 *
 * <p><b>没实现</b>：{@code AbstractLifeCycle} 与它带来的 {@code start/stop/getState}、
 * {@code getLoggerRegistry()}、{@code setConfiguration(...)} 与 {@code config.Configuration} 的装配。
 * 本宿主没有 log4j-core 配置链（见 {@code core/impl/Log4jContextFactory}），所以
 * {@link #getConfiguration()} **抛 {@link UnsupportedOperationException}** 而不是返回 null——
 * 返回 null 会被调用方当成「配置还没加载，去加载一次」，走进同一个死胡同却没有线索。
 */
public class LoggerContext {

    public static final String PROPERTY_CONFIG = "config";

    /** 共享实例的持有者：上游按类加载器建/查上下文，我们只有一份日志后端，所以只答一个实例。 */
    private static final class Shared {

        private static final LoggerContext ACTIVE = new LoggerContext("unimute");

        private Shared() {
        }
    }

    private final String name;

    private final Map<String, Logger> loggers = new ConcurrentHashMap<>();

    public LoggerContext(String name) {
        this(name, null);
    }

    public LoggerContext(String name, Object externalContext) {
        this.name = name == null ? "" : name;
    }

    /**
     * 当前上下文（上游 {@code LoggerContext#getContext()} 同签名）。
     *
     * <p>上游按类加载器建/查，并在没有时**初始化一个**；我们的日志后端只有一份
     * （{@code java.util.logging} 的全局表），所以这里恒定答同一个实例——这比「每次造一个新的」忠实：
     * 上游的语义是「当前上下文」，不是「一个新的上下文」。
     *
     * <p>拿到的上下文可以真的用：{@link #getLogger(String)} 同名同实例，{@link #getRootLogger()} 是根，
     * 它们的 {@code name()} 与 JUL 那边同名。{@link #getConfiguration()} 仍然恒抛（见类注释）。
     */
    public static LoggerContext getContext() {
        return Shared.ACTIVE;
    }

    public String getName() {
        return name;
    }

    public Logger getLogger(String loggerName) {
        String key = loggerName == null ? "" : loggerName;
        return loggers.computeIfAbsent(key, name -> new Logger(this, name, null));
    }

    /** 上游的根 logger 名字是空串。 */
    public Logger getRootLogger() {
        return getLogger("");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主没有 log4j-core 的配置对象（见类注释）
     */
    public org.apache.logging.log4j.core.config.Configuration getConfiguration() {
        throw new UnsupportedOperationException(
                "org.apache.logging.log4j.core.LoggerContext: 本宿主没有 log4j-core 配置链，getConfiguration() 不可用；"
                        + "logger 表本身可用（同一个名字拿回同一个实例）");
    }
}
