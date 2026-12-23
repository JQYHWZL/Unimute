package org.apache.logging.log4j.core.pattern;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.core.pattern.LogEventPatternConverter}：
 * 只处理 {@code LogEvent} 的 converter 基类。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public abstract class LogEventPatternConverter extends AbstractPatternConverter {
 *   protected LogEventPatternConverter(String name, String style);
 *   public abstract void format(org.apache.logging.log4j.core.LogEvent, StringBuilder);
 *   public void format(Object, StringBuilder);      // 只在 obj 是 LogEvent 时转发
 *   public boolean handlesThrowable();              // false
 *   public boolean isVariable();                    // false
 * }
 * </pre>
 *
 * <p><b>实现了</b>：构造器、{@link #format(Object, StringBuilder)}（上游语义：{@code Object} 是
 * {@code LogEvent} 才转给 {@link #format(org.apache.logging.log4j.core.LogEvent, StringBuilder)}，
 * 否则什么也不做——上游这里就是 {@code if (obj instanceof LogEvent)}），
 * {@link #handlesThrowable()} 与 {@link #isVariable()} 都答 {@code false}（上游默认）。
 *
 * <p><b>没实现</b>：{@code format(LogEvent, StringBuilder)} 是抽象方法，由子类（如
 * {@code ThrowablePatternConverter}、{@code MessagePatternConverter}）实现。
 */
public abstract class LogEventPatternConverter extends AbstractPatternConverter {

    protected LogEventPatternConverter(String name, String style) {
        super(name, style);
    }

    public abstract void format(org.apache.logging.log4j.core.LogEvent event, StringBuilder toAppendTo);

    /**
     * 上游语义：传进来的对象确实是 {@code LogEvent} 时才转发。
     *
     * <p>不是 {@code LogEvent} 的对象在这里被忽略——这是上游的行为（pattern 链里只有 LogEvent 会走到这里），
     * 不是我们吞掉了什么。
     */
    @Override
    public void format(Object obj, StringBuilder output) {
        if (obj instanceof org.apache.logging.log4j.core.LogEvent) {
            format((org.apache.logging.log4j.core.LogEvent) obj, output);
        }
    }

    /** 上游默认 {@code false}：本类不处理 throwable。 */
    public boolean handlesThrowable() {
        return false;
    }

    /** 上游默认 {@code false}：本类不是变量。 */
    public boolean isVariable() {
        return false;
    }
}
