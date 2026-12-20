package org.apache.logging.log4j.message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.EntryMessage}
 * （{@code interface}，{@code extends FlowMessage}，自身不声明任何成员）。
 *
 * <p>存在理由：上游 {@code Logger#traceEntry()} 的返回类型就是它。{@code traceEntry} 在 TRACE 开启时写一行
 * {@code Enter …} 并把「这次进入」的凭据交回调用方，调用方随后调 {@code traceExit(entry, result)}；
 * 两个类型（{@link EntryMessage} / {@link ExitMessage}）只是给 {@link FlowMessage} 贴上方向。
 *
 * <p>本接口是空的，与上游一致——它的全部内容在父接口上，多声明一条就是造一个上游没有的成员。
 */
public interface EntryMessage extends FlowMessage {
}
