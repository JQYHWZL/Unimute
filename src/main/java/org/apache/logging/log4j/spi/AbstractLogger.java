package org.apache.logging.log4j.spi;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.spi.AbstractLogger}
 * （{@code abstract class implements ExtendedLogger}）。
 *
 * <h2>为什么要手写而不是让生成器铺 438 个桩</h2>
 *
 * <p>{@code AbstractLogger} 是「自定义 logger 的基类」——真实制品里有直接 {@code extends AbstractLogger}
 * 的写法（日志封装、测试替身、桥接第三方日志）。生成器给它的做法是「438 条方法逐条抛
 * {@code UnsupportedOperationException}」，那等于**这个基类一旦被继承，构造就被拒**，而它的语义本来
 * 恰恰是「把工具方法都实现好，只留最小抽象面给子类」。
 *
 * <p>这个仓库的 {@link ExtendedLogger} 已经把全部重载写成 default 方法，并统一落到
 * {@link Logger} 的唯一写出点。所以「基类」在这里只需要<b>什么都不做</b>：
 * 子类实现 {@code getName()}/{@code getLevel()}/{@code isEnabled(Level)}/{@code logMessage(...)}，
 * 其余七八百条重载由接口默认实现转过去——这正是上游 AbstractLogger 的形态，只是实现位置从类挪到了接口。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public abstract class org.apache.logging.log4j.spi.AbstractLogger
 *     implements org.apache.logging.log4j.spi.ExtendedLogger, java.io.Serializable {
 *   public static final java.util.Map LEVELS;
 *   public org.apache.logging.log4j.spi.AbstractLogger();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：类型、{@code public AbstractLogger()} 构造器（上游就是 public）、以及
 * {@code LEVELS} 静态表（级别名 → {@link Level}，上游用它做 {@code Level.toLevel} 的查表；这里给出同名同义的表）。
 *
 * <p><b>没实现</b>：上游本类里的 {@code logIfEnabled} 一族「先判门槛再求值」的优化实现——我们这版由
 * {@link ExtendedLogger} 的 default 方法提供（判据相同：先 {@code isEnabled} 再求值），差别只在这些方法
 * 声明在接口上而不是类上。子类若覆盖，也照常生效。
 */
public abstract class AbstractLogger implements ExtendedLogger, java.io.Serializable {

    private static final long serialVersionUID = 1L;

    /** 上游同名字段：级别名 → {@link Level}。名字是公开契约，模组会直接读它。 */
    public static final java.util.Map<String, Level> LEVELS = java.util.Map.of(
            Level.OFF.name(), Level.OFF,
            Level.FATAL.name(), Level.FATAL,
            Level.ERROR.name(), Level.ERROR,
            Level.WARN.name(), Level.WARN,
            Level.INFO.name(), Level.INFO,
            Level.DEBUG.name(), Level.DEBUG,
            Level.TRACE.name(), Level.TRACE,
            Level.ALL.name(), Level.ALL);

    /** 上游的构造器就是 public：子类在任意包都能继承。 */
    public AbstractLogger() {
    }
}
