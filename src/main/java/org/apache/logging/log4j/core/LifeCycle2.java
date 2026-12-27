package org.apache.logging.log4j.core;

import java.util.concurrent.TimeUnit;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.LifeCycle2}：
 * 带「超时停止」的生命周期（{@code AbstractLifeCycle} 实现的正是这一档）。
 *
 * <p>上游 {@code javap} 原文：{@code public interface LifeCycle2 extends LifeCycle}，
 * 唯一新增成员 {@code boolean stop(long, TimeUnit)}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface LifeCycle2 extends LifeCycle {

    boolean stop(long timeout, TimeUnit timeUnit);
}
