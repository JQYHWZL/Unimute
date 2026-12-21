package org.apache.logging.log4j.util;

/**
 * 上游 log4j-api 2.19.0 的 {@code org.apache.logging.log4j.util.StringBuilderFormattable}：
 * 「能把自己写进一个 {@link StringBuilder}」的消息/字符串形态。
 *
 * <p>上游 {@code javap} 原文只有一个成员：{@code void formatTo(StringBuilder)}。
 * 模组与 log4j 自己的 layout 都按这个接口问「不再多造一个 String 能不能直接写」；
 * 没有这个类型，那条判型永远为假，我们的 {@code SimpleMessage}/{@code ParameterizedMessage} 也就
 * 只能被当成普通 {@code Object} 拼字符串。
 */
public interface StringBuilderFormattable {

    void formatTo(StringBuilder buffer);
}
