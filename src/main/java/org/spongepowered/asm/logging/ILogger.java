/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/logging/ILogger.java
 *
 * 本文件原样抄入后内部化。改动：**按上游补齐 8 条成员**——原垫片只有 11 条，缺 {@code catching(Level, Throwable)}、
 * {@code fatal(...)} 两条、{@code log(Level, ...)} 两条、{@code throwing(T)}、{@code trace(...)} 两条。
 * 这些不是没人用的边角：模组经 {@code MixinService.getService().getLogger("x")} 拿到这个接口后按上游调，
 * 缺一条就是 {@code NoSuchMethodError}。19 条与上游 {@code javap -p} 逐条同描述符。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.logging;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.logging.ILogger}：注入引擎的日志面。
 *
 * <h2>语料证据</h2>
 *
 * <p>2 个制品经 {@code IMixinService#getLogger(String)} 拿到它并调 {@code info}/{@code warn} 一族；
 * 另有模组实现自己的 {@code IMixinService} 时必须实现这 19 条。
 *
 * <h2>约定</h2>
 *
 * <p>{@code message} 里的 {@code {}} 占位符由实现自己格式化（上游 {@code LoggerAdapterDefault} 直接交给
 * log4j）。{@code throwing(T)} 返回原异常并打一条 ERROR，是上游 {@code throw logger.throwing(ex);} 这句写法的另一半。
 */
public interface ILogger {

    String getId();

    String getType();

    void catching(Level level, Throwable throwable);

    void catching(Throwable throwable);

    void debug(String message, Object... params);

    void debug(String message, Throwable throwable);

    void error(String message, Object... params);

    void error(String message, Throwable throwable);

    void fatal(String message, Object... params);

    void fatal(String message, Throwable throwable);

    void info(String message, Object... params);

    void info(String message, Throwable throwable);

    void log(Level level, String message, Object... params);

    void log(Level level, String message, Throwable throwable);

    <T extends Throwable> T throwing(T throwable);

    void trace(String message, Object... params);

    void trace(String message, Throwable throwable);

    void warn(String message, Object... params);

    void warn(String message, Throwable throwable);
}
