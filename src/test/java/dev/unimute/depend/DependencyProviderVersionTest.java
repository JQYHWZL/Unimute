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
 * 依赖的「提供方版本」必须取自集合里那件制品自己声明的版本，不是我方身份表。
 *
 * <p>由头是一次真实读数：{@code Botania}、{@code appleskin}、{@code architectury-fabric}、{@code create-fabric}
 * 四件在**已经把 {@code fabric-api-0.92.12+1.20.1.jar} 放进同一个集合**之后仍被报成
 * {@code DEPENDENCY_UNRESOLVABLE} 指向 {@code fabric-api}。两处错都在我们把
 * {@code fabric-api} 当成「平台身份 / 平台自带模块」处理：
 *
 * <ol>
 *   <li>{@link DependencyGraph#PLATFORM_IDENTITIES} 里有 {@code fabric-api}，于是这条依赖在版本求值之前
 *       就被平台档截走，集合里那件制品声明了什么版本根本没看；</li>
 *   <li>{@code fabric-} 前缀让 {@link DependencySources#platformModule} 把缺席的 {@code fabric-api}
 *       判成「我方没提供」，于是玩家的安装问题被记成我们的债。</li>
 * </ol>
 *
 * <p>四条用例的方向各不相同（放行 / 版本不符 / 缺席 / 版本读不懂），唯一变量是集合里那件制品的版本——
 * 只钉一个方向的话，把这处判据改回常量也不会红。
 */
class DependencyProviderVersionTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/fabric-api");

    @Test
    void providerInsideTheSetIsEvaluatedAgainstItsOwnDeclaredVersion() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));
        UmIr.Mod provider = mod("fabric-api", "0.92.12+1.20.1");

        DependencyGraph.Verdict verdict = DependencyGraph.resolve(
                        List.of(consumer, provider), completeSources(List.of(consumer, provider)))
                .verdict();

        DependencyGraph.Verdict.Accepted accepted = assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class,
                verdict,
                () -> "集合里那件 fabric-api 自己声明 0.92.12，满足 >=0.90.0，必须放行: " + verdict);
        assertEquals(1, accepted.edges().size());
        assertEquals("fabric-api", accepted.edges().get(0).toModId());
    }

    @Test
    void providerInsideTheSetBelowTheRangeIsRefusedWithBothVersionsInTheDetail() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));
        UmIr.Mod provider = mod("fabric-api", "0.80.0");

        LoadRefusal refusal = onlyRefusal(List.of(consumer, provider));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "装配侧的事实（装的是 0.80.0）不是我们的能力缺口: " + refusal.detail());
        assertTrue(refusal.detail().contains("0.80.0"), "必须写出提供方实际声明的版本: " + refusal.detail());
        assertTrue(refusal.detail().contains(">=0.90.0"), "必须写出制品声明的范围: " + refusal.detail());
    }

    @Test
    void absentFabricApiIsAnInstallationSideMissingNotOurDebt() {
        UmIr.Mod consumer = mod("botania", "1.0.0", required("fabric-api", ">=0.90.0"));

        LoadRefusal refusal = onlyRefusal(List.of(consumer));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                "fabric-api 是一件制品，缺席是安装侧的事实；记成 DEPENDENCY_UNRESOLVABLE 会把玩家的问题算成我方债: "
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

    /** 全档可见的素材：缺席判定才落到「安装侧」，不会因为「我们没看全」翻成我方债。 */
    private static DependencySources completeSources(List<UmIr.Mod> mods) {
        return new DependencySources(DependencySources.loadedOnly(mods).candidates(), Map.of(), true);
    }

    private static LoadRefusal onlyRefusal(List<UmIr.Mod> mods) {
        DependencyGraph.Verdict verdict = DependencyGraph.resolve(mods, completeSources(mods)).verdict();
        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class, verdict, () -> "期望一次带码拒绝: " + verdict);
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
