package org.apache.logging.log4j.core;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.LifeCycle}：日志组件的生命周期
 * （初始化 → 启动 → 停止）。
 *
 * <h2>为什么必须声明</h2>
 *
 * <p>上游有十七个类/接口直接 extends/implements 它，其中 {@link Appender}/{@code Filter}/{@code Layout}
 * 是模组最常强转的三条。模组写 {@code instanceof LifeCycle} 或 {@code ((LifeCycle) appender).getState()}
 * 时，字节码里检查的是这个名字；我们此前没有这个类型，那条判型永远为假（连编译都过不了）。
 *
 * <p>上游 {@code javap} 原文（2.19.0）：
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.LifeCycle {
 *   LifeCycle$State getState(); void initialize(); void start(); void stop();
 *   boolean isStarted(); boolean isStopped();
 *   enum State { INITIALIZING, INITIALIZED, STARTING, STARTED, STOPPING, STOPPED }
 * }
 * </pre>
 *
 * <p><b>没有未实现成员</b>：本接口只声明形状，行为由实现方给。本宿主没有 appender 链，
 * 所以除 {@link Appender} 之外的实现方一个都没有——这不是缺口，是这条链我们没建。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface LifeCycle {

    State getState();

    void initialize();

    void start();

    void stop();

    boolean isStarted();

    boolean isStopped();

    /** 状态机的六个取值，顺序与上游一致（{@code values()} 的顺序进了 {@code ordinal()}）。 */
    enum State {
        INITIALIZING,
        INITIALIZED,
        STARTING,
        STARTED,
        STOPPING,
        STOPPED
    }
}
