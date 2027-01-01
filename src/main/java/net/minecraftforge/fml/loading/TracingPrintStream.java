package net.minecraftforge.fml.loading;

import java.io.PrintStream;
import java.util.Objects;
import org.slf4j.Logger;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.loading.TracingPrintStream}：
 * 把 {@code System.out}/{@code System.err} 的每一行同时记到 slf4j 的流（启动期日志就是这样进日志文件的）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**；形状按基线 MEMBER 行（10 个 {@code println} 重载 + 构造器）。
 *
 * <p><b>实现了</b>：构造器与全部 10 个 {@code println} 重载。语义按上游：**先写底层流，再记一行到 logger**
 * （顺序反了会让崩溃时最后一行只出现在日志文件里、控制台看不到）。
 *
 * <p><b>继承关系按上游</b>：{@code extends PrintStream}。这不是可选的形态差异——模组会把
 * {@code new TracingPrintStream(...)} 当 {@code PrintStream} 用（例如 modernfix 的
 * {@code ModernFixPlatformHooksImpl.injectPlatformSpecificHacks()} 把它压到期望
 * {@code java/io/PrintStream} 的栈位上）；不继承时哪怕这个对象从未被调用，字节码验证期就
 * {@code VerifyError: Bad type on operand stack}，插件构造随之失败。
 * {@code write/flush/close} 一族随父类继承，全部转发到底层流。
 */
public class TracingPrintStream extends PrintStream {

    private final Logger logger;

    public TracingPrintStream(Logger logger, PrintStream delegate) {
        super(Objects.requireNonNull(delegate, "底层流不能为空：缺一件输出就会丢"));
        this.logger = Objects.requireNonNull(logger, "logger 不能为空：缺一件输出就会丢");
    }

    @Override
    public void println(String line) {
        super.println(line);
        logger.info(line);
    }

    @Override
    public void println(Object value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(char value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(boolean value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(int value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(long value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(float value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(double value) {
        println(String.valueOf(value));
    }

    @Override
    public void println(char[] value) {
        println(new String(value));
    }
}
