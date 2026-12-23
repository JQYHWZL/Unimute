package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 制品条目名只有一处（{@link DescriptorPaths}）：四处原来的路径常量都指向它。
 *
 * <h2>此前</h2>
 *
 * <p>{@code META-INF/mods.toml} 在四个类里各有一个常量：{@code InputKind.MODS_TOML}、
 * {@code LoaderClaims.FORGE_DESCRIPTOR}、{@code ModsTomlScan.PATH}、{@code ForgeModsToml.PATH}。
 * 任何一处改错（少个前缀、大小写不同）只会让**那一条**判据恒不命中，而「查不到」与「真的没有」
 * 在报表上长得一模一样。
 */
class DescriptorPathsTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().normalize();

    @Test
    void everyCopyPointsAtTheOneOwner() {
        assertEquals(DescriptorPaths.MODS_TOML, InputKind.MODS_TOML, "InputKind 那份必须是别名");
        assertEquals(DescriptorPaths.MODS_TOML, LoaderClaims.FORGE_DESCRIPTOR, "LoaderClaims 那份必须是别名");
        assertEquals(DescriptorPaths.MODS_TOML, dev.unimute.convert.forge.ModsTomlScan.PATH,
                "ModsTomlScan 那份必须是别名");
        assertEquals(DescriptorPaths.MODS_TOML, dev.unimute.depend.ForgeModsToml.PATH,
                "ForgeModsToml 那份必须是别名");
        assertEquals("META-INF/mods.toml", DescriptorPaths.MODS_TOML);
        assertEquals("META-INF/neoforge.mods.toml", DescriptorPaths.NEOFORGE_MODS_TOML);
        assertEquals("fabric.mod.json", DescriptorPaths.FABRIC_MOD_JSON);
    }

    @Test
    void nobodyKeepsTheirOwnLiteral() throws IOException {
        for (String relative : List.of("src/main/java/dev/unimute/convert/InputKind.java",
                "src/main/java/dev/unimute/convert/LoaderClaims.java",
                "src/main/java/dev/unimute/convert/forge/ModsTomlScan.java",
                "src/main/java/dev/unimute/depend/ForgeModsToml.java")) {
            Path file = ROOT.resolve(relative);
            assertTrue(Files.isRegularFile(file), "找不到 " + relative);
            StringBuilder code = new StringBuilder();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    continue;
                }
                code.append(line).append('\n');
            }
            assertFalse(code.toString().contains("= \"META-INF/mods.toml\""),
                    relative + " 里还留着自己那份描述符路径常量");
            assertTrue(code.toString().contains("DescriptorPaths"), relative + " 必须从唯一处取条目名");
        }
    }
}
