package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 落地程度的判据：缺口与注入拒绝任一非零，结论就不许说「完全生效」（审⑤ T5-05 / W9）。
 *
 * <p>缺陷原形：那条判断是 {@code LoaderMain.runHost} 里的一行内联布尔，触达它要跑整批装配
 * （转换 → 预检 → 注入 → 宿主加载器 → 入口点），所以一条用例都没有。W9 的实测现象就是它漏了：
 * 同一份日志里 `injection applied=0 located=0 refused=56` 与 `verdict FULLY_EFFECTIVE gaps=0` 并存。
 *
 * <p>两个方向都要钉住——只做「有拒绝要红」的一边，会让判据退化成常量；只做另一边，
 * 则「注入拒绝进没进结论」这件事仍然没人验。
 */
class LandingConclusionTest {

    @Test
    void injectionRefusalsAloneAreEnoughToStopSayingFullyEffective() {
        LandingConclusion conclusion = LandingConclusion.of(0, 56, 0);

        assertFalse(conclusion.fullyEffective(), "56 条注入一处没落下，结论不许是「完全生效」");
        assertEquals(LandingConclusion.PARTIALLY_EFFECTIVE, conclusion.verdict());
        assertTrue(conclusion.line().contains("injection-refused=56"),
                "那个数必须原样出现在行上，否则读的人看不出「部分」到底是多少: " + conclusion.line());
        assertTrue(conclusion.line().contains("不是模组写错"),
                "注入拒绝是我方的债，行上要说清，否则玩家会去找模组作者: " + conclusion.line());
    }

    @Test
    void gapsAloneAreEnoughToo() {
        LandingConclusion conclusion = LandingConclusion.of(3, 0, 0);

        assertEquals(LandingConclusion.PARTIALLY_EFFECTIVE, conclusion.verdict(), "有缺口就不是完全生效");
        assertTrue(conclusion.line().contains("gaps=3"), "缺口条数要原样带出: " + conclusion.line());
    }

    @Test
    void cleanRunIsNotMisjudged() {
        LandingConclusion conclusion = LandingConclusion.of(0, 0, 0);

        assertTrue(conclusion.fullyEffective(), "零缺口零注入拒绝就是完全生效——不许把干净的启动误判成部分");
        assertEquals("verdict FULLY_EFFECTIVE gaps=0 injection-refused=0 plan-debts=0", conclusion.line(),
                "干净那一档的行文不许带任何缺口说明");
    }

    /** P9：计划期债务是第三条必要条件——它不进这张表时，报表可以说「完全生效」而预检早记了债。 */
    @Test
    void planDebtsAloneAreEnoughToStopSayingFullyEffective() {
        LandingConclusion conclusion = LandingConclusion.of(0, 0, 7);

        assertFalse(conclusion.fullyEffective(), "计划期已经记了 7 条债，结论不许是「完全生效」");
        assertEquals(LandingConclusion.PARTIALLY_EFFECTIVE, conclusion.verdict());
        assertTrue(conclusion.line().contains("plan-debts=7"),
                "那个数必须原样出现在行上，否则读的人看不出「部分」来自哪一层: " + conclusion.line());
    }

    @Test
    void negativeCountsAreRejectedOutright() {
        assertThrows(IllegalArgumentException.class, () -> LandingConclusion.of(-1, 0, 0),
                "负条数只可能是我们自己算错：抛，而不是让结论悄悄变成「部分生效」");
        assertThrows(IllegalArgumentException.class, () -> LandingConclusion.of(0, -1, 0));
    }
}
