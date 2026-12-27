package net.minecraftforge.fml.util;

import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * 上游 {@code net.minecraftforge.fml.util.EnhancedRuntimeException}：带自定义堆栈打印钩子的运行时异常
 * （按 47.4.28 反编译源对齐）。
 *
 * <p>被 log4j 调用 {@code getMessage()} 时把「消息 + 自定义堆栈」拼成一串返回（上游同样判断调用者
 * 包名前缀）；两个 {@code printStackTrace} 重载先走自定义钩子再交给父类。
 */
public abstract class EnhancedRuntimeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EnhancedRuntimeException() {
    }

    public EnhancedRuntimeException(String message) {
        super(message);
    }

    public EnhancedRuntimeException(String message, Throwable cause) {
        super(message, cause);
    }

    public EnhancedRuntimeException(Throwable cause) {
        super(cause);
    }

    @Override
    public String getMessage() {
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        if (stack.length > 2 && stack[2].getClassName().startsWith("org.apache.logging.log4j.")) {
            final StringWriter buf = new StringWriter();
            String msg = super.getMessage();
            if (msg != null) {
                buf.append(msg);
            }
            buf.append('\n');
            this.printStackTrace(new WrappedPrintStream() {
                @Override
                public void println(String line) {
                    buf.append(line).append('\n');
                }
            });
            return buf.toString();
        }
        return super.getMessage();
    }

    @Override
    public void printStackTrace(final PrintWriter s) {
        this.printStackTrace(new WrappedPrintStream() {
            @Override
            public void println(String line) {
                s.println(line);
            }
        });
        super.printStackTrace(s);
    }

    @Override
    public void printStackTrace(final PrintStream s) {
        this.printStackTrace(new WrappedPrintStream() {
            @Override
            public void println(String line) {
                s.println(line);
            }
        });
        super.printStackTrace(s);
    }

    protected abstract void printStackTrace(WrappedPrintStream stream);

    /** 上游给子类用的打印流抽象：只暴露 {@code println(String)}。 */
    public static abstract class WrappedPrintStream {
        public abstract void println(String line);
    }
}
