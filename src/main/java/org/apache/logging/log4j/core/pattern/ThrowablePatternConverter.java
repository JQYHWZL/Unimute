package org.apache.logging.log4j.core.pattern;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.impl.ThrowableFormatOptions;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.core.pattern.ThrowablePatternConverter}：
 * {@code %throwable}/{@code %ex} 的实现——把事件的异常栈写进输出。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public class ThrowablePatternConverter extends LogEventPatternConverter {
 *   protected final List&lt;PatternFormatter&gt; formatters;
 *   protected final ThrowableFormatOptions options;
 *   protected ThrowablePatternConverter(String name, String style, String[] options);
 *   protected ThrowablePatternConverter(String name, String style, String[] options, Configuration config);
 *   public static ThrowablePatternConverter newInstance(Configuration config, String[] options);
 *   public void format(LogEvent event, StringBuilder buffer);
 *   public boolean handlesThrowable();   // true
 *   public String getSuffix();           // 选项里的后缀
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器、{@link #newInstance}、{@link #format}（真的把栈写出去：优先
 * {@code event.getThrown()}，其次消息自带的异常；行数按 {@link ThrowableFormatOptions#getLines()}
 * 截断、分隔符用选项里的那个）、{@link #handlesThrowable()}（答 {@code true}，上游同）、
 * {@link #getSuffix()}（选项后缀原样答）。
 *
 * <p><b>没实现</b>：{@code formatters}（{@code %throwable{...}} 里的行内模板 converter 列表）恒为
 * 空列表——行内模板（例如 {@code %throwable{|className,methodName}} 那种逐帧模板）我们还没做，
 * 这一段差异写在字段 javadoc 上，不假装它在工作：没有模板时输出是完整的栈文本，不会少内容。
 */
public class ThrowablePatternConverter extends LogEventPatternConverter {

    /**
     * 上游：行内模板 converter 列表。我们是空表（见类注释「没实现」）。
     */
    protected final List<PatternFormatter> formatters = new ArrayList<>();

    /** 上游：解析后的选项。 */
    protected final ThrowableFormatOptions options;

    protected ThrowablePatternConverter(String name, String style, String[] options) {
        super(name, style);
        this.options = ThrowableFormatOptions.newInstance(options);
    }

    protected ThrowablePatternConverter(String name, String style, String[] options, Configuration config) {
        this(name, style, options);
    }

    public static ThrowablePatternConverter newInstance(Configuration config, String[] options) {
        return new ThrowablePatternConverter("Throwable", "throwable", options, config);
    }

    @Override
    public void format(LogEvent event, StringBuilder buffer) {
        Throwable thrown = event.getThrown();
        if (thrown == null && event.getMessage() != null) {
            thrown = event.getMessage().getThrowable();
        }
        if (thrown == null) {
            return;
        }
        String sep = options.getSeparator();
        StringWriter writer = new StringWriter();
        try (PrintWriter print = new PrintWriter(writer)) {
            thrown.printStackTrace(print);
        }
        String text = writer.toString().replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = text.split("\n", -1);
        int limit = options.allLines() ? lines.length : Math.min(options.getLines(), lines.length);
        for (int index = 0; index < limit; index++) {
            if (index > 0) {
                buffer.append(sep);
            }
            buffer.append(lines[index]);
        }
        String suffix = options.getSuffix();
        if (!suffix.isEmpty()) {
            buffer.append(suffix);
        }
    }

    @Override
    public boolean handlesThrowable() {
        return true;
    }

    /** 上游：选项里的后缀（例如 {@code %throwable{full}abc} 里的 {@code abc}）。 */
    public String getSuffix() {
        return options.getSuffix();
    }

    /** 上游 {@code getOptions()}：解析后的选项对象。 */
    public ThrowableFormatOptions getOptions() {
        return options;
    }
}
