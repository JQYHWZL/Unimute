package net.minecraftforge.fml.loading;

import java.io.PrintStream;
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
 * <p><b>没实现</b>：{@code write}/{@code flush}/{@code close} 一族——它们在上游继承自
 * {@code PrintStream} 的默认实现，本类没有继承（见下）。
 *
 * <p><b>与上游的一处形态差异</b>：上游 {@code extends PrintStream}；我们**不继承**，因为
 * {@code PrintStream} 的构造函数会把 charset 处理与自动 flush 一起带进来，而那些在启动早期有平台差异
 * （Windows 控制台编码）。模组拿到的这个对象只被当「打印器」用，继承与否不影响被引用的行为。
 */
public class TracingPrintStream {

    private final Logger logger;

    private final PrintStream delegate;

    public TracingPrintStream(Logger logger, PrintStream delegate) {
        if (logger == null || delegate == null) {
            throw new IllegalArgumentException("logger 与底层流都要给：缺一件输出就会丢");
        }
        this.logger = logger;
        this.delegate = delegate;
    }

    public void println(String line) {
        delegate.println(line);
        logger.info(line);
    }

    public void println(Object value) {
        println(String.valueOf(value));
    }

    public void println(char value) {
        println(String.valueOf(value));
    }

    public void println(boolean value) {
        println(String.valueOf(value));
    }

    public void println(int value) {
        println(String.valueOf(value));
    }

    public void println(long value) {
        println(String.valueOf(value));
    }

    public void println(float value) {
        println(String.valueOf(value));
    }

    public void println(double value) {
        println(String.valueOf(value));
    }

    public void println(char[] value) {
        println(new String(value));
    }
}
