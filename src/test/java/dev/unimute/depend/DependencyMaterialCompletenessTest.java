package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 同一份制品、同一个「必需依赖真的没装」，素材完整度只改<b>归因</b>，不改<b>结不结局</b>。
 *
 * <p>2026-12-20 裁定覆盖 2026-12-13 那条：<b>必需依赖缺失一律拒绝启动</b>，不再分素材全不全——
 * 上游加载器遇到 {@code requires X which is missing} 也拒绝启动，而不是带缺口继续；玩家要看到的是
 * 「你少装了 X」，不是一个进游戏之后静默失效的功能。这条口径同时把「推荐依赖（recommends）缺失」
 * 留在「记缺口继续加载」那一侧，两者在玩家体感上不能混。
 *
 * <p>所以两个方向的断言选法变了，但选法本身仍然是判据的一部分：
 *
 * <ul>
 *   <li>素材不全那一档<b>也拒</b>，但归因是我方债（{@link FailureKind#LOADER_DEFECT}）——「我们没看全」
 *       不许被记成模组缺依赖；</li>
 *   <li>素材完整那一档拒，归因是安装侧（{@code DEPENDENCY_MISSING} / {@link FailureKind#ENVIRONMENT}）。</li>
 * </ul>
 *
 * <p>它同时防住两种安静的退化：谁把必需依赖缺失改回「记一行继续加载」，第一条与第二条都会红；
 * 谁把素材不全那一档记成安装侧/模组侧，第一条会红。
 */
class DependencyMaterialCompletenessTest {

    private static final UmIr.Origin ORIGIN =
            new UmIr.Origin("FABRIC", "needy.jar!/fabric.mod.json#/depends", "/depends/needy");

    @Test
    void incompleteMaterialRefusesAsOurDebtWhileTheSameArtifactIsAnEnvironmentFactOnCompleteMaterial() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("nowhere", null));

        // 素材不全 → 也拒（必需依赖缺失一律拒绝启动），但归因必须是我方债：
        // 「我们没看全」不许被写成一件事都没有，更不许被写成模组缺依赖。
        DependencyGraph.Outcome onIncompleteMaterial = DependencyGraph.resolve(
                List.of(mod), DependencySources.loadedOnly(List.of(mod)));
        LoadRefusal onIncomplete = singleRefusal(onIncompleteMaterial.verdict());
        assertEquals(
                FailureKind.LOADER_DEFECT,
                DependencyGraph.kindOf(onIncomplete.code()),
                () -> "素材不全这一档必须归我方债，不许记成模组/安装侧: " + onIncomplete);
        assertTrue(
                onIncomplete.detail().contains("制品自带") && onIncomplete.detail().contains("垫片"),
                "拒绝理由必须点名这次没参与判定的两档，否则读的人会以为我们查全了: " + onIncomplete.detail());

        DependencySources complete =
                new DependencySources(DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true);
        LoadRefusal onCompleteMaterial =
                singleRefusal(DependencyGraph.resolve(List.of(mod), complete).verdict());

        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_MISSING,
                onCompleteMaterial.code(),
                "六档都看过还找不到，那才是「依赖没装」: " + onCompleteMaterial);
        assertEquals(
                FailureKind.ENVIRONMENT,
                onCompleteMaterial.kind(),
                "看全了还找不到 = 这次装的件不全（安装侧事实），不是制品写错: " + onCompleteMaterial);
    }

    @Test
    void theIncompleteMaterialRefusalNamesTheDependencyItCouldNotSee() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("nowhere", null));

        DependencyGraph.Outcome outcome =
                DependencyGraph.resolve(List.of(mod), DependencySources.loadedOnly(List.of(mod)));
        LoadRefusal refusal = singleRefusal(outcome.verdict());

        assertTrue(
                refusal.detail().contains("nowhere"),
                "拒绝理由必须点名缺的是哪一个 id: " + refusal.detail());
    }

    @Test
    void aBundledCopyOfTheSameDependencyMakesTheCompleteMaterialAccept() {
        UmIr.Mod mod = mod("needy", "1.0.0", "FABRIC", required("nowhere", null));
        DependencySources.Candidate holder =
                new DependencySources.Candidate("needy.jar", "fabric", "needy", "1.0.0", Map.of("nowhere", "1.0.0"));
        DependencySources withBundle = new DependencySources(List.of(holder), Map.of(), true);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(List.of(mod), withBundle);

        assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class,
                outcome.verdict(),
                () -> "夹带里带着的依赖必须解得开——这正是「不许拿空表冒充满载」那一侧: " + outcome.verdict());
        assertEquals(
                DependencyGraph.Tier.NESTED,
                outcome.resolutions().get(0).tier(),
                "解析档位要记成「制品自带」，报表据此看得出是谁提供的");
    }

    private static LoadRefusal singleRefusal(DependencyGraph.Verdict verdict) {
        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict, verdict::toString);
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
}
