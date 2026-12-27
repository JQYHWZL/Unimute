/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.core.filter;

import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.filter.AbstractFilter}：
 * 模组自定义过滤器的基类（上游 {@code AbstractFilter} 的子类只需实现 {@code filter(LogEvent)}）。
 *
 * <h2>语料证据</h2>
 *
 * <pre>
 * Method org/apache/logging/log4j/core/filter/AbstractFilter."&lt;init&gt;"()V
 * </pre>
 *
 * <p>引用来自一个模组自己的过滤器子类（子类调 {@code super()}）——所以构造器的**可见性必须是
 * {@code protected}，不能收窄成包内**：收窄了那个子类就加载失败。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public abstract class org.apache.logging.log4j.core.filter.AbstractFilter
 *     extends org.apache.logging.log4j.core.AbstractLifeCycle
 *     implements org.apache.logging.log4j.core.Filter {
 *   protected final org.apache.logging.log4j.core.Filter$Result onMatch;
 *   protected final org.apache.logging.log4j.core.Filter$Result onMismatch;
 *   protected org.apache.logging.log4j.core.filter.AbstractFilter();
 *   protected org.apache.logging.log4j.core.filter.AbstractFilter(
 *       org.apache.logging.log4j.core.Filter$Result, org.apache.logging.log4j.core.Filter$Result);
 *   public org.apache.logging.log4j.core.Filter$Result getOnMatch();
 *   public org.apache.logging.log4j.core.Filter$Result getOnMismatch();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器（缺省 {@code NEUTRAL/NEUTRAL}，与上游一致）、{@code getOnMatch}/{@code getOnMismatch}、
 * 以及 {@link Filter#filter(LogEvent)} 的抽象声明（留给子类）。
 *
 * <p><b>没实现</b>：{@code extends AbstractLifeCycle}（要 {@code LifeCycle} 一族，语料零引用）与上游
 * {@code Filter} 的 13 个 {@code filter(Logger, …)} 重载（见 {@code core/Filter} 的类注释）。
 */
public abstract class AbstractFilter extends org.apache.logging.log4j.core.AbstractLifeCycle implements Filter {

    protected final Filter.Result onMatch;

    protected final Filter.Result onMismatch;

    protected AbstractFilter() {
        this(Filter.Result.NEUTRAL, Filter.Result.NEUTRAL);
    }

    protected AbstractFilter(Filter.Result onMatch, Filter.Result onMismatch) {
        this.onMatch = onMatch;
        this.onMismatch = onMismatch;
    }

    @Override
    public Filter.Result getOnMatch() {
        return onMatch;
    }

    @Override
    public Filter.Result getOnMismatch() {
        return onMismatch;
    }

    @Override
    public abstract Filter.Result filter(LogEvent event);
    public static abstract class AbstractFilterBuilder {
    }
}
