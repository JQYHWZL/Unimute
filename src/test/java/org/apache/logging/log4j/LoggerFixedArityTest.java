package org.apache.logging.log4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import org.apache.logging.log4j.simple.SimpleLogger;
import org.apache.logging.log4j.util.PropertiesUtil;
import org.junit.jupiter.api.Test;

/**
 * 定长形参族 {@code log(Level, String, Object p0 … p9)}：模组字节码真正链接的那十条。
 *
 * <h2>修的是什么</h2>
 *
 * <p>`logger.log(Level.WARN, "… {}", a, b)` 在源码里像一次 varargs 调用，编译出来却是
 * {@code invokeinterface log(Level,String,Object,Object)}——**定长那条**。垫片面只有 varargs 时，
 * 这类调用运行期直接 {@code NoSuchMethodError}，而报错看起来像模组写错了方法名。
 *
 * <h2>三条</h2>
 *
 * <ol>
 *   <li>形状：{@code Logger} 上真的有 p0…p9 十条（防止以后按语料引用面把它们裁掉）；</li>
 *   <li>语义：定长调用与 varargs 调用落到同一个写出点，{@code {}} 替换结果一致；</li>
 *   <li>反例：末位是 {@link Throwable} 时它当异常挂上，**不出现在正文的占位符里**。</li>
 * </ol>
 */
class LoggerFixedArityTest {

    private static final String NAME = "unimute.test.logger.fixed-arity";

    @Test
    void theTenFixedArityOverloadsExistOnTheInterface() throws NoSuchMethodException {
        for (int count = 1; count <= 10; count++) {
            Class<?>[] params = new Class<?>[2 + count];
            params[0] = Level.class;
            params[1] = String.class;
            for (int index = 0; index < count; index++) {
                params[2 + index] = Object.class;
            }
            Method method = Logger.class.getMethod("log", params);
            assertNotNull(method, "缺 log(Level,String,Object…) 的第 " + count + " 条定长重载");
        }
    }

    @Test
    void fixedArityKeepsTheSamePlaceholderRuleAsTheVarargsForm() {
        List<String> fixed = capture(logger -> logger.log(Level.INFO, "a {} b {}", 1, 2));

        assertEquals(1, fixed.size(), "定长调用必须写出一行：" + fixed);
        assertEquals("INFO a 1 b 2", fixed.get(0),
                "定长族与 varargs 族落到同一个写出点：{} 替换规则必须逐字一致");
    }

    @Test
    void aTrailingThrowableStaysAnExceptionAndNeverEntersTheMessage() {
        IllegalStateException boom = new IllegalStateException("trailing");

        List<String> lines = capture(logger -> logger.log(Level.WARN, "bad {}", "value", boom));

        assertTrue(lines.size() >= 1, "带异常的那次调用必须写出一行：" + lines);
        assertEquals("WARN bad value", lines.get(0), "异常不许被当成 {} 的实参塞进正文");
        assertTrue(String.join("\n", lines).contains("IllegalStateException: trailing"),
                "末位那个异常必须出现在输出里，不许丢掉：" + lines);
    }

    private static List<String> capture(Consumer<Logger> action) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream stream = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        Logger logger = new SimpleLogger(NAME, Level.ALL, false, false, false, false, null, null,
                new PropertiesUtil("log4j2.simplelog.properties"), stream);
        action.accept(logger);
        stream.flush();
        String text = bytes.toString(StandardCharsets.UTF_8);
        if (text.isEmpty()) {
            return List.of();
        }
        return List.of(text.split("\\R"));
    }
}
