package dev.unimute.host.arbitration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 互斥家族到场时，「有没有别的模组真被挡住」必须进判据——它不是好看的分级，是**要不要拦启动**。
 *
 * <p>真实形态：{@code embeddium-0.3.31} 与 {@code sodium} 同属 {@code render-backend} 族，两者确实不能共存；
 * 但那一批里**没有任何模组依赖它们中的任何一个**，于是挑哪边都不改变其余制品的装载结果。旧口径按规则表的
 * {@code CRITICAL} 原样判，把这一件拦成 {@code UI_LAUNCH_CHOICE_UNAVAILABLE}——问一个答案不影响任何事的
 * 问题，却让玩家一次都起不来。
 *
 * <p>两条用例的**唯一变量是「有没有依赖者」**：没有 ⇒ 记 {@code family-exclusive-no-dependents} 观测并放行；
 * 有 ⇒ 照旧 {@code CRITICAL} + {@code CHOOSE_ONE} 拦。只做前一条会把真冲突一起放掉，只做后一条就是这次的事故。
 */
class ArbitratorFamilyAffectedTest {

    private static final String FAMILY = "render-backend";

    @Test
    void anExclusiveFamilyNothingDependsOnDoesNotBlockTheLaunch() {
        Arbitrator.Result result = evaluate(List.of(
                artifact("sodium-fabric-0.5.13.jar", "sodium", "0.5.13"),
                artifact("embeddium-0.3.31.jar", "embeddium", "0.3.31")));

        ArbitrationFinding finding = result.findings().get(0);
        assertEquals(ArbitrationFinding.Kind.FAMILY_EXCLUSIVE, finding.kind(),
                "事实仍是「这一族互斥」，只是不再拦启动: " + finding.logLine());
        assertEquals(0, finding.affectedCount(), "两侧都没有依赖者");
        assertEquals(CompatFamilies.Severity.WARNING, finding.severity(),
                "affected=0 不许判 critical: " + finding.logLine());
        assertEquals(ArbitrationFinding.Options.WARN_ONLY, finding.options());
        assertFalse(result.blocking(), "没有一件真被挡住，就不许拦启动");
        assertTrue(finding.logLine().contains("severity=warning") && finding.logLine().contains("affected=0"),
                "日志行也必须不再写 critical，否则读的人会去追「为什么 critical 没拦」: " + finding.logLine());
        assertTrue(result.observations().stream().anyMatch(line -> line.startsWith("family-exclusive-no-dependents")
                        && line.contains("family=" + FAMILY) && line.contains("affected=0")),
                "放行也要留一行「为什么放行」: " + result.observations());
    }

    @Test
    void anExclusiveFamilyWithADependentStillBlocks() {
        Arbitrator.Result result = evaluate(List.of(
                artifact("sodium-fabric-0.5.13.jar", "sodium", "0.5.13"),
                artifact("embeddium-0.3.31.jar", "embeddium", "0.3.31"),
                requires("architectury-9.2.14.jar", "architectury", "9.2.14", "embeddium")));

        ArbitrationFinding finding = result.findings().get(0);
        assertEquals(CompatFamilies.Severity.CRITICAL, finding.severity(),
                "有人依赖就必须让玩家选，不许为了修误杀把真冲突一起放掉");
        assertEquals(ArbitrationFinding.Options.CHOOSE_ONE, finding.options());
        assertEquals(1, finding.affectedCount(), "architectury 依赖 embeddium，被挡住的是一件");
        assertTrue(result.blocking(), "有依赖者的互斥族照旧拦启动");
        assertTrue(result.observations().stream()
                        .noneMatch(line -> line.startsWith("family-exclusive-no-dependents")),
                "有依赖者时不许再写「没人依赖」那行: " + result.observations());
    }

    private static Arbitrator.Result evaluate(List<ArbitrationArtifact> artifacts) {
        return Arbitrator.evaluate(new Arbitrator.Case(
                artifacts,
                new CompatFamilies.Rules(
                        List.of(family()), new CompatFamilies.GlobalImpact(2, CompatFamilies.Severity.CRITICAL),
                        "fp0", List.of()),
                Map.of(),
                InjectionSurface.Scope.none(),
                DomainLedger.Ledger.absent("contracts/domain-ledgers.json"),
                List.<LoadRefusal>of()));
    }

    private static CompatFamilies.Rule family() {
        return new CompatFamilies.Rule(
                FAMILY,
                CompatFamilies.Kind.CONFLICT,
                FAMILY,
                true,
                CompatFamilies.Severity.CRITICAL,
                List.of("sodium", "embeddium"),
                "why",
                List.of(),
                List.of());
    }

    private static ArbitrationArtifact artifact(String fileName, String modId, String version) {
        return member(fileName, modId, version, List.of());
    }

    private static ArbitrationArtifact requires(
            String fileName, String modId, String version, String required) {
        return member(fileName, modId, version, List.of(required));
    }

    private static ArbitrationArtifact member(
            String fileName, String modId, String version, List<String> requires) {
        return new ArbitrationArtifact(
                fileName,
                DependencyClosureTest.sha(fileName),
                false,
                Optional.empty(),
                List.of(new ArbitrationArtifact.Member(modId, version, requires, List.of())));
    }
}
