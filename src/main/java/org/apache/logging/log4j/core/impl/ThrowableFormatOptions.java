package org.apache.logging.log4j.core.impl;

import java.util.List;
import org.apache.logging.log4j.core.pattern.TextRenderer;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.core.impl.ThrowableFormatOptions}：
 * {@code %throwable} converter 的「选项解析结果」——行数、分隔符、后缀、忽略的包。
 *
 * <h2>对齐情况（{@code javap -p} 原文，2.19.0）</h2>
 *
 * <pre>
 * public final class ThrowableFormatOptions {
 *   public static final String CLASS_NAME, METHOD_NAME, LINE_NUMBER, FILE_NAME, MESSAGE, LOCALIZED_MESSAGE;
 *   protected ThrowableFormatOptions(int lines, String separator, List&lt;String&gt; ignorePackages, TextRenderer renderer, String suffix);
 *   protected ThrowableFormatOptions(List&lt;String&gt; packages);
 *   protected ThrowableFormatOptions();
 *   public int getLines();  public String getSeparator();  public TextRenderer getTextRenderer();
 *   public List&lt;String&gt; getIgnorePackages();
 *   public boolean allLines();  public boolean anyLines();  public int minLines(int);  public boolean hasPackages();
 *   public String toString();  public static ThrowableFormatOptions newInstance(String[] options);  public String getSuffix();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上面全部成员。解析口径照上游的选项文法：
 * {@code none} → 0 行；{@code short} → 2 行；{@code full} → 不限行；纯数字 N → N 行；
 * 其余串按 {@code |} 切分：名字含 {@code .} 或 {@code $} 的进忽略包，含 {@code \n}/{@code \r} 的当分隔符，
 * 与 {@code MESSAGE}/{@code CLASS_NAME}/{@code METHOD_NAME}/{@code LINE_NUMBER}/{@code FILE_NAME}/
 * {@code LOCALIZED_MESSAGE} 之一匹配的当「行内模板」，余下的串当后缀。
 *
 * <p><b>没实现</b>：无（行内模板只在 {@code toString()} 里原样回显；真正按模板拼行是 converter 的活）。
 */
public final class ThrowableFormatOptions {

    /** 上游：不限制行数。 */
    protected static final int DEFAULT_LINES = Integer.MAX_VALUE;

    public static final String CLASS_NAME = "className";

    public static final String METHOD_NAME = "methodName";

    public static final String LINE_NUMBER = "lineNumber";

    public static final String FILE_NAME = "fileName";

    public static final String MESSAGE = "message";

    public static final String LOCALIZED_MESSAGE = "localizedMessage";

    private static final String FULL = "full";

    private static final String NONE = "none";

    private static final String SHORT = "short";

    private final int lines;

    private final String separator;

    private final String suffix;

    private final List<String> ignorePackages;

    private final TextRenderer textRenderer;

    protected ThrowableFormatOptions(int lines, String separator, List<String> ignorePackages,
            TextRenderer textRenderer, String suffix) {
        this.lines = lines;
        this.separator = separator == null ? System.lineSeparator() : separator;
        this.ignorePackages = ignorePackages == null ? List.of() : List.copyOf(ignorePackages);
        this.textRenderer = textRenderer;
        this.suffix = suffix == null ? "" : suffix;
    }

    protected ThrowableFormatOptions(List<String> packages) {
        this(DEFAULT_LINES, null, packages, null, null);
    }

    protected ThrowableFormatOptions() {
        this(DEFAULT_LINES, null, null, null, null);
    }

    public int getLines() {
        return lines;
    }

    public String getSeparator() {
        return separator;
    }

    public TextRenderer getTextRenderer() {
        return textRenderer;
    }

    public List<String> getIgnorePackages() {
        return ignorePackages;
    }

    public boolean allLines() {
        return lines == DEFAULT_LINES;
    }

    public boolean anyLines() {
        return lines > 0;
    }

    public int minLines(int maxLines) {
        return allLines() ? maxLines : Math.min(lines, maxLines);
    }

    public boolean hasPackages() {
        return !ignorePackages.isEmpty();
    }

    public String getSuffix() {
        return suffix;
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        builder.append('{').append("lines:").append(allLines() ? "all" : Integer.toString(lines));
        builder.append(",separator:").append(separator.isEmpty() ? "null" : "\\n");
        if (hasPackages()) {
            builder.append(",ignore:").append(String.join(",", ignorePackages));
        }
        if (!suffix.isEmpty()) {
            builder.append(",suffix:").append(suffix);
        }
        return builder.append('}').toString();
    }

    /**
     * 上游 {@code newInstance(String[])}：把 {@code %throwable{...}} 里的选项串解析成本对象。
     *
     * <p>{@code null} 或空数组 → 缺省（全行、系统行分隔符、不过滤包）。
     */
    public static ThrowableFormatOptions newInstance(String[] options) {
        if (options == null || options.length == 0) {
            return new ThrowableFormatOptions();
        }
        String joined = String.join(",", options);
        String[] parts = joined.split("\\|");
        int lines = DEFAULT_LINES;
        String separator = null;
        String suffix = "";
        List<String> packages = new java.util.ArrayList<>();
        for (String part : parts) {
            String option = part.trim();
            if (option.isEmpty()) {
                continue;
            }
            if (FULL.equalsIgnoreCase(option)) {
                lines = DEFAULT_LINES;
                continue;
            }
            if (NONE.equalsIgnoreCase(option)) {
                lines = 0;
                continue;
            }
            if (SHORT.equalsIgnoreCase(option)) {
                lines = 2;
                continue;
            }
            if (option.chars().allMatch(Character::isDigit)) {
                lines = Integer.parseInt(option);
                continue;
            }
            if (option.contains("\\n") || option.contains("\n") || option.contains("\\r")) {
                separator = option.replace("\\n", "\n").replace("\\r", "\r");
                continue;
            }
            boolean template = option.contains("{" + CLASS_NAME) || option.contains("{" + METHOD_NAME)
                    || option.contains("{" + LINE_NUMBER) || option.contains("{" + FILE_NAME)
                    || option.contains("{" + MESSAGE) || option.contains("{" + LOCALIZED_MESSAGE)
                    || option.startsWith(CLASS_NAME) || option.startsWith(METHOD_NAME)
                    || option.startsWith(LINE_NUMBER) || option.startsWith(FILE_NAME)
                    || option.startsWith(MESSAGE) || option.startsWith(LOCALIZED_MESSAGE);
            if (template) {
                suffix = option;
                continue;
            }
            if (option.indexOf('.') >= 0 || option.indexOf('$') >= 0) {
                packages.add(option);
                continue;
            }
            suffix = option;
        }
        return new ThrowableFormatOptions(lines, separator, packages, null, suffix);
    }
}
