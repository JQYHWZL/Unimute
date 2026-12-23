package dev.unimute.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT 合并：可见性取宽不冲突，{@code final} 方向相反才冲突；给不出见证时必须降级为我方债。
 *
 * <p>口径依据见 {@link AtMerge}：{@code public} 与 {@code public-f} 是对同一个更宽终态的两种写法，
 * 而 {@code +f}/{@code -f} 是方向相反的两个终态。
 */
class AtMergeTest {

    private static AtMerge.Rule rule(String artifact, String access, String suffix) {
        return new AtMerge.Rule(
                artifact,
                artifact + "!META-INF/accesstransformer.cfg:1",
                "net.minecraft.world.entity.vehicle.AbstractMinecart",
                "m_213728_",
                "",
                AtMerge.Target.METHOD,
                AtMerge.Visibility.valueOf(access),
                switch (suffix) {
                    case "+f" -> AtMerge.Final.ADD;
                    case "-f" -> AtMerge.Final.REMOVE;
                    default -> AtMerge.Final.KEEP;
                },
                access.toLowerCase(java.util.Locale.ROOT) + suffix
                        + " net.minecraft.world.entity.vehicle.AbstractMinecart m_213728_");
    }

    @Test
    void thirdPartyModLoadingIsNotAConflict() {
        AtMerge.Result result = AtMerge.merge(List.of(
                rule("alpha.jar", "PROTECTED", ""),
                rule("beta.jar", "PUBLIC", "")));

        assertTrue(result.conflicts().isEmpty(), "两件都只想放宽，取宽即可，没有相反的要求");
        AtMerge.Combined combined = result.combined().get(
                "net.minecraft.world.entity.vehicle.AbstractMinecart#m_213728_");
        assertEquals(AtMerge.Visibility.PUBLIC, combined.access(), "可见性取更宽的那一档（上游语义）");
        assertEquals(AtMerge.Final.KEEP, combined.finalMode());
        assertEquals(List.of("alpha.jar", "beta.jar"), combined.contributors());
    }

    @Test
    void publicAndPublicFinalOnTheSameMemberWidenInsteadOfConflicting() {
        AtMerge.Result result = AtMerge.merge(List.of(
                rule("alpha.jar", "PUBLIC", ""),
                rule("beta.jar", "PUBLIC", "-f")));

        assertTrue(result.conflicts().isEmpty(),
                "public 与 public-f 只差一个 final 方向：只有一条在提 final 要求，取它即可，不是冲突");
        assertEquals(AtMerge.Final.REMOVE, result.combined().get(
                "net.minecraft.world.entity.vehicle.AbstractMinecart#m_213728_").finalMode());
    }

    @Test
    void oppositeFinalDirectionsAreAConflictWithWitness() {
        AtMerge.Result result = AtMerge.merge(List.of(
                rule("alpha.jar", "PUBLIC", "-f"),
                rule("beta.jar", "PUBLIC", "+f")));

        assertEquals(1, result.conflicts().size());
        MergeFinding finding = result.conflicts().get(0);
        assertTrue(finding.witnessed(), "单放一件不冲突、两件一起才冲突，见证成立");
        assertEquals(List.of("alpha.jar", "beta.jar"), finding.minimalSet());

        LoadRefusal refusal = finding.toRefusal();
        assertEquals(Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT, refusal.code());
        assertEquals(FailureKind.MOD_CONFLICT, refusal.kind(), "两件制品之间的事实冲突");
        assertTrue(refusal.detail().contains("+f") && refusal.detail().contains("-f"),
                "detail 必须同时写出两个方向与来源：" + refusal.detail());
    }

    @Test
    void oneArtifactContradictingItselfIsNotBlamedOnAMod() {
        AtMerge.Result result = AtMerge.merge(List.of(
                rule("alpha.jar", "PUBLIC", "-f"),
                rule("alpha.jar", "PUBLIC", "+f")));

        assertEquals(1, result.conflicts().size());
        MergeFinding finding = result.conflicts().get(0);
        assertFalse(finding.witnessed(), "同一件制品的两条规则不能当「两方冲突」的见证");
        LoadRefusal refusal = finding.toRefusal();
        assertEquals(FailureClassifier.CODE_ATTRIBUTION_UNPROVEN, refusal.code(),
                "给不出见证时分类器把码换成 ATTRIBUTION_UNPROVEN");
        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "归我方，不许指向模组");
    }

    @Test
    void distinctDescriptorsMeanDistinctOverloadsAndDoNotConflict() {
        AtMerge.Rule alpha = new AtMerge.Rule(
                "alpha.jar", "alpha.jar!cfg:3", "net.minecraft.world.level.Level", "m_46472_",
                "(Lnet/minecraft/world/level/Level;)V", AtMerge.Target.METHOD,
                AtMerge.Visibility.PUBLIC, AtMerge.Final.REMOVE, "public-f …(Level)V");
        AtMerge.Rule beta = new AtMerge.Rule(
                "beta.jar", "beta.jar!cfg:7", "net.minecraft.world.level.Level", "m_46472_",
                "(I)V", AtMerge.Target.METHOD,
                AtMerge.Visibility.PUBLIC, AtMerge.Final.ADD, "public+f …(I)V");

        AtMerge.Result result = AtMerge.merge(List.of(alpha, beta));

        assertTrue(result.conflicts().isEmpty(), "两个不同描述符是两条重载：一条去 final 一条加 final 互不相干");
        assertEquals(2, result.combined().size(), "按重载分别合并，各得一条");
        assertEquals(1, result.notes().size(), "为什么不合成一格，必须写出来");
    }

    @Test
    void wildcardMemberRuleOverlapsTheDescribedOverload() {
        AtMerge.Rule wildcard = new AtMerge.Rule(
                "alpha.jar", "alpha.jar!cfg:3", "net.minecraft.world.level.Level", "m_46472_", "",
                AtMerge.Target.METHOD, AtMerge.Visibility.PUBLIC, AtMerge.Final.REMOVE, "public-f …");
        AtMerge.Rule described = new AtMerge.Rule(
                "beta.jar", "beta.jar!cfg:7", "net.minecraft.world.level.Level", "m_46472_", "(I)V",
                AtMerge.Target.METHOD, AtMerge.Visibility.PUBLIC, AtMerge.Final.ADD, "public+f …(I)V");

        AtMerge.Result result = AtMerge.merge(List.of(wildcard, described));

        assertEquals(1, result.conflicts().size(),
                "没写描述符的规则落地到该类所有同名重载，所以它确实会碰到那一条");
        assertTrue(result.conflicts().get(0).witnessed());
    }
}
