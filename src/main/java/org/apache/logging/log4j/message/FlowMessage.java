package org.apache.logging.log4j.message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.FlowMessage}
 * （{@code interface}，{@code extends Message}）。
 *
 * <p>「流程」消息：{@code traceEntry}/{@code traceExit} 那一族用的就是它。上游把它与普通消息分开，
 * 是因为流程行有<b>两段</b>文字——标题（{@code getText()}，例如 {@code "Enter"}）与内容
 * （{@link #getMessage()}，例如格式化后的实参），而写出点要能分别拿到它们。
 *
 * <p>实现见 {@link DefaultFlowMessageFactory}；子接口是 {@link EntryMessage} 与 {@link ExitMessage}。
 */
public interface FlowMessage extends Message {

    /** 标题部分（上游 {@code DefaultFlowMessageFactory} 里是 {@code "Enter"} / {@code "Exit"}）。 */
    String getText();

    /** 内容部分；没有内容时返回 {@code null}（上游明确用 null 表示「只有标题」）。 */
    Message getMessage();
}
