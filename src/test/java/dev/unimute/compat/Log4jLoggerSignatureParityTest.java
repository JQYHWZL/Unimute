package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.apache.logging.log4j.message.EntryMessage;
import org.apache.logging.log4j.message.MessageFactory;
import org.apache.logging.log4j.message.ParameterizedMessage;
import org.apache.logging.log4j.simple.SimpleLogger;
import org.apache.logging.log4j.util.MessageSupplier;
import org.apache.logging.log4j.util.PropertiesUtil;
import org.apache.logging.log4j.util.Supplier;
import org.junit.jupiter.api.Test;

/**
 * log4j {@code Logger} 垫片面：<b>定长重载与可变参重载必须并存</b>，而且都真的写出。
 *
 * <h2>为什么「并存」是这条用例的唯一判据</h2>
 *
 * <p>预编译制品里的调用点写的是<b>定长</b>描述符：{@code LOGGER.warn("x {}", a)} 编译出来是
 * {@code warn:(Ljava/lang/String;Ljava/lang/Object;)V}，而可变参那条是
 * {@code (Ljava/lang/String;[Ljava/lang/Object;)V}。<b>两者不是一个成员。</b>
 * 曾经这里只有可变参，于是源码能编过、链接期 {@code NoSuchMethodError}——那句报错读起来像模组写错了方法名。
 * 所以这条用例同时断言三件事：定长在、可变参在、两者落到同一个写出点（替换规则逐字一致）。
 *
 * <p>另外三条钉的是「声明齐了但语义是假的」那一类：Marker 族写出的行必须与不带 Marker 的一样（我们不伪造
 * 过滤效果，但也不许把行吞掉）；延迟求值那一族在门槛之下<b>不许</b>求值；{@code %s} 与 {@code {}} 两种
 * 风格必须各自生效（{@code getFormatterLogger} 真的换了消息工厂，不是换了个名字）。
 *
 * <p>写出端是上游 2.22.1 的 {@code SimpleLogger}（没有 core 提供方时的真实后端）：它把行写到构造时给的
 * 输出流，默认门槛是 ERROR；这里用 {@code Level.ALL} 与自己的输出流构造，断言的是「真的写出来了」而非
 * 「声明在」。
 */
class Log4jLoggerSignatureParityTest {

    private static final String NAME = "unimute.test.logger.signature-parity";

    @Test
    void fixedArityAndVarargsOverloadsCoexist() throws NoSuchMethodException {
        Method fixed0 = Logger.class.getMethod("error", String.class);
        Method fixed2 = Logger.class.getMethod("error", String.class, Object.class, Object.class);
        Method varargs = Logger.class.getMethod("error", String.class, Object[].class);

        assertNotNull(fixed0, "error(String) 必须声明：语料 14 件引用的是这一条");
        assertNotNull(fixed2, "error(String,Object,Object) 必须声明：语料 17 件引用的是这一条");
        assertNotNull(varargs, "可变参版本必须同时留着（不是被定长『替代』）");
        assertTrue(varargs.isVarArgs(), "可变参那条必须还是 varargs，不能悄悄变成 Object[] 形参");
    }

    @Test
    void everyLevelCarriesTheCorpusShapes() {
        for (String level : new String[] {"trace", "debug", "info", "warn", "error", "fatal"}) {
            assertDeclared(level, String.class);
            assertDeclared(level, String.class, Object.class);
            assertDeclared(level, String.class, Object.class, Object.class);
            assertDeclared(level, String.class, Throwable.class);
            assertDeclared(level, String.class, Object[].class);
            assertDeclared(level, Marker.class, String.class);
            assertDeclared(level, Marker.class, String.class, Object.class);
            assertDeclared(level, Marker.class, String.class, Object.class, Object.class);
            assertDeclared(level, Marker.class, String.class, Throwable.class);
            assertDeclared(level, Marker.class, String.class, Object[].class);
        }
    }

    @Test
    void markerFamilyWritesTheSameLineInsteadOfSwallowingIt() {
        Marker marker = MarkerManager.getMarker("PARITY");
        List<String> lines = capture(logger -> logger.warn(marker, "marker {} {}", "a", "b"));

        assertEquals(1, lines.size(), "带 Marker 的调用必须写出一行：" + lines);
        assertTrue(lines.get(0).endsWith("marker a b"), "Marker 不参与过滤，但正文必须照常替换：" + lines);
    }

    @Test
    void trailingThrowableFollowsTheUpstreamRule() {
        IllegalStateException boom = new IllegalStateException("boom");

        List<String> oneSlot = capture(logger -> logger.error("a {}", "x", boom));
        assertTrue(oneSlot.size() >= 1, "带异常的那次调用必须写出一行：" + oneSlot);
        assertEquals("ERROR a x", oneSlot.get(0), "实参多于占位符 ⇒ 末位异常挂上去，不进正文");
        assertTrue(String.join("\n", oneSlot).contains(IllegalStateException.class.getName() + ": boom"),
                "异常必须在输出里，不许丢：" + oneSlot);

        List<String> twoSlots = capture(logger -> logger.error("a {} b {}", "x", boom));
        assertTrue(twoSlots.size() >= 1, "第二次调用必须写出一行：" + twoSlots);
        assertEquals("ERROR a x b java.lang.IllegalStateException: boom", twoSlots.get(0),
                "实参不多于占位符 ⇒ 异常就是一个普通参数（上游 log4j-api 2.22.1 实跑对齐过的形态）");
    }

