package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.cache.CacheKey;
import dev.unimute.contract.ClauseRegistry;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 旧差集表（补丁面）读端的判据：**表要能自证**，读不懂的形态一条都不许跳过。
 *
 * <p>这张表是「补丁加」的唯一事实，读错的后果是把「原版有」读成「补丁加的」——那 179 条
 * {@code GlStateManager} 字段就是这么长出来的。所以三条闸都在读端而不是在报表端：正文哈希、
 * 行数与清单、种类不认识。
 */
class PatchSurfaceTableTest {

    private static final Path REPOSITORY = ClauseRegistry.resolveRepositoryRoot();

    /** 入库的那份表读得动，且逐项与它自己的清单对得上（sha、行数、每种 kind 的条数）。 */
    @Test
    void theShippedSurfaceTableProvesItself() throws IOException {
        Path table = REPOSITORY.resolve("libs/forge-47.4.28-surface-42b42b9a.tsv");
        PatchSurfaceTable.Table read = PatchSurfaceTable.read(table);

        assertEquals(Files.readString(PatchSurfaceTable.sidecarOf(table), StandardCharsets.UTF_8)
                        .lines()
                        .filter(line -> line.startsWith("surface.sha256="))
                        .map(line -> line.substring("surface.sha256=".length()))
                        .findFirst()
                        .orElseThrow(),
                read.sha256(), "读出来的正文哈希必须就是清单里记的那一个");
        assertEquals(7671, read.rows().size(), "清单记着 surface.rows=7671");
        Map<PatchSurfaceTable.Kind, Integer> byKind = read.byKind();
        assertEquals(95, byKind.get(PatchSurfaceTable.Kind.MEMBER_ADDED), "surface.members.added=95");
        assertEquals(552, byKind.get(PatchSurfaceTable.Kind.MEMBER_ACCESS_CHANGED),
                "surface.members.access.changed=552");
        assertEquals(7003, byKind.get(PatchSurfaceTable.Kind.MEMBER_UNRESOLVED),
                "surface.members.unresolved.name=7003");
        assertEquals(21, byKind.get(PatchSurfaceTable.Kind.CLASS_ACCESS_CHANGED),
                "surface.classes.access.changed=21");
        assertEquals(0, byKind.get(PatchSurfaceTable.Kind.CLASS_ADDED), "surface.classes.added=0");
    }

    /** 正文被改过一个字：带码拒，不许按「改了就按改的读」放行。 */
    @Test
    void aTamperedBodyIsRefusedWithThePatchProvenanceCode(@TempDir Path dir) throws IOException {
        Path table = dir.resolve("surface.tsv");
        String body = String.join("\n",
                "# forge patch surface: vanilla vs patched",
                "MEMBER_ADDED\tnet/minecraft/class_1\tlastBrightnessX\tF\tsynthetic\t0\t9",
                "");
        Files.writeString(table, body, StandardCharsets.UTF_8);
        writeSidecar(table, body, "7671");

        Files.writeString(table, "MEMBER_ADDED\tnet/minecraft/class_2\tx\tF\tsynthetic\t0\t9\n",
                StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> PatchSurfaceTable.read(table));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "正文与清单不符必须带 PATCH_PROVENANCE_MISMATCH 出去，实际: " + refused.getMessage());
    }

    /** 没有 sidecar 就是一份来历不明的表：带码拒，不许「没有清单那就照读」。 */
    @Test
    void aTableWithoutItsSidecarIsRefused(@TempDir Path dir) throws IOException {
        Path table = dir.resolve("surface.tsv");
        Files.writeString(table, "MEMBER_ADDED\tnet/minecraft/class_1\tx\tF\tnote\t0\t9\n", StandardCharsets.UTF_8);

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> PatchSurfaceTable.read(table));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "缺清单必须带码拒，实际: " + refused.getMessage());
    }

    /** 不认识的 kind：带码拒，绝不跳过——少掉的那几行正好是「补丁加了什么」的答案。 */
    @Test
    void anUnknownKindIsRefusedInsteadOfSkipped(@TempDir Path dir) throws IOException {
        Path table = dir.resolve("surface.tsv");
        String body = String.join("\n",
                "MEMBER_ADDED\tnet/minecraft/class_1\tok\tF\tnote\t0\t9",
                "CLASS_WE_NEVER_HEARD_OF\tnet/minecraft/class_2\t\t\tnote\t0\t0",
                "");
        Files.writeString(table, body, StandardCharsets.UTF_8);
        writeSidecar(table, body, "2");

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> PatchSurfaceTable.read(table));
        assertTrue(refused.getMessage().startsWith(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "不认识的种类必须带码拒，实际: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("CLASS_WE_NEVER_HEARD_OF"),
                "拒绝理由必须点名那个取值，实际: " + refused.getMessage());
    }

    /** 列数不对（列中间出现 TAB）：带码拒，不许把错位的坐标当成事实。 */
    @Test
    void aRowWithTheWrongColumnCountIsRefused(@TempDir Path dir) throws IOException {
        Path table = dir.resolve("surface.tsv");
        String body = "MEMBER_ADDED\tnet/minecraft/class_1\tx\tF\n";
        Files.writeString(table, body, StandardCharsets.UTF_8);
        writeSidecar(table, body, "1");

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> PatchSurfaceTable.read(table));
        assertTrue(refused.getMessage().contains("列"), "拒绝理由要说清是列数不对，实际: " + refused.getMessage());
    }

    private static void writeSidecar(Path table, String body, String rows) throws IOException {
        String name = table.getFileName().toString();
        Path sidecar = table.getParent().resolve(name.substring(0, name.length() - ".tsv".length()) + ".properties");
        Files.writeString(sidecar, String.join("\n",
                "format=tsv",
                "columns=" + String.join(",", PatchSurfaceTable.COLUMNS),
                "namespace=intermediary",
                "surface=" + name,
                "surface.sha256=" + CacheKey.sha256Hex(body.getBytes(StandardCharsets.UTF_8)),
                "surface.rows=" + rows,
                "source.vanilla.sha256=34d604be01282a22e502bd41e3ff2cc69eb16f809bf8f59622e6eecd2cf57c70",
                ""), StandardCharsets.UTF_8);
    }
}
