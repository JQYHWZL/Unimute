package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「清单声明没随仓」与「清单说随仓但磁盘上没有」是两件事，结局必须不同。
 *
 * <p>为什么要专门守这一格：本仓 54 张表里有 53 张不随仓（`.gitignore:25-28`），
 * 靠 manifest 里一条 {@code absent} 声明说清「我们知道它、但它没入库」。
 * 把这两种情形混成一种，就会出现两个方向的错：
 *
 * <ul>
 *   <li>把「声明没随仓」当成「这一版没有表」——我们把自己的缺席说成上游的缺席；</li>
 *   <li>把「说随仓却没文件」当成「少一张无所谓」——那是清单与磁盘漂了，必须当场炸。</li>
 * </ul>
 *
 * <p>{@link VersionTables#materialization()} 那一行台账也是同一件事的另一半：报表侧要能直接读到
 * 「这次手上有没有这张表」，而不是各自去 stat 目录猜。
 */
class VersionTablesMaterializationTest {

    @TempDir
    Path temp;

    private Path onePresentOneDeclaredAbsent(Path directory) throws IOException {
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, "1.20.1", "26.4");
        var tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(directory, "1.20.1",
                List.of(TestTables.Row.type("net/minecraft/class_310")), "net/minecraft/"));
        ObjectNode absent = TestTables.tableEntry(directory, "26.4",
                List.of(TestTables.Row.type("net/minecraft/client/ClientPacketListener")), "net/minecraft/");
        absent.put("absent", "not-shipped: 本仓只随仓一张表，其余按 manifest 的复算链路现场重算");
        tables.add(absent);
        TestTables.writeManifest(directory, manifest);
        // 声明缺席的那张不留字节：这正是「声明了没随仓」的形态。
        for (String name : List.of(directory.toFile().list())) {
            if (name != null && name.contains("26.4")) {
                Files.delete(directory.resolve(name));
            }
        }
        return directory;
    }

    @Test
    void declaredAbsentTableDoesNotBlockTheOneOnDisk() throws IOException {
        Path directory = onePresentOneDeclaredAbsent(temp.resolve("tables"));
        VersionTables tables = VersionTables.load(directory);

        assertEquals(1, tables.table("1.20.1", "intermediary").table().classCount(),
                "在盘那张必须照常可用");
        assertEquals("26.4/intermediary", String.join(",", tables.absentTables().keySet()),
                "声明缺席的那张要进 absentTables（版本/命名空间）");
    }

    @Test
    void askingForTheDeclaredAbsentTableIsRejectedWithTheReason() throws IOException {
        Path directory = onePresentOneDeclaredAbsent(temp.resolve("tables"));
        VersionTables tables = VersionTables.load(directory);

        TableRejected rejected = assertThrows(TableRejected.class, () -> tables.table("26.4", "intermediary"));
        assertTrue(rejected.getMessage().contains("26.4") && rejected.getMessage().contains("not-shipped"),
                "拒绝要点名哪一版，并把缺席理由原样带出来：" + rejected.getMessage());
    }

    @Test
    void ledgerSaysWhichTablesThisCheckoutActuallyHas() throws IOException {
        Path directory = onePresentOneDeclaredAbsent(temp.resolve("tables"));
        List<String> ledger = VersionTables.load(directory).materialization();

        assertTrue(ledger.stream().anyMatch(line -> line.contains("version=26.4/intermediary")
                && line.contains("materialized=false")), "缺席那张要留一行账：" + ledger);
        assertTrue(ledger.stream().anyMatch(line -> line.contains("version=1.20.1/intermediary")
                && line.contains("materialized=true")), "在盘那张也要有一行：" + ledger);
    }

    @Test
    void entryThatClaimsToShipButHasNoFileIsRejected() throws IOException {
        Path directory = temp.resolve("tables-dangling");
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, "1.20.1");
        manifest.putArray("tables").add(TestTables.tableEntry(directory, "1.20.1",
                List.of(TestTables.Row.type("net/minecraft/class_310")), "net/minecraft/"));
        TestTables.writeManifest(directory, manifest);
        for (String name : List.of(directory.toFile().list())) {
            if (name != null && name.endsWith(".tsv")) {
                Files.delete(directory.resolve(name));
            }
        }

        TableRejected rejected = assertThrows(TableRejected.class, () -> VersionTables.load(directory));
        assertTrue(rejected.getMessage().contains("absent"), "要告诉读的人：这与「声明了没随仓」不是一回事："
                + rejected.getMessage());
    }
}
