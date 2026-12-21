package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.Reconfigurable}：
 * 「能被重新配置」的组件（{@code Logger} 一族实现它）。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code Configuration reconfigure()}。
 */
public interface Reconfigurable {

    Configuration reconfigure();
}
