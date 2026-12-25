package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.version.TierCodes;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 补丁成员的跨版本映射表：源版本 → 目标版本，按需要注意的档位（CARRY / NOW_VANILLA / INCREMENT /
 * SEMI_INCREMENT / UNMAPPABLE）逐行给证据（两侧表行号 + patched jar sha256 + 来源补丁行）。
 *
 * <p>映射不存在或有歧义时 <b>带码返回</b>（{@link TierCodes#UNMAPPABLE}），不按字典序猜一个。
 */
public final class PatchedMembersCrossVersion {

    /** 清单里跨版本表的段名前缀。 */
    private static final String PREFIX = "crossversion.";

    public record Row(
            String sourceMcVersion,
            String sourceLoader,
            String sourceLoaderVersion,
            String sourceOwnerMojmap,
            String sourceName,
            String sourceDescriptorMojmap,
            String kind,
            String sourceCanonicalPatchId,
            String tier,
            String targetMcVersion,
            String targetLoader,
            String targetLoaderVersion,
            String targetOwnerMojmap,
            String targetName,
            String targetDescriptorMojmap,
            String targetCanonicalPatchId,
            String sourceRow,
            String targetRow,
            String sourcePatchedSha256,
            String targetPatchedSha256,
            String sourcePatch,
            String reason) {

        public String key() {
            return sourceMcVersion + "|" + sourceLoader + "|" + sourceLoaderVersion + "|"
                    + sourceOwnerMojmap + "|" + sourceName + "|" + sourceDescriptorMojmap + "|" + kind;
        }

        public boolean hasEquivalent() {
            return !tier.equals("UNMAPPABLE") && !tier.equals("AMBIGUOUS");
        }
    }

    /** 一条映射查询的结局：要么有唯一等价成员，要么带码拒绝（绝不猜）。 */
    public sealed interface Resolution {
        record Mapped(Row row) implements Resolution {}

        record Unmapped(String code, String reason) implements Resolution {}
    }

    private PatchedMembersCrossVersion() {}

    /** 读 classpath 上全部跨版本表（逐张核 sha256），按 key 建索引。 */
    public static List<Row> bundledRows() {
        ClassLoader loader = PatchedMembersCrossVersion.class.getClassLoader();
        try (InputStream manifestStream = loader.getResourceAsStream(PatchedMemberTable.MANIFEST)) {
            if (manifestStream == null) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 缺少补丁成员清单 " + PatchedMemberTable.MANIFEST);
            }
            Properties manifest = new Properties();
            manifest.load(manifestStream);
            List<Row> rows = new ArrayList<>();
            TreeSet<String> keys = new TreeSet<>(manifest.stringPropertyNames());
            for (String key : keys) {
                if (!key.startsWith(PREFIX) || !key.endsWith(".file")) {
                    continue;
                }
                String stem = key.substring(PREFIX.length(), key.length() - ".file".length());
                String file = manifest.getProperty(key);
                String expected = manifest.getProperty(PREFIX + stem + ".sha256");
                byte[] body = readResource(loader, PatchedMemberTable.RESOURCE_DIR + "/" + file);
                String actual = CacheKey.sha256Hex(body);
                if (expected == null || !expected.equals(actual)) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                            + ": 跨版本补丁成员表 " + file + " 的正文哈希是 " + actual + "，清单记的是 " + expected);
                }
                rows.addAll(parse(body, file));
            }
            return List.copyOf(rows);
        } catch (IOException unreadable) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁成员清单读不动: " + unreadable.getMessage(), unreadable);
        }
    }

    private static byte[] readResource(ClassLoader loader, String path) throws IOException {
        try (InputStream stream = loader.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 清单点名的跨版本表不在 classpath 上: " + path);
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            stream.transferTo(buffer);
            return buffer.toByteArray();
        }
    }

    private static List<Row> parse(byte[] body, String label) {
        List<Row> rows = new ArrayList<>();
        String[] lines = new String(body, StandardCharsets.UTF_8).split("\r?\n", -1);
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] f = line.split("\t", -1);
            if (f.length != 22) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 跨版本表 " + label + " 第 " + (index + 1) + " 行有 " + f.length + " 列，期望 22 列");
            }
            rows.add(new Row(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9], f[10], f[11], f[12],
                    f[13], f[14], f[15], f[16], f[17], f[18], f[19], f[20], f[21]));
        }
        return rows;
    }

    /** 建索引（key → row）。同一 key 出现两次带不同结论时直接拒，不静默取先到者。 */
    public static Map<String, Row> byKey(List<Row> rows) {
        Map<String, Row> index = new TreeMap<>();
        for (Row row : rows) {
            Row previous = index.putIfAbsent(row.key(), row);
            if (previous != null && !previous.equals(row)) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 跨版本表里同一个源成员出现两条不同结论: " + row.key());
            }
        }
        return index;
    }

    /** 解析一条跨版本映射；没有映射或有歧义都返回带码的 {@link Resolution.Unmapped}。 */
    public static Resolution resolve(
            Map<String, Row> index,
            String sourceMcVersion,
            String sourceLoader,
            String sourceLoaderVersion,
            String ownerMojmap,
            String name,
            String descriptorMojmap,
            String kind) {
        String key = sourceMcVersion + "|" + sourceLoader + "|" + sourceLoaderVersion + "|"
                + ownerMojmap + "|" + name + "|" + descriptorMojmap + "|" + kind;
        Row row = index.get(key);
        if (row == null) {
            return new Resolution.Unmapped(
                    TierCodes.UNMAPPABLE, "跨版本表里没有这个源成员: " + key + "（不许按名字猜）");
        }
        if (!row.hasEquivalent()) {
            return new Resolution.Unmapped(TierCodes.UNMAPPABLE, row.tier() + ": " + row.reason());
        }
        return new Resolution.Mapped(row);
    }
}
