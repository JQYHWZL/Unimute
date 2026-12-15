package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ModelDeclaration;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientModelDeclarationNoParentTest {

    @Test
    void aModelWithoutParentIsAcceptedAsADeclaration(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/item/no_parent.json", "{\"textures\":{\"layer0\":\"demo:item/x\"}}"));

        ModelDeclaration declaration = assertInstanceOf(
                ModelDeclaration.class, scan.mapped().get(0), "缺省 parent 是上游合法形态，必须收成声明");
        assertTrue(declaration.parent().isEmpty(), "缺省 parent 用 Optional.empty 表示：" + declaration.parent());
        assertTrue(
                declaration.description().contains("parent=<缺省>"),
                "描述里必须打出可 grep 的字面 parent=<缺省>：" + declaration.description());
        assertEquals(1, scan.modelsWithoutParent(), "自证计数必须跟着涨");
        assertTrue(scan.unmapped().isEmpty(), "这一格不再进缺口台账：" + scan.unmapped());
    }

    @Test
    void aPresentParentIsStillValidated(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/item/with_parent.json",
                "{\"parent\":\"Minecraft:Block/Cube\",\"textures\":{}}"));

        assertTrue(scan.mapped().isEmpty(), "大写/非法父模型仍必须拒：" + scan.mapped());
        assertEquals(1, scan.unmapped().size(), "拒要落在缺口台账上");
        assertEquals(ClientRule.MODEL, scan.unmapped().get(0).rule());
    }

    @Test
    void aModelWithVanillaGeometryKeysIsAccepted(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(artifactWithModels(dir,
                "assets/demo/models/item/geometry.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"elements\":[]}"));

        assertEquals(1, scan.mapped().size(), "elements 是原版自己画的几何，不该记缺口：" + scan.unmapped());
        assertTrue(scan.unmapped().isEmpty(), "这一格不该再出现在缺口台账里：" + scan.unmapped());
    }

    @Test
    void theParentSlotCannotBeNullSoConsumersCannotNpe() throws Exception {
        assertEquals(
                Optional.class,
                ModelDeclaration.class.getRecordComponents()[1].getType(),
                "parent 槽位必须是 Optional：一旦有人改回 String，将来渲染面接上就是静默 NPE 的入口");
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
