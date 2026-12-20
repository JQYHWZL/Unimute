package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 上游对照记录的读法与索引口径：按制品内容哈希索引、同制品取最新、读不动就抛。
 *
 * <p>三条判据各自对应一种真实会犯的错：
 * <ul>
 *   <li>按文件名索引 → 「上游跑的是另一件同名制品」被当成同一件对照；</li>
 *   <li>取最旧或随便一条 → 上游修好之后我们还在拿旧的失败记录判模组有罪；</li>
 *   <li>读不动当空集 → 配置坏了却表现成「上游没跑过」，一次本该成立的判决悄悄变成我方债。</li>
 * </ul>
 */
class UpstreamLedgerTest {

    private static final String SHA_A = "a".repeat(64);
    private static final String SHA_B = "b".repeat(64);

    @Test
    void newestRecordForTheSameArtifactWins() {
        UpstreamLedger ledger = UpstreamLedger.of(List.of(
                record(SHA_A, UpstreamOracle.Outcome.FAILS, "2026-12-01T00:00:00Z"),
                record(SHA_A, UpstreamOracle.Outcome.RUNS, "2026-12-20T00:00:00Z")));

        assertEquals(
                UpstreamOracle.Outcome.RUNS,
                ledger.forArtifact(SHA_A).orElseThrow().outcome(),
                "同一制品取最新那一条：上游修好之后不许还拿旧失败判模组有罪");
        assertEquals(2, ledger.size(), "旧记录不丢弃，报告才说得出「上次跑通、这次失败」这种形态");
        assertEquals(1, ledger.artifacts());
    }

    @Test
    void recordsAreIndexedByContentHashNotByFileName(@TempDir Path directory) {
        UpstreamLedger ledger = UpstreamLedger.of(List.of(record(SHA_A, UpstreamOracle.Outcome.FAILS, "2026-12-20T00:00:00Z")));

        assertTrue(ledger.forArtifact(SHA_B).isEmpty(), "文件名相同也不是同一件制品");
        assertTrue(ledger.forArtifact("lithium.jar").isEmpty(), "拿文件名当键必须查不到，不许回落到模糊匹配");
        assertEquals(SHA_A, ledger.forArtifact(SHA_A.toUpperCase(java.util.Locale.ROOT)).orElseThrow().artifactSha256());
    }

    @Test
    void jsonRoundTripReadsEveryProvenanceKey(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("oracle.json");
        Files.writeString(file, """
                {"schema":"unimute-upstream-oracle/1","records":[
                  {"artifactFileName":"lithium-fabric-mc1.20.1-0.11.4.jar",
                   "artifactSha256":"%s","loaderName":"fabric","loaderVersion":"0.15.11",
                   "minecraftVersion":"1.20.1","jdkVersion":"openjdk 21.0.13.1",
                   "oracleVersion":"unimute-oracle/1","outcome":"FAILS",
                   "evidence":"[09:58:04] Exception in thread \\"main\\"","when":"2026-12-20T01:58:57Z"}
                ]}
                """.formatted(SHA_A), StandardCharsets.UTF_8);

        UpstreamOracle loaded = UpstreamLedger.load(file).forArtifact(SHA_A).orElseThrow();

        assertTrue(loaded.provenanceComplete(), "五项 provenance 齐全时这条记录应能参与判决: " + loaded.missingProvenance());
        assertEquals(UpstreamOracle.Outcome.FAILS, loaded.outcome());
        assertEquals("fabric", loaded.loaderName());
        assertTrue(loaded.evidence().contains("Exception in thread"), "证据原文必须原样读出: " + loaded.evidence());
    }

    @Test
    void unknownSchemaIsRefusedInsteadOfReadAsEmpty(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("wrong-schema.json");
        Files.writeString(file, "{\"schema\":\"something-else/1\",\"records\":[]}", StandardCharsets.UTF_8);

        IOException failure = assertThrows(IOException.class, () -> UpstreamLedger.load(file));
        assertTrue(failure.getMessage().contains("unimute-upstream-oracle/1"), "报错要点名期望的 schema: " + failure.getMessage());
    }

    @Test
    void unknownOutcomeIsRefusedInsteadOfGuessed(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("bad-outcome.json");
        Files.writeString(
                file,
                "{\"schema\":\"unimute-upstream-oracle/1\",\"records\":[{\"artifactSha256\":\"" + SHA_A
                        + "\",\"outcome\":\"MAYBE\"}]}",
                StandardCharsets.UTF_8);

        IOException failure = assertThrows(IOException.class, () -> UpstreamLedger.load(file));
        assertTrue(failure.getMessage().contains("MAYBE"), "把不认识的结局原文贴出来，别让人猜: " + failure.getMessage());
    }

    @Test
    void incompleteRecordIsStillRetrievableSoTheGateCanNameWhatIsMissing() {
        UpstreamOracle thin = new UpstreamOracle(
                "x.jar", SHA_A, "fabric", "", "", "openjdk 21", "oracle/1", UpstreamOracle.Outcome.FAILS, "crash", "t");

        Optional<UpstreamOracle> found = UpstreamLedger.of(List.of(thin)).forArtifact(SHA_A);

        assertTrue(found.isPresent(), "缺 provenance 的记录仍要取得到：判决要说清缺哪一项，而不是只说「没有对照」");
        assertEquals(List.of("minecraftVersion", "loaderVersion"), thin.missingProvenance(), "缺哪几项要按固定顺序列全");
        assertEquals(2, thin.missingProvenance().size());
    }

    private static UpstreamOracle record(String sha, UpstreamOracle.Outcome outcome, String when) {
        return new UpstreamOracle(
                "lithium.jar", sha, "fabric", "0.15.11", "1.20.1", "openjdk 21.0.13.1", "unimute-oracle/1",
                outcome, "evidence line", when);
    }
}
