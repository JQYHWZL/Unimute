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
 * 模型判据只拒**真几何/状态键**：不参与几何的元数据键（{@code credit} / {@code format_version} /
 * {@code __comment} / {@code __info} / {@code texture_size} / {@code gui_light} / {@code base}）不该把一个
 * 正常简单模型记成「我们承载不了」。
 *
 * <p>证伪形态：同一个模型，只加一个 {@code credit} 不得产生缺口；把 {@code credit} 换成 {@code elements}
 * 必须仍产生缺口，且 reason 里点名 {@code elements} 而不是 {@code credit}（以前按字段顺序只报首键，
 * 于是带署名的几何模型会被读成「原因是署名」）。
 *
 * <p>**不许收的两类**：{@code elements}/{@code display}/{@code overrides}/{@code loader}（真几何与运行期状态机）
 * 与 {@code render_type}/{@code ambientocclusion}（渲染分层与遮蔽）——后者收下却不真用就是假绿。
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
    void anElementModelIsStillAGapAndTheReasonNamesTheGeometricKey(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/geometry.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"credit\":\"Made with Blockbench\","
                        + "\"textures\":{\"layer0\":\"demo:block/x\"},\"elements\":[]}"));

        assertEquals(1, scan.unmapped().size(), "带 elements 的模型仍是缺口：" + scan.unmapped());
        assertEquals(ClientRule.MODEL, scan.unmapped().get(0).rule());
        String message = scan.unmapped().get(0).message();
        assertTrue(message.contains("<elements>"),
                "reason 必须点名真正的越界键 elements，而不是先撞到的 credit：" + message);
        assertTrue(message.contains("唯一的越界键") || message.contains("另有"),
                "reason 要说清有没有别的越界键，否则按首键分桶会算错：" + message);
    }

    @Test
    void severalOffendingKeysAreAllListed(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/block/two.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{},"
                        + "\"elements\":[],\"display\":{}}"));

        assertEquals(1, scan.unmapped().size(), "两个越界键仍是一条缺口：" + scan.unmapped());
        String message = scan.unmapped().get(0).message();
        assertTrue(message.contains("另有 1 个越界键") && message.contains("display"),
                "越界键要全部列出来，读报表的人才知道不止一个：" + message);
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
