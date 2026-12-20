package org.apache.logging.log4j.message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.ExitMessage}
 * （{@code interface}，{@code extends FlowMessage}，自身不声明任何成员）。
 *
 * <p>与 {@link EntryMessage} 成对：{@code traceExit} 交给写出点的那一行。上游把两个方向分成两个类型，
 * 是为了让 {@code FlowMessageFactory} 的四个方法能按方向收窄返回值（进去的进去、出来的出来），
 * 而不是靠一个泛泛的 {@link FlowMessage} 让调用方自己记方向。
 *
 * <p>本接口是空的，与上游一致。
 */
public interface ExitMessage extends FlowMessage {
}
