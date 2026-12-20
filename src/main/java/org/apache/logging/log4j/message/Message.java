package org.apache.logging.log4j.message;

import java.io.Serializable;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.Message}
 * （{@code interface}，{@code extends Serializable}，四条成员）。
 *
 * <h2>成员面按上游，一条不多</h2>
 *
 * <p>上游只有这四条：格式化后的正文、原始模板、参数数组、异常。早先这里多声明了一条
 * {@code String getMessage()}——上游<b>没有</b>它，而 {@code FlowMessage} 恰好要求
 * {@code Message getMessage()}（返回类型不同），两条一起声明就是编译期的返回类型冲突。
 * 少声明一条上游没有的成员，比让两个上游类型互相打架便宜。
 *
 * <h2>谁会实现它</h2>
 *
 * <p>我们自己的三份：{@link SimpleMessage}（纯文本）、{@link ParameterizedMessage}（{@code {}} 占位符）、
 * {@link StringFormattedMessage}（{@code %s} 占位符），加上 {@link FlowMessage} 家族的流程消息。
 * {@code Logger} 的每一族重载都先造一条它，再由唯一写出点读 {@link #getFormattedMessage()} 与
 * {@link #getThrowable()}。
 */
public interface Message extends Serializable {

    /** 已经格式化好的那一段（写出时用的就是它）。 */
    String getFormattedMessage();

    /** 未格式化的原始模板（与 {@link #getFormattedMessage()} 的差别就是「参数有没有填进去」）。 */
    String getFormat();

    /** 参数数组；没有参数时是空数组，不是 {@code null}。 */
    Object[] getParameters();

    /** 这条消息携带的异常（没有则 {@code null}——上游明确用 null 表示「没有」）。 */
    Throwable getThrowable();
}
