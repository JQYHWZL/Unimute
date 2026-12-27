/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.common;

import java.text.FieldPosition;
import java.text.Format;
import java.text.ParsePosition;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import org.apache.commons.lang3.text.ExtendedMessageFormat;

/**
 * 上游 Forge 47.4.28 的 {@code ForgeI18n}：加载期日志与界面用的轻量 i18n（拿不到 locale 资源时的兜底格式）。
 *
 * <p>语义与上游一致：{@code loadLanguageData} 放入模式表，{@code getPattern} 查不到时原样返回入参；
 * {@code parseMessage} 先取模式再按 {@code ExtendedMessageFormat} 格式化（{@code {}}/{@code '} 都没有时直接返回原文）；
 * 格式化异常时回落到原模式；{@code stripControlCodes} 去掉 {@code §} 控制码，
 * {@code stripSpecialChars} 只保留可打印字符（去掉控制码后的非可打印字符）。
 */
public class ForgeI18n {

    private static final Pattern PATTERN_CONTROL_CODE = Pattern.compile("(?i)\u00A7[0-9A-FK-OR]");
    private static Map<String, String> i18n;

    public static String getPattern(String patternName) {
        return i18n == null ? patternName : i18n.getOrDefault(patternName, patternName);
    }

    public static void loadLanguageData(Map<String, String> properties) {
        i18n = properties;
    }

    public static String parseMessage(String i18nMessage, Object... args) {
        String pattern = getPattern(i18nMessage);
        try {
            return parseFormat(pattern, args);
        } catch (IllegalArgumentException e) {
            return pattern;
        }
    }

    public static String parseFormat(String format, Object... args) {
        if (format != null && format.indexOf('{') < 0 && format.indexOf('\'') < 0) {
            return format;
        }
        return new ExtendedMessageFormat(format).format(args);
    }

    public static String stripControlCodes(String text) {
        return PATTERN_CONTROL_CODE.matcher(text).replaceAll("");
    }

    public static String stripSpecialChars(String message) {
        String stripped = stripControlCodes(message);
        StringBuilder out = new StringBuilder(stripped.length());
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if ((c >= 0x20 && c <= 0x7E) || (c >= 0xA0 && c <= 0xFF)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** 上游 {@code CustomReadOnlyFormat}：只写不读的自定义格式（给 modinfo/lower/upper 这类占位符用）。 */
    public static class CustomReadOnlyFormat extends Format {

        private final BiConsumer<StringBuffer, Object> formatter;

        CustomReadOnlyFormat(BiConsumer<StringBuffer, Object> formatter) {
            this.formatter = formatter;
        }

        @Override
        public StringBuffer format(Object obj, StringBuffer toAppendTo, FieldPosition pos) {
            formatter.accept(toAppendTo, obj);
            return toAppendTo;
        }

        @Override
        public Object parseObject(String source, ParsePosition pos) {
            throw new UnsupportedOperationException("Parsing is not supported");
        }
    }
}
