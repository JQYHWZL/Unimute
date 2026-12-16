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
 * 一条版本线缺表，不许打死别的版本线；但也不许把缺表当成「这版没有这些符号」。
 *
 * <p>为什么需要这一组：真实仓库里 53 张表只落了 1 张字节（其余按内容寻址现场重算），
 * 而 {@code load} 原先对**任一**登记表缺字节就抛——于是「装 1.20.1」会因为「26.4 没落盘」而失败。
 * 两个方向都要有用例：缺的那张**只在被取到时**拒绝（且消息里点名是哪一版），在盘的照常可用。
 */
class VersionTablesMaterializationTest {

    @TempDir
    Path temp;

    private Path twoEntriesOneFile(Path directory) throws IOException {
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, "1.20.1", "26.4");
        var tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(directory, "1.20.1",
                List.of(TestTables.Row.type("net/minecraft/class_310")), "net/minecraft/"));
        tables.add(TestTables.tableEntry(directory, "26.4",
                List.of(TestTables.Row.type("net/minecraft/client/ClientPacketListener")), "net/minecraft/"));
        TestTables.writeManifest(directory, manifest);
        // 只留 1.20.1 那张的字节：26.4 的条目留在 manifest 里，文件不在盘上。
        for (String name : List.of(directory.toFile().list())) {
            if (name != null && name.contains("26.4")) {
                Files.delete(directory.resolve(name));
            }
        }
        return directory;
    }

    @Test
    void missingTableOfAnotherVersionLineDoesNotBlockTheOneInUse() throws IOException {
        Path directory = twoEntriesOneFile(temp.resolve("tables"));
        VersionTables tables = VersionTables.load(directory);

        assertEquals(1, tables.table("1.20.1", "intermediary").table().classCount(),
                "在盘的那条版本线必须照常可用");
        assertTrue(tables.hasTable("26.4", "intermediary"), "26.4 是登记过的，`hasTable` 不许说没登记");
    }

    @Test
    void materializationLedgerNamesEveryTableThatIsNotOnDisk() throws IOException {
        Path directory = twoEntriesOneFile(temp.resolve("tables"));
        VersionTables tables = VersionTables.load(directory);

        List<String> ledger = tables.materialization();
        assertEquals(2, ledger.size(), "每条登记一行");
        assertTrue(ledger.stream().anyMatch(line -> line.contains("version=26.4")
                        && line.contains("materialized=false") && line.contains("reason=file-missing")),
                "缺表要留一行账，并点名是哪一版：" + ledger);
    }

    @Test
    void askingForTheMissingVersionLineIsRejectedWithItsName() throws IOException {
        Path directory = twoEntriesOneFile(temp.resolve("tables"));
        VersionTables tables = VersionTables.load(directory);

        TableRejected rejected = assertThrows(TableRejected.class, () -> tables.table("26.4", "intermediary"));
        assertTrue(rejected.getMessage().contains("26.4") && rejected.getMessage().contains("intermediary"),
                "拒绝必须点名哪一版哪一命名空间：" + rejected.getMessage());
    }
}
