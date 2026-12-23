package org.apache.logging.log4j.core.pattern;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.core.pattern.AbstractPatternConverter}：
 * 所有 pattern converter 的公共父类，只负责「名字 + 样式类」两个字段。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public abstract class AbstractPatternConverter implements PatternConverter {
 *   protected static final org.apache.logging.log4j.Logger LOGGER;
 *   private final String name;
 *   private final String style;
 *   protected AbstractPatternConverter(String name, String style);
 *   public final String getName();
 *   public String getStyleClass(Object event);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个字段、构造器、{@link #getName()}（{@code final}，上游也是 final）、
 * {@link #getStyleClass(Object)}（答构造时给的样式类，与上游同）。
 *
 * <p><b>没实现</b>：{@code format(Object, StringBuilder)}——那是子类的职责，本类是抽象的。
 */
public abstract class AbstractPatternConverter implements PatternConverter {

    /** 上游同名 protected 字段：converter 自己的日志器（走我们自己的 LogManager）。 */
    protected static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger(AbstractPatternConverter.class);

    private final String name;

    private final String style;

    protected AbstractPatternConverter(String name, String style) {
        this.name = name;
        this.style = style;
    }

    @Override
    public final String getName() {
        return name;
    }

    @Override
    public String getStyleClass(Object event) {
        return style;
    }
}
