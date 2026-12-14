package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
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
    void anArtifactWithoutBlockstatesSaysClosureNone(@TempDir Path dir) throws IOException {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try (PrintStream replacement = new PrintStream(captured, true, StandardCharsets.UTF_8)) {
            System.setOut(replacement);
            ClientModelScanner.scan(jar(dir, Map.of(
                    "assets/demo/models/block/orphan.json",
                    "{\"parent\":\"minecraft:block/cube_all\"}")));
        } finally {
            System.setOut(original);
        }
        String out = captured.toString(StandardCharsets.UTF_8);
        assertTrue(out.contains("closure=none reason=no-blockstates-entry"),
                "没有 blockstates 条目必须显式说出来，不能与「我们没解析到」同形：" + out);
    }

    private static Path jar(Path dir, Map<String, String> entries) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        entries.forEach((name, json) -> files.put(name, json.getBytes(StandardCharsets.UTF_8)));
        return ModJarBuilder.write(Files.createDirectories(dir), "models.jar", files);
    }
}
