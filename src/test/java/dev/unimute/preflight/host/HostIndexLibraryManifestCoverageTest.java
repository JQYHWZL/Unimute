package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 库清单台账 → coverage 三档：`declared = included + missing`、`resolved = included`、`COMPLETE iff missing == 0`。
 *
 * <p>为什么这一格必须由台账算而不是由自己并入的条数算：此前生成器写的是
 * `writeLibraryInventory(jar, declared, declared)`——拿自己的数给自己作证（同义反复），于是消费方的
 * `coverage=COMPLETE` 永远成立，而「我们按规则排除了 49 条」在报表上完全消失。
 *
 * <p>四条边界：
 *
 * <ol>
 *   <li>{@code missing=0} → 完整；{@code excluded-by-rule} 不进分母，但计数与**理由分布**必须在同一行可见；</li>
 *   <li>{@code missing>0} → 不完整，且缺的坐标要能逐条点名；</li>
 *   <li>表头/注释/空行跳过（台账是脚本产出的表格，不是我们的内部格式）；</li>
 *   <li>三档以外的状态**不许静默折进任何一档**——那会让 coverage 说一句不成立的话。</li>
 * </ol>
 */
class HostIndexLibraryManifestCoverageTest {

    @Test
    void aManifestWithoutMissingLibrariesIsCompleteAndStillShowsWhatWasExcludedByRule(@TempDir Path dir)
            throws IOException {
        Path manifest = manifest(
                dir,
                "coordinate\tstatus\treason\tpath",
                "com.example:a:1.0\tincluded\t\tlib/a.jar",
                "com.example:b:1.0\tincluded\t\tlib/b.jar",
                "org.lwjgl:lwjgl:3.3.1\texcluded-by-rule\tnatives\t",
                "org.lwjgl:lwjgl:3.3.1\texcluded-by-rule\tnatives\t",
                "com.example:c:2.0\texcluded-by-rule\tclassifier\t");

        HostIndexJarMain.LibraryManifestCounts counts = HostIndexJarMain.readLibraryManifest(manifest);

        assertTrue(counts.complete(), "缺 0 条就是完整");
        assertEquals(2, counts.declared(), "declared = included + missing（排除的不进分母）");
        assertEquals(2, counts.resolved());
        assertEquals(3, counts.excludedByRule(), "按规则排除的三条要单独计数");
        assertEquals(
                "natives=2 classifier=1",
                counts.reasonBreakdown(),
                "理由分布必须能聚合：只给总数等于「我们排除了几条」又一次消失在报表里");
    }

    @Test
    void aMissingLibraryMakesItIncompleteAndNamesTheCoordinate(@TempDir Path dir) throws IOException {
        Path manifest = manifest(
                dir,
                "coordinate\tstatus\treason\tpath",
                "com.example:a:1.0\tincluded\t\tlib/a.jar",
                "com.example:gone:9.9\tmissing\tnohit\t");

        HostIndexJarMain.LibraryManifestCounts counts = HostIndexJarMain.readLibraryManifest(manifest);

        assertFalse(counts.complete(), "缺一条就不是完整");
        assertEquals(2, counts.declared());
        assertEquals(1, counts.resolved());
        assertTrue(
                counts.missingCoordinates().contains("com.example:gone:9.9"),
                "缺哪几条要能点名：" + counts.missingCoordinates());
    }

    @Test
    void aStatusOutsideTheThreeTiersIsRefusedInsteadOfBeingFoldedIntoOneOfThem(@TempDir Path dir)
            throws IOException {
        Path manifest = manifest(dir, "coordinate\tstatus\treason\tpath", "com.example:a:1.0\tskipped\t\t");

        IllegalArgumentException refused = assertThrows(
                IllegalArgumentException.class,
                () -> HostIndexJarMain.readLibraryManifest(manifest),
                "三档以外的状态不许静默忽略：折进任何一档，coverage 都会说一句不成立的话");
        assertTrue(refused.getMessage().contains("skipped"), "拒绝理由要点名那个状态：" + refused.getMessage());
    }

    private static Path manifest(Path dir, String... lines) throws IOException {
        Path manifest = dir.resolve("library-manifest.tsv");
        Files.writeString(manifest, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        return manifest;
    }
}
