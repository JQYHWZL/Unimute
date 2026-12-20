// SEMANTICS-HANDWRITTEN: 本类由 tools/shimgen 生成骨架，但成员体是**手写的真实现**（log4j 2.19.0 语义）。
// 重新生成前请把本文件纳入 shimgen 的「语义实现」名单，否则桩体会覆盖掉这里的实现，
// 而覆盖后的症状是「模组静态初始化撞 SHIM_MEMBER_UNIMPLEMENTED」——solmaid 就是这么被误判成 MOD_DEFECT 的。

package org.apache.logging.log4j.util;

import java.util.Iterator;
import java.util.Locale;

public class Strings {
    public static final java.lang.String EMPTY = "";
    public static final java.lang.String[] EMPTY_ARRAY = new java.lang.String[0];
    public static final java.lang.String LINE_SEPARATOR = System.lineSeparator();

    public Strings() {
        // 上游这个类是工具类，构造器可调用且什么都不做（log4j 2.19 里是隐式 public 构造）。
    }

    public static java.lang.String dquote(java.lang.String a0) {
        return a0 == null ? null : "\"" + a0 + "\"";
    }

    public static boolean isBlank(java.lang.String a0) {
        return a0 == null || isBlankText(a0);
    }

    public static boolean isEmpty(java.lang.CharSequence a0) {
        return a0 == null || a0.length() == 0;
    }

    public static boolean isNotBlank(java.lang.String a0) {
        return !isBlank(a0);
    }

    public static boolean isNotEmpty(java.lang.CharSequence a0) {
        return !isEmpty(a0);
    }

    public static java.lang.String join(java.lang.Iterable<?> a0, char a1) {
        return a0 == null ? null : join(a0.iterator(), a1);
    }

    public static java.lang.String join(java.util.Iterator<?> a0, char a1) {
        return a0 == null ? null : joinEach(a0, a1);
    }

    /** 上游语义：{@code null} 元素写成 {@code "null"}（与 {@link String#valueOf(Object)} 同口径）。 */
    private static java.lang.String joinEach(java.util.Iterator<?> iterator, char separator) {
        StringBuilder text = new StringBuilder();
        boolean first = true;
        while (iterator.hasNext()) {
            if (!first) {
                text.append(separator);
            }
            Object each = iterator.next();
            text.append(each == null ? "null" : each.toString());
            first = false;
        }
        return text.toString();
    }

    public static java.lang.String[] splitList(java.lang.String a0) {
        return a0 == null ? EMPTY_ARRAY : splitOnCommas(a0);
    }

    public static java.lang.String left(java.lang.String a0, int a1) {
        return a0 == null ? null : (a1 < 0 ? "" : (a0.length() <= a1 ? a0 : a0.substring(0, a1)));
    }

    public static java.lang.String quote(java.lang.String a0) {
        return a0 == null ? null : "'" + a0 + "'";
    }

    public static java.lang.String trimToNull(java.lang.String a0) {
        return a0 == null ? null : emptyToNull(a0.trim());
    }

    /** 上游语义：trim 之后为空串就是「没有值」，答 {@code null}。 */
    private static java.lang.String emptyToNull(java.lang.String trimmed) {
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static java.lang.String toRootLowerCase(java.lang.String a0) {
        return a0 == null ? null : a0.toLowerCase(Locale.ROOT);
    }

    public static java.lang.String toRootUpperCase(java.lang.String a0) {
        return a0 == null ? null : a0.toUpperCase(Locale.ROOT);
    }

    public static java.lang.String concat(java.lang.String a0, java.lang.String a1) {
        if (a0 == null) {
            return a1;
        }
        return a1 == null ? a0 : a0 + a1;
    }

    public static java.lang.String repeat(java.lang.String a0, int a1) {
        return a0 == null ? null : (a1 <= 0 ? EMPTY : a0.repeat(a1));
    }

    /** 上游语义：任一字符是空白即算空（与 {@code String#isBlank} 同口径，比 {@code trim().isEmpty()} 更严）。 */
    private static boolean isBlankText(java.lang.CharSequence text) {
        for (int index = 0; index < text.length(); index++) {
            if (!Character.isWhitespace(text.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /** 上游语义：按逗号切分、每段 {@code trim}、丢掉空段；没有逗号时返回单元素数组。 */
    private static java.lang.String[] splitOnCommas(java.lang.String text) {
        java.util.List<java.lang.String> parts = new java.util.ArrayList<>();
        for (java.lang.String each : text.split(",")) {
            java.lang.String trimmed = each.trim();
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
        return parts.isEmpty() ? EMPTY_ARRAY : parts.toArray(EMPTY_ARRAY);
    }
}
