package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.contract.ClauseRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 清单里「声明了但没随仓」的表：必须让 {@link VersionTables#load} 读完，并且缺席是**一个显式状态**。
 *
 * <p>为什么要有这一组：`libs/version-tables/manifest.json` 登记了 53 张表、磁盘上只有 1 张，
 * 而读表是逐条急切的——第一张缺文件就中止，于是「跨版本判定」整条门都打不开，症状看起来却像
 * 「这一版没有表」。把缺席标出来之后，两种结局各有各的说法：
 *
 * <ul>
 *   <li>清单说没随仓 + 磁盘上没有 → 读完，进 {@link VersionTables#absentTables()}；</li>
 *   <li>问这张表 → {@link XVersionCodes#VERSION_UNSUPPORTED}，正文点名「未随仓发布」与理由，
 *       **不是**「这一版没有表」；</li>
 *   <li>清单说没随仓 + 磁盘上有 → 拒绝（两边只能有一边说真话）。</li>
 * </ul>
 */
class VersionTablesAbsentTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void loadFinishesWithDeclaredAbsentTablesAndReportsThem(@TempDir Path directory) throws IOException {
        TestTables.single(
                directory, "1.20.1", List.of(TestTables.Row.type("com/example/Thing")), "com/example/");
        appendAbsent(directory, "1.21.1", "1.21.1-intermediary-deadbeef.tsv.gz", "not-shipped: 那一版没入库");

        VersionTables tables = VersionTables.load(directory);

        assertEquals(
                java.util.Map.of("1.21.1/intermediary", "not-shipped: 那一版没入库"),
                tables.absentTables(),
                "缺席的表要能被读出来，否则「读完了」与「跳过了一堆」在调用方眼里一样");
        assertEquals(List.of("1.20.1"), tables.versions(), "versions() 只报真有字节的版本");
        assertTrue(tables.absentTables().containsKey("1.21.1/intermediary"), "清单声明过这一版——它是「没入库」，不是「没做」");
        assertFalse(tables.absentTables().containsKey("1.20.1/intermediary"), "随仓的表不该出现在缺席那一栏");
        assertFalse(tables.hasTable("1.21.1", "intermediary"));
        assertEquals("1.20.1", tables.table("1.20.1", "intermediary").table().identity().version(),
                "随仓的那张表照常可查");

        TableRejected rejected = assertThrows(
                TableRejected.class,
                () -> tables.table("1.21.1", "intermediary"),
                "问到缺席的表必须拒绝，不许回落、也不许当成「这一版不存在」");
        assertEquals(XVersionCodes.VERSION_UNSUPPORTED, rejected.code());
        assertTrue(rejected.detail().contains("未随仓发布"), "正文要说清结局：" + rejected.detail());
        assertTrue(rejected.detail().contains("not-shipped: 那一版没入库"), "正文要带缺席理由：" + rejected.detail());
    }

    @Test
    void anAbsentEntryWhoseFileIsOnDiskIsRefused(@TempDir Path directory) throws IOException {
        TestTables.single(
                directory, "1.20.1", List.of(TestTables.Row.type("com/example/Thing")), "com/example/");
        appendAbsent(directory, "1.21.1", "1.21.1-intermediary-deadbeef.tsv.gz", "not-shipped: 那一版没入库");
        Files.writeString(
                directory.resolve("1.21.1-intermediary-deadbeef.tsv.gz"), "not really a table", StandardCharsets.UTF_8);

        TableRejected rejected = assertThrows(
                TableRejected.class,
                () -> VersionTables.load(directory),
                "清单说没随仓、磁盘上却有：两边只能有一边说真话，读下去等于替它们选一边");

        assertEquals(XVersionCodes.TABLE_REJECTED, rejected.code());
        assertTrue(rejected.detail().contains("1.21.1/intermediary"), "判决行要点名是哪张表：" + rejected.detail());
    }

    @Test
    void anAbsentEntryWithoutAReasonIsRefused(@TempDir Path directory) throws IOException {
        TestTables.single(
                directory, "1.20.1", List.of(TestTables.Row.type("com/example/Thing")), "com/example/");
        appendAbsent(directory, "1.21.1", "1.21.1-intermediary-deadbeef.tsv.gz", "");

        TableRejected rejected = assertThrows(TableRejected.class, () -> VersionTables.load(directory));

        assertEquals(XVersionCodes.TABLE_REJECTED, rejected.code());
        assertTrue(rejected.detail().contains(VersionTables.ABSENT_KEY), "要指出坏在哪个键上：" + rejected.detail());
    }

    @Test
    void aLineageVersionWithNoEntryAtAllIsStillRefused(@TempDir Path directory) throws IOException {
        TestTables.single(
                directory, "1.20.1", List.of(TestTables.Row.type("com/example/Thing")), "com/example/");
        ObjectNode manifest = readManifest(directory);
        manifest.withArray("lineage").add("1.21.1");
        TestTables.writeManifest(directory, manifest);

        TableRejected rejected = assertThrows(
                TableRejected.class,
                () -> VersionTables.load(directory),
                "把缺席显式标出来不等于可以什么都不写：lineage 声明了版本就必须有它的条目");

        assertEquals(XVersionCodes.TABLE_REJECTED, rejected.code());
        assertTrue(rejected.detail().contains("1.21.1"), rejected.detail());
    }

    @Test
    void theRepositoriesOwnManifestLoadsAndEveryDeclaredTableIsAccountedFor() throws IOException {
        Path root = ClauseRegistry.resolveRepositoryRoot().resolve(Path.of("libs", "version-tables"));
        VersionTables tables = VersionTables.load(root);
        JsonNode manifest = JSON.readTree(root.resolve("manifest.json").toFile());

        List<String> problems = new ArrayList<>();
        int shipped = 0;
        int absent = 0;
        for (JsonNode entry : manifest.path("tables")) {
            String version = entry.path("version").asText("");
            String namespace = entry.path("namespace").asText("");
            String path = entry.path("path").asText("");
            JsonNode declaredAbsent = entry.get(VersionTables.ABSENT_KEY);
            if (declaredAbsent == null) {
                shipped++;
                if (!tables.hasTable(version, namespace)) {
                    problems.add(version + "/" + namespace + " 该随仓却没有读到（" + path + "）");
                }
                continue;
            }
            absent++;
            assertEquals(
                    declaredAbsent.asText(),
                    tables.absent(version, namespace).orElse(""),
                    version + "/" + namespace + " 的缺席理由必须原样带出来");
            assertFalse(tables.hasTable(version, namespace), version + "/" + namespace + " 声明没随仓，却读到了表");
        }

        try (Stream<Path> listing = Files.list(root)) {
            List<String> shippedFiles = new ArrayList<>();
            for (JsonNode entry : manifest.path("tables")) {
                if (entry.get(VersionTables.ABSENT_KEY) == null) {
                    shippedFiles.add(entry.path("path").asText(""));
                }
            }
            listing.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".tsv") || name.endsWith(".tsv.gz"))
                    .filter(name -> !shippedFiles.contains(name))
                    .forEach(name -> problems.add("磁盘上有 " + name + "，清单里没有一条把它当随仓表"));
        }

        assertEquals(List.of(), problems, "清单与磁盘对不上：读表就会在第一条缺文件处中止");
        assertTrue(shipped >= 1, "至少一张表要真的随仓，否则这份数据什么都不回答（现有 " + shipped + " 张）");
        assertEquals(manifest.path("tables").size(), shipped + absent, "每条登记都要落在「随仓」或「缺席」之一");
    }

    private static void appendAbsent(Path directory, String version, String path, String reason)
            throws IOException {
        ObjectNode manifest = readManifest(directory);
        manifest.withArray("lineage").add(version);
        ObjectNode entry = manifest.withArray("tables").addObject();
        entry.put("version", version);
        entry.put("namespace", "intermediary");
        entry.put("path", path);
        entry.put(VersionTables.ABSENT_KEY, reason);
        TestTables.writeManifest(directory, manifest);
    }

    private static ObjectNode readManifest(Path directory) throws IOException {
        return (ObjectNode) JSON.readTree(directory.resolve("manifest.json").toFile());
    }
}
