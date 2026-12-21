package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.ConfigurationListener}：
 * 配置变了要通知的一方（{@code LoggerContext} 实现它，重配置后刷新自己的 logger 表）。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void onChange(Reconfigurable, Configuration)}。
 */
public interface ConfigurationListener {

    void onChange(Reconfigurable reconfigurable, Configuration configuration);
}
