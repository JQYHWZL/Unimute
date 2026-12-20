package org.apache.logging.log4j.core.util;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.util.ShutdownCallbackRegistry}：
 * 「JVM 关掉时还有哪些回调要跑」的登记处。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.util.ShutdownCallbackRegistry {
 *   public static final java.lang.String SHUTDOWN_CALLBACK_REGISTRY;
 *   public static final java.lang.String SHUTDOWN_HOOK_ENABLED;
 *   public abstract org.apache.logging.log4j.core.util.Cancellable addShutdownCallback(java.lang.Runnable);
 * }   // stop() 不在这里：上游把它放在 core.LifeCycle2 上
 * </pre>
 *
 * <p><b>实现了</b>：{@link #addShutdownCallback} 与 {@link #stop()}，两个常量字符串的名字与取值按上游
 * （{@code "log4j.shutdownCallbackRegistry"}、{@code "log4j.shutdownHookEnabled"}）。
 *
 * <p><b>没实现</b>：常量 {@code SHUTDOWN_HOOK_MARKER}（类型 {@code org.apache.logging.log4j.Marker} 我们有，
 * 但上游那个 marker 的构造依赖 {@code MarkerManager} 的注册表语义，语料零引用，所以不提供）。
 *
 * <p>{@link #stop()} 在上游是 {@code LifeCycle2} 的方法；这里直接放进本接口——语料正是
 * {@code DefaultShutdownCallbackRegistry.stop()} 被真实调用，把它留在接口上比再造一个
 * {@code LifeCycle2} 更贴近引用面。
 */
public interface ShutdownCallbackRegistry {

    String SHUTDOWN_CALLBACK_REGISTRY = "log4j.shutdownCallbackRegistry";

    String SHUTDOWN_HOOK_ENABLED = "log4j.shutdownHookEnabled";

    Cancellable addShutdownCallback(Runnable callback);

    void stop();
}
