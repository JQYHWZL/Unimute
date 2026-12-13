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
 * 依赖的「提供方版本」取自集合里那件制品自己声明的版本，我方身份表只在「提供方由我们垫」时生效。
 *
 * <p>由头是一次真实读数：{@code Botania}、{@code appleskin}、{@code architectury-fabric}、{@code create-fabric}
 * 四件在**已经把 {@code fabric-api-0.92.12+1.20.1.jar} 放进同一个集合**之后仍被判
 * {@code DEPENDENCY_UNRESOLVABLE} 指向 {@code fabric-api}。批次 45（#600）已把 {@code fabric-api}
 * 从身份表与平台模块前缀里摘出去；本用例钉住剩下那一半：<b>求值次序</b>——
 * 身份表命中必须让位于「集合里真有这件制品」。
 *
 * <p>四条按口径要求的方向（满足 / 不满足 / 缺席 / 版本读不懂），第五条专钉次序：拿一个
 * <b>仍在身份表里</b>的 id 造一件集合内制品，版本合规时必须放行——身份表若先截走，它永远不会被求值。
 */
class DependencyProviderVersionTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/fabric-api");

    @Test
    void providerInsideTheSetIsEvaluatedAgainstItsOwnDeclaredVersion() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));
        UmIr.Mod provider = mod("fabric-api", "0.92.12+1.20.1");

        DependencyGraph.Verdict.Accepted accepted = assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class,
                verdict(List.of(consumer, provider)),
                () -> "集合里那件 fabric-api 自己声明 0.92.12+1.20.1，满足 >=0.90.0，必须放行");

        assertEquals(1, accepted.edges().size());
        assertEquals("fabric-api", accepted.edges().get(0).toModId());
    }

    @Test
    void providerInsideTheSetBelowTheRangeIsRefusedWithBothVersionsInTheDetail() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));
        UmIr.Mod provider = mod("fabric-api", "0.80.0");

        LoadRefusal refusal = onlyRefusal(List.of(consumer, provider));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "装的是 0.80.0 属于装配侧事实，不是我们的能力缺口: " + refusal.detail());
        assertTrue(refusal.detail().contains("0.80.0"), "必须写出提供方实际声明的版本: " + refusal.detail());
        assertTrue(refusal.detail().contains(">=0.90.0"), "必须写出制品声明的范围: " + refusal.detail());
    }

    @Test
    void absentFabricApiIsAnInstallationSideMissingNotOurDebt() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));

        LoadRefusal refusal = onlyRefusal(List.of(consumer));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "fabric-api 是一件制品，缺席是安装侧事实；记成 DEPENDENCY_UNRESOLVABLE 会把玩家的问题算成我方债: "
                        + refusal.detail());
    }

    @Test
    void providerVersionThatCannotBeReadIsRefusedAndQuotedVerbatim() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));
        UmIr.Mod provider = mod("fabric-api", "not-a-version");

        LoadRefusal refusal = onlyRefusal(List.of(consumer, provider));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_RANGE_UNPARSEABLE, refusal.code(),
                "版本读不懂时不许当成满足: " + refusal.detail());
        assertTrue(refusal.detail().contains("not-a-version"), "读不懂的值必须原样贴出来: " + refusal.detail());
    }

    @Test
    void anIdentityNamedArtifactInsideTheSetWinsOverTheIdentityTable() {
        // `forge` 仍在身份表里；集合里却真的有一件叫 forge 的制品，版本落在范围内。
        // 身份表若先截走，这条依赖会记成平台档、版本从不参与比较——放行是「假通过」，
        // 而换个不合规的版本也不会红。这条用例的证伪：把 `!byModId.containsKey(id) &&` 去掉即变绿为不变色。
        UmIr.Mod consumer = mod("needy", "1.0.0", required("forge", ">=47.0"));
        UmIr.Mod provider = mod("forge", "47.4.28");

        assertInstanceOf(DependencyGraph.Verdict.Accepted.class, verdict(List.of(consumer, provider)),
                () -> "集合内那件 forge 声明 47.4.28，满足 >=47.0，必须走版本求值后放行");

        UmIr.Mod tooOld = mod("forge", "46.0.1");
        LoadRefusal refusal = onlyRefusal(List.of(consumer, tooOld));
        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "集合内的 forge 只有 46.0.1 时不许因为「它在身份表里」被判满足: " + refusal.detail());
    }

    private static DependencyGraph.Verdict verdict(List<UmIr.Mod> mods) {
        return DependencyGraph.resolve(mods, completeSources(mods)).verdict();
    }

    /** 全档可见的素材：缺席判定才落到「安装侧」，不会因为「我们没看全」翻成我方债。 */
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
