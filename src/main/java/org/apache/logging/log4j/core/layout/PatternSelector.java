package org.apache.logging.log4j.core.layout;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.pattern.PatternFormatter;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.layout.PatternSelector}：
 * 「同一个 appender 按事件挑不同格式」的钩子。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public interface org.apache.logging.log4j.core.layout.PatternSelector {
 *   public static final java.lang.String ELEMENT_TYPE;
 *   public abstract org.apache.logging.log4j.core.pattern.PatternFormatter[] getFormatters(
 *       org.apache.logging.log4j.core.LogEvent);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #getFormatters(LogEvent)} 与常量 {@code ELEMENT_TYPE}。
 * 语义按上游：按事件挑一组格式化器，**空数组是合法答案**（上游对「这个事件不需要格式化」也返回空）。
 *
 * <p><b>没实现</b>：无。本接口只有这一个方法，形状与上游一致。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface PatternSelector {

    String ELEMENT_TYPE = "patternSelector";

    PatternFormatter[] getFormatters(LogEvent event);
}
