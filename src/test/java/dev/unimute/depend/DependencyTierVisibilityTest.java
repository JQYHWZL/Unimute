package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 「我们没看那两档」与「制品真的没带」是两个事实，出口必须不同。
 *
 * <p>产品当前走 {@link DependencySources#loadedOnly}：那份素材里只有本次装载的模组，制品自带（JiJ / 夹带）
 * 与垫片都没有参与判定。在这个前提下把 {@code REQUIRED} 落空判成 {@code DEPENDENCY_MISSING}，
 * 等于把一件自带依赖的正常制品记成模组缺陷——玩家会去找模组作者，而作者是对的。
 *
 * <p>本用例的唯一变量是「素材有没有覆盖全部六档」：同一份输入，素材不全时记我方债
 * （{@code DEPENDENCY_UNRESOLVABLE}）；素材完整时才是模组的事。第三条证明「夹带里有的依赖解得开」——
 * 那是接线之后产品该有的形状。
 */
class DependencyTierVisibilityTest {

    /**
     * 素材不全 → <b>我方债 + 拒</b>（2026-12-20 裁定覆盖 2026-12-13 的「继续加载」）。
     *
     * <p>改前：{@code Accepted} + 一行 logged 记录（不阻断）。改后：必需依赖缺失一律拒绝启动，
     * 但归因是 {@code LOADER_DEFECT/DEPENDENCY_UNRESOLVABLE}——「我们没看全」是我们的债，不是制品缺依赖。
     * 证据行的要求不变：以 {@code inventory=incomplete} 开头，且点名没参与判定的两档。
     */
    @Test
    void missingDependencyOnIncompleteInventoryIsOurDebtAndStillRefuses() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("lib", null));

        DependencyGraph.Outcome outcome =
                DependencyGraph.resolve(List.of(mod), DependencySources.loadedOnly(List.of(mod)));

        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class,
                outcome.verdict(),
                () -> "必需依赖缺失一律拒绝启动（2026-12-20），但归因必须是我方债: " + outcome);
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals(DependencyGraph.CODE_DEPENDENCY_UNRESOLVABLE, refusal.code(),
                "素材不全时不许用「缺依赖」那枚码：那是把我们的视野缺口记成制品缺件");
        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "这是我们没看全，不是模组写错");
        assertTrue(refusal.detail().startsWith("inventory=incomplete"),
                () -> "理由行必须以它开头，读的人第一眼就能看出「是我们没看全」: " + refusal.detail());
        assertTrue(
                refusal.detail().contains("制品自带") && refusal.detail().contains("垫片"),
                "证据行必须点名这次没参与判定的两档，实际是: " + refusal.detail());
    }

    @Test
    void missingDependencyOnCompleteInventoryIsAnEnvironmentFact() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("nowhere", null));
        DependencySources complete =
                new DependencySources(DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(List.of(mod), complete);

        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, outcome.verdict());
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_MISSING,
                refusal.code(),
                "六档都看过还找不到，那才是「依赖没装」");
        // 2026-12-20 裁定（CLS-001 四档）：清单完整说明「我们看全了」，于是这一次的结论是
        // 「这件依赖确实不在这次装载集合里」——安装侧事实，不是制品写错，也不是我们没做到。
        assertEquals(FailureKind.ENVIRONMENT, refusal.kind());
    }

    @Test
    void dependencyShippedInsideTheArtifactsOwnNestedJarsIsResolved() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("lib", ">=1.0 <2.0"));
        DependencySources.Candidate holder = new DependencySources.Candidate(
                "needy.jar", "fabric", "needy", "1.0.0", Map.of("lib", "1.4.2"));
        DependencySources withNested = new DependencySources(List.of(holder), Map.of(), true);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(List.of(mod), withNested);

        assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class,
                outcome.verdict(),
                () -> "夹带里带着的依赖必须解得开，不许被判成缺失: " + outcome.verdict());
        assertEquals(
                DependencyGraph.Tier.NESTED,
                outcome.resolutions().get(0).tier(),
                "解析档位要记成「制品自带」，报表据此看得出是谁提供的");
    }

    private static LoadRefusal singleRefusal(DependencyGraph.Verdict verdict) {
        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict);
        assertEquals(1, refused.refusals().size(), () -> "期望恰好一条拒绝: " + refused.refusals());
        return refused.refusals().get(0);
    }

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(modId, UmIr.DependencyKind.REQUIRED, range, ORIGIN);
    }

    private static UmIr.Mod mod(String modId, String version, String loader, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                loader,
                UmIr.Side.BOTH,
                new UmIr.Artifact(modId + ".jar", "0".repeat(56) + String.format("%08x", modId.hashCode()), 128L),
                new UmIr.Identity(modId, version, null),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }

    private static final UmIr.Origin ORIGIN =
            new UmIr.Origin("FABRIC", "needy.jar!/fabric.mod.json#/depends", "/depends/needy");
}
