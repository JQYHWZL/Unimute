package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.contract.ClauseRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 随仓语义清单（{@code libs/maps/manifest.json}）与真实表字节的一致性断言。
 *
 * <p>为什么这条断言必须在：清单是「哪个版本用哪张表」的唯一来源，一旦它说的和文件里实际是什么不一致，
 * 库层会按对的名字选出错的表——查出来的每个名字都成立，只是来自另一份数据，症状最后出现在模组身上。
 * 而 {@code build.gradle} 的 {@code verifyMapSnapshots} 只管「文件名 sha8 = 内容 sha256 前 8 位」，
 * 它看不见清单写了什么。
 *
 * <p>sha256 的算法不在这里另写一份：{@link MappingTables#sha256} 与 {@code verifyMapSnapshots}、
 * 与清单里那一列是同一个算法（文件字节的 SHA-256 十六进制）。
 */
class MappingManifestTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();

    private static final Path MAPS = REPOSITORY_ROOT.resolve(Path.of("libs", "maps"));

    private static final Path MANIFEST = MAPS.resolve(MappingLibrary.MANIFEST_FILE);

    private static final Pattern ADDRESSED = Pattern.compile("^(.+)-([0-9a-f]{8})\\.tiny$");

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void everyTableInTheRepositoryIsRegisteredAndItsBytesMatchTheDeclaredSha256() throws IOException {
        List<String> problems = new ArrayList<>();
        for (JsonNode node : tables()) {
            String file = node.path("file").asText("");
            Path path = MAPS.resolve(file);
            if (!Files.isRegularFile(path)) {
                problems.add(file + ": 清单登记了，但 libs/maps/ 里没有这个文件");
                continue;
            }
            String actual = MappingTables.sha256(Files.readAllBytes(path));
            String declared = node.path("sha256").asText("");
            if (!actual.equals(declared)) {
                problems.add(file + ": 清单写的 sha256=" + declared + "，内容是 " + actual);
            }
            Matcher addressed = ADDRESSED.matcher(file);
            if (!addressed.matches()) {
                problems.add(file + ": 文件名不带 -<sha8>.tiny 后缀（内容寻址的唯一凭据）");
            } else if (!actual.startsWith(addressed.group(2))) {
                problems.add(file + ": 文件名说 " + addressed.group(2) + "，内容是 " + actual.substring(0, 8));
            }
        }
        assertEquals(List.of(), problems, "语义清单与真实表字节对不上：清单说 A、字节是 B 时，选出来的表是全对的、只是错的");
    }

    @Test
    void everyTinyTableInTheDirectoryIsRegistered() throws IOException {
        List<String> registered = new ArrayList<>();
        for (JsonNode node : tables()) {
            registered.add(node.path("file").asText(""));
        }
        List<String> unregistered = new ArrayList<>();
        try (Stream<Path> listing = Files.list(MAPS)) {
            listing.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".tiny"))
                    .filter(name -> !registered.contains(name))
                    .sorted()
                    .forEach(unregistered::add);
        }
        assertEquals(List.of(), unregistered,
                "表进了仓库却没登记：未经登记的表永远选不中，而它的存在会让人以为这份数据已经可用");
        assertEquals(registered.size(), registered.stream().distinct().count(), "同一份文件不许登记两遍");
    }

    @Test
    void theDeclaredSemanticsAreWhatTheTableItselfSays() throws IOException {
        List<String> problems = new ArrayList<>();
        for (JsonNode node : tables()) {
            String file = node.path("file").asText("");
            Path path = MAPS.resolve(file);
            if (!Files.isRegularFile(path)) {
                problems.add(file + ": 文件不在，跳过语义核对");
                continue;
            }
            String[] header = Files.readAllLines(path, StandardCharsets.UTF_8).get(0).split("\t");
            List<String> namespaces = new ArrayList<>();
            for (int index = 3; index < header.length; index++) {
                namespaces.add(header[index]);
            }
            RowCounts counts = count(path);
            String version = node.path("version").asText("");
            MappingLibrary library;
            try {
                library = MappingLibrary.open(version, namespaces.toArray(new String[0]));
            } catch (RuntimeException unreadable) {
                problems.add(file + ": 按清单写的版本与命名空间打不开（" + unreadable.getMessage() + "）");
                continue;
            }
            MappingLibrary.TableFact fact = library.table();
            if (!fact.file().equals(file)) {
                problems.add(file + ": 按 " + version + " + " + namespaces + " 打开的是 " + fact.file());
            }
            if (!fact.namespaces().equals(namespaces)) {
                problems.add(file + ": 清单 namespaces=" + fact.namespaces() + "，表头是 " + namespaces);
            }
            if (!node.path("from").asText("").equals(namespaces.get(0))
                    || !node.path("to").asText("").equals(namespaces.get(namespaces.size() - 1))) {
                problems.add(file + ": from/to 必须是表头第一列与最后一列（" + namespaces + "）");
            }
            if (fact.classes() != counts.classes()) {
                problems.add(file + ": 清单 rows.classes=" + node.path("rows").path("classes").asInt(-1)
                        + "，文件里是 " + counts.classes());
            }
            if (fact.members() != counts.members()) {
                problems.add(file + ": 清单 rows.members=" + node.path("rows").path("members").asInt(-1)
                        + "，文件里是 " + counts.members());
            }
            List<String> declaredCoverage = new ArrayList<>();
            node.path("coverage").forEach(value -> declaredCoverage.add(value.asText("")));
            if (!fact.coverage().equals(declaredCoverage)) {
                problems.add(file + ": 清单 coverage=" + declaredCoverage + "，" + namespaces.get(namespaces.size() - 1)
                        + " 那一侧量出来的是 " + fact.coverage());
            }
        }
        assertEquals(List.of(), problems, "清单的语义栏与表自己说的不一致：这两处一漂，选表和裁覆盖就各按一套说法算");
    }

    @Test
    void theManifestDeclaresTheFormatVersionTheLibraryUnderstands() throws IOException {
        JsonNode root = JSON.readTree(MANIFEST.toFile());
        assertEquals(MappingLibrary.FORMAT_VERSION, root.path("formatVersion").asInt(-1),
                "清单格式版本与库层认的那一个必须同一个数：读不懂就拒绝，不猜");
        assertTrue(root.path("tables").size() >= 5, "1.20.1 的五张表都要在册，当前 " + root.path("tables").size());
    }

    private static List<JsonNode> tables() throws IOException {
        List<JsonNode> tables = new ArrayList<>();
        JSON.readTree(MANIFEST.toFile()).path("tables").forEach(tables::add);
        return tables;
    }

    /** 表里现数的行数：类行与成员行（{@code m}/{@code f}）。 */
    private static RowCounts count(Path table) throws IOException {
        int classes = 0;
        int members = 0;
        for (String line : Files.readAllLines(table, StandardCharsets.UTF_8)) {
            if (line.startsWith("c\t")) {
                classes++;
            } else if (line.startsWith("\tm\t") || line.startsWith("\tf\t")) {
                members++;
            }
        }
        return new RowCounts(classes, members);
    }

    private record RowCounts(int classes, int members) {}
}
