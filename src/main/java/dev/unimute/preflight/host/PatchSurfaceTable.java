package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

/**
 * 旧差集表（Forge 补丁面）的**只读**读取端：{@code libs/forge-47.4.28-surface-<sha8>.tsv} 及其 sidecar。
 *
 * <h2>为什么要有这一层</h2>
 *
 * <p>这张表是「补丁加」这一来源的唯一事实：它逐行说明原版 vs 打完补丁的客户端差在哪。此前它只被生成器
 * 写出来、被注释引用，没有任何代码按它回答「这个成员到底来自哪儿」，于是归因只能靠推断。三来源差集
 * （{@link ThreeSourceDiff}）读它，但**不写它、不删它**：退役这张表是单独一步，顺序不许颠倒。
 *
 * <h2>读之前先让它自证</h2>
 *
 * <p>sidecar（同名 {@code .properties}）里记着 {@code surface.sha256}，那是表正文的哈希。正文哈希对不上，
 * 说明手上这份表不是那份清单描述的表——拿它当基准，`MEMBER_ADDED` 会指向一批原版本来就有的成员，
 * 而读的人会以为它们在补丁面里。这类错本仓记过多次（「拿过期索引当基准」），所以这里**带码拒**：
 * {@link CapabilityGapCodes.Code#PATCH_PROVENANCE_MISMATCH}。
 *
 * <p>生成器指纹（{@code generator.class.sha256}）**只印不拒**：同一个源、不同的编译器就会换指纹，
 * 拿它当硬拒会把刚重建的合法产物判死（{@code ForgePatchDonorMain} 那一处已按同一口径落地）。
 * 真正稳定、能当硬判据的是正文哈希，它按内容寻址、与编译器无关。
 *
 * <p>{@code kind} 这一列<b>不认识的取值一律拒</b>，绝不跳过：静默跳过会让一张变了形态的表看起来「干净」，
 * 而少掉的那几行正好是「补丁加了什么」的答案。
 */
public final class PatchSurfaceTable {

    /** 表的列顺序（来自 sidecar 的 {@code columns=}，与正文逐行按 TAB 切开后必须对上）。 */
    public static final List<String> COLUMNS =
            List.of("kind", "class", "member", "descriptor", "note", "vanillaAccess", "patchedAccess");

    /** sidecar 必须齐的键：缺任何一项，读的人分不清「表就是这么生成的」与「加载器读错了一半」。 */
    public static final List<String> REQUIRED_KEYS = List.of(
            "format", "columns", "namespace", "surface", "surface.sha256", "source.vanilla.sha256");

    public static final String FORMAT = "tsv";

    public static final String NAMESPACE = "intermediary";

    /**
     * 一行差集：{@code kind} 说这一行是「补丁加了 / 去了 / 改了访问位 / 加载器没资格下结论」，其余是坐标。
     *
     * <p>{@code member} 在类级行上是空串（{@code CLASS_ADDED} 这类）：那时坐标只有类本身。
     */
    public record Row(Kind kind, String className, String member, String descriptor, String note) {

        /**
         * 成员文本：方法 {@code name(descriptor)}、字段 {@code name:descriptor}、类级行空串。
         *
         * <p>与 {@code HostClassIndex.ClassFacts} 里的键同形——两处不同形就要在每个消费点各拼一次，
         * 而拼错的表现是「原版明明有这一行却查不到」。
         */
        public String memberText() {
            if (member.isEmpty()) {
                return "";
            }
            return descriptor.startsWith("(") ? member + descriptor : member + ":" + descriptor;
        }
    }

    /** 差集里一行的种类（原样来自生成器，不在这里重新分类）。 */
    public enum Kind {
        CLASS_ADDED,
        CLASS_REMOVED,
        CLASS_ACCESS_CHANGED,
        MEMBER_ADDED,
        MEMBER_REMOVED,
        MEMBER_ACCESS_CHANGED,
        MEMBER_UNRESOLVED;

        /** 类级行（坐标里没有成员）：补丁面对整类下的结论。 */
        public boolean classLevel() {
            return this == CLASS_ADDED || this == CLASS_REMOVED || this == CLASS_ACCESS_CHANGED;
        }
    }

    /** 读进来的一张表：正文哈希、逐行事实、sidecar 原文（报表要原样印出来源与计数）。 */
    public record Table(Path path, String sha256, List<Row> rows, Map<String, String> properties) {

        public Table {
            rows = List.copyOf(rows);
            properties = Map.copyOf(properties);
        }

        /** 每种 kind 的行数（升序，含 0 的那些不出现在这里；报表里要不要列 0 由报表决定）。 */
        public Map<Kind, Integer> byKind() {
            Map<Kind, Integer> counts = new TreeMap<>();
            for (Kind kind : Kind.values()) {
                counts.put(kind, 0);
            }
            for (Row row : rows) {
                counts.merge(row.kind(), 1, Integer::sum);
            }
            return counts;
        }

        /** sidecar 里自己记的行数：与正文行数不等就是「清单与正文不是同一份」，读的人必须先看见。 */
        public Optional<Integer> recordedRows() {
            return Optional.ofNullable(properties.get("surface.rows")).map(Integer::parseInt);
        }
    }

    private PatchSurfaceTable() {}

