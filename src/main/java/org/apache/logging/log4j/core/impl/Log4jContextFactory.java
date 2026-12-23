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
 * {@link #addShutdownCallback}、{@link #stop()}、{@link #hasContext}（答 {@code true}：进程级上下文随时都在）、
 * {@link #getContext}（答**真的** {@code core.LoggerContext} 单例）、{@link #removeContext}（见它的 javadoc）。
 *
 * <p><b>为什么 {@code getContext} 现在是真的一层（不是抛）</b>：真实制品里 {@code LogManager.getFactory()}
 * 被 15 件制品调用过 102 次，模组拿到工厂下一步就是 {@code getContext(...)} 再 {@code getLogger(...)}。
 * 那一步抛出让「日志器拿不到」，模组入口点第一行就炸，而玩家看到的只是「模组坏了」。
 * 我们的日志后端只有一份（{@code java.util.logging} 全局表），所以这里答同一个
 * {@code core.LoggerContext} 实例——这正是上游「当前上下文」的语义。
 *
 * <p><b>没实现</b>：上游这一步会按配置装配上下文（选择器 + 配置工厂 + 一大堆 core 类型），
 * 我们<b>不做配置装配</b>：{@code core.LoggerContext#getConfiguration()} 恒抛（见那个类）。
 * {@code configLocation}/{@code name} 两个形参因此不改变结果——不是静默忽略，是这里确实没有配置可读，
 * 差异写在本文档里。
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

    /** 进程级上下文随时都在（{@code java.util.logging} 的全局表就是它），所以答 {@code true}。 */
    @Override
    public boolean hasContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return true;
    }

    /** 上游 {@code Log4jContextFactory#getContext}：答当前上下文（我们只有一份，见类注释）。 */
    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext,
            boolean currentContext) {
        return org.apache.logging.log4j.core.LoggerContext.getContext();
    }

    /** 上游同签名版本：{@code configLocation}/{@code name} 在这里不改变结果（没有配置链可读，见类注释）。 */
    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, Object externalContext,
            boolean currentContext, URI configLocation, String name) {
        return org.apache.logging.log4j.core.LoggerContext.getContext();
    }

    /**
     * 上游 {@code Log4jContextFactory#removeContext}：把自建的上下文从工厂的记账里摘掉。
     *
     * <p>我们只有一个进程级上下文，而且它就是 {@code java.util.logging} 的全局表本身——
     * 摘掉它不会让日志后端消失，只会让下一次 {@code getContext} 又答同一个实例。
     * 所以这里什么也不做，并把理由写在方法上：这不是「静默降级」，是这个调用在本宿主里没有对应的可撤销状态。
     */
    @Override
    public void removeContext(LoggerContext context) {
        // 单例上下文没有可撤销的记账；上游在配置重载时才会用到这里。
    }
}
