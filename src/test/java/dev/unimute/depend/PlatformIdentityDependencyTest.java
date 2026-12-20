package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 平台身份不是依赖：{@code minecraft} / {@code fabricloader} 这类由加载器替上游作答的 id
 * <b>永远不参与依赖判定</b>，它们不在「本次加载的模组集合」里是正常形态。
 *
 * <p>来由：L5 把依赖校验接到 pipeline 后，第一个真实 Fabric 制品就被拒成 {@code DEPENDENCY_MISSING}，
 * 因为每个真实 Fabric 制品都把这两个 id 声明成必需依赖。判据从此只有一份实现（{@link DependencyGraph#PLATFORM_IDENTITIES}），
 * 不许各调用点各自手扣。
 */
class PlatformIdentityDependencyTest {

    @Test
    void ordinaryFabricArtifactDeclaringMinecraftAndLoaderPasses() {
        UmIr.Mod mod = mod("s5probe", "1.0.0",
                dep("minecraft", UmIr.DependencyKind.REQUIRED, "1.20.1"),
                dep("fabricloader", UmIr.DependencyKind.REQUIRED, ">=0.15.0"));

        DependencyGraph.Verdict verdict = DependencyGraph.evaluate(List.of(mod));

        assertTrue(
                verdict instanceof DependencyGraph.Verdict.Accepted,
                "声明 minecraft / fabricloader 的普通 Fabric 制品必须通过，实际: "
                        + (verdict instanceof DependencyGraph.Verdict.Refused refused
                                ? refused.refusals().get(0).detail()
                                : verdict));
    }

    @Test
    void genuinelyMissingRequiredDependencyIsStillRefusedWithNames() {
        UmIr.Mod mod = mod("s5probe", "1.0.0", dep("somethingelse", UmIr.DependencyKind.REQUIRED, ">=1.0.0"));

        // 清单完整的一侧：`loadedOnly` 里判不出「装没装」，那条路由 DependencyTierVisibilityTest 钉住。
        DependencyGraph.Verdict verdict = DependencyGraph.resolve(
                        List.of(mod),
                        new DependencySources(
                                DependencySources.loadedOnly(List.of(mod)).candidates(), java.util.Map.of(), true))
                .verdict();

        LoadRefusal refusal = ((DependencyGraph.Verdict.Refused) verdict).refusals().get(0);
        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code());
        // 缺一件普通模组的 id：安装侧缺件（ENVIRONMENT），不是制品写错（CLS-001 四档，2026-12-20 裁定）。
        assertEquals(FailureKind.ENVIRONMENT, refusal.kind());
        assertTrue(refusal.detail().contains("s5probe"), "理由必须点名制品: " + refusal.detail());
        assertTrue(refusal.detail().contains("somethingelse"), "理由必须点名缺的依赖: " + refusal.detail());
        assertTrue(refusal.detail().contains(">=1.0.0"), "理由必须带上声明的范围: " + refusal.detail());
    }

    @Test
    void callerCanDeclareExtraProvidedIdsWithoutChangingThePlatformTable() {
        UmIr.Mod mod = mod("s5probe", "1.0.0", dep("hostprovided", UmIr.DependencyKind.REQUIRED, "*"));
        // 旧期望「素材不全 = 我方债 + 继续加载，所以 Accepted」**已过期**：2026-12-20 裁定「必需依赖缺失
        // 一律拒绝启动」，覆盖了 2026-12-13 那条「素材不全就带着缺口继续」。同一条路现在仍然拒绝，
        // 只是归属与码不同——素材不全时「找不到」只说明我们没看第 3、5 档，所以记我方债
        // （DEPENDENCY_UNRESOLVABLE / LOADER_DEFECT，理由行以 inventory=incomplete 开头），
        // 不是 DEPENDENCY_MISSING（那会把我们的视野缺口算成玩家的安装问题）。
        // 真正的对照仍然必须交全档素材——那时「平台自带的那档没提供」才是安装侧的事实。
        DependencySources complete =
                new DependencySources(DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true);

        LoadRefusal incompleteMaterial = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class, DependencyGraph.evaluate(List.of(mod)))
                .refusals()
                .get(0);
        assertEquals(DependencyGraph.CODE_DEPENDENCY_UNRESOLVABLE, incompleteMaterial.code(),
                "素材不全时「找不到」是我们没看全，不是玩家没装：" + incompleteMaterial);
        assertEquals(FailureKind.LOADER_DEFECT, incompleteMaterial.kind(),
                "归因必须落在我方债那一档：" + incompleteMaterial);
        assertTrue(incompleteMaterial.detail().startsWith("inventory=incomplete"),
                "理由行必须以 inventory=incomplete 开头，读的人才分得清这一条的前提：" + incompleteMaterial.detail());
        assertTrue(
                DependencyGraph.resolve(List.of(mod), complete).verdict()
                        instanceof DependencyGraph.Verdict.Refused,
                "素材完整、平台那一档也没提供时，仍要拒");
        assertTrue(
                DependencyGraph.resolve(List.of(mod), complete, Set.of("hostprovided"), Map.of()).verdict()
                        instanceof DependencyGraph.Verdict.Accepted,
                "调用方声明 hostprovided 之后应当 Accepted：改的是 providedIds，不是平台表");
    }

    private static UmIr.Dependency dep(String modId, UmIr.DependencyKind kind, String range) {
        return new UmIr.Dependency(
                modId, kind, range, new UmIr.Origin("fabric", "fabric.mod.json", "/depends/" + modId));
    }

    private static UmIr.Mod mod(String id, String version, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, version, id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }
}
