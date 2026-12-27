package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.Configuration}：
 * 一次「配置」的只读视图（名字 + logger 配置 + appender 表 + 过滤器）。
 *
 * <h2>为什么只声明一个成员</h2>
 *
 * <p>上游这个接口有四十余条方法，参数与返回值横跨 {@code config.LoggerConfig}、{@code core.Appender}、
 * {@code core.filter.Filterable}、{@code config.Node}、{@code config.ConfigurationScheduler} 等
 * 一整个配置子树。语料里对它的引用是**类型引用**（{@code LoggerContext#getConfiguration()} 的返回类型），
 * 没有任何成员调用。
 *
 * <p>按「先量引用面、按窄面实现」的口径，这里只声明 {@link #getName()}——它是这个类型的定义性方法，
 * 且不需要任何别的类型。其余成员缺席：**调用方拿到的是 {@code NoSuchMethodError}，不是「配置读出来是空的」**
 * （后者会让模组以为配置真的没有内容）。
 *
 * <p>对齐：{@code public interface Configuration extends Filterable { String getName(); ... }}（2.19.0）。
 * 没实现 {@code extends Filterable}（要 {@code core.filter.Filterable} 一族，语料零引用）。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Configuration extends org.apache.logging.log4j.core.filter.Filterable {

    String CONTEXT_PROPERTIES = "ContextProperties";

    String getName();

    // ---- 上游 2.19.0 的其余成员面（按 javap -p 的描述符逐条补齐；实现由具体配置类给） ----

    void addAppender(org.apache.logging.log4j.core.Appender appender);

    void addComponent(String key, Object value);

    void addListener(ConfigurationListener listener);

    void addLogger(String name, LoggerConfig loggerConfig);

    void addLoggerAppender(org.apache.logging.log4j.core.Logger logger, org.apache.logging.log4j.core.Appender appender);

    void addLoggerFilter(org.apache.logging.log4j.core.Logger logger, org.apache.logging.log4j.core.Filter filter);

    void createConfiguration(Node node, org.apache.logging.log4j.core.LogEvent event);

    org.apache.logging.log4j.core.net.Advertiser getAdvertiser();

    org.apache.logging.log4j.core.Appender getAppender(String name);

    java.util.Map<String, org.apache.logging.log4j.core.Appender> getAppenders();

    org.apache.logging.log4j.core.async.AsyncLoggerConfigDelegate getAsyncLoggerConfigDelegate();

    org.apache.logging.log4j.core.async.AsyncWaitStrategyFactory getAsyncWaitStrategyFactory();

    Object getComponent(String key);

    ConfigurationSource getConfigurationSource();

    org.apache.logging.log4j.core.lookup.StrSubstitutor getConfigurationStrSubstitutor();

    java.util.List getCustomLevels();

    LoggerConfig getLoggerConfig(String name);

    org.apache.logging.log4j.core.LoggerContext getLoggerContext();

    java.util.Map<String, LoggerConfig> getLoggers();


    org.apache.logging.log4j.core.util.NanoClock getNanoClock();

    java.util.List<String> getPluginPackages();

    java.util.Map<String, String> getProperties();

    ReliabilityStrategy getReliabilityStrategy(LoggerConfig loggerConfig);

    LoggerConfig getRootLogger();

    ConfigurationScheduler getScheduler();

    org.apache.logging.log4j.core.script.ScriptManager getScriptManager();

    long getShutdownTimeoutMillis();

    org.apache.logging.log4j.core.lookup.StrSubstitutor getStrSubstitutor();

    org.apache.logging.log4j.core.util.WatchManager getWatchManager();

    boolean isShutdownHookEnabled();

    void removeListener(ConfigurationListener listener);

    void removeLogger(String name);

    void setAdvertiser(org.apache.logging.log4j.core.net.Advertiser advertiser);

    void setLoggerAdditive(org.apache.logging.log4j.core.Logger logger, boolean additive);

    void setNanoClock(org.apache.logging.log4j.core.util.NanoClock nanoClock);
}
