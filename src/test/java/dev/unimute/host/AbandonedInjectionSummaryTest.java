package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 启动摘要里「本次加载放弃的注入」这一节：一行一条（目标 / 能力 / 结局码），没有放弃时只印「无」。
 *
 * <p>存在的理由：被放弃的注入此前只活在按码聚合的 {@code DEBT} 行与预测表里，玩家看不到「少的是哪个功能」。
 * 这一节的判据是**两种情形必须能分辨**——有缺口时逐条列出目标与码；一条都没有时只印一行「无」，
 * 不许两种情形打同一行（那会让「没有放弃」和「放弃了一条但没写清」长得一样）。
 *
 * <p>数据必须来自预检的**真实**拒绝记录（{@code LoaderPipeline#abandonedInjections()}），
 * 不是任何预测表；这里验的是把它渲染成摘要的那一步，包括「能力指不出来就写未定」。
 */
class AbandonedInjectionSummaryTest {

    @Test
    void anAbandonedInjectionIsListedWithItsTargetCapabilityAndCode() {
        List<String> lines = LoaderPipeline.abandonedInjectionLines(List.of(
                new LoaderPipeline.AbandonedInjection("net/minecraft/class_1921#method_1()V",
                        "MIXIN_TARGET_CLASS_UNRESOLVED", LoaderPipeline.CAPABILITY_UNKNOWN)));

        assertEquals("本次加载放弃的注入：1 条", lines.get(0), "有缺口时先给条数，实际 " + lines);
        String entry = lines.get(1);
        assertTrue(entry.contains("net/minecraft/class_1921#method_1()V"), "必须点名注入目标，实际 " + entry);
        assertTrue(entry.contains("结局=MIXIN_TARGET_CLASS_UNRESOLVED"), "必须带结局码，实际 " + entry);
        assertTrue(entry.contains("能力=" + LoaderPipeline.CAPABILITY_UNKNOWN),
                "归属指不出来时写「未定」，不许编一个能力名，实际 " + entry);
    }

    @Test
    void nothingAbandonedPrintsASingleNoneLineInsteadOfTheSection() {
        List<String> lines = LoaderPipeline.abandonedInjectionLines(List.of());

        assertEquals(List.of("本次加载放弃的注入：无"), lines,
                "没有放弃时必须只印一行「无」，不许与「有缺口」打同一行");
        assertFalse(lines.get(0).contains("结局="), "「无」那一行不该带结局码: " + lines);
    }

    @Test
    void anEmptyCapabilityIsNeverPrintedAsBlank() {
        LoaderPipeline.AbandonedInjection injected =
                new LoaderPipeline.AbandonedInjection("bench/T#m()V", "MIXIN_TARGET_MEMBER_UNRESOLVED", "");

        assertEquals(LoaderPipeline.CAPABILITY_UNKNOWN, injected.capability(),
                "空的能力串必须折成「未定」：印成空白等于这一栏没有信息量");
    }
}
