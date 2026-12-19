package dev.unimute.host.arbitration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@code CRITICAL_DEPENDENCY_CONFLICT} 必须**有产出点**，而且拒绝行要点名两边。
 *
 * <h2>它此前只活在 javadoc 里</h2>
 *
 * <p>{@code DomainLedger} 类头写着「它必须与 {@code CRITICAL_DEPENDENCY_CONFLICT} 共用同一份事实」，
 * 而全仓没有任何地方产出这个码（{@code RefusalTableAlignmentGuardTest.OPEN} 里它挂在 {@code REGISTERED_ONLY}）。
 * 于是「同一领域两份权威实现」在 CLI 上以 {@code LAUNCH_CHOICE_UNAVAILABLE} 收场——那个码说的是
 * 「问不到玩家」，不是「两个模组抢同一个领域」。两句话对读者完全不同。
 *
 * <h2>为什么用临时账本</h2>
 *
 * <p>正式的 {@code contracts/domain-ledgers.json} 归 主（本笔禁改契约），所以用例自己写一份
 * 只含一个不可桥接领域的账本——判据在 {@link DomainLedger} 与 {@link Arbitrator} 里，不在这里重写。
 */
class ArbitrationRefusalsTest {

    private static final String LEDGER = """
            {
              "domains": [
                {
                  "domain": "energy",
                  "bridgeable": false,
                  "authorities": [
                    { "id": "teamreborn:energy", "modIds": ["teamreborn_energy"], "classes": ["team/reborn/energy/base/EnergyStorage"] },
                    { "id": "technici4n:tr-energy", "modIds": ["tr_energy"], "classes": ["net/fabricmc/fabric/api/transfer/v1/energy/EnergyStorage"] }
                  ]
                }
              ]
            }
            """;

    @Test
    void twoAuthoritiesInOneNonBridgeableDomainProduceTheCodeAndNameBothSides() throws IOException {
        Path root = Files.createTempDirectory("arb-refusals");
        Path ledger = root.resolve("domain-ledgers.json");
        Files.writeString(ledger, LEDGER, StandardCharsets.UTF_8);
        Path mods = Files.createDirectories(root.resolve("mods"));
        Files.writeString(mods.resolve("modA.jar"), "a", StandardCharsets.UTF_8);
        Files.writeString(mods.resolve("modB.jar"), "b", StandardCharsets.UTF_8);

        List<ArbitrationArtifact> artifacts = List.of(
                artifact("modA.jar", mods, "teamreborn_energy", "moda"),
                artifact("modB.jar", mods, "tr_energy", "modb"));

        LaunchArbitration.Prepared prepared = LaunchArbitration.prepare(
                new LaunchArbitration.Inputs(
                        mods,
                        root.resolve("compat-families.json"),
                        root.resolve("overlap-scope.json"),
                        root.resolve("injection-surface"),
                        ledger,
                        root.resolve("conflict-choices.json")),
                artifacts,
                List.of(),
                java.time.Instant.EPOCH);

        Optional<ArbitrationFinding> conflict = prepared.result().findings().stream()
                .filter(finding -> finding.kind() == ArbitrationFinding.Kind.DOMAIN_CONFLICT)
                .findFirst();
        assertTrue(conflict.isPresent(), () -> "同一领域两个权威在用必须出 DOMAIN_CONFLICT: "
                + prepared.result().findings() + " / " + prepared.result().observations());

        LoadRefusal refusal = ArbitrationRefusals.criticalDependencyConflict(conflict.get())
                .orElseThrow(() -> new AssertionError("这条结论必须给出带码的拒绝记录"));
        assertEquals("CRITICAL_DEPENDENCY_CONFLICT", refusal.code(), "码必须是登记过的那一个常量");
        // subject 由冲突失败汇生成：`参与方+参与方`——这就是「点名两个来源」的最短形态。
        assertEquals("teamreborn_energy+tr_energy", refusal.subject(), "subject 要点名冲突两侧的完整 id");
        assertTrue(refusal.detail().toLowerCase(java.util.Locale.ROOT).contains("energy"),
                () -> "领域 id 必须在 detail 里出现: " + refusal.detail());
        // 「点名两个来源与完整 id」：两侧的模组 id 与制品名都要出现在拒绝行里。
        assertTrue(refusal.detail().contains("teamreborn_energy"), () -> "拒绝行要点名第一侧: " + refusal.detail());
        assertTrue(refusal.detail().contains("tr_energy"), () -> "拒绝行要点名第二侧: " + refusal.detail());
        assertTrue(refusal.detail().contains("modA.jar"), () -> "拒绝行要点名第一件制品: " + refusal.detail());
        assertTrue(refusal.detail().contains("modB.jar"), () -> "拒绝行要点名第二件制品: " + refusal.detail());
        // 冲突必须有可重算的最小见证：两个参与方都在归因里。
        assertEquals("MOD_CONFLICT", refusal.kind().name(), "归因必须是冲突，不是模组缺陷、也不是加载器缺陷");
        assertTrue(refusal.toString().contains("modA") || refusal.toString().contains("modB"),
                () -> "一行文本里要看得到参与方: " + refusal);
    }

    @Test
    void otherFindingKindsDoNotBorrowThisCode() {
        ArbitrationFinding warning = new ArbitrationFinding(
                ArbitrationFinding.Kind.FAMILY_WARNING,
                CompatFamilies.Severity.WARNING,
                "sodium",
                "两个渲染后端",
                "可共存但会重复",
                List.of("evidence"),
                "移出一个",
                dev.unimute.failure.AttributionTable.Debt.MOD_CONFLICT,
                List.of(),
                ArbitrationFinding.Options.WARN_ONLY,
                "fingerprint");
        assertTrue(ArbitrationRefusals.criticalDependencyConflict(warning).isEmpty(),
                "别的结论各有归宿，不许借用这个码——否则按码聚合时两件事会印成一件");
        assertFalse(ArbitrationRefusals.criticalDependencyConflicts(List.of(warning)).iterator().hasNext(),
                "列表版本同样不许产出");
    }

    private static ArbitrationArtifact artifact(String fileName, Path modsRoot, String modId, String version)
            throws IOException {
        Path file = modsRoot.resolve(fileName);
        // 指纹只用来「认人」，用例里不必真的算摘要：确定性、非空、64 位十六进制即可。
        String sha = String.format("%064x", Integer.toUnsignedLong(fileName.hashCode()));
        return new ArbitrationArtifact(
                fileName,
                sha,
                false,
                Optional.of(file),
                List.of(new ArbitrationArtifact.Member(modId, version, List.of(), List.of())));
    }
}
