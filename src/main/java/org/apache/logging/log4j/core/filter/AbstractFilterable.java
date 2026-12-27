package org.apache.logging.log4j.core.filter;

import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.core.AbstractLifeCycle;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Property;

/**
 * 机械移植自 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.filter.AbstractFilterable}：
 * 「挂得上过滤器」的组件基类（{@code AbstractFilter}/{@code LoggerConfig} 的父类）。
 *
 * <p>上游 {@code javap -p} 原文：{@code public abstract class AbstractFilterable extends AbstractLifeCycle
 * implements Filterable}，两个字段（{@code filter}/{@code propertyArray}）与 12 个成员。
 *
 * <p><b>语义</b>：一个组件只挂一个过滤器（上游就是这样，不是链）；{@code isFiltered(event)} 在没挂过滤器时
 * 恒 {@code false}（放行），挂了就问过滤器自己的判定；{@code addFilter} 换成新的那个并启动它；
 * {@code removeFilter} 只撤「同一个实例」——撤一个别的实例是静默无操作，上游同样如此。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public abstract class AbstractFilterable extends AbstractLifeCycle implements Filterable {

    private volatile Filter filter;

    private final Property[] propertyArray;

    protected AbstractFilterable() {
        this(null, null);
    }

    protected AbstractFilterable(Filter filter) {
        this(filter, null);
    }

    protected AbstractFilterable(Filter filter, Property[] propertyArray) {
        this.filter = filter;
        this.propertyArray = propertyArray == null ? null : propertyArray.clone();
    }

    @Override
    public synchronized void addFilter(Filter newFilter) {
        if (newFilter == null) {
            throw new IllegalArgumentException("过滤器不得为空：挂一个 null 会在求值时空指针，而没人知道是谁挂的");
        }
        this.filter = newFilter;
        newFilter.start();
    }

    @Override
    public Filter getFilter() {
        return this.filter;
    }

    @Override
    public boolean hasFilter() {
        return this.filter != null;
    }

    /** 上游: 没挂过滤器就放行；挂了就问那个过滤器。 */
    @Override
    public boolean isFiltered(LogEvent event) {
        Filter current = this.filter;
        return current != null && !current.filter(event).equals(Filter.Result.NEUTRAL);
    }

    /** 上游: 只撤同一个实例（别的实例是静默无操作）。 */
    @Override
    public synchronized void removeFilter(Filter removed) {
        if (this.filter == removed) {
            this.filter = null;
        }
    }

    @Override
    public void start() {
        if (this.filter != null) {
            this.filter.start();
        }
        super.start();
    }

    @Override
    public boolean stop(long timeout, TimeUnit timeUnit) {
        return stop(timeout, timeUnit, true);
    }

    /**
     * 上游: 带「要不要停过滤器」开关的停止。
     *
     * <p>开关的意义：{@code LoggerConfig} 复用一个外部过滤器时不能替别人停它。这里照抄那个语义。
     */
    protected boolean stop(long timeout, TimeUnit timeUnit, boolean changeLifeCycleState) {
        if (this.filter != null) {
            this.filter.stop();
        }
        if (changeLifeCycleState) {
            super.stop(timeout, timeUnit);
        }
        return true;
    }

    /** 上游: 配置里声明的属性（用于插值），没有就是 {@code null}。 */
    public Property[] getPropertyArray() {
        return this.propertyArray == null ? null : this.propertyArray.clone();
    }
    /** 上游 {@code AbstractFilterable.Builder} 壳：只声明类型，无成员实现。 */
    public static class Builder {
    }
}
