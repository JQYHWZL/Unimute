package org.apache.logging.log4j.core.util;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.util.Cancellable}：
 * 「这个注销回调还能不能撤」。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.util.Cancellable {
 *   public abstract boolean cancel();
 *   public abstract boolean isCancelled();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：接口本身。<b>没实现</b>：无。
 *
 * <p>存在理由：它是 {@link ShutdownCallbackRegistry#addShutdownCallback(Runnable)} 的返回类型，
 * 少了它那个方法声明不出来。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Cancellable extends Runnable {

    boolean cancel();

    boolean isCancelled();
}
