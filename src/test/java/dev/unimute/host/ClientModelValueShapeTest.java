package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「原版读得出来的键」不只要求键**存在**，还要求取值/形态与原版一致——判据可以比原版严，**不许比原版宽**。
 *
 * <p>依据（原始客户端 jar）：{@code BlockModel$Deserializer} 用 {@code getAsJsonArray} 读 {@code elements}/
 * {@code overrides}、{@code getAsJsonObject} 读 {@code display}；{@code gui_light} 走 {@code GuiLight.getByName}，
 * 只认 {@code front}/{@code side}，未知值抛 {@code IllegalArgumentException}。
 * 这些输入原版会抛，我们**必须仍记缺口**——否则「把 1377 行从缺口改判为记账错」就成了假绿的入口。
 *
 * <p>第四条：没有任何 {@code blockstates} 条目的制品要显式打 {@code closure=none reason=no-blockstates-entry}
 * ——「没有引用入口」与「我们没解析到」是两件事，读数上不许同形。
 */
class ClientModelValueShapeTest {

    @Test
    void aBogusGuiLightValueIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/light.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"gui_light\":\"bogus\"}")));

        assertTrue(scan.mapped().isEmpty(), "原版 GuiLight.getByName 对未知值抛异常，我们不能记成已承载：" + scan.mapped());
        assertEquals(1, scan.unmapped().size(), "必须落回缺口台账");
        assertEquals(ClientRule.MODEL, scan.unmapped().get(0).rule());
        assertTrue(scan.unmapped().get(0).message().contains("gui_light"), scan.unmapped().get(0).message());
    }

    @Test
    void theTwoGuiLightValuesVanillaAcceptsAreCarried(@TempDir Path dir) throws IOException {
        for (String light : new String[] {"front", "side"}) {
            ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir.resolve(light), Map.of(
                    "assets/demo/models/item/light.json",
                    "{\"parent\":\"minecraft:block/cube_all\",\"gui_light\":\"" + light + "\"}")));
            assertEquals(1, scan.mapped().size(), "原版认 " + light + "：" + scan.unmapped());
            assertTrue(scan.unmapped().isEmpty(), "合法取值不该产缺口：" + scan.unmapped());
        }
    }

    @Test
    void anElementsThatIsNotAnArrayIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/elements.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"elements\":\"x\"}")));

        assertTrue(scan.mapped().isEmpty(), "原版 getAsJsonArray 对非数组抛错：" + scan.mapped());
        assertEquals(1, scan.unmapped().size());
        assertTrue(scan.unmapped().get(0).message().contains("elements"), scan.unmapped().get(0).message());
    }

    @Test
    void aDisplayThatIsNotAnObjectIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/display.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"display\":\"x\"}")));

        assertTrue(scan.mapped().isEmpty(), "原版 getAsJsonObject 对非对象抛错：" + scan.mapped());
        assertEquals(1, scan.unmapped().size());
        assertTrue(scan.unmapped().get(0).message().contains("display"), scan.unmapped().get(0).message());
    }

    @Test
    void anOverridesThatIsNotAnArrayIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/overrides.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"overrides\":{}}")));

        assertTrue(scan.mapped().isEmpty(), "原版 getAsJsonArray 对非数组抛错：" + scan.mapped());
        assertEquals(1, scan.unmapped().size());
        assertTrue(scan.unmapped().get(0).message().contains("overrides"), scan.unmapped().get(0).message());
    }

    @Test
    void theSummaryLineSaysClosureNoneWhenThereAreNoBlockstates(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/block/orphan.json",
                "{\"parent\":\"minecraft:block/cube_all\"}")));

        String summary = HostRunner.clientSummary("demo", 0, 0, 0, 0, scan, 0);
        assertTrue(summary.startsWith("client declarations mod=demo "), "取的是启动摘要那一行：" + summary);
        assertTrue(summary.contains("closure=none"),
                "没有 blockstates 条目必须显式说出来，不能与「我们没解析到」同形：" + summary);
    }

    @Test
    void theSummaryLineSaysCompleteWhenTheClosureWasFullyReadable(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/blockstates/chair.json", "{\"variants\":{\"\":{\"model\":\"demo:block/chair\"}}}",
                "assets/demo/models/block/chair.json", "{\"parent\":\"minecraft:block/cube_all\"}")));

        String summary = HostRunner.clientSummary("demo", 0, 0, 0, 0, scan, 0);
        assertTrue(summary.contains("closure=complete"),
                "「什么都没缺」是个结论，必须显式印出来，不许沉默：" + summary);
    }

    @Test
    void theSummaryLineSaysPartialWhenNestedJarsWereNotScanned(@TempDir Path dir) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("assets/demo/models/item/x.json",
                "{\"parent\":\"minecraft:block/cube_all\"}".getBytes(StandardCharsets.UTF_8));
        files.put("META-INF/jars/inner.jar", new byte[] {'P', 'K', 3, 4});
        Path jar = ModJarBuilder.write(Files.createDirectories(dir), "models.jar", files);
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar);

        String summary = HostRunner.clientSummary("demo", 0, 0, 0, 0, scan, 0);
        assertTrue(summary.contains("closure=partial,nested-unscanned=1"),
                "嵌套 jar 里的 blockstates 我们没看，状态只能是 partial：" + summary);
        assertTrue(!summary.contains("closure=none") && !summary.contains("closure=complete"),
                "没看过的嵌套层不许说成「确实没有」，也不许说成 complete：" + summary);
    }

    @Test
    void anUnscannedArtifactNeverPrintsZeroNoneOrComplete() {
        String summary = HostRunner.clientSummary("demo", 0, 0, 0, 0, ClientModelScanner.Scan.notScanned(), 0);
        assertTrue(summary.contains("model-unreferenced=N/A(unscanned)"), summary);
        assertTrue(summary.contains("closure=unscanned"), "没测到写成 unscanned，不许是 none/complete/0：" + summary);
    }

    private static Path jar(Path dir, Map<String, String> entries) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        entries.forEach((name, json) -> files.put(name, json.getBytes(StandardCharsets.UTF_8)));
        return ModJarBuilder.write(Files.createDirectories(dir), "models.jar", files);
    }
}
