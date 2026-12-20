package org.apache.logging.log4j.core;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.Appender}：日志的落点（文件、控制台……）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.Appender extends org.apache.logging.log4j.core.LifeCycle {
 *   public static final org.apache.logging.log4j.core.Appender[] EMPTY_ARRAY;
 *   public abstract void append(org.apache.logging.log4j.core.LogEvent);
 *   public abstract java.lang.String getName();
 *   public abstract org.apache.logging.log4j.core.Layout&lt;? extends java.io.Serializable&gt; getLayout();
 *   public abstract boolean ignoreExceptions();
 *   public abstract org.apache.logging.log4j.core.ErrorHandler getHandler();
 *   public abstract void setHandler(org.apache.logging.log4j.core.ErrorHandler);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@code append}/{@code getName}/{@code getLayout}/{@code ignoreExceptions} 与
 * {@code EMPTY_ARRAY}。
 *
 * <p><b>没实现</b>：{@code getHandler}/{@code setHandler}（参数类型 {@code core.ErrorHandler} 在语料里零引用）
 * 与 {@code extends LifeCycle}（同 {@link Filter} 的理由）。**本宿主没有 appender 链**：我们把模组日志送到
 * 标准输出，`append` 由使用方实现，这层只提供类型契约。
 */
public interface Appender {

    Appender[] EMPTY_ARRAY = new Appender[0];

    String ELEMENT_TYPE = "appender";

    void append(LogEvent event);

    String getName();

    Layout<? extends java.io.Serializable> getLayout();

    boolean ignoreExceptions();
}
