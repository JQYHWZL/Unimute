package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.core.layout.PatternSelector;
import org.apache.logging.log4j.core.lookup.StrSubstitutor;
import org.apache.logging.log4j.core.pattern.PatternFormatter;
import org.apache.logging.log4j.core.pattern.RegexReplacement;
import org.junit.jupiter.api.Test;

/**
 * log4j 垫片面批次 3c（收尾）：{@code lookup/StrSubstitutor}、{@code pattern/RegexReplacement}、
 * {@code pattern/PatternFormatter}、{@code layout/PatternSelector}、{@code layout/PatternLayout}、
 * {@code appender/RandomAccessFileAppender}。
 *
 * <h2>语料引用形态</h2>
 *
 * <p>这六个类在 45 件语料里都是**类型引用**（描述符/父类），没有被调用的成员；因此本批按「窄面实现」：
 * 能诚实实现的行为按上游实现（{@code ${name}} 替换、正则替换），做不到的（appender 写出链、
 * 布局的编码面）只给类型，调用即 {@code NoSuchMethodError}。
 */
class Log4jCorePatternSurfaceTest {

    @Test
    void strSubstitutorFollowsUpstreamVariableRules() {
        StrSubstitutor substitutor = new StrSubstitutor(Map.of("name", "unimute", "empty", ""));

        assertEquals("hello unimute", substitutor.replace("hello ${name}"));
        assertEquals("hello ${missing}", substitutor.replace("hello ${missing}"),
                "查不到时原位保留 ${…}——上游不替换成空串");
        assertEquals("hello fallback", substitutor.replace("hello ${missing:-fallback}"),
                "带缺省的写法在缺失时用缺省");
        assertEquals("hello unimute", substitutor.replace("hello ${name:-fallback}"),
                "变量在时缺省不参与");
        assertEquals("cost: $5", substitutor.replace("cost: $$5"), "$$ 是转义，输出一个 $");
        assertEquals("", substitutor.replace("${empty}"), "值为空串就是空串（不是保留原文）");
        assertNull(substitutor.replace((String) null), "上游对 null 输入答 null");

        Properties properties = new Properties();
        properties.setProperty("k", "v");
        assertEquals("v", new StrSubstitutor(properties).replace("${k}"), "Properties 构造器同样可用");
    }

    @Test
    void regexReplacementUsesJdkReplacementSemantics() {
        RegexReplacement replacement =
                RegexReplacement.createRegexReplacement(Pattern.compile("\\d+"), "#");
        assertEquals("a#b#", replacement.format("a12b345"), "所有匹配都替换（replaceAll）");
        assertEquals("x-1-y", RegexReplacement.createRegexReplacement(Pattern.compile("(\\d)"), "-$1-")
                .format("x1y"), "替换串里的 $1 按 JDK 语义生效");
        assertNull(replacement.format(null), "上游对 null 输入答 null");
        assertThrows(IllegalArgumentException.class,
                () -> RegexReplacement.createRegexReplacement(null, "x"), "空正则当场拒");
        assertThrows(IllegalArgumentException.class,
                () -> RegexReplacement.createRegexReplacement(Pattern.compile("a"), null), "空替换串当场拒");
    }

    @Test
    void patternLayoutKeepsUpstreamVocabulary() {
        assertEquals("%m%n", PatternLayout.DEFAULT_CONVERSION_PATTERN);
        assertEquals("%r [%t] %p %c %notEmpty{%x }- %m%n", PatternLayout.TTCC_CONVERSION_PATTERN);
        assertEquals("%d [%t] %-5p %c - %m%n", PatternLayout.SIMPLE_CONVERSION_PATTERN);
        assertEquals("Converter", PatternLayout.KEY);
    }

    /** {@code PatternSelector} 只有一条方法：挑一组格式化器，空数组是合法答案。 */
    @Test
    void patternSelectorReturnsFormattersPerEvent() {
        PatternSelector selector = event -> new PatternFormatter[0];
        assertArrayEquals(new PatternFormatter[0], selector.getFormatters((LogEvent) null),
                "没有要格式化的东西时返回空数组——上游同样允许空");

        PatternSelector single = event -> new PatternFormatter[] {
            new PatternFormatter() {
                @Override
                public void format(Object event, StringBuilder buffer) {
                    buffer.append("x");
                }

                @Override
                public String getPattern() {
                    return "%x";
                }
            }
        };
        assertEquals(1, single.getFormatters(null).length);
        StringBuilder buffer = new StringBuilder();
        single.getFormatters(null)[0].format(null, buffer);
        assertEquals("x", buffer.toString(), "format 是追加语义");
    }

    /**
     * 「不声明的成员」必须真的不存在：{@code RandomAccessFileAppender} 只有类型，
     * 免得一次「写文件」的调用静默变成「什么都没写」。
     */
    @Test
    void appenderTypeHasNoSilentWritePath() throws Exception {
        assertThrows(NoSuchMethodException.class,
                () -> Class.forName("org.apache.logging.log4j.core.appender.RandomAccessFileAppender")
                        .getMethod("append", LogEvent.class),
                "没有 append 的真实实现就不声明它——空实现会让玩家找不到日志文件却以为写过了");
        assertTrue(java.lang.reflect.Modifier.isFinal(
                        Class.forName("org.apache.logging.log4j.core.appender.RandomAccessFileAppender").getModifiers()),
                "上游是 final 类");
    }
}
