package dev.unimute.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 注册事实这一档的采集状态：**空表只能是 {@code not-collected}，不许被读成「判过了、结果干净」**。
 *
 * <p>这三条钉的是同一件事的三个面：空清单进来的结局、显式 {@code not-collected} 的台账原文、
 * 以及「空表必须带理由」这条构造期不变量——没有理由的空表在报表里与通过无法区分，所以它连生成都不许。
 */
class PlanUniquenessFactStateTest {

    private static final String ARTIFACT = "dual.jar";

    @Test
    void anEmptyFactListIsRecordedAsNotCollectedInsteadOfPassing() {
        PlanUniqueness.Applied applied = assertInstanceOf(
                PlanUniqueness.Applied.class,
                PlanUniqueness.apply(ARTIFACT, List.of(unit("fabric")), List.of()));

        assertEquals(PlanUniqueness.FactSheet.class, applied.facts().getClass());
        assertFalse(applied.facts().collected(), "空清单不许被折成「采集到了 0 条」");
        assertEquals("not-collected", applied.facts().state());
        String line = applied.ledger().get(0);
        assertTrue(line.startsWith(PlanUniqueness.LEDGER_FACTS), () -> "台账第一行必须是采集读数: " + applied.ledger());
        assertTrue(line.contains("uniqueness.facts=0 state=not-collected"), line);
        assertTrue(line.contains("units=1"), line);
        assertTrue(line.contains("reason=") && !line.endsWith("reason="), () -> "空表要带理由: " + line);
    }

    @Test
    void anExplicitlyNotCollectedSheetKeepsItsReasonAndSiteCount() {
        PlanUniqueness.Applied applied = assertInstanceOf(
                PlanUniqueness.Applied.class,
                PlanUniqueness.apply(ARTIFACT, List.of(unit("fabric")),
                        PlanUniqueness.FactSheet.notCollected(1, 3, "标识符是运行期值")));

        String line = applied.ledger().get(0);
        assertTrue(line.contains("state=not-collected") && line.contains("sites=3"), line);
        assertTrue(line.contains("标识符是运行期值"), line);
    }

    @Test
    void anEmptySheetWithoutAReasonCannotBeConstructed() {
        assertThrows(IllegalArgumentException.class, () -> new PlanUniqueness.FactSheet(List.of(), 1, 0, " "),
                "没有理由的空表就是一次静默通过，构造期就拒掉它");
        assertThrows(IllegalArgumentException.class,
                () -> PlanUniqueness.FactSheet.collected(List.of(), 1, 0),
                "collected 不许用来表示「采集到 0 条」");
    }

    @Test
    void aCollectedSheetSaysSoAndTheCountsAgree() {
        PlanUniqueness.Applied applied = assertInstanceOf(
                PlanUniqueness.Applied.class,
                PlanUniqueness.apply(ARTIFACT, List.of(unit("fabric")),
                        List.of(new RegistrationFact("fabric", "minecraft:block", "example:ruby", "fabric#init"))));

        assertTrue(applied.facts().collected());
        String line = applied.ledger().get(0);
        assertTrue(line.contains("uniqueness.facts=1 state=collected"), line);
        assertEquals(Map.of("minecraft:block#example:ruby", "fabric"), applied.idOwners());
    }

    private static UnitCode unit(String unitId) {
        return new UnitCode(unitId, Map.of("com/example/Common", UnitCode.digest("shared".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
}
