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
 * 扫描面 = **被引用闭包覆盖的模型**：原版 {@code ModelBakery} 只烘焙被 {@code blockstates} 与
 * {@code models/item} 入口引用到的模型（再顺着 {@code parent} 往上走），不被引用的模型文件永远不会被请求。
 * 实测依据：车万女仆 17 个 {@code blockstates} 里 **0 个**引用 {@code bedrock/} 那一族基岩模型，
 * 把它们报成缺口等于替原版操没人问的心。
 *
 * <p>**两向都必须钉住**，缺一条就是自欺：
 * <ol>
 *   <li>被 blockstates 引用的模型**必须仍报**（否则把真缺口藏起来）；</li>
 *   <li>不被引用的模型**不报**，但会计数（{@code unreferencedModels}），不许静默消失；</li>
 *   <li>被 {@code models/item/**} 覆盖的模型**必须仍报**（物品模型由物品注册名直接请求，没有 blockstates 引用）；</li>
 *   <li>{@code parent} 链上的模型**必须仍报**（被引用模型继承的父模型同样会被烘焙）。</li>
 * </ol>
 */
class ClientModelReferenceClosureTest {

    @Test
    void aModelNobodyReferencesIsNotReportedAsAGap(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/maid/models/bedrock/chair.json",
                "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":\"geometry.chair\",\"textures\":{}}")));

        assertTrue(scan.unmapped().isEmpty(), "没人引用的模型不该进缺口台账：" + scan.unmapped());
        assertTrue(scan.mapped().isEmpty(), "也不该被算成已承载：" + scan.mapped());
        assertEquals(1, scan.unreferencedModels(), "要单独计数，不许静默丢掉");
    }

    @Test
    void aModelReferencedByABlockstateIsStillReported(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/blockstates/chair.json",
                "{\"variants\":{\"\":{\"model\":\"demo:block/chair\"}}}",
                "assets/demo/models/block/chair.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"loader\":\"forge:obj\","
                        + "\"textures\":{\"all\":\"demo:block/chair\"}}")));

        assertEquals(1, scan.unmapped().size(), "被 blockstates 引用的模型必须仍报缺口：" + scan.unmapped());
        assertTrue(scan.unmapped().get(0).message().contains("<loader>"), scan.unmapped().get(0).message());
        assertEquals(0, scan.unreferencedModels(), "被引用的模型不该落进未引用计数");
    }

    @Test
    void itemModelsAreEntryPointsEvenWithoutBlockstates(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/models/item/chair.json",
                "{\"parent\":\"minecraft:item/generated\",\"loader\":\"forge:obj\"}")));

        assertEquals(1, scan.unmapped().size(),
                "item 模型由物品注册名直接请求，没有 blockstates 引用也必须报：" + scan.unmapped());
        assertEquals(0, scan.unreferencedModels(), "item 模型是入口，不算未引用");
    }

    @Test
    void theParentChainOfAReferencedModelIsInsideTheClosure(@TempDir Path dir) throws IOException {
        ClientModelScanner.Scan scan = ClientModelScanner.scan(jar(dir, Map.of(
                "assets/demo/blockstates/chair.json",
                "{\"multipart\":[{\"apply\":{\"model\":\"demo:block/chair\"}}]}",
                "assets/demo/models/block/chair.json",
                "{\"parent\":\"demo:block/chair_base\",\"textures\":{\"all\":\"demo:block/chair\"}}",
                "assets/demo/models/block/chair_base.json",
                "{\"parent\":\"minecraft:block/cube_all\",\"minecraft:geometry\":\"geometry.chair\"}")));

        assertEquals(1, scan.unmapped().size(),
                "父模型同样会被烘焙，必须仍在缺口台账里：" + scan.unmapped());
        assertTrue(scan.unmapped().get(0).message().contains("minecraft:geometry"),
                scan.unmapped().get(0).message());
        assertEquals(1, scan.mapped().size(), "被引用的子模型本身是简单模型：" + scan.mapped());
    }

    private static Path jar(Path dir, Map<String, String> entries) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        entries.forEach((name, json) -> files.put(name, json.getBytes(StandardCharsets.UTF_8)));
        return ModJarBuilder.write(Files.createDirectories(dir), "models.jar", files);
    }
}