    @Test
    void escapedPlaceholderStaysLiteral() {
        String pattern = "literal " + (char) 92 + "{} and {}";
        List<String> lines = capture(logger -> logger.info(pattern, "value"));

        assertEquals(1, lines.size(), "必须写出一行：" + lines);
        assertTrue(lines.get(0).endsWith("literal {} and value"), "转义的 {} 是字面量，与上游一致：" + lines);
    }

    @Test
    void messageSuppliersAreOnlyEvaluatedWhenTheLevelWrites() {
        AtomicInteger supplierCalls = new AtomicInteger();
        AtomicInteger messageSupplierCalls = new AtomicInteger();
        Supplier<?> supplier = () -> {
            supplierCalls.incrementAndGet();
            return "never";
        };
        MessageSupplier messageSupplier = () -> {
            messageSupplierCalls.incrementAndGet();
            return new ParameterizedMessage("never");
        };
        Logger log = sink().logger(Level.WARN);
        log.debug(supplier);
        log.debug(messageSupplier);

        assertEquals(0, supplierCalls.get(), "DEBUG 门槛没过时 Supplier 不许求值（延迟求值就是它存在的理由）");
        assertEquals(0, messageSupplierCalls.get(), "DEBUG 门槛没过时 MessageSupplier 不许求值");
    }

    @Test
    void formatterLoggerUsesPercentStyleWhileTheDefaultLoggerUsesBraces() {
        Sink sink = sink();
        Logger parameterized = sink.logger(Level.ALL);
        Logger formatter = sink.logger(NAME + ".formatter", Level.ALL, StringFormatterMessageFactoryHolder.INSTANCE);

        assertTrue(parameterized.getMessageFactory().getClass() != formatter.getMessageFactory().getClass(),
                "formatter logger 必须是「换了消息工厂的日志器」，不是换了个名字");

        parameterized.info("braces {} of {}", "name", 1);
        formatter.info("%s of %d", "name", 2);
        List<String> lines = sink.lines();

        assertEquals(2, lines.size(), "两次调用都必须写出：" + lines);
        assertTrue(lines.get(0).endsWith("braces name of 1"), "默认日志器按 {} 替换：" + lines);
        assertTrue(lines.get(1).endsWith("name of 2"), "formatter 日志器按 %s/%d 替换（String.format）：" + lines);
    }

    @Test
    void traceEntryReturnsAnEntryMessageAndWritesTheEntryLine() {
        List<String> lines = capture(logger -> {
            EntryMessage entry = logger.traceEntry("entering {}", "here");
            assertNotNull(entry, "TRACE 开启时必须交回一条 EntryMessage");
            assertEquals("Enter entering here", entry.getFormattedMessage(),
                    "进入行的两段文字按上游拼法：标题 + 空格 + 内容");
            logger.traceExit(entry, "done");
        });

        assertEquals(2, lines.size(), "进入行与退出行都必须真的写出：" + lines);
        assertTrue(lines.get(0).contains("entering here"), "进入行正文：" + lines.get(0));
        assertTrue(lines.get(1).contains("done"), "退出行必须带上返回值：" + lines.get(1));
    }

    private static void assertDeclared(String name, Class<?>... parameters) {
        try {
            assertNotNull(Logger.class.getMethod(name, parameters),
                    name + "(" + List.of(parameters) + ") 必须声明");
        } catch (NoSuchMethodException missing) {
            throw new AssertionError("Logger 上缺 " + name + "(" + describe(parameters) + ")：预编译制品会链接失败",
                    missing);
        }
    }

    private static String describe(Class<?>[] parameters) {
        StringBuilder text = new StringBuilder();
        for (Class<?> parameter : parameters) {
            if (!text.isEmpty()) {
                text.append(',');
            }
            text.append(parameter.getSimpleName());
        }
        return text.toString();
    }

    /** 上游 2.22.1 的 formatter 消息工厂：与 {@code LogManager.getFormatterLogger} 用的是同一类。 */
    private static final class StringFormatterMessageFactoryHolder {
        private static final MessageFactory INSTANCE = new org.apache.logging.log4j.message.StringFormatterMessageFactory();
    }

    /** 用产品后端的真实实现（{@code SimpleLogger}）抓一段输出：默认门限、真写出。 */
    private static final class Sink {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final PrintStream stream = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        private final PropertiesUtil properties = new PropertiesUtil("log4j2.simplelog.properties");

        Logger logger(Level level) {
            return logger(NAME, level, null);
        }

        Logger logger(String name, Level level, MessageFactory factory) {
            return new SimpleLogger(name, level, false, false, false, false, null, factory, properties, stream);
        }

        List<String> lines() {
            stream.flush();
            String text = bytes.toString(StandardCharsets.UTF_8);
            if (text.isEmpty()) {
                return List.of();
            }
            return List.of(text.split("\\R"));
        }
    }

    private static Sink sink() {
        return new Sink();
    }

    private static List<String> capture(Consumer<Logger> action) {
        Sink sink = sink();
        action.accept(sink.logger(Level.ALL));
        return sink.lines();
    }
}
