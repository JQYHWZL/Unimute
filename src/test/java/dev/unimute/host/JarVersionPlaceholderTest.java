package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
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
 * {@code ${file.jarVersion}} 必须在**转换期**就代入成真值，依赖求值才拿得到可比较的版本。
 *
 * <p>真实形态（161 只读读数，45 件里 4 件）：{@code curios} / {@code Jade} / {@code Patchouli} /
 * {@code touhoulittlemaid} 的 {@code mods.toml} 把 version 写成 {@code ${file.jarVersion}}，真值在
 * MANIFEST 主节的 {@code Implementation-Version}。本语料不触发（唯一被依赖的 Patchouli 区间是 {@code *}），
 * 但换非通配区间就会撞上：原样把占位符当版本串，区间求值会落到「解析不了」，那是**假缺口**——真值就在 MANIFEST 里。
 *
 * <p>两条方向：有 MANIFEST → 转换后的 {@code mod().version()} 就是真值；没有 MANIFEST → 带码拒绝并贴原文，
 * 不许当满足、也不许当成「这个制品没有版本」。
 */
class JarVersionPlaceholderTest {

    @Test
    void placeholderIsReplacedWithTheManifestImplementationVersion(@TempDir Path directory) throws IOException {
        Path jar = forgeJar(directory, "1.2.3", true);

        LoaderPipeline.Stage stage = new LoaderPipeline().convert(List.of(jar));

        LoaderPipeline.Stage.Converted converted = assertInstanceOf(
                LoaderPipeline.Stage.Converted.class, stage, () -> "带 MANIFEST 的制品必须转换成功: " + stage);
        UmIr.Mod mod = converted.mods().get(0);
        assertEquals("1.2.3", mod.mod().version(),
                () -> "占位符必须在转换期代入成 MANIFEST 的真值，否则依赖求值拿到的不是版本: " + mod.mod().version());
    }

    @Test
    void placeholderWithoutAManifestIsRefusedAndQuoted(@TempDir Path directory) throws IOException {
        Path jar = forgeJar(directory, null, false);

        LoaderPipeline.Stage stage = new LoaderPipeline().convert(List.of(jar));

        LoaderPipeline.Stage.Refused refused = assertInstanceOf(
                LoaderPipeline.Stage.Refused.class, stage, () -> "没有 MANIFEST 时不许把占位符当版本号放行: " + stage);
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals("FORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED", refusal.code(),
                () -> "失败形态要单独成码: " + refusal.detail());
        assertTrue(refusal.detail().contains("${file.jarVersion}"),
                () -> "读不懂的值必须原样贴出来: " + refusal.detail());
    }

    /** 一件最小的 Forge 制品：{@code mods.toml} 的 version 用占位符，MANIFEST 可选。 */
    private static Path forgeJar(Path directory, String implementationVersion, boolean withManifest)
            throws IOException {
        String toml = """
                modLoader="javafml"
                loaderVersion="[47,)"

                [[mods]]
                modId="patchouli"
                version="${file.jarVersion}"

                [[dependencies.patchouli]]
                modId="minecraft"
                type="required"
                versionRange="[1.20.1]"
                ordering="NONE"
                side="BOTH"
                """;
        Path jar = directory.resolve("patchouli.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(toml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            // Forge 制品必须有入口点类（带 @Mod 的类），否则转换器在「入口点扫描」这一步就以
            // FORGE_ENTRYPOINT_ABSENT 拒掉，占位符那条判据根本轮不到——夹具少一个类就会把用例
            // 验的东西换掉（批 48 合成树上这条就是这么红的）。
            String entrypoint = "dev.unimute.testsupport.forge.PatchouliEntrypoint";
            out.putNextEntry(new ZipEntry(entrypoint.replace('.', '/') + ".class"));
            out.write(ModJarBuilder.classBytes(entrypoint));
            out.closeEntry();
            if (withManifest) {
                String manifest = "Manifest-Version: 1.0\r\n"
                        + "Implementation-Version: " + implementationVersion + "\r\n\r\n";
                out.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
                out.write(manifest.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return jar;
    }
}
