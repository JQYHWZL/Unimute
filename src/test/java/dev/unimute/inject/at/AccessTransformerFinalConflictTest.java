package dev.unimute.inject.at;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.Refusals;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 同一目标上 final 方向相反（{@code +f} 与 {@code -f}）**必须加载期硬失败**，带专属码。
 *
 * <p>此前的行为是静默按 {@code -f} 取、只印一行 {@code access-transform-conflict}。那不是「宽容」：
 * {@code final} 只有两个终态，方向相反的两条规则没有任何一个终态能同时满足两边——按哪边取，另一边都会在
 * 运行期撞 {@code IllegalAccessError} 或写不进它以为已经锁住的字段，而症状指向模组自己。
 *
 * <p>判据是冲突（{@code MOD_CONFLICT}）而不是加载器缺陷：见证可重算——只放 A 的规则不冲突、只放 B 的规则
 * 不冲突、两件一起才冲突。用例同时钉住「可见性不同不拒」（那是单调放宽，上游语义）这一侧，否则
 * 判据会被写成「同目标多条就拒」，把正常的 Forge widening 叠层一起判死。
 */
class AccessTransformerFinalConflictTest {

    private static final String TARGET = "test/FinalProbe";
    private static final String MEMBER = "flag";

    @Test
    void oppositeFinalRequestsOnTheSameMemberAreRefusedWithTheirCode() {
        AccessTransformerConflict refused = assertThrows(
                AccessTransformerConflict.class,
                () -> new AccessTransformerProgram(List.of(
                        rule("probe-a.jar", AccessTransformerRule.FinalMode.ADD),
                        rule("probe-b.jar", AccessTransformerRule.FinalMode.REMOVE))),
                "final 方向相反时不许继续改字节：没有任何取值能同时满足两边");

        assertEquals(Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT, refused.refusal().code(),
                "必须是登记在册的码");
        assertEquals(FailureKind.MOD_CONFLICT, refused.refusal().kind(), "这是两边撞车，不是加载器缺陷");
        assertTrue(refused.refusal().detail().contains("probe-a.jar")
                        && refused.refusal().detail().contains("probe-b.jar"),
                "拒绝行必须点名两边的来源，读的人才知道该去掉哪一个: " + refused.refusal().detail());
        assertTrue(refused.refusal().attribution() instanceof Attribution.ConflictWitness witness
                        && witness.minimalConflictSet().size() == 2,
                "见证是最小冲突集（两个来源），不许降级成无证据的加载器缺陷: " + refused.refusal().attribution());
        assertEquals(
                CapabilityGapCodes.all().contains(Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT) ? 1 : 0,
                0,
                "冲突码不是能力缺口码：它不进缺口桶（缺口是「我们没做」，冲突是「两边撞车」）");
    }

    /** 只有一条 {@code +f} 或只有一条 {@code -f}：不冲突，照常建规则表。 */
    @Test
    void singleSidedFinalRequestsAreAccepted() {
        AccessTransformerProgram program = new AccessTransformerProgram(List.of(
                rule("probe-a.jar", AccessTransformerRule.FinalMode.ADD),
                rule("probe-c.jar", AccessTransformerRule.FinalMode.KEEP)));

        assertEquals(2, program.ruleCount(), "没有相反要求时两条规则都该在表里");
    }

    /**
     * 可见性要求不同**不拒**：上游 {@code getFixedAccess} 单调放宽，多条规则天然收敛到最宽。
     * 这一条与上面那条是同一判据的两个方向——只做拒的那一侧，正常 Forge widening 叠层会被一起判死。
     */
    @Test
    void differentVisibilityOnTheSameMemberIsNotAConflict() {
        AccessTransformerProgram program = new AccessTransformerProgram(List.of(
                rule("probe-a.jar", AccessTransformerRule.AccessLevel.PUBLIC, AccessTransformerRule.FinalMode.KEEP),
                rule("probe-b.jar", AccessTransformerRule.AccessLevel.PROTECTED, AccessTransformerRule.FinalMode.KEEP)));

        assertEquals(2, program.ruleCount(), "可见性不同只是「取更宽的那个」，不许当终态冲突");
    }

    /** 规则原文：{@code +f}/{@code -f}/普通三种写法，与解析出来的 final 方向一致。 */
    private static String rawOf(AccessTransformerRule.FinalMode mode) {
        return switch (mode) {
            case ADD -> "+f test.FinalProbe flag";
            case REMOVE -> "-f test.FinalProbe flag";
            case KEEP -> "public test.FinalProbe flag";
        };
    }

    private static AccessTransformerProgram.ResolvedRule rule(String origin, AccessTransformerRule.FinalMode mode) {
        return rule(origin, AccessTransformerRule.AccessLevel.PUBLIC, mode);
    }

    private static AccessTransformerProgram.ResolvedRule rule(
            String origin, AccessTransformerRule.AccessLevel access, AccessTransformerRule.FinalMode mode) {
        return new AccessTransformerProgram.ResolvedRule(
                TARGET,
                AccessTransformerRule.Target.FIELD,
                Set.of(MEMBER),
                "Z",
                access,
                mode,
                origin,
                1,
                rawOf(mode));
    }
}
