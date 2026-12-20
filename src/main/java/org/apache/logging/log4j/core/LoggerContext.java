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

    private final String name;

    private final Map<String, Logger> loggers = new ConcurrentHashMap<>();

    public LoggerContext(String name) {
        this(name, null);
    }

    public LoggerContext(String name, Object externalContext) {
        this.name = name == null ? "" : name;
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
