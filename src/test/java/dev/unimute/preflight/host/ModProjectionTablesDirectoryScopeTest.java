package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 成套投影表只从**给定表所在目录**里找：全局前缀搜索在「同时存在两个版本的表」时必然混版。
 *
 * <p>实测后果（200 挖出来的）：把启动行指到 1.21.1 那套，仍然去 {@code libs/maps} 取 1.20.1 的
 * {@code srg-intermediary}，CARRIED 卡在 188 与不指定一样，而报表看不出任何异常。
 */
class ModProjectionTablesDirectoryScopeTest {

    private static final String PRIMARY = """
            tiny\t2\t0\tofficial\tmojmap\tintermediary
            c\tnamed\tobf\tclass_1
            """;

    @Test
    void missingCompanionIsReportedInsteadOfFallingBackToAGlobalSearch(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("official-mojmap-intermediary-aaaa1111.tiny");
        Files.writeString(primary, PRIMARY, StandardCharsets.UTF_8);

        ModProjectionTables.Assembled assembled = ModProjectionTables.assemble(primary);

        assertTrue(assembled.spelling().isEmpty(), "目录里没有拼写表就该是缺表，不许从别处捞一张");
        assertTrue(
                assembled.notes().stream().anyMatch(note -> note.contains("code=PROJECTION_SET_INCOMPLETE")),
                "缺表要带码点名：" + assembled.notes());
        assertTrue(
                assembled.notes().stream().anyMatch(note -> note.contains("missing=mojmap-srg-")),
                "要说清缺的是哪一张：" + assembled.notes());
        assertFalse(
                assembled.notes().stream().anyMatch(note -> note.contains("libs/maps")),
                "不许再出现全局搜索的痕迹——那正是混版的入口：" + assembled.notes());
    }

    @Test
    void aDeclaredVersionSetRefusesToAssembleWhileATableIsMissing(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("official-mojmap-intermediary-dddd4444.tiny");
        Files.writeString(primary, PRIMARY, StandardCharsets.UTF_8);
        Files.writeString(directory.resolve("manifest.json"), "{\"version\":\"1.21.1\"}", StandardCharsets.UTF_8);

        IllegalStateException refusal =
                assertThrows(IllegalStateException.class, () -> ModProjectionTables.assemble(primary));

        assertTrue(refusal.getMessage().contains("code=PROJECTION_SET_INCOMPLETE"), refusal.getMessage());
        assertTrue(refusal.getMessage().contains("missing=[") && refusal.getMessage().contains("mojmap-srg-"), "要点名缺的是哪一张：" + refusal.getMessage());
    }

    @Test
    void aLegacySingleTableWithoutManifestIsStillAccepted(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("official-mojmap-intermediary-eeee5555.tiny");
        Files.writeString(primary, PRIMARY, StandardCharsets.UTF_8);

        ModProjectionTables.Assembled assembled = ModProjectionTables.assemble(primary);

        assertEquals(1, assembled.projectionTables().size(), "没有版本清单时，显式只给一张表是合法形态，不许被硬拒误伤");
    }

    @Test
    void twoCandidatesInTheSameDirectoryAreNotGuessed(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("official-mojmap-intermediary-bbbb2222.tiny");
        Files.writeString(primary, PRIMARY, StandardCharsets.UTF_8);
        Files.writeString(
                directory.resolve("mojmap-srg-1111aaaa.tiny"), PRIMARY, StandardCharsets.UTF_8);
        Files.writeString(
                directory.resolve("mojmap-srg-2222bbbb.tiny"), PRIMARY, StandardCharsets.UTF_8);

        ModProjectionTables.Assembled assembled = ModProjectionTables.assemble(primary);

        assertTrue(assembled.spelling().isEmpty(), "同前缀两份时不许挑一份凑数");
        assertTrue(
                assembled.notes().stream().anyMatch(note -> note.contains("code=PROJECTION_SET_AMBIGUOUS")),
                "两份同前缀要带码点名，并把候选列出来：" + assembled.notes());
    }

    @Test
    void theChosenSetCarriesItsOwnFingerprint(@TempDir Path directory) throws Exception {
        Path primary = directory.resolve("official-mojmap-intermediary-cccc3333.tiny");
        Files.writeString(primary, PRIMARY, StandardCharsets.UTF_8);

        java.io.PrintStream original = System.out;
        java.io.ByteArrayOutputStream captured = new java.io.ByteArrayOutputStream();
        ModProjectionTables.Assembled assembled;
        try {
            System.setOut(new java.io.PrintStream(captured, true, StandardCharsets.UTF_8));
            assembled = ModProjectionTables.assemble(primary);
        } finally {
            System.setOut(original);
        }
        String evidence = captured.toString(StandardCharsets.UTF_8);

        // 自证行**不进 notes**：notes 是缺口通道（别处断言它「三张表都齐时不许有缺口行」），
        // 「本次主表是哪一份」是事实、不是缺口，所以它走 stdout。
        assertEquals(
                1,
                evidence.lines().filter(line -> line.startsWith("projection-set primary=")).count(),
                "要有且只有一条自证行，否则「三张表是不是同一版本」只能靠相信调用方：" + evidence);
        assertTrue(
                evidence.lines()
                        .anyMatch(line -> line.startsWith("projection-set primary=official-mojmap-intermediary-cccc3333.tiny sha8=")),
                "自证行要带文件名与内容 sha8：" + evidence);
        assertTrue(
                assembled.notes().stream().noneMatch(note -> note.startsWith("projection-set ")),
                "说明性自证行不许混进缺口通道：" + assembled.notes());
    }
}
