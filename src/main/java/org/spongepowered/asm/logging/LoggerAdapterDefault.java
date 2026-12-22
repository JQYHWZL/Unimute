/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/logging/LoggerAdapterDefault.java
 *
 * 本文件原样抄入后内部化。改动：随 {@link ILogger} 补齐到 19 条——新补的 8 条转发给底层 log4j logger，
 * 级别映射照上游（{@code fatal→fatal}、{@code trace→trace}、{@code catching→error}、{@code throwing→error 后返回原异常}）。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.logging;

import org.apache.logging.log4j.Logger;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.logging.LoggerAdapterDefault}：
 * 把 Mixin 的 {@link ILogger} 接到一个 log4j logger 上。
 *
 * <p>{@code {}} 占位符由 log4j 自己格式化；{@link #getId()} 用底层 logger 的名字，
 * {@link #getType()} 回报 {@code "log4j2"}（上游同一句）。
 */
public class LoggerAdapterDefault implements ILogger {

    private final Logger logger;

    /**
     * 上游 {@code LoggerAdapterDefault(String)}：按名取底层 logger（上游把它交给 {@code LoggerAdapterAbstract}
     * 的 name 字段与 {@code LoggerFactory}）。我们把这一步写成同一句 log4j 查找，名字即 {@code LogManager} 的键。
     */
    public LoggerAdapterDefault(String name) {
        this(org.apache.logging.log4j.LogManager.getLogger(name == null ? "mixin" : name));
    }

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
    public void catching(Level level, Throwable throwable) {
        log(level, "Catching", throwable);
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
    public void fatal(String message, Object... params) {
        logger.fatal(message, params);
    }

    @Override
    public void fatal(String message, Throwable throwable) {
        logger.fatal(message, throwable);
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
    public void log(Level level, String message, Object... params) {
        logger.log(map(level), message, params);
    }

    @Override
    public void log(Level level, String message, Throwable throwable) {
        logger.log(map(level), message, throwable);
    }

    @Override
    public <T extends Throwable> T throwing(T throwable) {
        logger.error("Throwing", throwable);
        return throwable;
    }

    @Override
    public void trace(String message, Object... params) {
        logger.trace(message, params);
    }

    @Override
    public void trace(String message, Throwable throwable) {
        logger.trace(message, throwable);
    }

    @Override
    public void warn(String message, Object... params) {
        logger.warn(message, params);
    }

    @Override
    public void warn(String message, Throwable throwable) {
        logger.warn(message, throwable);
    }

    /** 上游按级别名转发；两张枚举一一对应。 */
    private static org.apache.logging.log4j.Level map(Level level) {
        if (level == null) {
            return org.apache.logging.log4j.Level.INFO;
        }
        return switch (level) {
            case FATAL -> org.apache.logging.log4j.Level.FATAL;
            case ERROR -> org.apache.logging.log4j.Level.ERROR;
            case WARN -> org.apache.logging.log4j.Level.WARN;
            case INFO -> org.apache.logging.log4j.Level.INFO;
            case DEBUG -> org.apache.logging.log4j.Level.DEBUG;
            case TRACE -> org.apache.logging.log4j.Level.TRACE;
        };
    }
}
