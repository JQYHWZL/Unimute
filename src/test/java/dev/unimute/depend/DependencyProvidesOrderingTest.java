package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 判据次序：**先问有没有真实提供方，再问平台身份表**。
 *
 * <p>由头是 161 的只读读数（45 件语料）：唯一带 {@code provides} 的是
 * {@code fabric-api-0.92.12+1.20.1}，它声明 {@code provides: ["fabric"]}；而 {@code fabric} 同时在
 * {@link DependencyGraph#PLATFORM_IDENTITIES} 里。于是 4 件依赖 {@code fabric} 的制品
 * （createaddition / Patchouli / supplementaries / trinkets）的区间**从来没被求过值**——现在「碰巧」满足，
 * 一旦 fabric-api 缺席或版本旧到 0.86，它们仍会被判满足。**静默通过比缺件更难查：缺件至少有码。**
 *
 * <p>三条用例的唯一变量是「提供方在不在 / 版本够不够」：前两条钉住求值真的发生（旧行为下两条都会绿），
 * 第三条钉住平台身份那三族没被这次改动连带翻转。
 */
class DependencyProvidesOrderingTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/fabric");

    @Test
    void aProvidesProviderBelowTheDeclaredRangeIsRefused() {
        UmIr.Mod consumer = mod("supplementaries", "1.0.0", required("fabric", ">=0.92.0+1.20.1"));
        UmIr.Mod provider = mod("fabric-api", "0.86");

        LoadRefusal refusal = onlyRefusal(List.of(consumer, provider));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "提供方在、版本不够，属于安装侧，不许被「平台作答」放过: " + refusal.detail());
        assertTrue(refusal.detail().contains("0.86"), "必须写出提供方实际版本: " + refusal.detail());
        assertTrue(refusal.detail().contains(">=0.92.0+1.20.1"), "必须写出制品声明的范围: " + refusal.detail());
    }

    @Test
    void aProvidesProviderAboveTheDeclaredRangeSatisfiesTheDependency() {
        UmIr.Mod consumer = mod("supplementaries", "1.0.0", required("fabric", ">=0.92.0+1.20.1"));
        UmIr.Mod provider = mod("fabric-api", "0.92.12+1.20.1");

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, verdict(List.of(consumer, provider)),
                () -> "提供方版本满足时必段放行（否则第一条的红是靠「一律拒」得来的）");
    }

    @Test
    void purePlatformIdentitiesStillNeedNoArtifact() {
        UmIr.Mod consumer = mod("probe", "1.0.0",
                required("fabricloader", ">=0.15.0"),
                required("minecraft", "1.20.1"),
                required("java", ">=17"));

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, verdict(List.of(consumer)),
                () -> "平台身份三族缺席同名制品时仍不拒——这次改动不许把它们连带翻转");
    }

    private static DependencyGraph.Verdict verdict(List<UmIr.Mod> mods) {
        return DependencyGraph.resolve(
                        mods,
                        completeSources(mods),
                        DependencyGraph.platformProvidedIds(),
                        Map.of("fabric", "fabric-api"))
                .verdict();
    }

    private static DependencySources completeSources(List<UmIr.Mod> mods) {
        return new DependencySources(DependencySources.loadedOnly(mods).candidates(), Map.of(), true);
    }

    private static LoadRefusal onlyRefusal(List<UmIr.Mod> mods) {
        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class, verdict(mods), () -> "期望一次带码拒绝");
        assertEquals(1, refused.refusals().size(), () -> "期望恰好一条拒绝: " + refused.refusals());
        return refused.refusals().get(0);
    }

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(modId, UmIr.DependencyKind.REQUIRED, range, ORIGIN);
    }

    private static UmIr.Mod mod(String modId, String version, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(modId + ".jar", "0".repeat(56) + String.format("%08x", modId.hashCode()), 128L),
                new UmIr.Identity(modId, version, null),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }
}
