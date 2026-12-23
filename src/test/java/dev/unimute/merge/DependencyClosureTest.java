package dev.unimute.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 依赖闭包合并：区间求交后看本批有没有可用版本；无解给两件的最小见证；读不懂按我方债拒绝。
 *
 * <p>口径依据见 {@link DependencyClosure}：Forge/Fabric 都没有 SAT 求解器，
 * 「合并」就是「装的这个版本是否落在每个区间里」。
 */
class DependencyClosureTest {

    private static DependencyClosure.Requirement requirement(String artifact, String modId, String range) {
        return new DependencyClosure.Requirement(artifact, modId, "cloth-config", range);
    }

    @Test
    void overlappingRangesWithAnAvailableVersionPass() {
        DependencyClosure.Result result = DependencyClosure.solve(
                List.of(requirement("alpha.jar", "alpha", "[1.0,)"),
                        requirement("beta.jar", "beta", "[1.2,1.5)")),
                Map.of("cloth-config", List.of("1.3")));

        assertTrue(result.conflicts().isEmpty(),
                "交集是 [1.2,1.5)，本批装的 1.3 落在里面，两件都满足");
        assertEquals(List.of("1.3"), result.resolved().get(0).satisfied());
        assertTrue(result.resolved().get(0).violated().isEmpty());
    }

    @Test
    void rangesWithNoCommonAvailableVersionConflictWithPairWitness() {
        DependencyClosure.Result result = DependencyClosure.solve(
                List.of(requirement("alpha.jar", "alpha", "[1.0,1.2)"),
                        requirement("beta.jar", "beta", "[1.5,)")),
                Map.of("cloth-config", List.of("1.1", "1.6")));

        assertEquals(1, result.conflicts().size());
        MergeFinding finding = result.conflicts().get(0);
        assertTrue(finding.witnessed());
        assertEquals(List.of("alpha", "beta"), finding.minimalSet());
        LoadRefusal refusal = finding.toRefusal();
        assertEquals(Refusals.DEPENDENCY_CONFLICT, refusal.code());
        assertEquals(FailureKind.MOD_CONFLICT, refusal.kind());
        assertTrue(refusal.detail().contains("[1.0,1.2)") && refusal.detail().contains("[1.5,)"),
                "见证要把两个区间原文与「没有公共版本」摆出来：" + refusal.detail());
    }

    @Test
    void unparsableRangeIsRefusedAsLoaderDebtNotAsSatisfied() {
        DependencyClosure.Result result = DependencyClosure.solve(
                List.of(requirement("alpha.jar", "alpha", ">=banana")),
                Map.of("cloth-config", List.of("1.3")));

        assertEquals(1, result.unparsable().size());
        assertTrue(result.conflicts().isEmpty(), "读不懂不是冲突，是缺口");
        LoadRefusal refusal = result.unparsable().get(0).toRefusal();
        assertEquals(Refusals.DEPENDENCY_UNRESOLVABLE, refusal.code());
        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind());
        assertTrue(refusal.detail().contains("无法解析"), refusal.detail());
    }

    @Test
    void fabricConjunctionsAndTrailingDashAreUnderstood() {
        assertTrue(DependencyClosure.parsable(">=1.20.1 <1.21"));
        assertTrue(DependencyClosure.parsable(">=1.20.1-"), "Fabric 允许尾部预发布标记 -");
        assertTrue(DependencyClosure.holds(">=1.20.1 <1.21", "1.20.1"));
        assertFalse(DependencyClosure.holds(">=1.20.1 <1.21", "1.21.1"));
        assertTrue(DependencyClosure.holds("*", "0.1.0"));
    }

    @Test
    void oneSideSatisfiableIsNotAConflict() {
        DependencyClosure.Result result = DependencyClosure.solve(
                List.of(requirement("alpha.jar", "alpha", "[1.0,1.2)"),
                        requirement("beta.jar", "beta", "[2.0,)")),
                Map.of("cloth-config", List.of("1.1")));

        assertTrue(result.conflicts().isEmpty(),
                "beta 单独就满足不了，那是它自己的环境问题，不许拿它当两件之间的冲突见证");
        assertEquals(1, result.resolved().get(0).violated().size());
    }
}
