/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.core;


/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.Filter}：日志事件在写出前过的一道闸。
 *
 * <h2>谁在引用它</h2>
 *
 * <p>语料里 {@code core/Filter$Result.NEUTRAL} 被真实调用（`Fieldref Filter$Result NEUTRAL`），
 * {@code core/Filter} 本身出现在过滤器的字段/参数描述符里。那一轮的逐条扫描记录不入仓；本节的成员表就是它的结论。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.Filter extends org.apache.logging.log4j.core.LifeCycle {
 *   public static final org.apache.logging.log4j.core.Filter[] EMPTY_ARRAY;
 *   public abstract org.apache.logging.log4j.core.Filter$Result getOnMismatch();
 *   public abstract org.apache.logging.log4j.core.Filter$Result getOnMatch();
 *   public abstract org.apache.logging.log4j.core.Filter$Result filter(LogEvent);
 *   public enum Result { ACCEPT, NEUTRAL, DENY }   （内嵌，见 {@link Result}）
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link Result}（含 {@code NEUTRAL} 这一格——语料直接读它）与三个抽象方法
 * {@code getOnMismatch} / {@code getOnMatch} / {@code filter(LogEvent)}。
 *
 * <p><b>没实现的 13 个 {@code filter(Logger, Level, Marker, …)} 重载</b>：它们的第一个参数是
 * {@code org.apache.logging.log4j.core.Logger}，而上游那个类继承 {@code spi.AbstractLogger}（一个上百条
 * 方法的抽象类）。本批不声明 {@code core.Logger}，所以这 13 个重载也一并缺席——**一起缺席好过半个**：
 * 只声明其中不依赖它的两条，会让模组按上游写的 {@code Filter} 实现「看起来实现完了、运行期缺四个重载」。
 *
 * <p><b>没实现</b>：{@code extends LifeCycle}。上游的 {@code LifeCycle} 带
 * {@code start/stop/isStarted/isStopped/getState} 与 {@code State} 枚举，语料零引用；不声明它，
 * 模组调 {@code filter.stop()} 会拿到 {@code NoSuchMethodError}——**响亮地缺**，而不是让一次
 * 「停止过滤器」静默成功。
 */
public interface Filter extends LifeCycle {

    Filter[] EMPTY_ARRAY = new Filter[0];

    String ELEMENT_TYPE = "filter";

    Result getOnMismatch();

    Result getOnMatch();

    Result filter(LogEvent event);

    /** 上游的判定结果。**语料直接读 {@link #NEUTRAL}**，所以这三格的顺序与名字都是契约。 */
    enum Result {
        ACCEPT,
        NEUTRAL,
        DENY;

        /** 上游的字符串解析：大小写不敏感，无法识别时返回 {@code null}（上游如此，不是空串）。 */
        public static Result toResult(String name) {
            return toResult(name, null);
        }

        /** 上游语义：解析不了就用调用方给的缺省（缺省也可以为 {@code null}）。 */
        public static Result toResult(String name, Result defaultResult) {
            if (name == null) {
                return defaultResult;
            }
            for (Result candidate : values()) {
                if (candidate.name().equalsIgnoreCase(name.trim())) {
                    return candidate;
                }
            }
            return defaultResult;
        }
    }
}
