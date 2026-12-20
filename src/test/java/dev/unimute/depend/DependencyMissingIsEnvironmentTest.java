package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.DashboardBucket;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.RefusalTally;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.InjectionTargetRegistry;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.ModJarBuilder;
import dev.unimute.testsupport.Pipeline;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「缺依赖」是环境事实，不是模组缺陷（CLS-001，2026-12-20 主导者裁定）。
 *
 * <p>来由：2026-12-15 那批装载读数里 7 件正常模组（iris / supplementaries / waystones / createaddition /
 * Steam_Rails / True_POWER_of_Maid / solmaid）被判成模组缺陷，而上游两条对照线上它们要么跑通、
 * 要么是同一处缺件起不来——没有一件能指向上游同一制品的同一失败。产品当时的判决行同时写着
 * 「MOD_DEFECT」与「安装侧，它不是模组写错」，同一行自相矛盾。
 *
 * <p>三条判据各钉一个方向：①缺依赖必须是 {@code ENVIRONMENT}；②真正写坏的元数据仍然是
 * {@code MOD_DEFECT}（不许把这条修法变成「凡是拒绝都算环境」）；③这一档既不进模组缺陷，
 * 也不进通过率分子。
 */
class DependencyMissingIsEnvironmentTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/lib");

    @Test
    void missingRequiredDependencyIsAnEnvironmentFactNotAModDefect() {
        UmIr.Mod mod = mod("needy", "1.0.0", required("nowhere", ">=1.0"));

        LoadRefusal refusal = singleRefusalOf(DependencyGraph.resolve(
                        List.of(mod),
                        new DependencySources(
                                DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true))
                .verdict());

        assertEquals(DependencyGraph.CODE_DEPENDENCY_MISSING, refusal.code());
        assertEquals(
                FailureKind.ENVIRONMENT,
                refusal.kind(),
                "声明必需依赖是合法写法：缺的是这次装哪些件，不是模组写坏");
        assertEquals(
                RefusalTally.Bucket.ENVIRONMENT,
                RefusalTally.bucketOf(refusal),
                "统计桶与归因必须是同一件事，否则报表与日志互相指认对方在撒谎");
        assertEquals(
                dev.unimute.failure.CodeLabels.Owner.ENVIRONMENT,
                FailureClassifier.ownerOf(refusal.attribution()).orElseThrow(),
                "玩家看到的那句话要指向「装上缺的那一件」，不是「去找模组作者」");
        assertInstanceOf(
                Attribution.EnvironmentFact.class,
                refusal.attribution(),
                "归因的证据形态必须是环境事实：它带着「谁要什么」与安装侧的具体事实");
        assertFalse(
                refusal.detail().isBlank(),
                "证据行要能复述缺的是谁要什么，否则复核者回不到声明处");
    }

    /**
     * 反例：真正写坏的元数据仍然记模组缺陷。
     *
     * <p>没有这条，上面那条修法可以被读成「凡是拒绝都归环境」——那是把闸门关掉，不是修判据。
     */
    @Test
    void brokenMetadataIsStillAModDefect(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.fabricModMissingVersion(directory);
        InjectionTargetRegistry registry =
                IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK));

        LoadRefusal refusal = Pipeline.refusalOf(Pipeline.convertAndPreflight(jar, registry));

        assertEquals(
                FailureKind.MOD_DEFECT,
                refusal.kind(),
                "描述符缺必填字段是制品内部的事实，与环境无关：" + refusal.code());
        assertEquals(
                RefusalTally.Bucket.MOD_DEFECT,
                RefusalTally.bucketOf(refusal),
                "这条的桶也必须是模组缺陷，否则「缺依赖改环境」就顺手把所有模组缺陷洗白了");
    }

    /**
     * 报表口径：环境缺件不进通过率分子。
     *
     * <p>通过率的分母是全部制品、分子是「干净 PASS + 非我方问题」；这一档按「非我方问题」计入，
     * 但它是 REFUSED 而不是 PASS——所以它既不能被读成「跑通了」，也不能被读成「模组坏了」。
     */
    @Test
    void environmentRefusalIsNeverCountedAsModSideNorAsPass() {
        UmIr.Mod mod = mod("needy", "1.0.0", required("nowhere", ">=1.0"));
        LoadRefusal refusal = singleRefusalOf(DependencyGraph.resolve(
                        List.of(mod),
                        new DependencySources(
                                DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true))
                .verdict());

        DashboardBucket.Verdict verdict = DashboardBucket.ofArtifact(List.of(refusal), 0);
        assertTrue(verdict.bucket().isPresent(), "被拒绝的件不能落成「干净通过」");
        assertEquals(
                DashboardBucket.OUR_DEBT,
                verdict.bucket().orElseThrow(),
                "仪表按既有口径把环境缺件折进我方债（宁可高估我们的债），绝不折成模组缺陷");
        assertEquals(0, verdict.disagreements(), "归因、统计桶、标签三处必须一致，不许留「两张表打架」的痕迹");
        assertEquals(
                1,
                RefusalTally.of(List.of(refusal)).in(RefusalTally.Bucket.ENVIRONMENT).size(),
                "它单独进环境桶：既不并进模组缺陷，也不并进能力缺口");
    }

    private static LoadRefusal singleRefusalOf(DependencyGraph.Verdict verdict) {
        DependencyGraph.Verdict.Refused refused =
                assertInstanceOf(DependencyGraph.Verdict.Refused.class, verdict, () -> "必须被拒绝: " + verdict);
        assertEquals(1, refused.refusals().size(), "这条用例只验一条依赖，多出来的是夹具问题");
        return refused.refusals().get(0);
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

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(modId, UmIr.DependencyKind.REQUIRED, range, ORIGIN);
    }
}
