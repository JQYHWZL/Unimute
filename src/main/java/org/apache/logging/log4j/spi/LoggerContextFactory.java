package org.apache.logging.log4j.spi;

import java.net.URI;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContextFactory}：
 * 「按名字 + 类加载器造/取一个 {@link LoggerContext}」的工厂。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料里 {@code LogManager.getFactory()} 的返回类型就是本接口
 * （{@code org/apache/logging/log4j/LogManager.getFactory()Lorg/apache/logging/log4j/spi/LoggerContextFactory;}），
 * 所以它必须在场，否则那个签名声明不出来。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.spi.LoggerContextFactory {
 *   public default void shutdown(java.lang.String, java.lang.ClassLoader, boolean, boolean);
 *   public default boolean hasContext(java.lang.String, java.lang.ClassLoader, boolean);
 *   public abstract org.apache.logging.log4j.spi.LoggerContext getContext(java.lang.String, java.lang.ClassLoader,
 *       java.lang.Object, boolean);
 *   public abstract org.apache.logging.log4j.spi.LoggerContext getContext(java.lang.String, java.lang.ClassLoader,
 *       java.lang.Object, boolean, java.net.URI, java.lang.String);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：四条全部（两个抽象方法 + 两个 default）。default 体按上游：{@code shutdown} 什么也不做、
 * {@code hasContext} 恒答 {@code false}——上游对「本工厂不缓存上下文」的答案就是 false，不是编出来的值。
 */
public interface LoggerContextFactory {

    default void shutdown(String fqcn, ClassLoader loader, boolean currentContext, boolean allContexts) {
    }

    default boolean hasContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return false;
    }

    LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext, boolean currentContext);

    LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext, boolean currentContext,
            URI configLocation, String name);
}
