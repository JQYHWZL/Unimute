package org.apache.logging.log4j.message;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.message.SimpleMessage}：一条没有参数的文本消息。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code org/apache/logging/log4j/message/SimpleMessage} 出现在语料的类引用里（那一轮的逐条扫描
 * 记录不入仓）；本类按上游 2.19.0 的公开面声明。
 *
 * <pre>
 * public class org.apache.logging.log4j.message.SimpleMessage
 *     implements org.apache.logging.log4j.message.Message, org.apache.logging.log4j.util.StringBuilderFormattable,
 *                java.lang.CharSequence {
 *   public org.apache.logging.log4j.message.SimpleMessage();
 *   public org.apache.logging.log4j.message.SimpleMessage(java.lang.String);
 *   public org.apache.logging.log4j.message.SimpleMessage(java.lang.CharSequence);
 *   public java.lang.String getFormattedMessage();
 *   public java.lang.String getFormat();
 *   public java.lang.Object[] getParameters();
 *   public java.lang.Throwable getThrowable();
 *   public java.lang.String toString();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员。语义按上游：消息文本就是构造时那一串，{@code getParameters()} 是空数组，
 * {@code getThrowable()} 是 {@code null}（上游用 null 表示「没有异常」，不是缺省值），
 * {@code toString()} 与 {@code getFormattedMessage()} 同值。
 *
 * <p><b>没实现</b>：接口 {@code CharSequence} 与 {@code util.StringBuilderFormattable}。前者要 {@code length/charAt/subSequence} 三条与本类语义无关的转发，后者要 {@code util.StringBuilderFormattable}
 * 这个类型本身——语料里两者都零引用。**没有它们不影响任何被引用的用法**：模组读的是
 * {@code getFormattedMessage()}。
 */
public class SimpleMessage implements Message, CharSequence,
        org.apache.logging.log4j.util.StringBuilderFormattable {

    private static final long serialVersionUID = 1L;

    private final String message;

    public SimpleMessage() {
        this("");
    }

    public SimpleMessage(String message) {
        this.message = message == null ? "" : message;
    }

    public SimpleMessage(CharSequence message) {
        this(message == null ? "" : message.toString());
    }

    @Override
    public String getFormattedMessage() {
        return message;
    }


    /** 上游的 {@code getFormat()} 与 {@code getMessage()} 同值（SimpleMessage 没有占位符）。 */
    @Override
    public String getFormat() {
        return message;
    }

    @Override
    public Object[] getParameters() {
        return new Object[0];
    }

    // ---- CharSequence（上游 SimpleMessage 直接实现它：模组会把它当字符串用） ----

    @Override
    public int length() {
        return this.message.length();
    }

    @Override
    public char charAt(int index) {
        return this.message.charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return this.message.subSequence(start, end);
    }

    // ---- StringBuilderFormattable（上游: 直接把内容追加进缓冲，不再造一个 String） ----

    @Override
    public void formatTo(StringBuilder buffer) {
        buffer.append(this.message);
    }

    @Override
    public Throwable getThrowable() {
        return null;
    }

    @Override
    public String toString() {
        return message;
    }
}
