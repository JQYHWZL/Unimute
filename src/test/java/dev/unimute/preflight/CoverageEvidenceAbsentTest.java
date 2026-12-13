package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.InjectionTargetRegistry.ClassCoverage;
import dev.unimute.preflight.InjectionTargetRegistry.CoverageEvidence;
import dev.unimute.preflight.InjectionTargetRegistry.IndexSource;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * 归因行里「库条数取不到」的唯一写法是 {@code libs=absent}。
 *
 * <p>两方向：① 取不到 → {@code absent}（且不许再出现 {@code ?}）；② 取到了 → 数字照印。
 * 后者是反例守卫：改字面量时不许把「取到了」也写成一团，判据没有被放宽。
 */
class CoverageEvidenceAbsentTest {

    private static IndexSource callerIndex() {
        return new IndexSource("caller-index", false);
    }

    @Test
    void unknownLibraryCountIsPrintedAsAbsentNotAsAQuestionMark() {
        CoverageEvidence evidence = new CoverageEvidence(ClassCoverage.UNKNOWN, OptionalInt.empty(), callerIndex());

        String line = evidence.describe();

        assertEquals("coverage=UNKNOWN libs=absent source=caller-index provenance=none", line,
                "「不知道」只有一个写法：absent；问号会让同一事实长得像两处产出方");
        assertFalse(line.contains("libs=?"), "问号必须彻底消失：" + line);
        assertFalse(line.contains("libs=0"), "取不到不等于 0：0 是「一条都没并」，那是索引不全的证据：" + line);
    }

    @Test
    void aKnownLibraryCountIsStillPrintedAsItsNumber() {
        CoverageEvidence evidence = new CoverageEvidence(ClassCoverage.COMPLETE, OptionalInt.of(3), callerIndex());

        String line = evidence.describe();

        assertEquals("coverage=COMPLETE libs=3 source=caller-index provenance=none", line,
                "取到了就印数字——改字面量不许把这一档也吞掉");
        assertTrue(line.contains("libs=3"), line);
    }
}
