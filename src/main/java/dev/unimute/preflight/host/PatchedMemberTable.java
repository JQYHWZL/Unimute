package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Forge / NeoForge 补丁成员表：按 (mc_version, loader, loader_version) 分开存，每行带来源补丁与规范补丁 id。
 *
 * <p>这张表补的是「四套映射表只覆盖原版成员」那一段：补丁加在原版类上的成员没有映射条目，
 * 模组字节码里写的就是 Forge/NeoForge 给的名字。索引期把它们并进原版类表之后，运行期只查表，
 * 不再逐个模组算「这个成员是不是补丁加的」。
 *
 * <p>表的正文与 sidecar 都随源码发布在 {@code src/main/resources/patched-members/} 下，由
 * {@code tools/patched-members/gen.py} 从 patched client jar + vanilla intermediary jar + 上游 patches
 * 机械生成、可复算。读之前核 manifest 里的 sha256：不匹配就带码拒，不拿一份来历不明的表改索引。
 */
public final class PatchedMemberTable {

    /** 资源目录（classpath 相对路径）。 */
    public static final String RESOURCE_DIR = "patched-members";

    /** 清单：每个 (loader, mc_version) 一张表，表名带正文 sha8。 */
    public static final String MANIFEST = RESOURCE_DIR + "/manifest.properties";

    /** 清单格式标记。 */
    public static final String MANIFEST_FORMAT = "unimute-patched-members-bundle/1";

    /** 单张表的列顺序（与 {@code tools/patched-members/gen.py} 的 columns 行一致）。 */
    public static final List<String> COLUMNS = List.of(
            "mc_version", "loader", "loader_version", "owner", "name", "descriptor", "access",
            "visibility", "kind", "patch_file", "patch_line", "owner_mojmap", "descriptor_mojmap",
            "source_patched_sha256", "patches_rev", "upstream_patch_id", "canonical_patch_id");

    /**
     * 一行补丁成员。
     *
     * @param owner            intermediary 所有者类（宿主索引主命名空间）
     * @param name             成员名（补丁给的名字，模组字节码里写的就是它）
     * @param descriptor       方法 {@code (…)…} / 字段类型描述符（intermediary）
     * @param ownerMojmap      同一成员的 mojmap 所有者类（给 mojmap 索引用）
     * @param descriptorMojmap mojmap 描述符
     * @param canonicalPatchId 按功能归一的规范补丁 id（当前按成员名归一到 {@code member.<name>}，等 UNIM-418 的 schema 落地后替换）
     */
    public record Row(
            String mcVersion,
            String loader,
            String loaderVersion,
            String owner,
            String name,
            String descriptor,
            int access,
            String visibility,
            String kind,
            String patchFile,
            String patchLine,
            String ownerMojmap,
            String descriptorMojmap,
            String sourcePatchedSha256,
            String patchesRev,
            String upstreamPatchId,
            String canonicalPatchId) {

        public Row {
            owner = owner.replace('.', '/');
            ownerMojmap = ownerMojmap.replace('.', '/');
        }

        /** 索引里的成员键：方法 {@code name+desc}，字段 {@code name:desc}。 */
        public String methodKey() {
            return name + descriptor;
        }

        public String fieldKey() {
            return name + ":" + descriptor;
        }

        public String mojmapMethodKey() {
            return name + descriptorMojmap;
        }

        public String mojmapFieldKey() {
            return name + ":" + descriptorMojmap;
        }

        /** 这套坐标的稳定身份：同一 (版本, loader, owner, name, descriptor, kind) 只该出现一次。 */
        public String identity() {
            return mcVersion + "|" + loader + "|" + loaderVersion + "|" + owner + "|" + name + "|" + descriptor + "|" + kind;
        }

        public boolean isMethod() {
            return kind.equals("method") || descriptor.startsWith("(");
        }
    }

    /** 一张读进来的表：正文 sha、行、sidecar 原文。 */
    public record Table(String name, String sha256, List<Row> rows, Map<String, String> properties) {
        public Table {
            rows = List.copyOf(rows);
            properties = Map.copyOf(properties);
        }
    }

    private PatchedMemberTable() {}

