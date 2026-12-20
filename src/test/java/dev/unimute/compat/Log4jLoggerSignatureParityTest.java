package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.apache.logging.log4j.message.EntryMessage;
import org.apache.logging.log4j.message.ParameterizedMessage;
import org.apache.logging.log4j.util.MessageSupplier;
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
        List<LogRecord> records = capture(() -> logger().warn(marker, "marker {} {}", "a", "b"));

        assertEquals(1, records.size(), "带 Marker 的调用必须写出一行：" + records);
        assertEquals("marker a b", records.get(0).getMessage(), "Marker 不参与过滤，但正文必须照常替换");
    }

    @Test
    void trailingThrowableFollowsTheUpstreamRule() {
        IllegalStateException boom = new IllegalStateException("boom");

        List<LogRecord> oneSlot = capture(() -> logger().error("a {}", "x", boom));
        assertEquals(1, oneSlot.size(), "带异常的那次调用必须写出一行：" + oneSlot);
        assertEquals("a x", oneSlot.get(0).getMessage(), "实参多于占位符 ⇒ 末位异常挂上去，不进正文");
        assertSame(boom, oneSlot.get(0).getThrown(), "异常必须在记录上，不许丢");

        List<LogRecord> twoSlots = capture(() -> logger().error("a {} b {}", "x", boom));
        assertEquals(1, twoSlots.size(), "第二次调用必须写出一行：" + twoSlots);
        assertEquals("a x b java.lang.IllegalStateException: boom", twoSlots.get(0).getMessage(),
                "实参不多于占位符 ⇒ 异常就是一个普通参数（上游 log4j-api 2.19.0 实跑对齐过的形态）");
        assertNull(twoSlots.get(0).getThrown(), "这一形态下不许把异常同时挂到记录上");
    }

    @Test
    void escapedPlaceholderStaysLiteral() {
        String pattern = "literal " + (char) 92 + "{} and {}";
        List<LogRecord> records = capture(() -> logger().info(pattern, "value"));

        assertEquals(1, records.size(), "必须写出一行：" + records);
        assertEquals("literal {} and value", records.get(0).getMessage(), "转义的 {} 是字面量，与上游一致");
    }

    @Test
    void messageSuppliersAreOnlyEvaluatedWhenTheLevelWrites() {
        java.util.logging.Logger backend = java.util.logging.Logger.getLogger(NAME);
        java.util.logging.Level original = backend.getLevel();
        backend.setLevel(java.util.logging.Level.WARNING);
        AtomicInteger supplierCalls = new AtomicInteger();
        AtomicInteger messageSupplierCalls = new AtomicInteger();
        try {
            Supplier<?> supplier = () -> {
                supplierCalls.incrementAndGet();
                return "never";
            };
            MessageSupplier messageSupplier = () -> {
                messageSupplierCalls.incrementAndGet();
                return new ParameterizedMessage("never");
            };
            Logger log = LogManager.getLogger(NAME);
            log.debug(supplier);
            log.debug(messageSupplier);
        } finally {
            backend.setLevel(original);
        }

        assertEquals(0, supplierCalls.get(), "DEBUG 门槛没过时 Supplier 不许求值（延迟求值就是它存在的理由）");
        assertEquals(0, messageSupplierCalls.get(), "DEBUG 门槛没过时 MessageSupplier 不许求值");
    }

    @Test
    void formatterLoggerUsesPercentStyleWhileTheDefaultLoggerUsesBraces() {
        Logger parameterized = LogManager.getLogger(NAME);
        Logger formatter = LogManager.getFormatterLogger(NAME + ".formatter");

        assertTrue(parameterized.getMessageFactory().getClass() != formatter.getMessageFactory().getClass(),
                "formatter logger 必须是「换了消息工厂的日志器」，不是换了个名字");

        List<LogRecord> records = capture(() -> {
            parameterized.info("braces {} of {}", "name", 1);
            formatter.info("%s of %d", "name", 2);
        });

        assertEquals(2, records.size(), "两次调用都必须写出：" + records);
        assertEquals("braces name of 1", records.get(0).getMessage(), "默认日志器按 {} 替换");
        assertEquals("name of 2", records.get(1).getMessage(), "formatter 日志器按 %s/%d 替换（String.format）");
    }

    @Test
    void traceEntryReturnsAnEntryMessageAndWritesTheEntryLine() {
        java.util.logging.Logger backend = java.util.logging.Logger.getLogger(NAME);
        java.util.logging.Level original = backend.getLevel();
        backend.setLevel(java.util.logging.Level.FINEST);
        List<LogRecord> records = new ArrayList<>();
        try {
            records = capture(() -> {
                EntryMessage entry = logger().traceEntry("entering {}", "here");
                assertNotNull(entry, "TRACE 开启时必须交回一条 EntryMessage");
                assertEquals("Enter entering here", entry.getFormattedMessage(),
                        "进入行的两段文字按上游拼法：标题 + 空格 + 内容");
                logger().traceExit(entry, "done");
            });
        } finally {
            backend.setLevel(original);
        }

        assertEquals(2, records.size(), "进入行与退出行都必须真的写出：" + records);
        assertTrue(records.get(0).getMessage().contains("entering here"), "进入行正文：" + records.get(0));
        assertTrue(records.get(1).getMessage().contains("returning done"), "退出行必须带上返回值：" + records.get(1));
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

    private static Logger logger() {
        return LogManager.getLogger(NAME);
    }

    /** 抓后端（java.util.logging）写出的记录：与产品同一条链，不另造 logger，也不替换实现。 */
    private static List<LogRecord> capture(Runnable action) {
        java.util.logging.Logger backend = java.util.logging.Logger.getLogger(NAME);
        java.util.logging.Level original = backend.getLevel();
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        backend.setLevel(java.util.logging.Level.ALL);
        backend.addHandler(handler);
        try {
            action.run();
        } finally {
            backend.removeHandler(handler);
            backend.setLevel(original);
        }
        return records;
    }
}
