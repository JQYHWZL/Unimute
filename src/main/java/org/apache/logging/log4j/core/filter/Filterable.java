package org.apache.logging.log4j.core.filter;

import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LifeCycle;
import org.apache.logging.log4j.core.LogEvent;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.filter.Filterable}：
 * 「挂得上过滤器」的组件（{@code LoggerConfig}/{@code Configuration} 都实现它）。
 *
 * <p>上游 {@code javap} 原文：{@code public interface Filterable extends LifeCycle}，
 * 五个成员 {@code addFilter}/{@code removeFilter}/{@code getFilter}/{@code hasFilter}/
 * {@code isFiltered(LogEvent)}。
 */
public interface Filterable extends LifeCycle {

    void addFilter(Filter filter);

    void removeFilter(Filter filter);

    Filter getFilter();

    boolean hasFilter();

    boolean isFiltered(LogEvent event);
}
