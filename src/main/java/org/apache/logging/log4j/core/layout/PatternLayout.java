package org.apache.logging.log4j.core.layout;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.layout.PatternLayout}：
 * 按 {@code "%d [%t] %-5p %c - %m%n"} 这类模式格式化事件的布局。
 *
 * <h2>为什么只给常量</h2>
 *
 * <p>上游本类是 {@code final class} 且继承 {@code AbstractStringLayout}——后者带编码、头部/尾部、
 * 字节序与 {@code SerializerBuilder} 一整套。语料对本类的引用是**类型引用**（描述符），没有成员调用。
 *
 * <p>所以这里只声明四个**编译期常量**（取值用 {@code javap -constants} 逐字核对过），它们是这套模式语言的
 * 公开词汇表；实例构造与格式化方法都**不声明**：上游的构造器是私有的（只能走
 * {@code newBuilder()}/{@code createLayout()}），我们不提供 builder，也就不该伪造一个能 new 出来的布局。
 * 缺了就是 {@code NoSuchMethodError}，不会得到「格式化出来是空串」。
 */
public final class PatternLayout {

    /** 上游缺省模式。 */
    public static final String DEFAULT_CONVERSION_PATTERN = "%m%n";

    /** 上游的 TTCC 模式（时间/线程/类别/上下文）。 */
    public static final String TTCC_CONVERSION_PATTERN = "%r [%t] %p %c %notEmpty{%x }- %m%n";

    /** 上游的简易模式。 */
    public static final String SIMPLE_CONVERSION_PATTERN = "%d [%t] %-5p %c - %m%n";

    /** 上游配置键名。 */
    public static final String KEY = "Converter";

    private PatternLayout() {
    }
}
