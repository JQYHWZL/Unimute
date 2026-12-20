package org.apache.logging.log4j.core.impl;

import java.net.URI;
import org.apache.logging.log4j.core.util.Cancellable;
import org.apache.logging.log4j.core.util.DefaultShutdownCallbackRegistry;
import org.apache.logging.log4j.core.util.ShutdownCallbackRegistry;
import org.apache.logging.log4j.spi.LoggerContext;
import org.apache.logging.log4j.spi.LoggerContextFactory;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.impl.Log4jContextFactory}：
 * log4j-core 里那个 {@link LoggerContextFactory} 的实现，同时兼任关停回调登记处。
 *
 * <h2>语料证据</h2>
 *
 * <pre>
 * Method org/apache/logging/log4j/core/impl/Log4jContextFactory.getShutdownCallbackRegistry()
 *        ()Lorg/apache/logging/log4j/core/util/ShutdownCallbackRegistry;
 * </pre>
 *
 * <p>语料里被真实调用的就是这一条（配 {@code DefaultShutdownCallbackRegistry.stop()} 一起用：
 * 关掉日志系统时先拿到登记处、再停它）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.impl.Log4jContextFactory
 *     implements org.apache.logging.log4j.spi.LoggerContextFactory,
 *                org.apache.logging.log4j.core.util.ShutdownCallbackRegistry {
 *   public org.apache.logging.log4j.core.impl.Log4jContextFactory();
 *   public org.apache.logging.log4j.core.impl.Log4jContextFactory(
 *       org.apache.logging.log4j.core.util.ShutdownCallbackRegistry);
 *   public org.apache.logging.log4j.core.util.ShutdownCallbackRegistry getShutdownCallbackRegistry();
 *   public LoggerContext getContext(...);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器、{@link #getShutdownCallbackRegistry()}（返回**真的**那个登记处）、
 * {@link #addShutdownCallback}、{@link #stop()}。
 *
 * <p><b>没实现</b>：两个 {@code getContext(...)}。上游会按配置装配出 log4j-core 的上下文（选择器 +
 * 配置工厂 + 一大堆 core 类型）。本宿主不跑 log4j-core 的装配链——模组日志由我们的
 * {@code org.apache.logging.log4j.LogManager} 直接送到标准输出——所以这里**抛
 * {@link UnsupportedOperationException} 并说明原因**，不返回 {@code null}：
 * 一个 {@code null} 会被调用方当成「还没有上下文，去建一个」，从而走进同一个死胡同却没有线索。
 */
public class Log4jContextFactory implements LoggerContextFactory, ShutdownCallbackRegistry {

    private final ShutdownCallbackRegistry shutdownCallbackRegistry;

    public Log4jContextFactory() {
        this(new DefaultShutdownCallbackRegistry());
    }

    public Log4jContextFactory(ShutdownCallbackRegistry shutdownCallbackRegistry) {
        if (shutdownCallbackRegistry == null) {
            throw new IllegalArgumentException(
                    "登记处不得为空：上游缺省用 DefaultShutdownCallbackRegistry，本类照做而不是留 null");
        }
        this.shutdownCallbackRegistry = shutdownCallbackRegistry;
    }

    public ShutdownCallbackRegistry getShutdownCallbackRegistry() {
        return shutdownCallbackRegistry;
    }

    @Override
    public Cancellable addShutdownCallback(Runnable callback) {
        return shutdownCallbackRegistry.addShutdownCallback(callback);
    }

    @Override
    public void stop() {
        shutdownCallbackRegistry.stop();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主不装配 log4j-core 上下文（见类注释）
     */
    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext,
            boolean currentContext) {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主不装配 log4j-core 上下文（见类注释）
     */
    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext,
            boolean currentContext, URI configLocation, String name) {
        throw unsupported();
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "org.apache.logging.log4j.core.impl.Log4jContextFactory: 本宿主不装配 log4j-core 上下文"
                        + "（日志直接送标准输出），getContext(...) 不可用；关停回调登记处可用");
    }
}
