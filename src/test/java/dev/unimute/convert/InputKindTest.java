package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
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
 * 输入形态判定：七种形态各一条，判据只看内容（条目名与条目位置），不看文件扩展名。
 *
 * <p>为什么这一族必须有：{@code mods/} 里出现不是模组的东西时，此前的结局是
 * {@code MOD_DEFECT/MOD_METADATA_MISSING}——把「这不是模组」写成「这个模组坏了」。
 * 判型是那句话的主语，判错一次，玩家就会去找模组作者要说法。
 */
class InputKindTest {

    @Test
    void fabricDescriptorMakesItAMod() {
        InputKind.Verdict verdict = InputKind.classify(List.of("fabric.mod.json", "com/example/Mod.class"));
        assertEquals(InputKind.Kind.MOD, verdict.kind());
    }

    @Test
    void forgeAndNeoForgeDescriptorsAlsoMakeItAMod() {
        assertEquals(InputKind.Kind.MOD, InputKind.classify(List.of("META-INF/mods.toml", "a/B.class")).kind());
        assertEquals(InputKind.Kind.MOD,
                InputKind.classify(List.of("META-INF/neoforge.mods.toml", "a/B.class")).kind());
    }

    @Test
    void packMetaWithOnlyAssetsIsAResourcePack() {
        InputKind.Verdict verdict = InputKind.classify(List.of("pack.mcmeta", "assets/demo/textures/x.png"));
        assertEquals(InputKind.Kind.RESOURCE_PACK, verdict.kind());
    }

    @Test
    void packMetaWithOnlyDataIsADataPack() {
        InputKind.Verdict verdict = InputKind.classify(List.of("pack.mcmeta", "data/demo/recipe/x.json"));
        assertEquals(InputKind.Kind.DATA_PACK, verdict.kind());
    }

    @Test
    void packMetaWithBothIsTheLegalCombinedShapeNotAConflict() {
        InputKind.Verdict verdict = InputKind.classify(
                List.of("pack.mcmeta", "assets/demo/lang/en_us.json", "data/demo/recipe/x.json"));
        assertEquals(InputKind.Kind.RESOURCE_AND_DATA, verdict.kind());
        assertTrue(verdict.evidence().contains("不是冲突"), "证据里要写明这是合法形态：" + verdict.evidence());
    }

    @Test
    void glslSourcesUnderShadersMakeItAShaderPack() {
        InputKind.Verdict verdict = InputKind.classify(List.of("shaders/shaders.properties", "shaders/final.fsh"));
        assertEquals(InputKind.Kind.SHADER_PACK, verdict.kind());
    }

    @Test
    void shaderPackWinsOverResourcePackWhenBothArePresent() {
        // 光影包常带 pack.mcmeta；判成资源包会让它进 resourcepacks/ 然后什么都不发生。
        InputKind.Verdict verdict = InputKind.classify(
                List.of("pack.mcmeta", "assets/x/y.png", "shaders/composite.vsh"));
        assertEquals(InputKind.Kind.SHADER_PACK, verdict.kind());
    }

    @Test
    void aJarThatOnlyCarriesOtherPacksIsComposite(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("bundle.jar");
        ByteArrayOutputStream resourcePack = zipOf(List.of("pack.mcmeta"), List.of("assets/demo/x.png"));
        ByteArrayOutputStream dataPack = zipOf(List.of("pack.mcmeta"), List.of("data/demo/x.json"));
        ByteArrayOutputStream shaderPack = zipOf(List.of("shaders/shaders.properties"), List.of("shaders/final.fsh"));
        write(jar, List.of(
                new Entry("packs/resource.zip", resourcePack.toByteArray()),
                new Entry("packs/data.zip", dataPack.toByteArray()),
                new Entry("packs/shader.zip", shaderPack.toByteArray())));

        InputKind.Verdict verdict = InputKind.classify(jar);

        assertEquals(InputKind.Kind.COMPOSITE, verdict.kind());
        assertTrue(verdict.evidence().contains("RESOURCE_PACK"), verdict.evidence());
        assertTrue(verdict.evidence().contains("DATA_PACK"), verdict.evidence());
        assertTrue(verdict.evidence().contains("SHADER_PACK"), verdict.evidence());
    }

    @Test
    void nestedModsDoNotMakeAJarComposite(@TempDir Path directory) throws IOException {
        // 模组里带别的模组（JiJ）是常态，那不是「复合包」；复合包指的是里面装着**包**。
        Path jar = directory.resolve("mod.jar");
        ByteArrayOutputStream nestedMod = zipOf(List.of("fabric.mod.json"), List.of("a/B.class"));
        write(jar, List.of(
                new Entry("fabric.mod.json", "{}".getBytes(StandardCharsets.UTF_8)),
                new Entry("META-INF/jars/inner.jar", nestedMod.toByteArray())));

        assertEquals(InputKind.Kind.MOD, InputKind.classify(jar).kind());
    }

    @Test
    void nothingRecognisableIsUnknown() {
        InputKind.Verdict verdict = InputKind.classify(List.of("readme.txt", "docs/guide.md"));
        assertEquals(InputKind.Kind.UNKNOWN, verdict.kind());
        assertTrue(verdict.evidence().contains("既没有模组描述符"), verdict.evidence());
    }

    @Test
    void packMetaWithoutEitherDirectoryIsNotGuessedAsAPack() {
        InputKind.Verdict verdict = InputKind.classify(List.of("pack.mcmeta"));
        assertEquals(InputKind.Kind.UNKNOWN, verdict.kind());
        assertTrue(verdict.evidence().contains("判不出"), verdict.evidence());
    }

    @Test
    void unknownEntriesCannotBeJudgedByExtension() {
        // 名字里带 .jar 的普通文件不是模组：判据只看内容。
        assertEquals(InputKind.Kind.UNKNOWN, InputKind.classify(List.of("looks-like-a-mod.jar.txt")).kind());
    }

    private record Entry(String name, byte[] bytes) {}

    private static ByteArrayOutputStream zipOf(List<String> names, List<String> payloadEntries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("{}".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            for (String name : payloadEntries) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[] {1, 2, 3});
                zip.closeEntry();
            }
        }
        return out;
    }

    private static void write(Path jar, List<Entry> entries) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Entry entry : entries) {
                zip.putNextEntry(new ZipEntry(entry.name()));
                zip.write(entry.bytes());
                zip.closeEntry();
            }
        }
    }
}
