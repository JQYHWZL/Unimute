package org.apache.logging.log4j.message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.FlowMessageFactory}
 * （{@code interface}，四条方法）。
 *
 * <p>{@code AbstractLogger} 造 {@code traceEntry}/{@code traceExit} 的正文时走这里；上游可由
 * {@code Configuration} 换一份实现，所以它是接口而不是 {@code new}。
 *
 * <p>实现见 {@link DefaultFlowMessageFactory}。两个「带结果」的重载对应 {@code traceExit(entry, result)}：
 * 退出行要同时说出「退出了什么」和「返回了什么」。
 */
public interface FlowMessageFactory {

    /** 进入行。 */
    EntryMessage newEntryMessage(Message message);

    /** 退出行（不带返回值）。 */
    ExitMessage newExitMessage(Object result, Message message);

    /** 退出行，消息来自进入时拿到的那条凭据。 */
    ExitMessage newExitMessage(EntryMessage message);

    /** 退出行，消息来自进入凭据、并带上返回值。 */
    ExitMessage newExitMessage(Object result, EntryMessage message);
}
