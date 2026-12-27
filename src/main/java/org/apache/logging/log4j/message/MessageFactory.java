package org.apache.logging.log4j.message;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.message.MessageFactory}：把调用方给的东西
 * 包成 {@link Message}。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料里 {@code org/apache/logging/log4j/message/MessageFactory} 出现在描述符里（那一轮的逐条扫描
 * 记录不入仓），也出现在 {@code Level} 一族的方法参数上。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.message.MessageFactory {
 *   public abstract org.apache.logging.log4j.message.Message newMessage(java.lang.Object);
 *   public abstract org.apache.logging.log4j.message.Message newMessage(java.lang.String);
 *   public abstract org.apache.logging.log4j.message.Message newMessage(java.lang.String, java.lang.Object...);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：接口本身（三条抽象方法，形状与上游一致）。<b>没实现</b>：无——接口没有默认体；
 * 具体实现由使用方给（我们自己的 {@code LogBuilder} 一族不经它，走 {@link ParameterizedMessage}）。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface MessageFactory {

    Message newMessage(Object message);

    Message newMessage(String message);

    Message newMessage(String message, Object... parameters);
}
