package net.minecraftforge.fml.util;

/**
 * 上游 {@code net.minecraftforge.fml.util.EnhancedRuntimeException}：带自定义堆栈打印钩子的运行时异常。
 *
 * <p>构造器、{@code getMessage()} 与两个 {@code printStackTrace} 重载按 47.4.28 字节语义实现：
 * 前者照常回传消息；后两者把一个抽象打印流交给子类覆写的
 * {@code printStackTrace(WrappedPrintStream)}，让子类在堆栈前后补自己的说明（例如注册表加载失败时的
 * "Found From/To"）。
 */
public abstract class EnhancedRuntimeException extends java.lang.RuntimeException {

    private static final long serialVersionUID = 1L;

    public EnhancedRuntimeException() {
        super();
    }

    public EnhancedRuntimeException(java.lang.String message) {
        super(message);
    }

    public EnhancedRuntimeException(java.lang.String message, java.lang.Throwable cause) {
        super(message, cause);
    }

    public EnhancedRuntimeException(java.lang.Throwable cause) {
        super(cause);
    }

    @Override
    public java.lang.String getMessage() {
        return super.getMessage();
    }

    @Override
    public void printStackTrace(java.io.PrintStream out) {
        super.printStackTrace(out);
        java.util.Objects.requireNonNull(out, "out");
        printStackTrace(new WrappedPrintStream() {
            @Override
            public void println(java.lang.String line) {
                out.println(line);
            }
        });
    }

    @Override
    public void printStackTrace(java.io.PrintWriter out) {
        super.printStackTrace(out);
        java.util.Objects.requireNonNull(out, "out");
        printStackTrace(new WrappedPrintStream() {
            @Override
            public void println(java.lang.String line) {
                out.println(line);
            }
        });
    }

    protected abstract void printStackTrace(WrappedPrintStream stream);

    /** 上游给子类用的打印流抽象：只暴露 {@code println(String)}。 */
    public static abstract class WrappedPrintStream {

        public abstract void println(java.lang.String line);

        public WrappedPrintStream() {
        }
    }
}
