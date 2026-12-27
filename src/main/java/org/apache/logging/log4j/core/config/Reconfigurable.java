package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.Reconfigurable}：
 * 「能被重新配置」的组件（{@code Logger} 一族实现它）。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code Configuration reconfigure()}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Reconfigurable {

    Configuration reconfigure();
}
