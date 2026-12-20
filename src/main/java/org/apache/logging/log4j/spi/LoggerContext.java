package org.apache.logging.log4j.spi;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContext}：一个「日志上下文」
 * （名字 + 一组 logger + 外部上下文对象）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.spi.LoggerContext {
 *   public static final org.apache.logging.log4j.spi.LoggerContext[] EMPTY_ARRAY;
 *   public abstract java.lang.Object getExternalContext();
 *   public abstract org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.String);
 *   public abstract org.apache.logging.log4j.spi.ExtendedLogger getLogger(java.lang.String,
 *       org.apache.logging.log4j.message.MessageFactory);
 *   public abstract java.lang.String getName();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #getExternalContext()} 与 {@link #getName()}。
 *
 * <p><b>没实现</b>：两条 {@code getLogger(...)}。它们的返回类型是 {@code spi.ExtendedLogger}——
 * 一个带 {@code logIfEnabled}/{@code always}/{@code atDebug} 等三十余条方法的接口，语料零引用；
 * 声明它会把整条「扩展 logger」面拖进来。本宿主的 {@code LogManager} 不经过这个接口
 * （见 {@code org.apache.logging.log4j.LogManager}），所以这条路径上我们不会缺东西。
 */
public interface LoggerContext {

    LoggerContext[] EMPTY_ARRAY = new LoggerContext[0];

    Object getExternalContext();

    String getName();
}
