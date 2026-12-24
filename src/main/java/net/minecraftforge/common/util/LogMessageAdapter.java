package net.minecraftforge.common.util;

import java.util.function.Consumer;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.util.StringBuilderFormattable;

/**
 * 把「往 StringBuilder 里写日志」包成 Log4j2 的 {@link Message}（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.common.util.LogMessageAdapter}，成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code record LogMessageAdapter(Consumer<StringBuilder> builder) implements Message,
 * StringBuilderFormattable}：{@code formatTo(StringBuilder)} 直接把 builder 交给 {@code builder}；
 * {@code getFormattedMessage()}/{@code getFormat()} 都返回空串、{@code getParameters()} 返回静态空数组、
 * {@code getThrowable()} 返回 {@code null}（上游就是这些常量，照抄）；{@code adapt(Consumer)} 是一个
 * 构造 {@link Message} 的工厂。
 *
 * <p><b>实现了</b>：全部（纯格式化包装，语义逐条对上）。
 * <b>没实现</b>：无。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public record LogMessageAdapter(Consumer<StringBuilder> builder) implements Message, StringBuilderFormattable {

    private static final Object[] EMPTY = new Object[0];

    @Override
    public String getFormattedMessage() {
        return "";
    }

    @Override
    public String getFormat() {
        return "";
    }

    @Override
    public Object[] getParameters() {
        return EMPTY;
    }

    @Override
    public Throwable getThrowable() {
        return null;
    }

    @Override
    public void formatTo(StringBuilder buffer) {
        builder.accept(buffer);
    }

    public static Message adapt(Consumer<StringBuilder> builder) {
        return new LogMessageAdapter(builder);
    }
}
