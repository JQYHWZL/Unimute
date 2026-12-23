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
public class LoggerContext extends org.apache.logging.log4j.core.AbstractLifeCycle
        implements org.apache.logging.log4j.spi.LoggerContext, java.lang.AutoCloseable,
        org.apache.logging.log4j.core.config.ConfigurationListener,
        org.apache.logging.log4j.spi.LoggerContextShutdownEnabled, org.apache.logging.log4j.spi.Terminable {

    public static final String PROPERTY_CONFIG = "config";

    /** 共享实例的持有者：上游按类加载器建/查上下文，我们只有一份日志后端，所以只答一个实例。 */
    private static final class Shared {

        private static final LoggerContext ACTIVE = new LoggerContext("unimute");

        private Shared() {
        }
    }

    private final String name;

    private final Map<String, Logger> loggers = new ConcurrentHashMap<>();

    /** 收到过的重配置通知次数（诊断用；见 {@link #onChange}）。 */
    private int reconfigurations;

    /** 上游: 外部上下文（构造参数原样保存）。 */
    private final Object externalContext;

    /** 上游: 关停通知的监听方（{@code LoggerContextShutdownEnabled}）。 */
    private final java.util.List<org.apache.logging.log4j.spi.LoggerContextShutdownAware> shutdownListeners =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public LoggerContext(String name) {
        this(name, null);
    }

    /**
     * 上游: {@code AutoCloseable#close} —— 关掉这个上下文。
     *
     * <p>上游的 close 走 {@code stop(timeout, unit)}；我们同步停完（{@link AbstractLifeCycle#stop()}），
     * 并逐个通知登记过的关停监听方。
     */
    @Override
    public void close() {
        stop();
    }

    /**
     * 上游: {@code ConfigurationListener#onChange} —— 配置变了，刷新自己的 logger 表。
     *
     * <p>我们的 logger 是按名缓存的薄壳，配置换了不需要重算任何东西（表里那些实例仍然有效），
     * 所以这里只记录「收到过一次重配置」（不改变任何可见状态）。上游在这一步会重建 logger 的父链。
     */
    @Override
    public void onChange(org.apache.logging.log4j.core.config.Reconfigurable reconfigurable,
            org.apache.logging.log4j.core.config.Configuration configuration) {
        this.reconfigurations++;
    }

    /** 诊断入口：收到过几次重配置通知。 */
    public int reconfigurations() {
        return this.reconfigurations;
    }

    @Override
    public void addShutdownListener(org.apache.logging.log4j.spi.LoggerContextShutdownAware listener) {
        this.shutdownListeners.add(java.util.Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public java.util.List<org.apache.logging.log4j.spi.LoggerContextShutdownAware> getListeners() {
        return java.util.List.copyOf(this.shutdownListeners);
    }

    /** 上游: {@code Terminable#terminate} —— 终止这个上下文（同 close）。 */
    @Override
    public void terminate() {
        close();
    }

    @Override
    public void stop() {
        super.stop();
        for (org.apache.logging.log4j.spi.LoggerContextShutdownAware listener : this.shutdownListeners) {
            listener.contextStopped(this);
        }
    }

    public LoggerContext(String name, Object externalContext) {
        this.name = name == null ? "" : name;
        this.externalContext = externalContext;
    }

    /** 上游第 3 个构造器：带配置定位串。我们不做配置加载，委托给 2 参构造器。 */
    public LoggerContext(String name, Object externalContext, String configLocation) {
        this(name, externalContext);
    }

    /** 上游第 4 个构造器：带配置定位 URI。同上。 */
    public LoggerContext(String name, Object externalContext, java.net.URI configLocn) {
        this(name, externalContext);
    }

    /** 上游: {@code LoggerContext#getExternalContext} —— 外部上下文（我们没有，构造时给了什么就是什么）。 */
    @Override
    public Object getExternalContext() {
        return this.externalContext;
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
    // region generated by tools/shim-gen from org.apache.logging.log4j:log4j-core:2.19.0 sha256=b4a1796fab7bfc36df015c1b4052459147997e8d215a7199d71d05f9e747e4f4；不要手改，改请改生成器
    public void addFilter(org.apache.logging.log4j.core.Filter a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#addFilter(Lorg/apache/logging/log4j/core/Filter;)V");
    }
    public java.net.URI getConfigLocation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#getConfigLocation()Ljava/net/URI;");
    }
    public org.apache.logging.log4j.spi.LoggerRegistry getLoggerRegistry() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#getLoggerRegistry()Lorg/apache/logging/log4j/spi/LoggerRegistry;");
    }
    public java.util.Collection getLoggers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#getLoggers()Ljava/util/Collection;");
    }
    public java.lang.Object getObject(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#getObject(Ljava/lang/String;)Ljava/lang/Object;");
    }
    public boolean hasLogger(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#hasLogger(Ljava/lang/String;)Z");
    }
    public boolean hasLogger(java.lang.String a0, java.lang.Class a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#hasLogger(Ljava/lang/String;Ljava/lang/Class;)Z");
    }
    public boolean hasLogger(java.lang.String a0, org.apache.logging.log4j.message.MessageFactory a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#hasLogger(Ljava/lang/String;Lorg/apache/logging/log4j/message/MessageFactory;)Z");
    }
    protected org.apache.logging.log4j.core.Logger newInstance(org.apache.logging.log4j.core.LoggerContext a0, java.lang.String a1, org.apache.logging.log4j.message.MessageFactory a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#newInstance(Lorg/apache/logging/log4j/core/LoggerContext;Ljava/lang/String;Lorg/apache/logging/log4j/message/MessageFactory;)Lorg/apache/logging/log4j/core/Logger;");
    }
    public java.lang.Object putObject(java.lang.String a0, java.lang.Object a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#putObject(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;");
    }
    public java.lang.Object putObjectIfAbsent(java.lang.String a0, java.lang.Object a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#putObjectIfAbsent(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;");
    }
    public void reconfigure() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#reconfigure()V");
    }
    public void removeFilter(org.apache.logging.log4j.core.Filter a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#removeFilter(Lorg/apache/logging/log4j/core/Filter;)V");
    }
    public java.lang.Object removeObject(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#removeObject(Ljava/lang/String;)Ljava/lang/Object;");
    }
    public boolean removeObject(java.lang.String a0, java.lang.Object a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#removeObject(Ljava/lang/String;Ljava/lang/Object;)Z");
    }
    public void removePropertyChangeListener(java.beans.PropertyChangeListener a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#removePropertyChangeListener(Ljava/beans/PropertyChangeListener;)V");
    }
    public org.apache.logging.log4j.core.config.Configuration setConfiguration(org.apache.logging.log4j.core.config.Configuration a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#setConfiguration(Lorg/apache/logging/log4j/core/config/Configuration;)Lorg/apache/logging/log4j/core/config/Configuration;");
    }
    public void setName(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#setName(Ljava/lang/String;)V");
    }
    public void updateLoggers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.core.LoggerContext#updateLoggers()V");
    }
    // endregion generated by tools/shim-gen
}
