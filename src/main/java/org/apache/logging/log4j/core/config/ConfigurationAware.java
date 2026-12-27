package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.ConfigurationAware}：
 * 「知道自己在哪份配置里」的组件。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void setConfiguration(Configuration)}。
 * {@code StrSubstitutor} 一族靠它拿到配置里的属性表。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface ConfigurationAware {

    void setConfiguration(Configuration configuration);
}
