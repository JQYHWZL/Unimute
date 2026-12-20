package org.apache.logging.log4j.core.config;

import org.apache.logging.log4j.Level;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.LoggerConfig}：
 * 单个 logger 的配置（名字 + 级别 + 是否可加）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.config.LoggerConfig
 *     extends org.apache.logging.log4j.core.filter.AbstractFilterable
 *     implements org.apache.logging.log4j.core.impl.LocationAware {
 *   public static final java.lang.String ROOT;
 *   public org.apache.logging.log4j.core.config.LoggerConfig();
 *   public org.apache.logging.log4j.core.config.LoggerConfig(java.lang.String, org.apache.logging.log4j.Level, boolean);
 *   public java.lang.String getName();
 *   public org.apache.logging.log4j.Level getLevel();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #ROOT}（上游取值 {@code ""}）、两个构造器、{@link #getName()}、{@link #getLevel()}。
 *
 * <p><b>没实现</b>：父类 {@code AbstractFilterable} 与 {@code LocationAware}（两族语料零引用），
 * 以及 appender 管理（{@code addAppender}/{@code getAppenders}/{@code setLevel} 之外的配置项）——
 * 本宿主没有配置树，把这些方法声明成空体会让「配了 appender 却没生效」变得无声。
 */
public class LoggerConfig {

    public static final String ROOT = "";

    private final String name;

    private final Level level;

    private final boolean additive;

    public LoggerConfig() {
        this(ROOT, null, true);
    }

    public LoggerConfig(String name, Level level, boolean additive) {
        this.name = name == null ? ROOT : name;
        this.level = level;
        this.additive = additive;
    }

    public String getName() {
        return name;
    }

    public Level getLevel() {
        return level;
    }

    /** 上游 {@code isAdditive()}：这个 logger 是否把事件继续往父级传。 */
    public boolean isAdditive() {
        return additive;
    }
}
