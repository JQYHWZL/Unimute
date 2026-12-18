package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 第二条版本线（1.21.1）作为**数据**先落地，但**不进索引**。
 *
 * <p>这条线守的是「数据」与「能不能服务」两件事不许混：先把 spec 写对（十键形状、真实编号线），
 * 再把「能不能端到端服务」交给索引去回答。一旦有人为了让某个数字好看把 1.21.1 塞进索引，
 * {@link #onlyServableVersionsAreListedInTheShippedIndex()} 立刻红——因为 `supportedVersions()`
 * 是我们用来答「支不支持这一版」的，骗它就是骗玩家。
 *
 * <p>数据文件的形状与内容在这里真读一遍（`MappingProfile.load` 的整套不变量都跑），
 * 所以「写在 libs 里没人验」那种腐烂不会发生。
 */
class SecondVersionLineProfileTest {

    private static final Path REPO_ROOT = Path.of("").toAbsolutePath();
    private static final Path DATA_PROFILE =
            REPO_ROOT.resolve("libs/version-tables/profiles/1.21.1.json");
    private static final Path SHIPPED_PROFILE =
            REPO_ROOT.resolve("src/main/resources/dev/unimute/version/profiles/1.20.1.json");

    private static final String PROPERTY = ProfileSpecs.PROFILES_DIR_PROPERTY;

    @AfterEach
    void clearOverride() {
        System.clearProperty(PROPERTY);
    }

    @Test
    void theDataOnlyProfileIsACompleteProfileNotAStub() throws IOException {
        assertTrue(Files.isRegularFile(DATA_PROFILE), "1.21.1 的档案要真的存在：" + DATA_PROFILE);
        MappingProfile profile = MappingProfile.load(DATA_PROFILE);

        assertEquals("1.21.1", profile.minecraftVersion());
        assertEquals(Set.of("forge", "neoforge"), new TreeSet<>(profile.artifactNamespaces().keySet()),
                "能回答的**制品格式**就是 forge / neoforge：Fabric 那条要 intermediary 表，我们还没有，"
                        + "不许写进去冒充");
        assertTrue(profile.loaders().containsAll(List.of("forge", "neoforge", "minecraft")),
                "版本线里必须有 minecraft 这条身份行，否则区间求值拿不到目标版本：" + profile.loaders());
        assertEquals("mojmap", profile.runtimeNamespace());
        assertTrue(profile.sources().containsKey("official->mojmap"), "要说得出映射表是哪一张");
    }

    @Test
    void theLineTableLandsOnItsOwnMinecraftVersion() throws IOException {
        MappingProfile profile = MappingProfile.load(DATA_PROFILE);
        for (String loader : List.of("forge", "neoforge")) {
            List<String> onOurs = profile.knownLines(loader).stream()
                    .filter(line -> line.minecraftVersion().equals("1.21.1"))
                    .map(MappingProfile.VersionLine::line)
                    .toList();
            assertEquals(1, onOurs.size(), loader + " 必须有且只有一条编号落在 1.21.1 上，实际 " + onOurs);
        }
        assertEquals(List.of("52.0"), profile.knownLines("forge").stream()
                        .filter(line -> line.minecraftVersion().equals("1.21.1"))
                        .map(MappingProfile.VersionLine::line).toList(),
                "Forge 1.21.1 的编号线是 52.0（证据：libs/version-tables/loader-versions.json 里 "
                        + "1.21.1 的 forge range=[52.0.0,53.0.0)）");
    }

    @Test
    void twoProfilesLoadTogetherAndMergeTheirLines(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("index.json"), """
                { "formatVersion": 1, "profiles": [
                  { "version": "1.20.1", "resource": "1.20.1.json" },
                  { "version": "1.21.1", "resource": "1.21.1.json" } ] }
                """, StandardCharsets.UTF_8);
        Files.copy(SHIPPED_PROFILE, directory.resolve("1.20.1.json"));
        Files.copy(DATA_PROFILE, directory.resolve("1.21.1.json"));
        System.setProperty(PROPERTY, directory.toString());

        Map<String, MappingProfile> profiles = ProfileSpecs.profiles();
        assertEquals(new TreeSet<>(List.of("1.20.1", "1.21.1")), new TreeSet<>(profiles.keySet()),
                "两条档案都要能读到");

        List<String> forge = ProfileSpecs.loaderLines("forge").stream()
                .map(line -> line.line() + "->" + line.minecraftVersion())
                .toList();
        assertEquals(List.of("43.0->1.19.2", "44.0->1.19.3", "45.0->1.19.4", "46.0->1.20", "47.1->1.20.1",
                        "48.0->1.20.2", "49.0->1.20.4", "50.0->1.20.6", "51.0->1.21", "52.0->1.21.1"), forge,
                "跨档案合并后必须按 MC 版本排序，且两份档案里 43.0…47.1 那几行不许打架");
    }

    @Test
    void everyLineIsOrderedByMinecraftVersionNotByItsLiteral() {
        List<String> versions = ProfileSpecs.loaderLines("neoforge").stream()
                .map(MappingProfile.VersionLine::minecraftVersion)
                .toList();
        List<String> sorted = new java.util.ArrayList<>(versions);
        sorted.sort((left, right) -> ProfileSpecsOrder.compare(left, right));
        assertEquals(sorted, versions, "编号线的次序必须按 MC 版本：" + versions);
        assertEquals("1.20.1", versions.get(0),
                "neoforge 47.1 指 1.20.1，必须排在最前——按编号字面排会把它甩到最后");
    }

    @Test
    void onlyServableVersionsAreListedInTheShippedIndex() {
        assertEquals(Set.of("1.20.1"), ProfileSpecs.supportedVersions(),
                "1.21.1 还端到端服务不了（缺 fabic/intermediary 一侧的表、缺按版本削的补丁面），"
                        + "所以它只能待在 libs 里当数据；把它写进 index.json 等于对玩家撒谎");
        assertEquals(Set.of("1.20.1"), ProfileSpecs.profiles().keySet(),
                "生产档案集合必须只有索引里那一条");
    }

    /** MC 版本排序的判据写在这里，与被测实现分开——两边各写一份，谁坏了都能看出来。 */
    private static final class ProfileSpecsOrder {
        static int compare(String left, String right) {
            return compareSegments(segments(left), segments(right));
        }

        private static List<Integer> segments(String text) {
            List<Integer> parts = new java.util.ArrayList<>();
            for (String part : text.split("\\.")) {
                parts.add(Integer.valueOf(part));
            }
            return parts;
        }

        private static int compareSegments(List<Integer> left, List<Integer> right) {
            int length = Math.max(left.size(), right.size());
            for (int index = 0; index < length; index++) {
                int l = index < left.size() ? left.get(index) : 0;
                int r = index < right.size() ? right.get(index) : 0;
                if (l != r) {
                    return Integer.compare(l, r);
                }
            }
            return 0;
        }
    }
}
