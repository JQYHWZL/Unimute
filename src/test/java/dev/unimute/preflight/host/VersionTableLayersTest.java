package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 叠层读取的判据：顺序固定（`shared → 分区`）、自证行同时说出「用了哪几层」与「缺哪几层」、
 * 分层不许静默、未知分区与未知分类线都要拒。
 *
 * <p>为什么这几条是判据而不是风格：叠层不说话时，「这一版没有这张表」与「这一版用了 shared 那张」
 * 在报表上长得一样，而修法相反；分区键随便起名时，「哪些表是共用」这个判断本身就没有依据。
 */
class VersionTableLayersTest {


    /** 路径比较用：把 Windows 分隔符换成 `/`，不手写字符字面量（转义三次被吃过的教训）。 */
    private static String normalize(java.nio.file.Path path) {
        return path.toString().replace(java.io.File.separatorChar, '/');
    }

    @Test
    void layerOrderIsSharedThenPartition() {
        List<java.nio.file.Path> layers = VersionTableLayers.layerDirectories("1.21.1", "maps");
        assertEquals(3, layers.size(), "maps 这一线有三层：shared、分区、旧层 libs/maps");
        // 旧期望是相对路径（`libs/version-tables/shared/maps`）——**该期望已过期**：叠层根改成先认
        // `-Dunimute.repoRoot`、再按仓库标记向上找之后，`layerDirectories` 交出去的是绝对路径，
        // 而 `resolve()` 靠 `root().relativize(...)` 打自证行，只有绝对路径才说得清「用的是哪一层」。
        // 判据本身没放宽：仍然钉顺序与「相对仓库根」的那个拼写，只是先把绝对路径折回相对根再看。
        java.nio.file.Path repoRoot = dev.unimute.paths.RepositoryRoot.find("contracts/clauses.json")
                .map(dev.unimute.paths.RepositoryRoot.Found::root)
                .orElseThrow(() -> new AssertionError("找不到仓库根：这条用例要在仓库里跑"));
        assertEquals("libs/version-tables/shared/maps", normalize(repoRoot.relativize(layers.get(0))),
                "第一层必须是 shared（共用先铺，分区再覆盖）");
        assertEquals("libs/version-tables/1.21.1/maps", normalize(repoRoot.relativize(layers.get(1))),
                "第二层必须是分区自己");
        assertEquals("libs/maps", normalize(repoRoot.relativize(layers.get(2))),
                "第三层是旧层：1.20.1 的表还在 libs/maps（冻结不变量不许搬），只能垫在最底下");
        assertEquals(2, VersionTableLayers.layerDirectories("1.21.1", "at").size(),
                "别的分类线没有旧层：libs/maps 里只有映射表");
    }

    @Test
    void theSelfProofLineNamesBothTheLayersUsedAndTheLayersMissing() {
        VersionTableLayers.Resolved resolved = new VersionTableLayers.Resolved(
                java.nio.file.Path.of("libs/version-tables/1.21.1/maps/x.tiny"),
                List.of("1.21.1/maps"), List.of("shared/maps"));
        String line = resolved.selfProof("1.21.1", "maps");
        assertTrue(line.startsWith("TABLE_LAYERS version=1.21.1 category=maps "), "自证行要可 grep：" + line);
        assertTrue(line.contains("used=1.21.1/maps"), "要说清用了哪几层：" + line);
        assertTrue(line.contains("missing=shared/maps"), "要同时说清缺哪几层：" + line);
    }

    @Test
    void unknownPartitionOrCategoryIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> VersionTableLayers.layerDirectories("9.9.9", "maps"),
                "未知分区必须拒：分区键随便起名时，「哪些表是共用」就没有依据");
        assertThrows(IllegalArgumentException.class,
                () -> VersionTableLayers.layerDirectories("1.21.1", "whatever"),
                "未知分类线必须拒：只认 maps/at/patch/identity/shim");
    }

    @Test
    void anEmptyLayerSetIsAbsenceNotAnEmptyTable() throws IOException {
        // 骨架目录里没有 .tiny：解析结果必须是「没有这张表」，而不是「有一张空表」。
        assertTrue(VersionTableLayers.resolve("1.21.1", "at", "nonexistent-").isEmpty(),
                "两层都没有这张表时返回空——空表会让下游以为「表在、只是没行」");
        assertTrue(VersionTableLayers.CATEGORIES.containsAll(List.of("maps", "at", "patch", "identity", "shim")),
                "五条分类线要都在常量里：少一条会让那类表无处安放");
    }
}
