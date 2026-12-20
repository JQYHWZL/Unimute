package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 版本线的唯一数据来源是 `profiles/*.json`：代码里不许有第二份数字。
 *
 * <p>这一组守三件事，缺一件都会退回我们已经栽过的形态：
 *
 * <ol>
 *   <li><b>数据在档案里，代码里零字面量</b>——加一版要加数据，不是改代码；</li>
 *   <li><b>两种「空」分开</b>：档案没声明这个加载器 → 空列表（合法）；声明了但形状写坏 → 抛。
 *       压成「空就当没有」，坏档案会静默变成「用默认」，正是仓库反复拦的那一类；</li>
 *   <li><b>消费方读的是同一份</b>：`ProfileSpecs.loaderLines` 给出的行，就是档案里那几行（逐行相等的冻结值）。</li>
 * </ol>
 */
class ProfileSpecsLoaderLinesTest {

    private static final String PROPERTY = ProfileSpecs.PROFILES_DIR_PROPERTY;

    @AfterEach
    void clearOverride() {
        System.clearProperty(PROPERTY);
    }

    @Test
    void forgeAndNeoForgeLinesComeFromTheProfileNotFromCode() {
        List<String> forge = ProfileSpecs.loaderLines("forge", "1.20.1").stream()
                .map(line -> line.line() + "->" + line.minecraftVersion())
                .toList();
        assertEquals(List.of("43.0->1.19.2", "44.0->1.19.3", "45.0->1.19.4", "46.0->1.20", "47.1->1.20.1"), forge,
                "forge 的版本线必须来自 profiles/1.20.1.json");

        List<String> neoforge = ProfileSpecs.loaderLines("neoforge", "1.20.1").stream()
                .map(line -> line.line() + "->" + line.minecraftVersion())
                .toList();
        assertEquals(List.of("20.2->1.20.2", "20.4->1.20.4", "20.6->1.20.6", "21.0->1.21", "21.1->1.21.1",
                "47.1->1.20.1"), neoforge, "neoforge 的版本线必须来自同一个档案");
    }

    @Test
    void declaredButEmptyIsNotTheSameAsNotDeclared() {
        // fabric 在档案里声明了，但 knownLines 是空数组：合法形态，返回空列表。
        assertTrue(ProfileSpecs.hasLoader("fabric", "1.20.1"), "fabric 声明过");
        assertEquals(List.of(), ProfileSpecs.loaderLines("fabric", "1.20.1"), "声明了但空 → 空列表，不是异常");

        // 完全没声明的加载器：调用方看得出来（hasLoader=false），不许与上面那种混成一种。
        assertFalse(ProfileSpecs.hasLoader("quilt-loader", "1.20.1"), "没有声明的加载器必须看得出来");
        assertEquals(List.of(), ProfileSpecs.loaderLines("quilt-loader", "1.20.1"));
    }

    @Test
    void aBrokenKnownLineIsRefusedInsteadOfBecomingAnEmptyDefault(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("index.json"), """
                { "formatVersion": 1, "profiles": [
                  { "version": "1.20.1", "resource": "1.20.1.json" } ] }
                """, StandardCharsets.UTF_8);
        String good = Files.readString(productSpec("1.20.1.json"), StandardCharsets.UTF_8);
        // 把 forge 的第一行改坏：缺 minecraftVersion。这是「写了但写坏」，不是「没写」。
        String broken = good.replace("""
                        { "line": "43.0", "minecraftVersion": "1.19.2" },""",
                """
                        { "line": "43.0" },""");
        assertTrue(broken.contains("\"line\": \"43.0\" }"), "夹具替换必须真的生效，否则这条用例什么都没验");
        Files.writeString(directory.resolve("1.20.1.json"), broken, StandardCharsets.UTF_8);
        System.setProperty(PROPERTY, directory.toString());

