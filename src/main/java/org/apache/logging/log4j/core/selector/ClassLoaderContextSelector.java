package org.apache.logging.log4j.core.selector;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.spi.Terminable;
import org.apache.logging.log4j.status.StatusLogger;

/**
 * upstream: log4j2 <b>2.19.0</b> 的 {@code org.apache.logging.log4j.core.selector.ClassLoaderContextSelector}：
 * 上游按<b>类加载器</b>分上下文（每个 {@code ClassLoader} 一张弱引用表，缺省上下文另有一份强引用）。
 *
 * <h2>本宿主的口径：只有一个上下文</h2>
 *
 * <p>我们的日志后端是 {@code java.util.logging} 的全局表——它没有「按加载器分区」的概念，所以这里
 * <b>不会</b>为每个加载器造新上下文（那会让同一个日志器名在两处出现两份级别与 handler）。
 * 所有取上下文的路径都答同一个 {@link LoggerContext#getContext()} 实例，与上游「缺省上下文」那一支完全一致。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public class ClassLoaderContextSelector implements ContextSelector, LoggerContextShutdownAware {
 *   protected static final StatusLogger LOGGER;
 *   public ClassLoaderContextSelector();
 *   public LoggerContext getContext(String, ClassLoader, boolean);
 *   public LoggerContext getContext(String, ClassLoader, boolean, URI);
 *   public LoggerContext getContext(String, ClassLoader, Map.Entry&lt;String,Object&gt;, boolean, URI);
 *   public boolean hasContext(String, ClassLoader, boolean);
 *   public boolean isClassLoaderDependent();
 *   public List&lt;LoggerContext&gt; getLoggerContexts();
 *   public void removeContext(LoggerContext);
 *   public void contextShutdown(org.apache.logging.log4j.spi.LoggerContext);
 *   public void shutdown(String, ClassLoader, boolean, boolean);
 *   protected LoggerContext createContext(String, URI);
 *   protected String toContextMapKey(ClassLoader);
 *   protected LoggerContext getDefault();
 *   protected String defaultContextName();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上面全部公开/受保护成员，语义见各自方法注释；{@code createContext} 会<b>真的</b>建一个
 * {@link LoggerContext}（名字按上游规则：{@code loader} 的 {@code toString()}，缺省 {@code ""}），
 * 只是我们不会把它登记进按加载器分区的表里——{@link #getLoggerContexts()} 因此只答缺省那一个。
 *
 * <p><b>没实现</b>：上游的 {@code CONTEXT_MAP}（类加载器 → 弱引用上下文）与 {@code DEFAULT_CONTEXT} 两个
 * 静态字段。它们的语义是「每个加载器一份上下文」，本宿主没有这个维度；替代物是「只有一个上下文」，
 * 差异写在类注释里，不造两个名不副实的字段。
 */
public class ClassLoaderContextSelector implements ContextSelector,
        org.apache.logging.log4j.spi.LoggerContextShutdownAware {

    /** 上游同名 protected 字段：选择器自己的状态日志。 */
    protected static final StatusLogger LOGGER = StatusLogger.getLogger();

    public ClassLoaderContextSelector() {
    }

    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return LoggerContext.getContext();
    }

    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, boolean currentContext, URI configLocation) {
        return LoggerContext.getContext();
    }

    @Override
    public LoggerContext getContext(String fqcn, ClassLoader loader, Map.Entry<String, Object> entry,
            boolean currentContext, URI configLocation) {
        LoggerContext context = LoggerContext.getContext();
        if (entry != null) {
            context.putObject(entry.getKey(), entry.getValue());
        }
        return context;
    }

    /** 只有一个上下文，它随时都在（不是「缓存里有」——是我们只有这一份）。 */
    @Override
    public boolean hasContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return true;
    }

    /** 上游：上下文与类加载器有关。我们也答 {@code true}：调用方应当把加载器传进来（虽然结果不随它变）。 */
    @Override
    public boolean isClassLoaderDependent() {
        return true;
    }

    @Override
    public List<LoggerContext> getLoggerContexts() {
        return List.of(LoggerContext.getContext());
    }

    /**
     * 上游：把某个上下文从表里摘掉。
     *
     * <p>我们只有一份进程级上下文，摘掉它没有可撤销的状态（{@code java.util.logging} 的全局表不会因此消失），
     * 所以这里只记一行状态日志，让「有人想摘」这件事在日志里可见。
     */
    @Override
    public void removeContext(LoggerContext context) {
        LOGGER.debug("removeContext ignored: unimute keeps a single process-wide context ({})",
                context == null ? "null" : context.getName());
    }

    /**
     * 上游 {@code LoggerContextShutdownAware#contextStopped}（本仓接口用的就是这个方法名，见
     * {@code spi.LoggerContextShutdownAware}）：某个上下文关停了。
     *
     * <p>上游语义是「把它从选择器的缓存里摘掉，并把上下文停掉」。我们没有按加载器分区的缓存，
     * 所以两件事都落到同一份进程级上下文上：先 {@link #removeContext}（记一行），再把传入的上下文停掉。
     */
    @Override
    public void contextStopped(org.apache.logging.log4j.spi.LoggerContext context) {
        removeContext(context instanceof LoggerContext ? (LoggerContext) context : LoggerContext.getContext());
        if (context instanceof Terminable) {
            ((Terminable) context).terminate();
        } else {
            LOGGER.debug("contextStopped: {} 不是 Terminable，只做了摘表", context);
        }
    }

    /**
     * 上游同名的第二条通知入口（{@code javap -p} 原文里本类有 {@code contextShutdown(LoggerContext)}）。
     *
     * <p>本仓的 {@code spi.LoggerContextShutdownAware} 声明的是 {@code contextStopped}，所以这条不加
     * {@code @Override}——它是「按上游名字保留的公开面」，语义与 {@link #contextStopped} 一致。
     */
    public void contextShutdown(org.apache.logging.log4j.spi.LoggerContext context) {
        contextStopped(context);
    }

    /** 上游：关掉某个上下文（带 50ms 超时）。这里转给缺省上下文自己停。 */
    @Override
    public void shutdown(String fqcn, ClassLoader loader, boolean currentContext, boolean allContexts) {
        LoggerContext.getContext().stop(50L, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** 上游：按名字 + 配置位置造一个上下文。我们造，但不登记（见类注释）。 */
    protected LoggerContext createContext(String name, URI configLocation) {
        return new LoggerContext(name == null ? defaultContextName() : name);
    }

    /** 上游：类加载器 → 表键。 */
    protected String toContextMapKey(ClassLoader loader) {
        return loader == null ? "" : loader.toString();
    }

    /** 上游：缺省上下文。 */
    protected LoggerContext getDefault() {
        return LoggerContext.getContext();
    }

    /** 上游：缺省上下文的名字（空串是 root 上下文的约定）。 */
    protected String defaultContextName() {
        return "";
    }
}
