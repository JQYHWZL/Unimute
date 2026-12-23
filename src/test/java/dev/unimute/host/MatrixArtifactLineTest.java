package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.ir.UmIr;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 矩阵逐文件证据行：一个外层 jar 一条，文件名与展示用 mod id 不混用。 */
class MatrixArtifactLineTest {

    @Test
    void reportLinesUseOuterArtifactFileRatherThanModId() {
        UmIr.Mod first = mod("sodium", "sodium-fabric.jar");
        UmIr.Mod second = mod("sodium", "sodium-copy.jar");
        LoadReport report = LoadReportWriter.reportDefect(new IllegalStateException("boom"), List.of(first, second));

        List<String> lines = new ArrayList<>();
        HostLauncher.reportMatrixArtifacts(report, lines::add);

        assertEquals(2, lines.size(), "两个外层 jar 必须正好两行（哪怕 mod id 相同）");
        // 行序由外层文件名决定，不由输入顺序或展示名决定：LoadReport.artifacts() 按展示名排，
        // 而展示名在撞名时会带文件名，直接拿它当行序会让同一批文件的报表在两次运行里换位置。
        assertTrue(lines.get(0).startsWith("matrix-artifact file=sodium-copy.jar gaps=")
                && lines.get(0).endsWith(" verdict=PARTIALLY_EFFECTIVE"), lines.toString());
        assertTrue(lines.get(1).startsWith("matrix-artifact file=sodium-fabric.jar gaps=")
                && lines.get(1).endsWith(" verdict=PARTIALLY_EFFECTIVE"), lines.toString());

        // 反序输入必须得到同一份输出：行序不是「构造顺序的副产品」。
        List<String> reversed = new ArrayList<>();
        HostLauncher.reportMatrixArtifacts(
                LoadReportWriter.reportDefect(new IllegalStateException("boom"), List.of(second, first)),
                reversed::add);
        assertEquals(lines, reversed, "同一批文件换输入顺序后报表行必须逐字相同");
    }

    @Test
    void reportDefectKeepsArtifactFile() {
        UmIr.Mod mod = mod("example", "example.jar");
        LoadReport base = LoadReportWriter.reportDefect(new IllegalStateException("x"), List.of(mod));
        String file = base.artifacts().get(0).artifactFile();
        assertEquals("example.jar", file, "reportDefect 兜底也必须带上外层输入文件，不靠 name 猜");
        assertEquals(Path.of("example.jar").toString(), file);
    }

    private static UmIr.Mod mod(String modId, String fileName) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, "0".repeat(64), 128L),
                new UmIr.Identity(modId, "1.0.0", null),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
