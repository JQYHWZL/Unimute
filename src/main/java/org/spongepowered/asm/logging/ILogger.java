package org.spongepowered.asm.logging;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.logging.ILogger}：Mixin 自己的日志门面。
 *
 * <h2>语料证据</h2>
 *
 * <p>45 件语料里 {@code org/spongepowered/asm/logging/ILogger} 是**类型引用**（字段/参数描述符），
 * 没有成员调用；逐条证据在 {@code handoffs/UNIM-279/gap-ledger.tsv} 的 mixin 段。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.logging.ILogger {
 *   String getId();
 *   String getType();
 *   void catching(Throwable);
 *   void debug(String, Object...);
 *   void debug(String, Throwable);
 *   void error(String, Object...);
 *   void error(String, Throwable);
 *   void info(String, Object...);
 *   void info(String, Throwable);
 *   void warn(String, Object...);
 *   void warn(String, Throwable);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：接口本身，形状与上游一致。<b>没实现</b>：{@code catching(Level, Throwable)}、
 * {@code trace}/{@code fatal} 与 {@code logIfEnabled} 一族——它们依赖 {@code logging.Level} 与调用点判定，
 * 语料零引用。接口没有默认体，缺席即 {@code NoSuchMethodError}。
 */
public interface ILogger {

    String getId();

    String getType();

    void catching(Throwable throwable);

    void debug(String message, Object... params);

    void debug(String message, Throwable throwable);

    void error(String message, Object... params);

    void error(String message, Throwable throwable);

    void info(String message, Object... params);

    void info(String message, Throwable throwable);

    void warn(String message, Object... params);

    void warn(String message, Throwable throwable);
}
