package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * 资源路径 → 模型标识符：`assets/<ns>/models/<path>.json` 必须变成 `<ns>:<path>`。
 *
 * <p>来由是真实误判：此前这里少切一个字符，`assets/patchouli/models/item/book_blue.json` 被拼成
 * `patchouli/:item/book_blue`（命名空间尾巴多一个 `/`），于是每一条**正常**模型声明都过不了
 * `ModelDeclaration` 的小写 `namespace:path` 校验，整族被记成 `CLIENT_UNMAPPED`。
 * 实测：`FarmersDelight` **765 → 0**、`Patchouli` **18 → 7**（剩下的 7 是 `<__info>` 复合模型与
 * Forge 客户端总线，属真缺口，不是这条）。
 *
 * <p>两个方向：规范路径必须通过且**不产缺口**；复合模型（带 elements/display/overrides）仍按缺口记。
 */
class ClientModelIdentifierTest {

    @Test
    void aPlainModelPathBecomesALowercaseNamespacePath(@TempDir Path directory) throws IOException {
        Path jar = modelJar(directory, "patchouli", "item/book_blue",
                "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"patchouli:item/book_blue\"}}");

        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar);

        assertEquals(1, scan.mapped().size(), "规范路径必须被承载：" + scan.unmapped());
        assertEquals(
                "patchouli:item/book_blue",
                scan.mapped().get(0).identifier(),
                "标识符必须是小写 namespace:path（此前这里多一个斜杠，整族模型都过不了校验）");
        assertTrue(scan.unmapped().isEmpty(), "规范路径不许产缺口：" + scan.unmapped());
    }

    @Test
    void aModelWithElementsIsStillRecordedAsUnsupported(@TempDir Path directory) throws IOException {
        Path jar = modelJar(directory, "patchouli", "item/book_completion",
                "{\"elements\":[],\"display\":{}}");

        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar);

        assertTrue(
                scan.mapped().isEmpty(),
                "带 elements/display 的复合模型不属于简单模型，不许被当成已承载：" + scan.mapped());
        assertTrue(
                !scan.unmapped().isEmpty(),
                "复合模型仍要记缺口（我们没承载这类形状）：" + scan.mapped());
    }

    private static Path modelJar(Path directory, String namespace, String path, String json) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("assets/" + namespace + "/models/" + path + ".json", json.getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(Files.createDirectories(directory), "models.jar", entries);
    }
}
