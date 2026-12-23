package org.apache.logging.log4j.core.config;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LoggerContext;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.Configurator}：
 * 静态入口，用来「按配置初始化 / 改某个 logger 的级别 / 重配」。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public final class org.apache.logging.log4j.core.config.Configurator {
 *   public static org.apache.logging.log4j.core.LoggerContext initialize(java.lang.ClassLoader,
 *       org.apache.logging.log4j.core.config.ConfigurationSource);
 *   public static void setLevel(java.lang.String, org.apache.logging.log4j.Level);
 *   public static void setRootLevel(org.apache.logging.log4j.Level);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #setLevel(String, Level)} 与 {@link #setRootLevel(Level)}——它们是**级别设置**，
 * 只碰我们真有的那张 logger 表；语义按上游：名字对上就改那一格，对不上就什么都不做（上游同样不抛）。
 *
 * <p><b>没实现</b>：{@code initialize(...)} 一族（四个重载）。它们要按配置源装配整个 log4j-core，
 * 这里**抛 {@link UnsupportedOperationException}** 并说明原因：返回 {@code null} 会被当成「初始化失败」，
 * 返回一个空 {@link LoggerContext} 会被当成「初始化成功但没配置」——两种都比明说更糟。
 */
public final class Configurator {

    private Configurator() {
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主不装配 log4j-core 配置（见类注释）
     */
    public static LoggerContext initialize(ClassLoader loader, ConfigurationSource source) {
        throw unsupported();
    }

    /** 上游语义：把某个已存在的 logger 的级别改掉；名字不存在时什么都不做。 */
    public static void setLevel(String loggerName, Level level) {
        LoggerContext context = ACTIVE;
        if (loggerName == null) {
            throw new IllegalArgumentException("loggerName 不得为空：空名字在上游等于根 logger，别在这里猜");
        }
        context.getLogger(loggerName).setLevel(level);
    }

    /** 根 logger 的级别（名字按上游是空串）。 */
    public static void setRootLevel(Level level) {
        ACTIVE.getRootLogger().setLevel(level);
    }

    /** 本宿主实际在用的那个上下文：{@code LogManager} 与它共用同一张 logger 表。 */
    private static final LoggerContext ACTIVE = new LoggerContext("unimute");

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "org.apache.logging.log4j.core.config.Configurator: 本宿主不装配 log4j-core 配置"
                        + "（日志直接送标准输出），initialize(...) 不可用；setLevel/setRootLevel 可用");
    }
}
