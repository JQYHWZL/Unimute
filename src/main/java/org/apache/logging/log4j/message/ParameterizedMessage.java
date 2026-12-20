package org.apache.logging.log4j.message;

import java.util.Arrays;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.message.ParameterizedMessage}：
 * {@code "{}"} 占位符的消息，{@code logger.info("a={}", value)} 走的就是它。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.message.ParameterizedMessage
 *     implements org.apache.logging.log4j.message.Message {
 *   public org.apache.logging.log4j.message.ParameterizedMessage(java.lang.String, java.lang.Object);
 *   public org.apache.logging.log4j.message.ParameterizedMessage(java.lang.String, java.lang.Object, java.lang.Object);
 *   public org.apache.logging.log4j.message.ParameterizedMessage(java.lang.String, java.lang.Object...);
 *   public org.apache.logging.log4j.message.ParameterizedMessage(java.lang.String, java.lang.Object[], java.lang.Throwable);
 *   public java.lang.String getFormattedMessage();
 *   public java.lang.String getFormat();
 *   public java.lang.Object[] getParameters();
 *   public java.lang.Throwable getThrowable();
 *   public java.lang.String toString();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员，占位符替换按上游语义**在做 {@code getFormattedMessage()} 时懒做**、
 * 只做一次（上游缓存结果，这里同样只格式化一次）：{@code {}} 依次吃掉一个参数，多余的参数追加在末尾，
 * 参数不足时原位保留 {@code {}}（上游不抛、也不填空串）。
 *
 * <p><b>没实现</b>：接口 {@code util.StringBuilderFormattable}、上游的递归/错误标记常量
 * （{@code RECURSION_PREFIX} 一族）与 {@code (String, String[], Throwable)} 构造器——那一族服务于
 * 参数里再次出现格式化字符串的递归检测，语料零引用；省掉它不会让任何被引用的路径改变行为。
 */
public class ParameterizedMessage implements Message {

    private static final long serialVersionUID = 1L;

    private final String messagePattern;

    private final Object[] arguments;

    private final Throwable throwable;

    private String formatted;

    public ParameterizedMessage(String messagePattern, Object argument) {
        this(messagePattern, new Object[] {argument}, null);
    }

    public ParameterizedMessage(String messagePattern, Object argument0, Object argument1) {
        this(messagePattern, new Object[] {argument0, argument1}, null);
    }

    public ParameterizedMessage(String messagePattern, Object... arguments) {
        this(messagePattern, arguments, null);
    }

    public ParameterizedMessage(String messagePattern, Object[] arguments, Throwable throwable) {
        this.messagePattern = messagePattern == null ? "" : messagePattern;
        this.arguments = arguments == null ? new Object[0] : arguments.clone();
        this.throwable = throwable;
    }

    @Override
    public String getFormattedMessage() {
        if (formatted == null) {
            formatted = format();
        }
        return formatted;
    }

    /** 原始模板（上游 {@code getFormat()} 与 {@code getMessage()} 在参数化消息上是同一个东西）。 */
    @Override
    public String getMessage() {
        return messagePattern;
    }

    public String getFormat() {
        return messagePattern;
    }

    public Object[] getParameters() {
        return arguments.clone();
    }

    @Override
    public Throwable getThrowable() {
        return throwable;
    }

    @Override
    public String toString() {
        return getFormattedMessage();
    }

    private String format() {
        StringBuilder text = new StringBuilder(messagePattern.length() + 32);
        int argument = 0;
        int index = 0;
        while (index < messagePattern.length()) {
            int placeholder = messagePattern.indexOf("{}", index);
            if (placeholder < 0) {
                text.append(messagePattern, index, messagePattern.length());
                break;
            }
            text.append(messagePattern, index, placeholder);
            if (argument < arguments.length) {
                text.append(render(arguments[argument]));
                argument++;
            } else {
                text.append("{}");
            }
            index = placeholder + 2;
        }
        while (argument < arguments.length) {
            text.append(' ').append(render(arguments[argument]));
            argument++;
        }
        return text.toString();
    }

    /** 参数渲染按上游：{@code null} 打成字面量 {@code "null"}，其余交给 {@code toString()}。 */
    private static String render(Object argument) {
        if (argument == null) {
            return "null";
        }
        if (argument instanceof Object[] nested) {
            return Arrays.deepToString(nested);
        }
        return String.valueOf(argument);
    }
}
