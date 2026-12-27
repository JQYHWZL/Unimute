/*
 * upstream: com.conversantmedia:disruptor:1.2.15（jar sha256=bd3154a3fb41594b02950ad52bcd9b775a45577bd4d6ef1bee66ea6885c9f39e）；本文件按该版本对标。
 */
package com.conversantmedia.util.concurrent;

/**
 * 上游 1.2.15 的 {@code SpinPolicy} 枚举（{@code com.conversantmedia.util.concurrent.SpinPolicy}）。
 *
 * <p>它是上游 {@code DisruptorBlockingQueueFactory#createFactory} 的公开参数类型，所以必须存在同名同序的
 * 枚举常量才能把那个成员声明出来。本仓不随带 conversantmedia disruptor（可选依赖），因此只保留这条枚举面；
 * 队列主体由 {@code DisruptorBlockingQueueFactory} 用 JDK 的并发队列承担。
 */
public enum SpinPolicy {
    WAITING,
    BLOCKING,
    SPINNING
}