    /**
     * 读 sidecar + 正文，先核 sidecar 的自证，再逐行解析。
     *
     * @throws IllegalStateException sidecar 缺项 / 正文哈希不符 / 列数不符 / 种类不认识，消息以
     *                               {@code PATCH_PROVENANCE_MISMATCH} 开头并写明期望与实际
     */
    public static Table read(Path tsv) throws IOException {
        Path sidecar = sidecarOf(tsv);
        Map<String, String> properties = loadProperties(sidecar);
        requireKeys(properties, sidecar);
        requireSidecarAgreesWith(tsv, sidecar, properties);
        byte[] body = Files.readAllBytes(tsv);
        String actual = CacheKey.sha256Hex(body);
        String recorded = properties.get("surface.sha256");
        if (!actual.equals(recorded)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面表 " + tsv.getFileName() + " 的正文哈希是 " + actual
                    + "，sidecar 记的是 " + recorded
                    + "——拿一份与清单不符的表当基准，MEMBER_ADDED 会指向原版本来就有的成员，"
                    + "读的人却会以为它们在补丁面里");
        }
        List<Row> rows = parse(body, tsv);
        Integer recordedRows = new Table(tsv, actual, rows, properties).recordedRows().orElse(null);
        if (recordedRows != null && recordedRows != rows.size()) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面表 " + tsv.getFileName() + " 正文有 " + rows.size() + " 行，sidecar 记的是 "
                    + recordedRows + " 行——两份不是同一份，缺的那些行正好是「补丁加了什么」的答案");
        }
        return new Table(tsv, actual, rows, properties);
    }

    /** 与表同名的 sidecar：{@code x.tsv} → {@code x.properties}。缺了就拒，不猜别的名字。 */
    public static Path sidecarOf(Path tsv) {
        String name = tsv.getFileName().toString();
        String base = name.endsWith(".tsv") ? name.substring(0, name.length() - ".tsv".length()) : name;
        Path parent = tsv.toAbsolutePath().getParent();
        return parent == null ? Path.of(base + ".properties") : parent.resolve(base + ".properties");
    }

    private static Map<String, String> loadProperties(Path sidecar) throws IOException {
        if (!Files.isRegularFile(sidecar)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面表 " + sidecar.getFileName() + " 旁边没有 sidecar（" + sidecar + "）——"
                    + "没有清单就说不清这份表是哪一对输入、哪个生成器产出的，等于拿一份来历不明的表当基准");
        }
        Properties loaded = new Properties();
        try (java.io.Reader reader = Files.newBufferedReader(sidecar, StandardCharsets.UTF_8)) {
            loaded.load(reader);
        }
        Map<String, String> properties = new TreeMap<>();
        for (String key : loaded.stringPropertyNames()) {
            properties.put(key, loaded.getProperty(key));
        }
        return properties;
    }

    private static void requireKeys(Map<String, String> properties, Path sidecar) {
        List<String> missing = new ArrayList<>();
        for (String key : REQUIRED_KEYS) {
            String value = properties.get(key);
            if (value == null || value.isBlank()) {
                missing.add(key);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面 sidecar " + sidecar.getFileName() + " 缺项 " + String.join(", ", missing)
                    + "——缺项时无法分辨「表就是这么生成的」与「加载器读错了一半」；"
                    + "尤其 surface.sha256 缺了，正文哈希就无从核对");
        }
    }

    private static void requireSidecarAgreesWith(Path tsv, Path sidecar, Map<String, String> properties) {
        List<String> problems = new ArrayList<>();
        String format = properties.get("format");
        if (!FORMAT.equals(format)) {
            problems.add("format expected=" + FORMAT + " actual=" + format);
        }
        String namespace = properties.get("namespace");
        if (!NAMESPACE.equals(namespace)) {
            problems.add("namespace expected=" + NAMESPACE + " actual=" + namespace + "（差集表两侧已投影到 intermediary，"
                    + "换一套拼写就与宿主索引对不上）");
        }
        String surface = properties.get("surface");
        if (!tsv.getFileName().toString().equals(surface)) {
            problems.add("surface expected=" + tsv.getFileName() + " actual=" + surface
                    + "（sidecar 说的是另一份表：两份不是同一份）");
        }
        String columns = properties.get("columns");
        if (!String.join(",", COLUMNS).equals(columns)) {
            problems.add("columns expected=" + String.join(",", COLUMNS) + " actual=" + columns);
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面 sidecar " + sidecar.getFileName() + " 与本版判据不符：" + String.join("；", problems));
        }
    }

    private static List<Row> parse(byte[] body, Path tsv) {
        List<Row> rows = new ArrayList<>();
        String text = new String(body, StandardCharsets.UTF_8);
        String[] lines = text.split("\r?\n", -1);
        Map<String, Kind> kinds = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) {
            kinds.put(kind.name(), kind);
        }
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\t", -1);
            if (fields.length != COLUMNS.size()) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 补丁面表 " + tsv.getFileName() + " 第 " + (index + 1) + " 行有 " + fields.length
                        + " 列，期望 " + COLUMNS.size() + " 列（列中间出现 TAB 会让整行的坐标错位）");
            }
            String kindName = fields[0];
            Kind kind = kinds.get(kindName);
            if (kind == null) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": 补丁面表 " + tsv.getFileName() + " 第 " + (index + 1) + " 行的 kind=" + kindName
                        + " 不认识（本版只认 " + String.join(", ", kinds.keySet()) + "）——"
                        + "跳过它会让一张变了形态的表看起来「干净」，而那一行正好是「补丁加了什么」的答案");
            }
            rows.add(new Row(kind, fields[1].trim(), fields[2].trim(), fields[3].trim(), fields[4].trim()));
        }
        return rows;
    }
}
