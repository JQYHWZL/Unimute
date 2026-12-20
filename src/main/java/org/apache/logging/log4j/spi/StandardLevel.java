package org.apache.logging.log4j.spi;

/**
 * upstream: log4j2 2.19.0 {@code org.apache.logging.log4j.spi.StandardLevel}
 *
 * <p>八个标准级别的枚举。存在的理由是**签名**：{@code org.apache.logging.log4j.Level#getStandardLevel()}
 * 在上游返回本类型，模组的字节码里写着这个描述符；不提供它，调用点就是 {@code NoSuchMethodError}。
 *
 * <p>语义按上游：{@link #intLevel()} 的数值与 {@code Level} 常量同向（{@code OFF} 最小、{@code ALL} 最大），
 * {@link #getStandardLevel(int)} 按数值找最接近的一档（数值比 {@code OFF} 小给 {@code OFF}、
 * 比 {@code ALL} 大给 {@code ALL}），{@code LEVELSET} 是八档的枚举集合。
 */
public enum StandardLevel {

    OFF(0),
    FATAL(100),
    ERROR(200),
    WARN(300),
    INFO(400),
    DEBUG(500),
    TRACE(600),
    ALL(Integer.MAX_VALUE);

    /** 上游的 {@code LEVELSET}：八档的枚举集合（配置层按它做区间判断）。 */
    public static final java.util.EnumSet<StandardLevel> LEVELSET = java.util.EnumSet.allOf(StandardLevel.class);

    private final int intLevel;

    StandardLevel(final int level) {
        this.intLevel = level;
    }

    /** 数值：越大越详细，与 {@code Level} 常量同向。 */
    public int intLevel() {
        return intLevel;
    }

    /**
     * 按数值取标准级别。
     *
     * <p>上游按「最近的档」作答：用 {@code LEVELSET} 求不小于给定值的最近一档，越界时取端点。
     */
    public static StandardLevel getStandardLevel(final int intLevel) {
        StandardLevel best = OFF;
        for (StandardLevel level : values()) {
            if (level.intLevel <= intLevel && level.intLevel >= best.intLevel) {
                best = level;
            }
        }
        return best;
    }

    /** 数值是否落在 {@code [minLevel, maxLevel]} 内（上游同一判据，闭区间）。 */
    public boolean isInRange(final StandardLevel minLevel, final StandardLevel maxLevel) {
        return intLevel >= minLevel.intLevel && intLevel <= maxLevel.intLevel;
    }
}
