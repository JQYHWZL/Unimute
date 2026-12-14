package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.failure.LoadReport;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 客户端读数必须**同一份值**出现在两处：stdout 摘要行（{@link HostRunner#clientSummary}）与
 * {@code unimute-report.json} 的 {@code clientDeclarations.mods[]}。报告侧重算就是第二份判据，两处迟早分叉。
 *
 * <p>两个语义在这里各钉一条：
 * <ol>
 *   <li>{@code closure} 四态互斥，未扫描是 {@code unscanned}（不是 {@code none}）；</li>
 *   <li>未扫描时 {@code modelUnreferenced} 写 {@code N/A(unscanned)}，**不许写 0**——
 *       「没测到」与「真为 0」在报表上必须长得不一样。</li>
 * </ol>
 */
class ClientDeclarationsReportTest {

    @Test
    void theReportCarriesTheSameValuesAsTheSummaryLine(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan models = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/blockstates/chair.json", "{\"variants\":{\"\":{\"model\":\"demo:block/chair\"}}}",
                "assets/demo/models/block/chair.json", "{\"parent\":\"minecraft:block/cube_all\"}",
                "assets/demo/models/block/orphan.json", "{\"parent\":\"minecraft:block/cube_all\"}")));

        String summary = HostRunner.clientSummary("demo", 3, 2, 1, 4, models, 5);
        ClientDeclarationsReport report = new ClientDeclarationsReport(List.of(
                ClientDeclarationsReport.entryOf("demo", 3, 2, 1, 4, models, 5)));
        JsonNode mod = report.toJson().path("mods").get(0);

        assertEquals("demo", mod.path("name").asText());
        assertEquals(3, mod.path("scanned").asInt());
        assertEquals(2, mod.path("subscriberClasses").asInt());
        assertEquals(1, mod.path("hookClasses").asInt());
        assertEquals(4, mod.path("registrations").asInt());
        assertEquals(models.scannedFiles(), mod.path("modelFiles").asInt());
        assertEquals(models.mapped().size(), mod.path("simpleModels").asInt());
        assertEquals(5, mod.path("unmapped").asInt());
        assertEquals("complete", mod.path("closure").asText());
        // 与 stdout 行逐字一致：同一批数值在两处prints/JSON 里不许出现两种写法。
        assertTrue(summary.contains("scanned=3") && summary.contains("registrations=4"), summary);
        assertTrue(summary.contains("model-files=" + models.scannedFiles()), summary);
        assertTrue(summary.contains("closure=complete"), summary);
        assertTrue(summary.contains("model-unreferenced=" + models.unreferencedModels()), summary);
        assertTrue(mod.path("modelUnreferenced").asText().equals(String.valueOf(models.unreferencedModels())),
                "未引用计数两处必须同值：" + mod);
    }

    @Test
    void theWrittenFileCarriesClientDeclarations(@TempDir Path dir) throws IOException {
        Path gameDir = Files.createDirectories(dir.resolve("game"));
        ClientModelScanner.Scan models = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/x.json", "{\"parent\":\"minecraft:block/cube_all\"}")));
        ClientDeclarationsReport declarations = new ClientDeclarationsReport(List.of(
                ClientDeclarationsReport.entryOf("demo", 1, 0, 0, 0, models, 0)));

        Optional<Path> written = LoadReportWriter.write(
                new LoadReport(List.of(), Optional.empty()), java.util.Set.of(), gameDir,
                line -> { }, LoadReportWriter.Phase.EXITED, null, declarations);

        assertTrue(written.isPresent(), "报告必须写出来");
        JsonNode root = new ObjectMapper().readTree(written.get().toFile());
        JsonNode mod = root.path("clientDeclarations").path("mods").get(0);
        assertEquals("demo", mod.path("name").asText());
        assertEquals("none", mod.path("closure").asText(), "没有 blockstates 条目就是 none：" + mod);
        assertEquals("0", mod.path("modelUnreferenced").asText(),
                "这一件真扫过且模型被 item 入口引用，所以是 0：" + mod);
    }

    @Test
    void anUnscannedArtifactNeverWritesZero(@TempDir Path dir) throws IOException {
        Path gameDir = Files.createDirectories(dir.resolve("game"));
        ClientDeclarationsReport declarations = new ClientDeclarationsReport(List.of(
                ClientDeclarationsReport.entryOf("demo", 0, 0, 0, 0, ClientModelScanner.Scan.notScanned(), 0)));

        Optional<Path> written = LoadReportWriter.write(
                new LoadReport(List.of(), Optional.empty()), java.util.Set.of(), gameDir,
                line -> { }, LoadReportWriter.Phase.EXITED, null, declarations);

        JsonNode mod = new ObjectMapper().readTree(written.orElseThrow().toFile())
                .path("clientDeclarations").path("mods").get(0);
        assertEquals("N/A(unscanned)", mod.path("modelUnreferenced").asText(),
                "没测到不许写成 0：" + mod);
        assertEquals("unscanned", mod.path("closure").asText(), "没扫过不许说 none/complete：" + mod);
        assertFalse(mod.path("modelUnreferenced").asText().equals("0"), mod.toString());
    }

    @Test
    void aSecondScanDoesNotKeepTheFirstScansEntries(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan first = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/blockstates/chair.json", "{\"variants\":{\"\":{\"model\":\"demo:block/chair\"}}}",
                "assets/demo/models/block/chair.json", "{\"parent\":\"minecraft:block/cube_all\"}")));
        ClientDeclarationLedger.begin();
        HostRunner.clientScansOf("modA", EventSubscriberScanner.scan(Map.of()),
                ClientHookScanner.scan(Map.of()), first);
        assertEquals(1, ClientDeclarationLedger.snapshot().mods().size(), "第一次扫描要记一条");

        // 第二次：一件没有客户端声明的制品（mods=none 那一段）。台账必须清空，不许残留上一轮。
        ClientDeclarationLedger.begin();
        HostRunner.clientScansOf("modB", EventSubscriberScanner.scan(Map.of()),
                ClientHookScanner.scan(Map.of()), ClientModelScanner.Scan.notScanned());
        assertTrue(ClientDeclarationLedger.snapshot().mods().isEmpty(),
                "第二次扫描不许残留第一次的条目（账只在内存里攒着、清空时机不对就是这个形态）："
                        + ClientDeclarationLedger.snapshot().mods());
    }

    private static Path jar(Path dir, Map<String, String> entries) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        entries.forEach((name, json) -> files.put(name, json.getBytes(StandardCharsets.UTF_8)));
        return ModJarBuilder.write(Files.createDirectories(dir), "models.jar", files);
    }
}
