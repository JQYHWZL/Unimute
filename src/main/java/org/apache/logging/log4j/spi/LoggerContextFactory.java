/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.spi;

import java.net.URI;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.spi.LoggerContextFactory}：
 * 「按名字 + 类加载器造/取一个 {@link LoggerContext}」的工厂。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>真实制品里 {@code LogManager.getFactory()} 的返回类型就是本接口
 * （{@code org/apache/logging/log4j/LogManager.getFactory()Lorg/apache/logging/log4j/spi/LoggerContextFactory;}）。
 * 45 件语料里这一条被 15 件制品调用过 102 次，是「缺哪个成员」的第一名，所以这层必须是<b>能用的</b>，
 * 不是只把描述符挂上去。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.spi.LoggerContextFactory {
 *   public default void shutdown(java.lang.String, java.lang.ClassLoader, boolean, boolean);
 *   public default boolean hasContext(java.lang.String, java.lang.ClassLoader, boolean);
 *   public abstract org.apache.logging.log4j.spi.LoggerContext getContext(java.lang.String, java.lang.ClassLoader,
 *       java.lang.Object, boolean);
 *   public abstract org.apache.logging.log4j.spi.LoggerContext getContext(java.lang.String, java.lang.ClassLoader,
 *       java.lang.Object, boolean, java.net.URI, java.lang.String);
 *   public abstract void removeContext(org.apache.logging.log4j.spi.LoggerContext);
 *   public default boolean isClassLoaderDependent();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：四条 default 与两条抽象方法全部声明；{@code shutdown} 的 default 体逐字节照上游语义
 * （{@code hasContext} 为真就取上下文、是 {@link Terminable} 就 {@code terminate}），
 * {@code hasContext} 答 {@code false}、{@code isClassLoaderDependent} 答 {@code true}——
 * 这两个常量不是我们编的，是上游 {@code javap -c} 里 {@code iconst_0}/{@code iconst_1} 的原文。
 *
 * <p><b>没实现</b>：这里没有「没实现」的成员（接口没有方法体可缺）；具体行为由实现方
 * {@code org.apache.logging.log4j.core.impl.Log4jContextFactory} 提供，见那个类的 javadoc。
 */
public interface LoggerContextFactory {

    /**
     * 上游 default 体：这个工厂里已经有上下文（{@code hasContext} 为真）时，取出来终止掉。
     *
     * <p>逐条照上游：{@code hasContext(fqcn, loader, currentContext)} 为假就<b>什么也不做</b>；
     * 为真则 {@code getContext(...)}，若该上下文实现了 {@link Terminable} 就 {@code terminate()}。
     * {@code allContexts} 在上游这个 default 里没有参与（它只是给实现方留的口子），这里同样不用它。
     */
    default void shutdown(String fqcn, ClassLoader loader, boolean currentContext, boolean allContexts) {
        if (hasContext(fqcn, loader, currentContext)) {
            LoggerContext context = getContext(fqcn, loader, null, currentContext);
            if (context instanceof Terminable terminable) {
                terminable.terminate();
            }
        }
    }

    /**
     * 这个工厂里有没有「现在就能拿到」的上下文。上游 default 答 {@code false}（表示实现方不缓存上下文）。
     *
     * <p>我们的实现方答 {@code true}：只有一个进程级上下文，它随时都在。
     */
    default boolean hasContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return false;
    }

    LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext, boolean currentContext);

    LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext, boolean currentContext,
            URI configLocation, String name);

    /**
     * 把某个上下文从工厂里摘掉。上游实现方（{@code Log4jContextFactory}）用它做自建上下文的回收。
     *
     * <p>只传上下文对象、不传名字：上游就是这么设计的（名字在上下文里），所以实现方按对象身份找。
     */
    void removeContext(LoggerContext context);

    /** 上游 default 答 {@code true}：上下文与类加载器有关，取上下文时要带上调用方的加载器。 */
    default boolean isClassLoaderDependent() {
        return true;
    }
}
