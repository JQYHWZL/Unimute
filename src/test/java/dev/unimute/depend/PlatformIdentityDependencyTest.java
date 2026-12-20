package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        // evaluate(List) 走的是 loadedOnly 那条不全素材路：素材不全 = 我方债 + 继续加载，所以这一侧本来就是 Accepted。
        // 真正的对照必须交全档素材——那时「平台自带的那档没提供」才是拒绝的依据。
        DependencySources complete =
                new DependencySources(DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true);

        assertTrue(
                DependencyGraph.evaluate(List.of(mod)) instanceof DependencyGraph.Verdict.Accepted,
                "素材不全时不许整批拒（我方债 + 继续加载）");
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
