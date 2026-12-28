package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import org.apache.logging.log4j.core.pattern.FormattingInfo;
import org.apache.logging.log4j.core.pattern.LogEventPatternConverter;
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
        assertEquals("cost: $$5", substitutor.replace("cost: $$5"),
                "普通文本里的 $$ 原样保留（上游只在变量引用前当转义）");
        assertEquals("${name}", substitutor.replace("$${name}"), "变量引用前的 $$ 转义，输出字面 ${name}");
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
        assertThrows(NullPointerException.class, () -> replacement.format(null),
                "上游直接把输入交给 matcher：null 输入抛 NPE");
        assertNull(RegexReplacement.createRegexReplacement(null, "x"),
                "空正则：上游记一条 error 后返回 null");
        RegexReplacement nullReplacement =
                RegexReplacement.createRegexReplacement(Pattern.compile("a"), null);
        assertNotNull(nullReplacement, "空替换串在构造期不拒（上游只记 error）");
        assertThrows(NullPointerException.class, () -> nullReplacement.format("a"),
                "空替换串到真正 format 时才抛 NPE");
    }

    @Test
    void patternLayoutKeepsUpstreamVocabulary() {
        assertEquals("%m%n", PatternLayout.DEFAULT_CONVERSION_PATTERN);
        assertEquals("%r [%t] %p %c %notEmpty{%x }- %m%n", PatternLayout.TTCC_CONVERSION_PATTERN);
        assertEquals("%d [%t] %p %c - %m%n", PatternLayout.SIMPLE_CONVERSION_PATTERN);
        assertEquals("Converter", PatternLayout.KEY);
    }

    /** {@code PatternSelector} 只有一条方法：挑一组格式化器，空数组是合法答案。 */
    @Test
    void patternSelectorReturnsFormattersPerEvent() {
        PatternSelector selector = event -> new PatternFormatter[0];
        assertArrayEquals(new PatternFormatter[0], selector.getFormatters((LogEvent) null),
                "没有要格式化的东西时返回空数组——上游同样允许空");

        PatternFormatter formatter = new PatternFormatter(new LogEventPatternConverter("x", "x") {
            @Override
            public void format(LogEvent event, StringBuilder toAppendTo) {
                toAppendTo.append("x");
            }
        }, FormattingInfo.getDefault());
        PatternSelector single = event -> new PatternFormatter[] { formatter };
        assertEquals(1, single.getFormatters(null).length);
        StringBuilder buffer = new StringBuilder();
        single.getFormatters(null)[0].format(null, buffer);
        assertEquals("x", buffer.toString(), "format 是追加语义");
    }

    /**
     * {@code RandomAccessFileAppender} 是上游 2.22.1 的真实现：它必须真的挂上 appender 写出链
     * （{@code append(LogEvent)} + 静态工厂），而不是一个「声明在、调用即空转」的壳。
     */
    @Test
    void appenderTypeHasNoSilentWritePath() throws Exception {
        Class<?> appender = Class.forName("org.apache.logging.log4j.core.appender.RandomAccessFileAppender");

        assertTrue(org.apache.logging.log4j.core.Appender.class.isAssignableFrom(appender),
                "必须是真 Appender（沿继承链拿到 append(LogEvent)），否则调用一次写文件就是空转");
        assertNotNull(appender.getMethod("append", LogEvent.class), "写出入口 append(LogEvent) 必须在");
        assertNotNull(appender.getMethod("createAppender", String.class, String.class, String.class,
                        String.class, String.class, String.class, org.apache.logging.log4j.core.Layout.class,
                        org.apache.logging.log4j.core.Filter.class, String.class, String.class,
                        org.apache.logging.log4j.core.config.Configuration.class),
                "语料按这条静态工厂建 appender（journeymap 引用过它）");
    }
}
