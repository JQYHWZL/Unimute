package org.apache.logging.log4j.message;

import java.io.Serializable;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.message.DefaultFlowMessageFactory}
 * （{@code class}，{@code implements FlowMessageFactory, Serializable}）。
 *
 * <p>把 {@code traceEntry}/{@code traceExit} 的两段文字拼成一行：标题（{@code "Enter"} / {@code "Exit"}，
 * 可由构造器换掉）+ 内容（实参格式化后的那一段）。上游的拼法是「标题 + 空格 + 内容」，
 * 内容为空时只留标题；{@code traceExit(entry, result)} 的结果段按 {@code "Exit returning <result>"} 拼。
 *
 * <p><b>与上游的一处差别（写明，不假装）</b>：上游在 {@code traceExit} 上还会打耗时（进入/退出的时间差），
 * 我们不打——那需要一条与日志记录绑定的时间戳链路，而我们只有 {@code java.util.logging} 的记录时间。
 * 因此退出行里没有 {@code in N ms} 这一段，其余逐字相同。
 */
public class DefaultFlowMessageFactory implements FlowMessageFactory, Serializable {

    /** 上游默认的进入标题。 */
    public static final String ENTRY_TEXT = "Enter";

    /** 上游默认的退出标题。 */
    public static final String EXIT_TEXT = "Exit";

    private static final long serialVersionUID = 1L;

    private final String entryText;

    private final String exitText;

    /** 上游默认标题。 */
    public DefaultFlowMessageFactory() {
        this(ENTRY_TEXT, EXIT_TEXT);
    }

    /** 换掉两个标题（上游允许配置决定它们）。 */
    public DefaultFlowMessageFactory(final String entryText, final String exitText) {
        this.entryText = entryText == null ? ENTRY_TEXT : entryText;
        this.exitText = exitText == null ? EXIT_TEXT : exitText;
    }

    public String getEntryText() {
        return entryText;
    }

    public String getExitText() {
        return exitText;
    }

    @Override
    public EntryMessage newEntryMessage(final Message message) {
        return new SimpleEntryMessage(entryText, message);
    }

    @Override
    public ExitMessage newExitMessage(final Object result, final Message message) {
        return new SimpleExitMessage(exitText, message, result);
    }

    @Override
    public ExitMessage newExitMessage(final EntryMessage message) {
        return new SimpleExitMessage(exitText, message, null);
    }

    @Override
    public ExitMessage newExitMessage(final Object result, final EntryMessage message) {
        return new SimpleExitMessage(exitText, message, result);
    }

    /** 两段文字的公共部分：标题、内容、拼接规则只写一次。 */
    private abstract static class AbstractFlowMessage implements FlowMessage {

        private static final long serialVersionUID = 1L;

        private final String text;

        private final Message message;

        AbstractFlowMessage(final String text, final Message message) {
            this.text = text;
            this.message = message;
        }

        @Override
        public String getText() {
            return text;
        }

        @Override
        public Message getMessage() {
            return message;
        }

        @Override
        public String getFormattedMessage() {
            return message == null ? text : text + ' ' + message.getFormattedMessage();
        }

        @Override
        public String getFormat() {
            return text;
        }

        @Override
        public Object[] getParameters() {
            return new Object[0];
        }

        @Override
        public Throwable getThrowable() {
            return message == null ? null : message.getThrowable();
        }

        @Override
        public String toString() {
            return getFormattedMessage();
        }
    }

    /** 进入行。 */
    private static final class SimpleEntryMessage extends AbstractFlowMessage implements EntryMessage {

        private static final long serialVersionUID = 1L;

        SimpleEntryMessage(final String text, final Message message) {
            super(text, message);
        }
    }

    /** 退出行：可选的结果段拼在内容后面（与上游 {@code "Exit returning <result>"} 同形）。 */
    private static final class SimpleExitMessage extends AbstractFlowMessage implements ExitMessage {

        private static final long serialVersionUID = 1L;

        private final Object result;

        SimpleExitMessage(final String text, final Message message, final Object result) {
            super(text, message);
            this.result = result;
        }

        @Override
        public String getFormattedMessage() {
            String line = super.getFormattedMessage();
            return result == null ? line : line + " returning " + result;
        }
    }
}
