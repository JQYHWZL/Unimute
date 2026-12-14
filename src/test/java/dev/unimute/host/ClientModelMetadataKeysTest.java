package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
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
 * 模型判据 = **原版能反序列化的键集**（依据见 {@link ClientModelScanner} 的类注释：原版
 * {@code BlockModel$Deserializer} 读 parent/textures/elements/display/overrides/gui_light/ambientocclusion），
 * 而不是「我们描述得了的键集」。原版会画的模型不该被记成「我们承载不了」。
 *
 * <p>真正的缺口只剩三族：{@code render_type}（渲染分层）、{@code minecraft:geometry}（基岩几何）、
 * {@code loader}（obj 等外部几何）。原版反序列化器**遇未知键不报错**、按 parent/textures 当普通模型画，
 * 所以带这三族的后果是「几何缺失或画错」，不是「原版读不了」。
 *
 * <p>证伪形态：① 只加一个 {@code credit}／{@code elements}／{@code display} 不得产生缺口；
 * ② 加 {@code render_type}／{@code minecraft:geometry}／{@code loader} 必须仍产生缺口，且 reason 里点名那一族；
 * ③ 两个缺口键必须在同一行里都列出来（按首键分桶会算错）。
 */
class ClientModelMetadataKeysTest {

    @Test
    void aModelCarryingOnlyMetadataKeysIsAccepted(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/plain.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"credit\":\"Made with Blockbench\","
                        + "\"format_version\":\"1.21.1\",\"__comment\":\"note\",\"texture_size\":[16,16],"
                        + "\"gui_light\":\"front\",\"textures\":{\"layer0\":\"demo:block/x\"}}"));

        assertEquals(1, scan.mapped().size(), "只带元数据键的简单模型必须收成声明：" + scan.unmapped());
        assertTrue(scan.unmapped().isEmpty(), "这一格不该再出现在缺口台账里：" + scan.unmapped());
    }

    @Test
    void anElementModelIsAcceptedBecauseVanillaDrawsIt(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/geometry.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"credit\":\"Made with Blockbench\","
                        + "\"textures\":{\"layer0\":\"demo:block/x\"},\"elements\":[]}"));

        assertEquals(1, scan.mapped().size(), "elements 是原版自己画的几何，不该记成我方缺口：" + scan.unmapped());
        assertTrue(scan.unmapped().isEmpty(), "这一格不该再出现在缺口台账里：" + scan.unmapped());
    }

    @Test
    void displayAndOverridesAreAcceptedToo(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/item_like.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"layer0\":\"demo:block/x\"},"
                        + "\"display\":{\"gui\":{}},\"overrides\":[]}"));

        assertEquals(1, scan.mapped().size(), "display/overrides 是原版读的键，不是缺口：" + scan.unmapped());
        assertTrue(scan.unmapped().isEmpty(), scan.unmapped().toString());
    }

    @Test
    void aLoaderModelIsStillAGapAndTheReasonSpeaksOfMissingGeometry(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/obj.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"layer0\":\"demo:block/x\"},"
                        + "\"loader\":\"forge:obj\",\"model\":\"demo:models/block/x.obj\"}"));

        assertEquals(1, scan.unmapped().size(), "loader 族仍必须记缺口：" + scan.unmapped());
        assertEquals(ClientRule.MODEL, scan.unmapped().get(0).rule());
        String message = scan.unmapped().get(0).message();
        assertTrue(message.contains("<loader>"), "reason 要点名 loader：" + message);
        assertTrue(message.contains("几何缺失或画错"),
                "口径必须是「几何缺失或画错」，不许写成原版读不了：" + message);
    }

    @Test
    void aBedrockGeometryModelIsStillAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/bedrock.json",
                "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":\"geometry.x\","
                        + "\"textures\":{}}"));

        assertEquals(1, scan.unmapped().size(), "minecraft:geometry 族仍必须记缺口：" + scan.unmapped());
        assertTrue(scan.unmapped().get(0).message().contains("minecraft:geometry"),
                scan.unmapped().get(0).message());
    }

    @Test
    void severalGapKeysAreAllListed(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/two.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{},"
                        + "\"render_type\":\"minecraft:cutout\",\"loader\":\"forge:obj\"}"));

        assertEquals(1, scan.unmapped().size(), "两个缺口键仍是一条缺口：" + scan.unmapped());
        String message = scan.unmapped().get(0).message();
        assertTrue(message.contains("另有 1 个缺口键") && message.contains("loader"),
                "缺口键要全部列出来，读报表的人才知道不止一个：" + message);
    }

    @Test
    void renderTypeIsNotSwallowed(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/cutout.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{},\"render_type\":\"cutout\"}"));

        assertEquals(1, scan.unmapped().size(),
                "render_type 收下却不真用就是假绿：渲染分层没实现之前必须仍记缺口");
        assertTrue(scan.unmapped().get(0).message().contains("<render_type>"), scan.unmapped().get(0).message());
    }

    private static Path artifactWithModels(Path dir, String entryName, String json) throws IOException {
        Path jar = dir.resolve("models.jar");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entryName));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
