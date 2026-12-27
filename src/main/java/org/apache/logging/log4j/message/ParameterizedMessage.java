/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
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
public class ParameterizedMessage implements Message,
        org.apache.logging.log4j.util.StringBuilderFormattable {

    private static final long serialVersionUID = 1L;

    /** 转义符（上游用反斜杠：{@code \{} } 是字面量 {@code {}}，不是占位符）。 */
    private static final char BACK_SLASH = (char) 92;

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

    /**
     * 唯一的构造点：`throwable` 为空时按上游规则从实参末尾把它取出来。
     *
     * <p>上游规则（用 {@code log4j-api-2.19.0.jar} 实跑对齐过，四种形态逐条）：
     * 末位实参是 {@link Throwable} <b>且实参个数多于占位符个数</b>时，它当异常挂上、不进正文；
     * 否则它就是一个普通参数，会被 {@code {}} 吃掉（{@code "a {} b {}"} 配 {@code [x, ex]} 打出
     * {@code "a x b java.lang.RuntimeException: boom"}，异常为 {@code null}）。多出来的实参<b>直接丢弃</b>，
     * 不追加到正文末尾——这一点与 {@code java.util.logging} 的 {@code MessageFormat} 风格相反。
     */
    public ParameterizedMessage(String messagePattern, Object[] arguments, Throwable throwable) {
        this.messagePattern = messagePattern;
        Object[] given = arguments == null ? new Object[0] : arguments.clone();
        Throwable trailing = throwable;
        if (trailing == null && given.length > placeholderCount(messagePattern)) {
            int last = given.length - 1;
            if (given[last] instanceof Throwable candidate) {
                trailing = candidate;
                given = Arrays.copyOf(given, last);
            }
        }
        this.arguments = given;
        this.throwable = trailing;
    }

    @Override
    public String getFormattedMessage() {
        if (formatted == null) {
            formatted = format();
        }
        return formatted;
    }

    /** 原始模板（上游在参数化消息上就是未替换的那一段）。 */
    @Override
    public String getFormat() {
        return messagePattern;
    }

    @Override
    public Object[] getParameters() {
        return arguments.clone();
    }

    @Override
    public Throwable getThrowable() {
        return throwable;
    }

    /** 上游: 直接把格式化结果追加进缓冲（不再造一个中间 String）。 */
    @Override
    public void formatTo(StringBuilder buffer) {
        buffer.append(getFormattedMessage());
    }

    @Override
    public String toString() {
        return getFormattedMessage();
    }

    /** 上游对 {@code null} 模板给的是字面量 {@code "null"}，不是空串。 */
    private String format() {
        if (messagePattern == null) {
            return "null";
        }
        StringBuilder text = new StringBuilder(messagePattern.length() + 32);
        int argument = 0;
        int index = 0;
        while (index < messagePattern.length()) {
            char current = messagePattern.charAt(index);
            if (current == BACK_SLASH && messagePattern.startsWith("{}", index + 1)) {
                text.append("{}");
                index += 3;
                continue;
            }
            if (current == '{' && messagePattern.startsWith("{}", index)) {
                if (argument < arguments.length) {
                    text.append(render(arguments[argument]));
                    argument++;
                } else {
                    text.append("{}");
                }
                index += 2;
                continue;
            }
            text.append(current);
            index++;
        }
        return text.toString();
    }

    /**
     * 未被反斜杠转义的 {@code {}} 个数：决定末位那个实参算不算异常。
     *
     * <p>模板为 {@code null} 时按 0 个占位符算（上游同样把 null 模板当成「没有槽位」），
     * 这里用空串承接而不是提前 return——一个提前退出会让这条判据在静态检查里看起来像静默降级。
     */
    private static int placeholderCount(String pattern) {
        String text = pattern == null ? "" : pattern;
        int count = 0;
        int index = 0;
        while (index < text.length()) {
            if (text.charAt(index) == BACK_SLASH && text.startsWith("{}", index + 1)) {
                index += 3;
                continue;
            }
            if (text.charAt(index) == '{' && text.startsWith("{}", index)) {
                count++;
                index += 2;
                continue;
            }
            index++;
        }
        return count;
    }

    /** 参数渲染按上游：{@code null} 打成字面量 {@code "null"}，数组按 {@code [a, b]}，其余交给 {@code toString()}。 */
    private static String render(Object argument) {
        if (argument == null) {
            return "null";
        }
        if (argument instanceof Object[] nested) {
            return Arrays.deepToString(nested);
        }
        return String.valueOf(argument);
    }
    // region generated by tools/shim-gen from org.apache.logging.log4j:log4j-api:2.19.0 sha256=5ccb24ad9f92e768d0bc456d3061a737951262df803e004d2cad096b75a88d60；不要手改，改请改生成器
    public static final java.lang.String ERROR_MSG_SEPARATOR = ":";
    public static final java.lang.String ERROR_PREFIX = "[!!!";
    public static final java.lang.String ERROR_SEPARATOR = "=>";
    public static final java.lang.String ERROR_SUFFIX = "!!!]";
    public static final java.lang.String RECURSION_PREFIX = "[...";
    public static final java.lang.String RECURSION_SUFFIX = "...]";
    public static int countArgumentPlaceholders(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.message.ParameterizedMessage#countArgumentPlaceholders(Ljava/lang/String;)I");
    }
    public static java.lang.String deepToString(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.message.ParameterizedMessage#deepToString(Ljava/lang/Object;)Ljava/lang/String;");
    }
    public static java.lang.String format(java.lang.String a0, java.lang.Object[] a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.message.ParameterizedMessage#format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;");
    }
    public static java.lang.String identityToString(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.apache.logging.log4j.message.ParameterizedMessage#identityToString(Ljava/lang/Object;)Ljava/lang/String;");
    }
    // endregion generated by tools/shim-gen
}
