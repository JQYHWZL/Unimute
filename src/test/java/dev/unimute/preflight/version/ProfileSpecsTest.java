package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 版本档案是数据：加一版是加一份 JSON + 索引一行，**不改 Java**；删掉 spec 就是缺档而不是兜底。
 *
 * <p>为什么这两条要各写一条用例：
 *
 * <ol>
 *   <li>「加一版不改代码」是这次改动唯一的收益。没有用例，下一轮有人把索引读成硬编码常量表，
 *       功能看起来一样，收益却没了；</li>
 *   <li>「删掉 spec 就带码拒」是这次改动最容易退化的地方——退回 {@code minecraft1201()} 当兜底，
 *       症状是任何版本都按 1.20.1 的命名空间处理，日志里看不出来是猜的。</li>
 * </ol>
 *
 * <p>等价性（spec ≡ 旧的手写 ten-key）由 {@code MappingProfileTest#profileJsonLoadsIntoTheSameProfileTheFactoryBuilds}
 * 守着：那条用例与这里读的是**同一份独立内联 JSON** 与**同一份产品 spec**，比对的是对象相等。
 */
class ProfileSpecsTest {

    private static final String PROPERTY = ProfileSpecs.PROFILES_DIR_PROPERTY;

    @AfterEach
    void clearOverride() {
        System.clearProperty(PROPERTY);
    }

    @Test
    void addingAVersionIsAFileAndAnIndexLineNotACodeChange(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("index.json"), """
                { "formatVersion": 1, "profiles": [
                  { "version": "1.20.1", "resource": "1.20.1.json" },
                  { "version": "1.21.1", "resource": "1.21.1.json" } ] }
                """, StandardCharsets.UTF_8);
        Files.copy(productSpec("1.20.1.json"), directory.resolve("1.20.1.json"));
        // 「另一版」的档案直接由 26.4 那份改版本号得到：本用例验加载器认索引，不验那一版的语义。
        // 26.4 的 spec 在 libs/version-tables/profiles/（数据），不在产品 classpath 索引里。
        String other = Files.readString(Path.of(System.getProperty("unimute.repoRoot", "."))
                        .resolve("libs/version-tables/profiles/26.4.json"), StandardCharsets.UTF_8)
                .replace("\"profile\": \"26.4\"", "\"profile\": \"1.21.1\"")
                .replace("\"minecraftVersion\": \"26.4\"", "\"minecraftVersion\": \"1.21.1\"");
        Files.writeString(directory.resolve("1.21.1.json"), other, StandardCharsets.UTF_8);

        System.setProperty(PROPERTY, directory.toString());
        assertEquals(2, ProfileSpecs.supportedVersions().size(), ProfileSpecs.describe());
        assertTrue(ProfileSpecs.supportedVersions().contains("1.21.1"), ProfileSpecs.describe());
        assertEquals("1.21.1", ProfileSpecs.require("1.21.1").minecraftVersion(),
                "取到的必须是索引声明的那一版");
    }

    @Test
    void removingTheSpecIsAMissingProfileNotAFallbackToSomeOtherVersion(@TempDir Path directory)
            throws IOException {
        // 「spec 没了」= 索引里不再有这一版：结局必须是缺档，而不是兜底到别的版本。
        Files.writeString(directory.resolve("index.json"), """
                { "formatVersion": 1, "profiles": [
                  { "version": "1.21.1", "resource": "1.21.1.json" } ] }
                """, StandardCharsets.UTF_8);
        String other = Files.readString(Path.of(System.getProperty("unimute.repoRoot", "."))
                        .resolve("libs/version-tables/profiles/26.4.json"), StandardCharsets.UTF_8)
                .replace("\"profile\": \"26.4\"", "\"profile\": \"1.21.1\"")
                .replace("\"minecraftVersion\": \"26.4\"", "\"minecraftVersion\": \"1.21.1\"");
        Files.writeString(directory.resolve("1.21.1.json"), other, StandardCharsets.UTF_8);
        System.setProperty(PROPERTY, directory.toString());

        MappingProfile.MissingProfile rejected =
                assertThrows(MappingProfile.MissingProfile.class, () -> MappingProfile.requireForVersion("1.20.1"));
        assertTrue(rejected.getMessage().contains("1.20.1"), "拒绝要点名是哪一版：" + rejected.getMessage());
    }

    @Test
    void indexPointingAVersionAtAnotherVersionsSpecIsRejected(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("index.json"), """
                { "formatVersion": 1, "profiles": [
                  { "version": "1.21.1", "resource": "1.20.1.json" } ] }
                """, StandardCharsets.UTF_8);
        Files.copy(productSpec("1.20.1.json"), directory.resolve("1.20.1.json"));
        System.setProperty(PROPERTY, directory.toString());

        assertThrows(IllegalStateException.class, () -> ProfileSpecs.all(),
                "查 1.21.1 得到 1.20.1 的档案是配错，不是找不到");
    }

    private static Path productSpec(String name) {
        Path root = Path.of(System.getProperty("unimute.repoRoot", "."));
        return root.resolve("src/main/resources/dev/unimute/version/profiles").resolve(name);
    }
}
