package org.apache.logging.log4j.core.selector;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.core.LoggerContext;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.core.selector.ContextSelector}：
 * 「按调用方类名 + 类加载器挑一个 {@link LoggerContext}」的策略接口。
 *
 * <h2>为什么这一版是手写而不是生成</h2>
 *
 * <p>生成器只能把方法体写成抛 {@code UnsupportedOperationException}。本接口的四个 {@code default}
 * 方法在被实现类**继承**时会被真实调用（{@code hasContext} 一次调用就炸），而且它们的语义很短很确定：
 * 上游 {@code javap -c} 里就是 {@code iconst_0}/{@code iconst_1} 与一次 {@code stop(50, MILLISECONDS)}。
 * 按上游写出来比抛异常更省事，也更安全。
 *
 * <h2>对齐情况（{@code javap -p}/{@code -c} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface ContextSelector {
 *   long DEFAULT_STOP_TIMEOUT;                                        // 0L
 *   default void shutdown(String, ClassLoader, boolean, boolean);      // hasContext 为真则 stop(50, MILLISECONDS)
 *   default boolean hasContext(String, ClassLoader, boolean);          // false
 *   LoggerContext getContext(String, ClassLoader, boolean);            // abstract
 *   default LoggerContext getContext(String, ClassLoader, Map.Entry, boolean);
 *   LoggerContext getContext(String, ClassLoader, boolean, URI);       // abstract
 *   default LoggerContext getContext(String, ClassLoader, Map.Entry, boolean, URI);
 *   List&lt;LoggerContext&gt; getLoggerContexts();                          // abstract
 *   void removeContext(LoggerContext);                                 // abstract
 *   default boolean isClassLoaderDependent();                          // true
 * }
 * </pre>
 *
 * <p><b>实现了</b>：四条 default 全部按上游字节码的语义实现（{@code stop} 的 50 毫秒超时也照抄）。
 *
 * <p><b>没实现</b>：无——四个抽象方法由实现类（{@link ClassLoaderContextSelector}）提供。
 */
public interface ContextSelector {

    /** 上游：停上下文时用的缺省超时（{@code javap -c} 里是 {@code ldc2_w 0L}）。 */
    long DEFAULT_STOP_TIMEOUT = 0L;

    default void shutdown(String fqcn, ClassLoader loader, boolean currentContext, boolean allContexts) {
        if (hasContext(fqcn, loader, currentContext)) {
            LoggerContext context = getContext(fqcn, loader, currentContext);
            context.stop(50L, TimeUnit.MILLISECONDS);
        }
    }

    default boolean hasContext(String fqcn, ClassLoader loader, boolean currentContext) {
        return false;
    }

    LoggerContext getContext(String fqcn, ClassLoader loader, boolean currentContext);

    default LoggerContext getContext(String fqcn, ClassLoader loader, Map.Entry<String, Object> entry,
            boolean currentContext) {
        LoggerContext context = getContext(fqcn, loader, currentContext);
        if (entry != null) {
            context.putObject(entry.getKey(), entry.getValue());
        }
        return context;
    }

    LoggerContext getContext(String fqcn, ClassLoader loader, boolean currentContext, URI configLocation);

    default LoggerContext getContext(String fqcn, ClassLoader loader, Map.Entry<String, Object> entry,
            boolean currentContext, URI configLocation) {
        LoggerContext context = getContext(fqcn, loader, currentContext, configLocation);
        if (entry != null) {
            context.putObject(entry.getKey(), entry.getValue());
        }
        return context;
    }

    List<LoggerContext> getLoggerContexts();

    void removeContext(LoggerContext context);

    default boolean isClassLoaderDependent() {
        return true;
    }
}
