package org.apache.logging.log4j.message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.ParameterizedMessageFactory}
 * （{@code final class}，{@code newMessage(String, Object…)} 一族 + {@code INSTANCE}）。
 *
 * <p>这是 {@code Logger} 的默认消息工厂：{@code {}} 占位符那一套。{@code Logger#getMessageFactory()}
 * 答的就是 {@link #INSTANCE}，所以模组自己造消息（{@code logger.info(factory.newMessage("x {}", a))}）
 * 与我们内部造消息走的是同一份实现。
 *
 * <p><b>三种入参的分工按上游</b>：给 {@code String} 的直接是纯文本（{@link SimpleMessage}，
 * <b>不做</b> {@code {}} 替换——上游就是这样，字符串里带花括号不会被当成模板）；给
 * {@code (String, Object…)} 的进 {@link ParameterizedMessage}（替换、转义、末位异常四条规则都在那里）；
 * 给任意对象的按 {@code String.valueOf} 落成文本。
 */
public final class ParameterizedMessageFactory implements MessageFactory {

    /** 无状态的单例（上游同名字段）。 */
    public static final ParameterizedMessageFactory INSTANCE = new ParameterizedMessageFactory();

    /** 上游允许直接 new，语义与 {@link #INSTANCE} 相同。 */
    public ParameterizedMessageFactory() {
    }

    @Override
    public Message newMessage(final Object message) {
        if (message instanceof Message already) {
            return already;
        }
        return new ParameterizedMessage(String.valueOf(message));
    }

    @Override
    public Message newMessage(final String message) {
        return new SimpleMessage(message);
    }

    @Override
    public Message newMessage(final String message, final Object... parameters) {
        return new ParameterizedMessage(message, parameters);
    }

    /** 上游的定长便捷重载：少一次装箱，语义与可变参那条相同。 */
    public Message newMessage(final String message, final Object p0) {
        return new ParameterizedMessage(message, new Object[] {p0});
    }

    /** 上游的定长便捷重载。 */
    public Message newMessage(final String message, final Object p0, final Object p1) {
        return new ParameterizedMessage(message, new Object[] {p0, p1});
    }
}
