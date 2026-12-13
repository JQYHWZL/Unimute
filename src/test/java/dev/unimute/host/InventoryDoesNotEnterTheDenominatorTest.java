package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 提供方清单（{@code inventory}）只当提供方：**不进逐件判决、不进分母**。
 *
 * <p>这是「判定集合与提供方集合分开」这一笔最重要的守卫。逐件面判一件时，它的提供方常常在同批的别的件里；
 * 但一旦把那些件也送进同一条转换，它们就会落进 {@link LoaderPipeline#artifactOutcomes()}——
 * 而逐件判决、{@code LOAD_ARTIFACT} 行、通过率分母全从那里出。**「没判过的件出现在分母里」比
 * 「提供方找不到」更贵：前者会让通过率凭空变好看。**
 *
 * <p>三条断言同一输入：判定 {@code [A]}，提供方给 {@code [A, B, C]}——
 * 逐件判决里只许有 A；判决行只许点 A；B、C 一次都不许出现。{@code LOAD_ARTIFACT} 行由
 * {@link LoaderPipeline#artifactOutcomes()} 直接渲染，所以第二条由第一条机械保证，用例把两条都钉住。
 */
class InventoryDoesNotEnterTheDenominatorTest {

    @Test
    void inventoryArtifactsNeverAppearInThePerArtifactVerdict(@TempDir Path directory) throws IOException {
        Path judged = modJar(directory, "probe-a");
        Path providerB = modJar(directory, "probe-b");
        Path providerC = modJar(directory, "probe-c");

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Stage stage = pipeline.convert(List.of(judged), List.of(judged, providerB, providerC));

        assertInstanceOf(LoaderPipeline.Stage.Converted.class, stage,
                () -> "判定集合本身没被拒，转换应当成功: " + stage);

        List<LoaderPipeline.ArtifactOutcome> outcomes = pipeline.artifactOutcomes();
        assertEquals(1, outcomes.size(), () -> "逐件判决里只许有被判的那一件: " + names(outcomes));
        assertEquals(judged.getFileName().toString(), outcomes.get(0).artifact(),
                () -> "逐件判决点名必须是被判的那一件: " + names(outcomes));
        for (String artifact : names(outcomes)) {
            assertTrue(!artifact.equals(providerB.getFileName().toString())
                            && !artifact.equals(providerC.getFileName().toString()),
                    () -> "提供方清单里的件不许出现在逐件判决（分母）里: " + names(outcomes));
        }
    }

    private static List<String> names(List<LoaderPipeline.ArtifactOutcome> outcomes) {
        return outcomes.stream().map(LoaderPipeline.ArtifactOutcome::artifact).toList();
    }

    /** 造一件「有描述符 + 有真实入口点类」的 Fabric 制品：只有描述符的 jar 会被判成桩。 */
    private static Path modJar(Path directory, String modId) throws IOException {
        String entrypoint = "com.example." + modId.replace('-', '.') + ".Entry";
        String metadata = """
                {"schemaVersion":1,"id":"%s","version":"1.0.0",
                 "entrypoints":{"main":["%s"]}}
                """.formatted(modId, entrypoint);
        Path jar = directory.resolve(modId + ".jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write(metadata.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(entrypoint.replace('.', '/') + ".class"));
            out.write(ModJarBuilder.classBytes(entrypoint));
            out.closeEntry();
        }
        return jar;
    }
}