        // `02715ac82` 之后「档案读不成」被包成 `ProfileSpecs.ProfileRejected`（带版本、文件、
        // 原因与信封 formatVersion 的下一步），底层 `MappingProfile` 的形状错误留在 cause 里。
        // 结局没变——仍然是拒，不是「空就当没有」；变的是拒绝的类型比 `IllegalArgumentException` 更具体，
        // 所以这里钉那个具体类型，并核它仍把底层罪名带在身上。
        ProfileSpecs.ProfileRejected rejected = assertThrows(ProfileSpecs.ProfileRejected.class,
                () -> ProfileSpecs.loaderLines("forge", "1.20.1"),
                "写坏的 knownLines 必须拒，绝不能退化成「空就当没有」");
        assertTrue(rejected.getMessage().contains("1.20.1"),
                "拒绝信息必须点名是哪一份档案: " + rejected.getMessage());
        assertTrue(rejected.getCause() instanceof IllegalArgumentException,
                "底层的形状错误必须留在 cause 里，不许被折成一句没有下文的话: " + rejected.getCause());
    }

    @Test
    void theUnionEntryPointIsWhatVersionsShouldRead() {
        // 176 的 Versions.loaderLines(loader) 读这一份：单参、按编号排序、跨档案去重。
        List<String> union = ProfileSpecs.loaderLines("forge").stream()
                .map(line -> line.line() + "->" + line.minecraftVersion())
                .toList();
        assertEquals(List.of("43.0->1.19.2", "44.0->1.19.3", "45.0->1.19.4", "46.0->1.20", "47.1->1.20.1"), union,
                "单参入口给出的行必须与档案里的逐行相同（145 的判据）");

        // 与带版本号的那一份同源：两条入口不许各读一份数据。
        assertEquals(ProfileSpecs.loaderLines("forge", "1.20.1"), ProfileSpecs.loaderLines("forge"),
                "单参入口与按版本入口必须同源");
    }

    @Test
    void profilesExposeEveryLoadedVersionKeyedByVersion() {
        Map<String, MappingProfile> profiles = ProfileSpecs.profiles();
        assertEquals(ProfileSpecs.supportedVersions(), Set.copyOf(profiles.keySet()),
                "profiles() 的键集必须就是能回答的版本键，键是版本号不是文件名");
        assertTrue(profiles.containsKey("1.20.1"));
        assertThrows(UnsupportedOperationException.class, () -> profiles.clear(), "档案集合是只读快照");
    }

    @Test
    void noVersionLiteralLivesInTheVersionCodePaths() throws IOException {
        // 判据：版本号只许出现在 profiles/*.json。出现在代码路径的字符串字面量里，
        // 就意味着加一版要改代码，而「版本是数据」正是这条线的前提。
        assertEquals(List.of(), offenders(sourceFiles("src/main/java/dev/unimute/preflight/version")),
                "preflight/version/** 里不许有版本号字面量");
    }

    @Test
    void theOnlyPieceOfDebtLeftInMappingProfileIsTheOne176IsRemoving() throws IOException {
        // 176 按 C 把 MappingProfile.minecraft1201() 整个删掉之后，这类只剩 0 处。
        // 在此之前它是「已知债」，一条，逐字钉死：**新增任何一条都会红**，删掉不会红。
        List<String> allowed = List.of("MappingProfile.java: return "
                + "dev.unimute.preflight.version.ProfileSpecs.require(\"1.20.1\");");
        List<String> unexpected = offenders(List.of(
                        Path.of("").toAbsolutePath().resolve("src/main/java/dev/unimute/preflight/host/MappingProfile.java")))
                .stream().filter(line -> !allowed.contains(line)).toList();
        assertEquals(List.of(), unexpected,
                "MappingProfile 里除 176 正在删的那一行外，不许再出现版本号字面量");
    }

    private static List<Path> sourceFiles(String relative) throws IOException {
        try (Stream<Path> walk = Stream.of(Path.of("").toAbsolutePath().resolve(relative))) {
            return walk.flatMap(directory -> {
                try {
                    return Files.walk(directory);
                } catch (IOException error) {
                    throw new java.io.UncheckedIOException(error);
                }
            }).filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    /**
     * 版本号形态：1.13 / 1.20.1 / 1.21.11 / 26.4 这类点分数字出现在**字符串字面量**里。
     *
     * <p>注释与 javadoc 不算：那里写版本号是在解释数据长什么样，不是在代码里第二遍写死同一份数据。
     */
    private static List<String> offenders(List<Path> files) throws IOException {
        java.util.regex.Pattern literal = java.util.regex.Pattern.compile(
                "\"(1\\.(1[3-9]|2[01])(\\.[0-9]{1,2})?|26\\.[0-9]{1,2})\"");
        List<String> offenders = new java.util.ArrayList<>();
        for (Path file : files) {
            for (String line : Files.readString(file, StandardCharsets.UTF_8).split("\n")) {
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    continue;
                }
                String code = line.split("//", 2)[0];
                if (literal.matcher(code).find()) {
                    offenders.add(file.getFileName() + ": " + trimmed);
                }
            }
        }
        return offenders;
    }

    private static Path productSpec(String name) {
        Path root = Path.of("").toAbsolutePath();
        return root.resolve("src/main/resources/dev/unimute/version/profiles").resolve(name);
    }
}
