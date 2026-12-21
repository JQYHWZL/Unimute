package org.apache.logging.log4j.core.pattern;

import java.util.regex.Pattern;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.pattern.PatternFormatter}：
 * 「一个转换符 + 它的选项」在一次格式化里的执行者。
 *
 * <h2>为什么只开这一个口</h2>
 *
 * <p>它是 {@link org.apache.logging.log4j.core.layout.PatternSelector#getFormatters} 的返回元素类型，
 * 所以那个签名要能声明就必须有它。上游本类的公开面绑定 {@code Converter}（一个带
 * {@code format(LogEvent, StringBuilder)} 与状态机的抽象类），语料对 {@code Converter} 零引用。
 *
 * <p><b>实现了</b>：{@link #format(Object, StringBuilder)} 的声明（把一条事件按本转换符追加进 builder）。
 * <b>没实现</b>：{@code Converter} 一族与 {@code toSerializable}——理由同上。
 *
 * <p>本类**不提供公开构造器**（上游同样没有：实例由 {@code PatternParser} 造），所以模组拿不到实例，
 * 也就不会在一条半实现的格式化路径上跑。
 */
public class PatternFormatter {

    /** 上游: 这条格式化器的原文（{@code %-5p} 这种）。 */
    private final String pattern;

    protected PatternFormatter() {
        this(null);
    }

    protected PatternFormatter(String pattern) {
        this.pattern = pattern;
    }

    /**
     * 把一条事件格式化后追加进 {@code buffer}（上游的语义：追加，不替换）。
     *
     * <p>上游转调自己持有的 {@code PatternConverter}；我们没有 {@code pattern/**} 那一族转换器，
     * 所以带码抛——类本身保持与上游一样是**具体类**（类头那一位是形状闸门判的），
     * 而这个方法要的东西我们没有，绝不编一个空串追加进去。
     */
    public void format(Object event, StringBuilder buffer) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                + "unimute 垫片未实现 PatternFormatter#format：PatternConverter 一族我们没有作答");
    }

    /** 上游的 {@code getPattern()}：转换符 + 选项的原文（例如 {@code %-5p}）。 */
    public String getPattern() {
        return this.pattern;
    }

    /** 供 {@link org.apache.logging.log4j.core.layout.PatternSelector} 的实现方参考：不做正则编译。 */
    protected static Pattern compile(String regex) {
        return Pattern.compile(regex);
    }
}
