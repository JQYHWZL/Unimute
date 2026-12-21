package org.apache.logging.log4j.core;

import java.io.Serializable;
import java.util.Map;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.Layout}：把一条 {@link LogEvent}
 * 变成要写出去的字节或对象。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.Layout&lt;T extends java.io.Serializable&gt;
 *     extends org.apache.logging.log4j.core.layout.Encoder&lt;org.apache.logging.log4j.core.LogEvent&gt; {
 *   public abstract byte[] getFooter();
 *   public abstract byte[] getHeader();
 *   public abstract byte[] toByteArray(org.apache.logging.log4j.core.LogEvent);
 *   public abstract T toSerializable(org.apache.logging.log4j.core.LogEvent);
 *   public abstract java.lang.String getContentType();
 *   public abstract java.util.Map&lt;java.lang.String, java.lang.String&gt; getContentFormat();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表六条，形状与上游一致（{@code T} 的界也是 {@code Serializable}，
 * 擦除后 {@code toSerializable} 的返回类型就是 {@code Serializable}——界写错会让模组的实现不构成覆盖）。
 *
 * <p><b>没实现</b>：{@code extends Encoder<LogEvent>}。上游的 {@code layout.Encoder} 只有一个
 * {@code encode(LogEvent)}，语料零引用；不声明它，模组写 {@code encode} 只是多一个方法，
 * 不构成编译/链接错误（覆盖是单向的）。**本宿主不跑写出链**，这层只给类型契约。
 */
public interface Layout<T extends Serializable> extends org.apache.logging.log4j.core.layout.Encoder<T> {

    byte[] getFooter();

    byte[] getHeader();

    byte[] toByteArray(LogEvent event);

    T toSerializable(LogEvent event);

    String getContentType();

    Map<String, String> getContentFormat();
}
