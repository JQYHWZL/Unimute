package dev.unimute.plan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 「谁是替换渲染管线的模组」这个判据只在 {@link RenderTier#classify} 里算一次，结论随 {@code Verdict} 出去。
 *
 * <p>来由：摘要那边曾经自己再查一遍集合印 {@code pipeline-replacing} 行，同一事实两处判——
 * 两处判据迟早会漂（今天已经因为「同一事实两处来源」踩过两次）。这里钉住「判据给的结论」与「独立重算」一致，
 * 以后谁再在调用方另写一份，这条就会红。
 */
class RenderTierVerdictFlagTest {

    private static final Set<String> REPLACING = Set.of("sodium", "iris");

    private static RenderTier.Subject subject(String unit, Set<String> targets) {
        return new RenderTier.Subject(unit, targets, true, Set.of(), false, List.of());
    }

    @Test
    void theFlagIsTrueForTheReplacingUnitEvenWithoutRenderTargets() {
        List<RenderTier.Verdict> verdicts = RenderTier.classify(
                List.of(subject("sodium", Set.of("net/minecraft/client/Minecraft"))), REPLACING);

        assertTrue(verdicts.get(0).pipelineReplacing(), "sodium 自己是替换者：结论必须随 verdict 出来");
    }

    @Test
    void theFlagIsFalseForOrdinaryUnits() {
        List<RenderTier.Verdict> verdicts = RenderTier.classify(
                List.of(subject("create", Set.of("net/minecraft/client/renderer/GameRenderer"))), REPLACING);

        assertFalse(verdicts.get(0).pipelineReplacing(), "create 不是替换者，但仍是渲染单元（两个事实要分开）");
        assertTrue(verdicts.get(0).renderTarget(), "它落在渲染包里，renderTarget 仍为真");
    }

    @Test
    void theFlagMatchesAnIndependentRecheck() {
        List<RenderTier.Subject> subjects = List.of(
                subject("sodium", Set.of("net/minecraft/client/Minecraft")),
                subject("create", Set.of("net/minecraft/world/level/Level")));

        List<RenderTier.Verdict> verdicts = RenderTier.classify(subjects, REPLACING);

        for (RenderTier.Verdict verdict : verdicts) {
            assertTrue(verdict.pipelineReplacing() == REPLACING.contains(verdict.unitId()),
                    "判据结论必须与独立重算一致：" + verdict.unitId());
        }
    }
}
