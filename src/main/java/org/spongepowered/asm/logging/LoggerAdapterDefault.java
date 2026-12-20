package org.spongepowered.asm.logging;

import org.apache.logging.log4j.Logger;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.logging.LoggerAdapterDefault}：
 * 把 Mixin 的 {@link ILogger} 接到一个 log4j logger 上。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.spongepowered.asm.logging.LoggerAdapterDefault implements org.spongepowered.asm.logging.ILogger {
 *   public org.spongepowered.asm.logging.LoggerAdapterDefault(org.apache.logging.log4j.Logger);
 *   public java.lang.String getId();
 *   public java.lang.String getType();
 *   public void error(java.lang.String, java.lang.Object...);
 *   ...
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员，语义按上游——消息直接转给底层 log4j logger，
 * {@code {}} 占位符由 log4j 自己格式化（我们提供的 {@code Logger} 面就是这么做的）；
 * {@link #getId()} 用底层 logger 的名字，{@link #getType()} 回报 {@code "log4j2"}。
 *
 * <p><b>没实现</b>：无（本类只做转发，没有需要宿主能力的地方）。
 */
public class LoggerAdapterDefault implements ILogger {

    private final Logger logger;

    public LoggerAdapterDefault(Logger logger) {
        if (logger == null) {
            throw new IllegalArgumentException("底层 logger 不得为空：上游的适配器就是把每条消息转给它");
        }
        this.logger = logger;
    }

    @Override
    public String getId() {
        return logger.getName();
    }

    @Override
    public String getType() {
        return "log4j2";
    }

    @Override
    public void catching(Throwable throwable) {
        logger.error("Catching", throwable);
    }

    @Override
    public void debug(String message, Object... params) {
        logger.debug(message, params);
    }

    @Override
    public void debug(String message, Throwable throwable) {
        logger.debug(message, throwable);
    }

    @Override
    public void error(String message, Object... params) {
        logger.error(message, params);
    }

    @Override
    public void error(String message, Throwable throwable) {
        logger.error(message, throwable);
    }

    @Override
    public void info(String message, Object... params) {
        logger.info(message, params);
    }

    @Override
    public void info(String message, Throwable throwable) {
        logger.info(message, throwable);
    }

    @Override
    public void warn(String message, Object... params) {
        logger.warn(message, params);
    }

    @Override
    public void warn(String message, Throwable throwable) {
        logger.warn(message, throwable);
    }
}
