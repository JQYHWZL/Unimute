package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ModelDeclaration;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code ambientocclusion} 是**几何中性键**：原版自己的模型反序列化器就读它（客户端 jar 里只有一个类
 * 命中该字符串，同处还读 {@code elements}/{@code textures}/{@code parent}/{@code overrides}/{@code gui_light}），
 * 而模组 jar 已由 {@code host/builtin/PackRepositoryHook} 挂成资源包 —— 模型是原版在画，这个值由真实渲染器兑现。
 * 把它记成 {@code MODEL} 缺口是我们自己的记账错，不是能力缺口。
 *
 * <p>三条边必须同时钉住，缺一条就是「收一切」或「什么都不收」：
 * <ol>
 *   <li>布尔值 + 只带 parent/textures → 收成简单模型（不再记缺口）；</li>
 *   <li>值不是布尔 → **仍落缺口**（原版也读不出来，不替模组猜缺省值）；</li>
 *   <li>带 {@code elements} 的模型同样收——那是原版自己画的几何（见 {@code ClientModelMetadataKeysTest}）；</li>
 *   <li>{@code render_type} 一律不进白名单：原版客户端 jar 里它对 0 个类可见，收下等于把
 *       「渲染层不承载」报成「已承载」（真实语料里有 337 个只带 parent+textures+render_type 的模型）。</li>
 * </ol>
 */
class ClientModelAmbientOcclusionTest {

    @Test
    void aBooleanAmbientOcclusionIsAcceptedWithTheModel(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModel(dir,
                "assets/demo/models/block/glass.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"ambientocclusion\":false,"
                        + "\"textures\":{\"all\":\"demo:block/glass\"}}"));

        ModelDeclaration declaration = assertInstanceOf(
                ModelDeclaration.class, scan.mapped().get(0), "布尔的 ambientocclusion 不得让模型掉进缺口");
        assertEquals("demo:block/glass", declaration.identifier(), declaration.identifier());
        assertEquals(1, declaration.textures().size(), "纹理仍要按声明收下：" + declaration.textures());
        assertTrue(scan.unmapped().isEmpty(), "这一格不该再有缺口：" + scan.unmapped());
    }

    @Test
    void aNonBooleanAmbientOcclusionIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModel(dir,
                "assets/demo/models/block/odd.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"ambientocclusion\":\"yes\","
                        + "\"textures\":{\"all\":\"demo:block/odd\"}}"));

        assertTrue(scan.mapped().isEmpty(), "值不是布尔时不许猜：" + scan.mapped());
        assertEquals(1, scan.unmapped().size(), "非布尔值必须落回缺口台账");
        assertEquals(ClientRule.MODEL, scan.unmapped().get(0).rule());
        assertTrue(scan.unmapped().get(0).shape().contains("ambientocclusion"),
                "缺口要点名是哪个键：" + scan.unmapped().get(0).shape());
    }

    @Test
    void ambientOcclusionDoesNotTurnAKnownGeometryModelIntoAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModel(dir,
                "assets/demo/models/block/geometry.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"ambientocclusion\":true,\"elements\":[]}"));

        assertEquals(1, scan.mapped().size(), "elements 是原版自己画的几何，加不加 AO 都该收下");
        assertTrue(scan.unmapped().isEmpty(), "这一格不该再有缺口：" + scan.unmapped());
    }

    @Test
    void renderTypeIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModel(dir,
                "assets/demo/models/block/rail.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"render_type\":\"minecraft:cutout\","
                        + "\"textures\":{\"all\":\"demo:block/rail\"}}"));

        assertTrue(scan.mapped().isEmpty(),
                "render_type 不承载：收下它就是假绿（客户端仍按默认 RenderType 画）：" + scan.mapped());
        assertEquals(1, scan.unmapped().size(), "它必须留在缺口台账里");
        assertTrue(scan.unmapped().get(0).shape().contains("render_type"),
                "缺口要点名 render_type：" + scan.unmapped().get(0).shape());
    }

    private static Path artifactWithModel(Path dir, String entryName, String json) throws IOException {
        Path jar = dir.resolve("models-ao.jar");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entryName));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
