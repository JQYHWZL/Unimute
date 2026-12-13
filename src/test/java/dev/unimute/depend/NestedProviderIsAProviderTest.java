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
 * 嵌套模块（JiJ）的 mod id 也是提供者，且来源标识必须区分 {@code self} 与 {@code <外层>!/<模块>}。
 *
 * <p>由头：11 条的原文都是「没有任何制品提供 fabric-api…（我方债）」，而
 * {@code fabric-api-0.92.12+1.20.1.jar} **就在这批制品里**，它自带 53 个嵌套模块
 * （{@code META-INF/jars/*.jar}，{@code fabric-api-base} / {@code fabric-renderer-api-v1} … 全在）。
 * 玩家装了 fabric-api 却被告知「没装必需依赖」，那句话是假的。
 *
 * <p>三向，唯一变量是「提供方在最外层、在嵌套层、还是根本不在」；来源标识那一条是这次要新增的判据：
 * 出问题时我们必须说得出认的是哪一个（{@code fabric-api.jar} 还是
 * {@code fabric-api.jar!/META-INF/jars/fabric-api-base-0.4.29.jar}）。
 */
class NestedProviderIsAProviderTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/fabric-api-base");

    @Test
    void aNestedModuleSatisfiesTheDependencyAndItsOriginSaysSo() {
        UmIr.Mod consumer = mod("trinkets", "1.0.0", required("fabric-api-base", ">=0.1.2"));

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(
                List.of(consumer), sourcesWithNested("0.4.29"));

        DependencyGraph.Verdict.Accepted accepted = assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class, outcome.verdict(),
                () -> "嵌套模块提供的 id 必须算提供者: " + outcome.verdict());
        DependencyGraph.Resolution resolved = outcome.resolutions().stream()
                .filter(one -> one.dependencyId().equals("fabric-api-base"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("应当留下一条解析记录: " + outcome.resolutions()));
        assertEquals(DependencyGraph.Tier.NESTED, resolved.tier(),
                () -> "来源是嵌套件，档位必须记 NESTED: " + resolved);
        assertTrue(resolved.resolvedBy().contains("!/"),
                () -> "来源标识必须能区分 self 与 <外层>!/<模块>: " + resolved.resolvedBy());
    }

    @Test
    void aNestedModuleBelowTheRangeIsRefusedWithBothVersions() {
        UmIr.Mod consumer = mod("trinkets", "1.0.0", required("fabric-api-base", ">=0.1.2"));

        LoadRefusal refusal = onlyRefusal(List.of(consumer), sourcesWithNested("0.0.1"));

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                () -> "嵌套件版本不够属于安装侧: " + refusal.detail());
        assertTrue(refusal.detail().contains("0.0.1"), "必须写出提供方的版本: " + refusal.detail());
        assertTrue(refusal.detail().contains(">=0.1.2"), "必须写出声明范围: " + refusal.detail());
    }

    @Test
    void neitherTopLevelNorNestedProviderIsAMissingDependency() {
        UmIr.Mod consumer = mod("trinkets", "1.0.0", required("fabric-api-base", ">=0.1.2"));

        DependencySources none = new DependencySources(
                List.of(new DependencySources.Candidate("trinkets.jar", "fabric", "trinkets", "1.0.0")),
                Map.of(),
                true);

        LoadRefusal refusal = onlyRefusal(List.of(consumer), none);

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code(),
                () -> "既无顶层也无嵌套提供方，才是真的缺: " + refusal.detail());
    }

    /**
     * 一件外层 fabric-api，夹带一个 {@code fabric-api-base} 嵌套模块。
     *
     * <p>候选的 {@code fileName} 是**外层制品名**、{@code innerPath} 是制品内路径——这正是
     * {@link DependencySources.Candidate#origin()} 拼出 {@code <外层>!/<内层>} 的两个输入。
     */
    private static DependencySources sourcesWithNested(String nestedVersion) {
        return new DependencySources(
                List.of(
                        new DependencySources.Candidate("fabric-api-0.92.12+1.20.1.jar", "fabric", "fabric-api",
                                "0.92.12+1.20.1"),
                        new DependencySources.Candidate(
                                "fabric-api-0.92.12+1.20.1.jar",
                                "fabric",
                                "fabric-api-base",
                                nestedVersion,
                                "META-INF/jars/fabric-api-base-" + nestedVersion + ".jar",
                                Map.of())),
                Map.of(),
                true);
    }

    private static LoadRefusal onlyRefusal(List<UmIr.Mod> mods, DependencySources sources) {
        DependencyGraph.Verdict verdict = DependencyGraph.resolve(mods, sources).verdict();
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
