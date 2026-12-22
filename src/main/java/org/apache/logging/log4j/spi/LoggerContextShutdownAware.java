package org.apache.logging.log4j.spi;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContextShutdownAware}：
 * 「上下文关停时通知我一声」的监听方。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void contextStopped(LoggerContext)}。
 */
public interface LoggerContextShutdownAware {

    void contextStopped(LoggerContext context);
}
