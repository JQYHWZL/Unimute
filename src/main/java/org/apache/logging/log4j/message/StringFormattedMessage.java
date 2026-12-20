package org.apache.logging.log4j.message;

import java.util.Arrays;
import java.util.Locale;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.StringFormattedMessage}
 * （{@code class}，{@code implements Message}）。
 *
 * <p>{@code %s} 风格的消息：{@code LogManager.getFormatterLogger(...)} 拿到的日志器用它，
 * 于是 {@code LOGGER.info("%s of %d", name, count)} 走 {@link String#format} 而不是 {@code {}} 替换。
 * 两种风格必须分得开——把 {@code %s} 当成普通文本原样打出去，模组看到的日志会全是占位符。
 *
 * <p>与上游一致的细节：缺省 locale 是 {@link Locale#getDefault(Locale.Category)}（{@code FORMAT} 那一档），
 * 参数数组在构造时复制，{@code getParameters()} 返回副本。
 */
public class StringFormattedMessage implements Message {

    private static final long serialVersionUID = 1L;

    private final Locale locale;

    private final String messagePattern;

    private final Object[] parameters;

    private String formatted;

    /** 用运行环境缺省的 {@code FORMAT} locale 格式化（上游 {@code (String, Object…)} 重载）。 */
    public StringFormattedMessage(final String messagePattern, final Object... parameters) {
        this(Locale.getDefault(Locale.Category.FORMAT), messagePattern, parameters);
    }

    /** 用指定 locale 格式化（上游 {@code (Locale, String, Object…)} 重载）。 */
    public StringFormattedMessage(final Locale locale, final String messagePattern, final Object... parameters) {
        this.locale = locale == null ? Locale.getDefault(Locale.Category.FORMAT) : locale;
        this.messagePattern = messagePattern;
        this.parameters = parameters == null ? new Object[0] : parameters.clone();
    }

    @Override
    public String getFormattedMessage() {
        if (formatted == null) {
            formatted = formatMessage(messagePattern, parameters);
        }
        return formatted;
    }

    @Override
    public String getFormat() {
        return messagePattern;
    }

    @Override
    public Object[] getParameters() {
        return parameters.clone();
    }

    /**
     * 这条消息不带异常：{@code %s} 风格里没有「末位实参是异常」这条约定（那条只属于 {@code {}} 风格），
     * 把异常当普通参数打出来才是上游行为。
     */
    @Override
    public Throwable getThrowable() {
        return null;
    }

    /** 真正的格式化点；子类可换（上游同签名 {@code protected} 成员）。 */
    protected String formatMessage(final String format, final Object... arguments) {
        return String.format(locale, format, arguments);
    }

    @Override
    public boolean equals(final Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof StringFormattedMessage that)) {
            return false;
        }
        return java.util.Objects.equals(locale, that.locale)
                && java.util.Objects.equals(messagePattern, that.messagePattern)
                && Arrays.equals(parameters, that.parameters);
    }

    @Override
    public int hashCode() {
        int hash = java.util.Objects.hashCode(locale);
        hash = 31 * hash + java.util.Objects.hashCode(messagePattern);
        return 31 * hash + Arrays.hashCode(parameters);
    }

    @Override
    public String toString() {
        return getFormattedMessage();
    }
}
