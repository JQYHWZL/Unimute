package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.ParameterizedMessage;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;

/**
 * log4j 垫片面批次 3a：{@code message/*} 三条 + {@code core} 的四个类型契约。
 *
 * <h2>语料证据</h2>
 *
 * <p>被真实调用的是这些（那一轮逐条扫描的结论，扫描记录不入仓）：
 * {@code core/Filter$Result.NEUTRAL}（{@code Fieldref}）、{@code core/LogEvent} 的
 * {@code getLoggerName/getMessage/getThreadName/getThrown}、{@code core/impl/Log4jContextFactory}
 * 的 {@code getShutdownCallbackRegistry}、{@code core/filter/AbstractFilter."<init>"()}、
 * {@code core/util/DefaultShutdownCallbackRegistry.stop()}。其余同族类是**类型引用**。
 *
 * <h2>签名对齐</h2>
 *
 * <p>每条声明都以 {@code org.apache.logging.log4j:log4j-core:2.19.0} / {@code log4j-api:2.19.0} 的
 * {@code javap} 原文为准（1.20.1 那一代的版本）。本机把两份 jar 与我们的 class 同时加载逐成员比对过：
 * 本批声明的成员全部与上游同名同参数同返回。
 */
class Log4jCoreMessageSurfaceTest {

    /**
     * {@code {}} 替换按上游：懒做一次、缺参数留原样、**多余参数丢弃**、{@code null} 打成 {@code "null"}。
     *
     * <p>「多余参数丢弃」这一条是拿 {@code log4j-api-2.19.0.jar} 实跑核过的，不是推理：
     * {@code new ParameterizedMessage("a", ["x", "y"]).getFormattedMessage()} 在上游是 {@code "a"}、
     * 在我们的实现里也必须 {@code "a"}。先前这里写的是「追加在末尾」，那是我们自己的便利行为，与上游不一致；
     * 不一致的代价是「实参个数写错」的模组看起来没问题，所以按上游改判据。
     */
    @Test
    void parameterizedMessageFormatsLikeUpstream() {
        assertEquals("a=1 b=2", new ParameterizedMessage("a={} b={}", 1, 2).getFormattedMessage());
        IllegalArgumentException tooFew = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> new ParameterizedMessage("a={} b={}").getFormattedMessage(),
                "参数不足时上游 2.22.1 直接拒：frames/占位符数量对不上不许糊过去");
        assertTrue(tooFew.getMessage().contains("found 2 argument placeholders"),
                "拒绝理由要点名占位符与实参的数量：" + tooFew.getMessage());
        assertEquals("a=1", new ParameterizedMessage("a={}", 1, "trailing").getFormattedMessage(),
                "多余参数丢弃（上游 log4j-api 2.19.0 实跑得 <a>，不是 <a x>）");
        assertEquals("failed: null", new ParameterizedMessage("failed: {}", (Object) null).getFormattedMessage(),
                "null 参数打成字面量 null，不是空串");

        ParameterizedMessage withCause = new ParameterizedMessage("x={}", new Object[] {1},
                new IllegalStateException("boom"));
        assertEquals("x=1", withCause.getFormattedMessage());
        assertTrue(withCause.getThrowable() instanceof IllegalStateException, "throwable 原样带出去");
        assertEquals("x={}", withCause.getFormat(), "getFormat 是未格式化的模板");
        assertArrayEquals(new Object[] {1}, withCause.getParameters(), "getParameters 是原始参数");
    }

    @Test
    void simpleMessageCarriesItsTextAndNoParameters() {
        assertEquals("hello", new SimpleMessage("hello").getFormattedMessage());
        assertEquals("hello", new SimpleMessage((CharSequence) "hello").getFormattedMessage(),
                "CharSequence 构造器与 String 构造器同值");
        assertEquals("null", new SimpleMessage().getFormattedMessage(),
                "无参构造器 getFormattedMessage 走 String.valueOf(null)，得到字面量 null（上游 2.22.1）");
        assertNull(new SimpleMessage().getFormat(), "无参构造器的 getFormat 才是 null（没存过 message）");
        assertNull(new SimpleMessage("x").getParameters(), "SimpleMessage 没有参数：上游答 null（不是空数组）");
        assertNull(new SimpleMessage("x").getThrowable(), "上游用 null 表示「没有异常」");
        Message message = new SimpleMessage("y");
        // 上游 Message（2.19.0）没有 getMessage()，只有 getFormat()/getFormattedMessage()；
        // 这一条改断言 getFormat()：同样的强度（SimpleMessage 的模板就是它的正文），但不钉一个上游没有的成员。
        assertEquals("y", message.getFormat(), "getFormat 与 getFormattedMessage 同值");
    }

    /** {@code Filter$Result} 三格的顺序是契约：语料直接读 {@code NEUTRAL}。 */
    @Test
    void filterResultKeepsUpstreamOrderAndParsing() {
        assertArrayEquals(new Filter.Result[] {Filter.Result.ACCEPT, Filter.Result.NEUTRAL, Filter.Result.DENY},
                Filter.Result.values(), "顺序照抄上游：ACCEPT, NEUTRAL, DENY");
        assertSame(Filter.Result.NEUTRAL, Filter.Result.toResult("neutral"), "大小写不敏感");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Filter.Result.toResult(" DENY "),
                "上游 2.22.1 不裁空白：带空白的名字不是合法枚举名，必须当场拒");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Filter.Result.toResult("nope"),
                "解析不了抛 IllegalArgumentException（上游 EnglishEnums 如此，不是 null 也不是 ACCEPT）");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Filter.Result.toResult("nope", Filter.Result.DENY),
                "缺省只对 null 生效；非空但认不出的名字照样抛（上游 EnglishEnums 如此）");
        assertSame(Filter.Result.ACCEPT, Filter.Result.toResult(null, Filter.Result.ACCEPT),
                "null 名字才回落到缺省");
    }

    /** 类型契约：本批声明的成员必须是真的存在（模组按上游写实现才不会被判 NoSuchMethodError）。 */
    @Test
    void typeContractsDeclareTheCorpusReferencedMembers() throws Exception {
        Filter.class.getMethod("filter", LogEvent.class);
        Filter.class.getMethod("getOnMismatch");
        Filter.class.getMethod("getOnMatch");
        assertEquals(Filter.Result.class, Filter.class.getMethod("getOnMatch").getReturnType());

        Appender.class.getMethod("append", LogEvent.class);
        Appender.class.getMethod("getName");
        Appender.class.getMethod("getLayout");

        Layout.class.getMethod("toByteArray", LogEvent.class);
        Layout.class.getMethod("toSerializable", LogEvent.class);
        Layout.class.getMethod("getContentType");

        for (String getter : new String[] {"getLoggerName", "getMessage", "getThreadName", "getThrown"}) {
            LogEvent.class.getMethod(getter);
        }
        assertEquals(org.apache.logging.log4j.message.Message.class,
                LogEvent.class.getMethod("getMessage").getReturnType(),
                "getMessage 返回 message.Message：换了类型，模组按上游写的 appender 就链接不上");
    }
}