    /** 读 classpath 上全部随包发布的表（按 manifest，逐张核 sha256）。 */
    public static List<Table> bundled() {
        ClassLoader loader = PatchedMemberTable.class.getClassLoader();
        try (InputStream manifestStream = loader.getResourceAsStream(MANIFEST)) {
            if (manifestStream == null) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 缺少补丁成员清单 " + MANIFEST
                        + "（没有清单就不知道索引里该并哪些补丁成员；空表是事实，缺表不是）");
            }
            Properties manifest = new Properties();
            manifest.load(manifestStream);
            String format = manifest.getProperty("format");
            if (!MANIFEST_FORMAT.equals(format)) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 补丁成员清单格式 " + format + " 不是 " + MANIFEST_FORMAT);
            }
            List<Table> tables = new ArrayList<>();
            TreeSet<String> keys = new TreeSet<>(manifest.stringPropertyNames());
            for (String key : keys) {
                if (!key.startsWith("table.") || !key.endsWith(".file")) {
                    continue;
                }
                String stem = key.substring("table.".length(), key.length() - ".file".length());
                String file = manifest.getProperty(key);
                String expectedSha = manifest.getProperty("table." + stem + ".sha256");
                if (expectedSha == null || expectedSha.isBlank()) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                            + ": 清单条目 " + stem + " 没有 sha256，读到的表无从自证");
                }
                byte[] body = readResource(loader, RESOURCE_DIR + "/" + file);
                String actual = CacheKey.sha256Hex(body);
                if (!actual.equals(expectedSha)) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                            + ": 补丁成员表 " + file + " 的正文哈希是 " + actual + "，清单记的是 " + expectedSha
                            + "——拿一份与清单不符的表改索引，补丁成员会指向错的行");
                }
                tables.add(new Table(file, actual, parse(body, file), Map.of("stem", stem, "sha256", expectedSha)));
            }
            return List.copyOf(tables);
        } catch (IOException unreadable) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁成员清单读不动: " + unreadable.getMessage(), unreadable);
        }
    }

    /** 全部随包表的行展开、按稳定身份去重、按固定顺序排序。 */
    public static List<Row> bundledRows() {
        Map<String, Row> byIdentity = new LinkedHashMap<>();
        for (Table table : bundled()) {
            for (Row row : table.rows()) {
                byIdentity.putIfAbsent(row.identity(), row);
            }
        }
        List<Row> rows = new ArrayList<>(byIdentity.values());
        rows.sort((a, b) -> {
            int c = a.owner().compareTo(b.owner());
            if (c != 0) {
                return c;
            }
            c = a.name().compareTo(b.name());
            if (c != 0) {
                return c;
            }
            c = a.descriptor().compareTo(b.descriptor());
            if (c != 0) {
                return c;
            }
            c = a.loader().compareTo(b.loader());
            if (c != 0) {
                return c;
            }
            c = a.mcVersion().compareTo(b.mcVersion());
            if (c != 0) {
                return c;
            }
            return a.loaderVersion().compareTo(b.loaderVersion());
        });
        return List.copyOf(rows);
    }

    /** 读一份独立的补丁成员表（测试与离线工具用）；同样要求正文与 sidecar 的哈希一致。 */
    public static Table read(Path tsv) throws IOException {
        Path sidecar = sidecarOf(tsv);
        Properties props = new Properties();
        if (!Files.isRegularFile(sidecar)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁成员表 " + tsv.getFileName() + " 旁边没有 sidecar（" + sidecar + "）");
        }
        try (java.io.Reader reader = Files.newBufferedReader(sidecar, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        byte[] body = Files.readAllBytes(tsv);
        String actual = CacheKey.sha256Hex(body);
        String expected = props.getProperty("table.sha256");
        if (expected == null || !expected.equals(actual)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁成员表 " + tsv.getFileName() + " 的正文哈希是 " + actual + "，sidecar 记的是 " + expected);
        }
        Map<String, String> copy = new TreeMap<>();
        for (String name : props.stringPropertyNames()) {
            copy.put(name, props.getProperty(name));
        }
        return new Table(tsv.getFileName().toString(), actual, parse(body, tsv.getFileName().toString()), copy);
    }

    public static Path sidecarOf(Path tsv) {
        String name = tsv.getFileName().toString();
        String base = name.endsWith(".tsv") ? name.substring(0, name.length() - ".tsv".length()) : name;
        Path parent = tsv.toAbsolutePath().getParent();
        return parent == null ? Path.of(base + ".properties") : parent.resolve(base + ".properties");
    }

    private static byte[] readResource(ClassLoader loader, String path) throws IOException {
        try (InputStream stream = loader.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 清单点名的补丁成员表不在 classpath 上: " + path);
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
            String[] fields = line.split("\t", -1);
            if (fields.length != COLUMNS.size()) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 补丁成员表 " + label + " 第 " + (index + 1) + " 行有 " + fields.length
                        + " 列，期望 " + COLUMNS.size() + " 列");
            }
            int access;
            try {
                access = Integer.parseInt(fields[6]);
            } catch (NumberFormatException bad) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 补丁成员表 " + label + " 第 " + (index + 1) + " 行 access=" + fields[6] + " 不是整数", bad);
            }
            rows.add(new Row(
                    fields[0], fields[1], fields[2], fields[3], fields[4], fields[5], access, fields[7], fields[8],
                    fields[9], fields[10], fields[11], fields[12], fields[13], fields[14], fields[15], fields[16]));
        }
        return rows;
    }

    /** 索引 jar 里记录的「本次并入了哪些补丁成员」（名字 + 来源，便于回读）。 */
    public static byte[] originLedger(List<Row> applied) {
        StringBuilder out = new StringBuilder();
        out.append("# mc_version\tloader\tloader_version\towner\tname\tdescriptor\taccess\tpatch_file\tpatch_line\tcanonical_patch_id\n");
        for (Row row : applied) {
            out.append(row.mcVersion()).append('\t')
                    .append(row.loader()).append('\t')
                    .append(row.loaderVersion()).append('\t')
                    .append(row.owner()).append('\t')
                    .append(row.name()).append('\t')
                    .append(row.descriptor()).append('\t')
                    .append(row.access()).append('\t')
                    .append(row.patchFile()).append('\t')
                    .append(row.patchLine()).append('\t')
                    .append(row.canonicalPatchId()).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }
}
