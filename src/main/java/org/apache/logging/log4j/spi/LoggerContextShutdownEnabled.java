package org.apache.logging.log4j.spi;

import java.util.List;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContextShutdownEnabled}：
 * 上下文关停通知的登记处。
 *
 * <p>上游 {@code javap} 原文两个成员：{@code addShutdownListener(LoggerContextShutdownAware)} 与
 * {@code List<LoggerContextShutdownAware> getListeners()}。
 */
public interface LoggerContextShutdownEnabled {

    void addShutdownListener(LoggerContextShutdownAware listener);

    List<LoggerContextShutdownAware> getListeners();
}
