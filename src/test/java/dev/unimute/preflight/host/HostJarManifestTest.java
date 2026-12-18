package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.preflight.version.ProfileSpecs;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 宿主索引的**清单**（`libs/version-tables/host-jars.json`）必须能自证，否则「我验的是哪一份」永远说不清。
 *
 * <p>三条判据，每条都对应一次真实事故：
 *
 * <ol>
 *   <li><b>按内容寻址</b>：清单里的 `sha256` 必须是文件名里的那个 sha8 展开——名字与内容对不上时，
 *       「这只 jar 就是清单说的那只」这句话没有依据；</li>
 *   <li><b>来源 jar 对得上</b>：`source.jar.sha256` 必须与该版本符号表自己记的客户端 jar sha 相同。
 *       这一条专抓「1.21.1 的源 + 1.20.1 的表」那种混合体——它长得像证据，用起来把结论集体指到模组头上；</li>
 *   <li><b>重建不出来就要说</b>：一只产物在当前输入下重建不出同样的字节时，清单里必须写明
 *       `reproducible=no` 与原因，不许让读者以为它是今天的基准。</li>
 * </ol>
 *
 * <p>顺带钉住「索引有了也不能进服务面」：1.21.1 有了 mojmap 索引≠能端到端服务，
 * `supportedVersions()` 仍只答 1.20.1。
 */
class HostJarManifestTest {

    private static final Path REPO_ROOT = Path.of("").toAbsolutePath();
    private static final Path MANIFEST = REPO_ROOT.resolve("libs/version-tables/host-jars.json");
    private static final Path TABLES = REPO_ROOT.resolve("libs/version-tables");

    @Test
    void everyEntryIsAddressedByItsOwnContent() throws IOException {
        for (JsonNode entry : entries()) {
            String jar = entry.path("jar").asText();
            String sha256 = entry.path("sha256").asText();
            assertTrue(sha256.length() == 64, jar + " 的 sha256 不像 sha256：" + sha256);
            assertTrue(jar.contains(sha256.substring(0, 8)),
                    "文件名里的 sha8 必须就是清单记的那个 sha256 的前 8 位（内容寻址）：" + jar + " vs " + sha256);
        }
    }

    @Test
    void theSourceJarIsTheOneThisVersionReallyShipped() throws IOException {
        List<String> disagreements = new ArrayList<>();
        for (JsonNode entry : entries()) {
            String version = entry.path("version").asText();
            String namespace = entry.path("namespace").asText("");
            if (!"mojmap".equals(namespace)) {
                continue;
            }
            Path table = mojmapTableProperties(version);
            if (!Files.isRegularFile(table)) {
                disagreements.add(version + "：没有符号表自述文件，无法核对 source.jar.sha256（" + table + "）");
                continue;
            }
            Properties properties = new Properties();
            try (var reader = Files.newBufferedReader(table, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            String declared = properties.getProperty("source.client.jar.sha256", "");
            String recorded = entry.path("source.jar.sha256").asText("");
            if (!declared.equals(recorded)) {
                disagreements.add(version + "：符号表说客户端 jar 是 " + declared + "，索引清单记的是 " + recorded);
            }
        }
        assertEquals(List.of(), disagreements,
                "索引的源必须就是这一版真的客户端 jar——「1.21.1 的源 + 别的版的表」这种混合体长得像证据，"
                        + "用起来会把结论集体指到模组头上");
    }

    @Test
    void anEntryWeCannotRebuildSaysSoInTheManifest() throws IOException {
        for (JsonNode entry : entries()) {
            if (!"no".equals(entry.path("reproducible").asText(""))) {
                continue;
            }
            assertTrue(entry.path("reproducible.reason").asText("").length() > 20,
                    entry.path("jar").asText() + " 标了 reproducible=no 却没写清为什么——读者没法判断它能不能当基准");
            assertTrue(entry.hasNonNull("generator.class.sha256"),
                    "连生成器指纹都没有的产物，说不出它是哪一版生成器做的");
        }
    }

    @Test
    void oneEntryPerVersionAndNamespace() throws IOException {
        Set<String> seen = new TreeSet<>();
        for (JsonNode entry : entries()) {
            if (entry.hasNonNull("superseded.by")) {
                // 被取代的旧声明留着是为了不把旧读数洗掉，它不是「当前那一只」，不参与唯一性。
                assertTrue(entry.hasNonNull("superseded.reason"),
                        entry.path("jar").asText() + " 标了 superseded.by 却没写为什么被取代");
                continue;
            }
            String key = entry.path("version").asText() + "/" + entry.path("namespace").asText("");
            assertTrue(seen.add(key), "同一版本同一命名空间只能有一条**当前**索引声明：" + key);
        }
    }

    @Test
    void oneTwoOneOneHasBothNamespacesButStillIsNotServed() throws IOException {
        Set<String> namespaces = new TreeSet<>();
        for (JsonNode entry : entries()) {
            if ("1.21.1".equals(entry.path("version").asText())) {
                namespaces.add(entry.path("namespace").asText());
            }
        }
        assertTrue(namespaces.containsAll(List.of("mojmap", "intermediary")),
                "1.21.1 两个命名空间各要有一份声明，实际：" + namespaces);
        assertEquals(Set.of("1.20.1"), ProfileSpecs.supportedVersions(),
                "有了索引不等于能端到端服务：把 1.21.1 写进档案索引仍然是对玩家撒谎");
    }

    /** 该版本符号表自述文件（`<version>-mojmap-<sha8>.properties`）；没有就返回一个不存在的路径。 */
    private static Path mojmapTableProperties(String version) throws IOException {
        try (var files = Files.list(TABLES)) {
            return files.filter(path -> path.getFileName().toString().startsWith(version + "-mojmap-"))
                    .filter(path -> path.getFileName().toString().endsWith(".properties"))
                    .findFirst()
                    .orElse(TABLES.resolve(version + "-mojmap-absent.properties"));
        }
    }

    private static JsonNode entries() throws IOException {
        if (!Files.isRegularFile(MANIFEST)) {
            throw new AssertionError("索引清单不在：" + MANIFEST);
        }
        return new ObjectMapper().readTree(MANIFEST.toFile()).path("hostJars");
    }
}
