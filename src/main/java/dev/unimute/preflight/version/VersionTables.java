package dev.unimute.preflight.version;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一个目录里的「版本符号表集合」：一份 manifest + 每 {@code (version, namespace)} 一张表。
 *
 * <p>版本身份**不透明**：这里没有一处解析版本号，也没有一处按字符串排序版本。顺序只来自 manifest 的
 * {@code lineage}（旧 → 新）。{@code 26.1} 排在 {@code 1.21.1} 之后只因为 {@code lineage} 这么写，
 * 不是因为任何人解析了「26」与「1」谁大——26.x 的编号形态与 1.x 不同，任何「按号比」的实现当天就会错。
 *
 * <p>读入时的四条拒绝（缺一条都不许降级成「空表」——空表的后果是每一条目标都变成「模组声明不存在」）：
 *
 * <ol>
 *   <li>manifest 里有不认识的键：写键的人以为它会生效，静默忽略等于让那条意图消失（同
 *       {@code MappingProfile.load} 的口径）；</li>
 *   <li>{@code lineage} 与表的版本集合对不上：顺序没有来源，或某个版本有表却没进 lineage；</li>
 *   <li>表文件的 sha256 与自述不一致：拿着过期/被换掉的表在作答；</li>
 *   <li>缺 provenance（覆盖声明、生成者、任一源指纹）：{@code ABSENT} 就没有凭据。</li>
 * </ol>
 *
 * <p>{@code aliases} 是唯一一个**不含判定数据**的根键：它只回答「旧名字问你哪一张表」，指向的版本必须在
 * {@code lineage} 里，别名不许与任何真实版本同名（两个名字都能查表时谁是准的没有来源）。查询时先折成规范名
 * （{@link #table}、{@link #hasTable}、{@link #hasVersion}），{@link #lineage()} 与 {@link #versions()}
 * 仍然只报规范名——别名是同一个版本的第二种写法，不是第二个版本。
 */
public final class VersionTables {

    /** 支持的 manifest 格式版本。加一次就说明方言变了，消费方必须显式认识它。 */
    public static final int FORMAT_VERSION = 1;

    private static final Set<String> ROOT_KEYS = Set.of("formatVersion", "lineage", "aliases", "tables");
    private static final Set<String> TABLE_KEYS = Set.of(
            "version", "namespace", "path", "sha256", "rows", "classes", "members",
            "coverage", "hierarchy", "source", "generator", "generator.version");

    /** 一张表与它 manifest 里那段 source 自述：报表与证据行原样带走。 */
    public record Loaded(SymbolTable table, Map<String, Object> source) {
        public Loaded {
            Objects.requireNonNull(table, "table");
            source = Map.copyOf(source);
        }
    }

    /**
     * 一条**登记**（manifest 里的一个条目）的现状：元数据已经读过，字节按需读。
     *
     * <p>为什么不在 {@code load} 里就把 53 张表全读进来：那样任何一条版本线缺表，整棵都加载不了
     * （本仓就是 52/53 张缺字节）。**一条版本线的缺失不许打死别的版本线**——但也绝不许把缺表
     * 悄悄当成「这版没有这些符号」：缺表在**请求到它**时带码拒绝，并在台账里留一行。
     */
    public record Slot(String version, String namespace, String path, String sha256, List<SymbolTable.Prefix> coverage,
            boolean hierarchy, int classes, int members, Map<String, Object> source, Path file) {
        public Slot {
            source = Map.copyOf(source);
            coverage = List.copyOf(coverage);
        }

        /** 这次登记对应的磁盘文件在不在。**只 stat，不读字节**：读一遍 20MB × 53 是 GB 级的空转。 */
        public boolean onDisk() {
            return Files.isRegularFile(file);
        }

        /** 台账一行：发包方与报表都用它说「这次装载放弃了哪张表」。 */
        public String ledgerLine() {
            return "table.materialized=" + onDisk() + " version=" + version + " namespace=" + namespace
                    + " path=" + path + (onDisk() ? "" : " reason=file-missing");
        }
    }

    private final List<String> lineage;
    private final Map<String, Slot> slots;
    private final Map<String, Loaded> materialized = new ConcurrentHashMap<>();
    private final Map<String, String> aliases;

    private VersionTables(List<String> lineage, Map<String, Slot> slots, Map<String, String> aliases) {
        this.lineage = lineage;
        this.slots = slots;
        this.aliases = aliases;
    }

    /** 版本顺序（旧 → 新），原样来自 manifest。 */
    public List<String> lineage() {
        return lineage;
    }

    /** 本集合里真有表的版本（升序按 lineage 位置）。 */
    public List<String> versions() {
        Set<String> seen = new TreeSet<>(
                (left, right) -> Integer.compare(lineage.indexOf(left), lineage.indexOf(right)));
        for (Slot slot : slots.values()) {
            seen.add(slot.version());
        }
        return List.copyOf(seen);
    }

    /** 每条登记的现状，一行一条（`table.materialized=false version=26.4 … reason=file-missing`）。 */
    public List<String> materialization() {
        List<String> lines = new ArrayList<>();
        for (Slot slot : slots.values()) {
            lines.add(slot.ledgerLine());
        }
        Collections.sort(lines);
        return List.copyOf(lines);
    }

    /**
     * 取一张表；没这条登记就带码拒绝，**绝不回落到最近的版本**。别名先折成规范名。
     *
     * <p>字节在**第一次取这张表时**才读：缺文件/指纹不符都只在这条版本线被真正用到时炸，
     * 并且错误里点名是哪一版哪一命名空间——不点名的话，读日志的人只会看到「表不可用」。
     */
    public Loaded table(String version, String namespace) {
        String canonical = canonical(version);
        String key = key(canonical, namespace);
        Slot slot = slots.get(key);
        if (slot == null) {
            throw new TableRejected(XVersionCodes.VERSION_UNSUPPORTED,
                    "目标 " + (canonical.equals(version) ? version : version + "(→" + canonical + ")")
                            + "/" + namespace + " 没有符号表；已有 "
                            + new TreeSet<>(slots.keySet().stream().map(k -> k.replace('\u0000', '/')).toList()));
        }
        return materialized.computeIfAbsent(key, ignored -> materialize(slot));
    }

    /** 这个 (版本, 命名空间) 有没有表——用来把「这版没有表」与「这版只有另一套写法的表」分开报。 */
    public boolean hasTable(String version, String namespace) {
        return slots.containsKey(key(canonical(version), namespace));
    }

    /** 这个版本有没有任何命名空间的表（给「这版我们根本没做」与「这版缺这套写法」分开报用）。 */
    public boolean hasVersion(String version) {
        String canonical = canonical(version);
        for (Slot slot : slots.values()) {
            if (slot.version().equals(canonical)) {
                return true;
            }
        }
        return false;
    }

    /** 旧名字 → 规范名；不是别名就原样返回。 */
    private String canonical(String version) {
        return aliases.getOrDefault(version, version);
    }

    public static VersionTables load(Path root) throws IOException {
        Objects.requireNonNull(root, "root");
        Path manifestPath = root.resolve("manifest.json");
        if (!Files.isRegularFile(manifestPath)) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, manifestPath + " 不存在：没有 manifest 就没有版本顺序");
        }
        JsonNode manifest = new ObjectMapper().readTree(Files.readString(manifestPath, StandardCharsets.UTF_8));
        if (!manifest.isObject()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, manifestPath + " 根节点必须是对象");
        }
        Set<String> unknown = new TreeSet<>();
        manifest.fieldNames().forEachRemaining(unknown::add);
        unknown.removeAll(ROOT_KEYS);
        if (!unknown.isEmpty()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, manifestPath + " 有不认识的头键 " + unknown);
        }
        int format = requireInt(manifest, "formatVersion", manifestPath.toString());
        if (format != FORMAT_VERSION) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    manifestPath + " formatVersion=" + format + "，本消费方只认 " + FORMAT_VERSION);
        }
        List<String> lineage = new ArrayList<>();
        for (JsonNode node : requireArray(manifest, "lineage", manifestPath.toString())) {
            String version = node.asText();
            if (lineage.contains(version)) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED, "lineage 里重复出现版本「" + version + "」");
            }
            lineage.add(version);
        }
        if (lineage.isEmpty()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, "lineage 为空：没有任何版本，顺序也就无从谈起");
        }
        Map<String, String> aliases = readAliases(manifest, lineage, manifestPath);
        Map<String, Slot> slots = new LinkedHashMap<>();
        Set<String> tableVersions = new TreeSet<>();
        for (JsonNode node : requireArray(manifest, "tables", manifestPath.toString())) {
            Slot slot = readSlot(root, node, manifestPath);
            String key = key(slot.version(), slot.namespace());
            if (slots.containsKey(key)) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        "同一 (version, namespace) 出现两张表：" + key.replace('\u0000', '/'));
            }
            slots.put(key, slot);
            tableVersions.add(slot.version());
        }
        for (String version : tableVersions) {
            if (!lineage.contains(version)) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        "版本「" + version + "」有表，却不在 lineage 里：它的顺序没有来源");
            }
        }
        for (String version : lineage) {
            if (!tableVersions.contains(version)) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        "lineage 声明了版本「" + version + "」，却没有任何一张属于它的表");
            }
        }
        return new VersionTables(List.copyOf(lineage), Map.copyOf(slots), aliases);
    }

    /**
     * 读 {@code aliases}（规范名 → 旧名列表）。缺这个键就是没有别名，不是错误。
     *
     * <p>三条拒绝都指向同一件事：**别名只许换名字，不许造出第二个版本**。所以指向的规范名必须在
     * {@code lineage} 里、别名不许与任何真实版本同名、同一个别名不许挂在两个规范名下。
     */
    private static Map<String, String> readAliases(JsonNode manifest, List<String> lineage, Path manifestPath) {
        JsonNode node = manifest.path("aliases");
        Map<String, String> aliases = new LinkedHashMap<>();
        if (!node.isMissingNode()) {
            if (!node.isObject()) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        manifestPath + ": aliases 必须是对象（规范名 → 旧名数组）");
            }
            var canonicals = node.fieldNames();
            while (canonicals.hasNext()) {
                String canonical = canonicals.next();
                if (!lineage.contains(canonical)) {
                    throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                            manifestPath + ": aliases 的键「" + canonical + "」不在 lineage 里：旧名指向一个没有顺序的版本");
                }
                JsonNode names = node.get(canonical);
                if (!names.isArray() || names.isEmpty()) {
                    throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                            manifestPath + ": aliases[" + canonical + "] 必须是非空的旧名数组");
                }
                for (JsonNode aliasNode : names) {
                    if (!aliasNode.isTextual() || aliasNode.asText().isBlank()) {
                        throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                                manifestPath + ": aliases[" + canonical + "] 里有非字符串或空串");
                    }
                    String alias = aliasNode.asText();
                    if (lineage.contains(alias)) {
                        throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                                manifestPath + ": 「" + alias + "」既是 lineage 里的版本、又是 " + canonical
                                        + " 的别名：两个名字都能查表，谁是准的没有来源");
                    }
                    String previous = aliases.put(alias, canonical);
                    if (previous != null) {
                        throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                                manifestPath + ": 旧名「" + alias + "」同时指向 " + previous + " 与 " + canonical);
                    }
                }
            }
        }
        return Map.copyOf(aliases);
    }

    /**
     * 读一条登记的**元数据**：manifest 里那一行 + 覆盖声明 + 自述。不读表字节。
     *
     * <p>文件在不在只记进 {@link Slot#onDisk()}，不在 {@code load} 里抛：本仓 52/53 张表字节不入库，
     * 在这里抛就是把「别的版本线缺表」变成「这一版也用不了」。真正用到时由 {@link #materialize} 点名拒绝。
     */
    private static Slot readSlot(Path root, JsonNode node, Path manifestPath) throws IOException {
        String where = manifestPath.toString();
        if (!node.isObject()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": tables 的元素必须是对象");
        }
        Set<String> unknown = new TreeSet<>();
        node.fieldNames().forEachRemaining(unknown::add);
        unknown.removeAll(TABLE_KEYS);
        if (!unknown.isEmpty()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": 表条目有不认识的键 " + unknown);
        }
        String version = requireText(node, "version", where);
        String namespace = requireText(node, "namespace", where);
        String path = requireText(node, "path", where);
        String declared = requireText(node, "sha256", where).toLowerCase(java.util.Locale.ROOT);
        Path file = root.resolve(path);
        // 在盘的表：指纹**当场核**（「手上这份不是自述那一份」不许滑到判定阶段）。
        // 不在盘的表：只记进 Slot.onDisk()，等真正取它时点名拒绝——本仓 52/53 张字节不入库，
        // 在这里抛就等于让「别的版本线缺表」打死本次装载。
        if (Files.isRegularFile(file)) {
            byte[] onDisk = SymbolTable.bytesOf(file);
            String actual = sha256(onDisk);
            if (!declared.equals(actual)) {
                throw new TableRejected(XVersionCodes.TABLE_FINGERPRINT_MISMATCH,
                        path + " 的 sha256 = " + actual + "，自述写的是 " + declared
                                + "：手上这份不是自述那一份，判定中止");
            }
        }
        List<SymbolTable.Prefix> coverage = new ArrayList<>();
        for (JsonNode entry : requireArray(node, "coverage", where)) {
            JsonNode prefixNode = entry.get("prefix");
            if (prefixNode == null || !prefixNode.isTextual()) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": coverage 的元素缺字符串键「prefix」");
            }
            JsonNode membersNode = entry.get("members");
            if (membersNode == null || !membersNode.isBoolean()) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        where + ": coverage[" + prefixNode.asText() + "] 缺 members 布尔值——「成员表完整吗」是 ABSENT 的凭据");
            }
            coverage.add(new SymbolTable.Prefix(prefixNode.asText(), membersNode.asBoolean()));
        }
        if (coverage.isEmpty()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    where + ": 表 " + version + "/" + namespace + " 没有任何覆盖声明");
        }
        coverage.sort((left, right) -> Integer.compare(right.prefix().length(), left.prefix().length()));
        JsonNode source = node.get("source");
        if (source == null || !source.isObject() || source.isEmpty()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    where + ": 表 " + version + "/" + namespace + " 没有 source 自述");
        }
        boolean hasFingerprint = false;
        var names = source.fieldNames();
        while (names.hasNext()) {
            if (names.next().endsWith(".sha256")) {
                hasFingerprint = true;
            }
        }
        if (!hasFingerprint) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    where + ": 表 " + version + "/" + namespace + " 的 source 里没有任何源指纹（*.sha256）");
        }
        // 生成者两项仍必须存在（自述缺它就分不清「表是旧版生成的」与「我们读错了」），但不在本方法里使用。
        requireText(node, "generator", where);
        requireText(node, "generator.version", where);
        int classes = requireInt(node, "classes", where);
        int members = requireInt(node, "members", where);
        if (classes <= 0) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": 表 " + version + "/" + namespace + " 的 classes=0");
        }
        Map<String, Object> sourceText = new java.util.LinkedHashMap<>();
        var sourceNames = source.fieldNames();
        while (sourceNames.hasNext()) {
            String name = sourceNames.next();
            sourceText.put(name, source.get(name).asText());
        }
        JsonNode hierarchyNode = node.get("hierarchy");
        boolean hierarchy = true;
        if (hierarchyNode != null) {
            if (!hierarchyNode.isBoolean()) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        where + ": 表 " + version + "/" + namespace + " 的 hierarchy 必须是布尔值");
            }
            hierarchy = hierarchyNode.asBoolean();
        }
        SymbolTable.Identity identity =
                new SymbolTable.Identity(version, namespace, declared, classes, members, hierarchy);
        return new Slot(version, namespace, path, declared, List.copyOf(coverage), hierarchy, classes, members,
                sourceText, file);
    }

    /**
     * 把一条登记变成可查询的表：读字节、核指纹、解析行。
     *
     * <p>三条拒绝都点名「哪一版、哪一命名空间、哪个文件」——不点名的拒绝在日志里长得像环境故障。
     */
    private static Loaded materialize(Slot slot) {
        if (!slot.onDisk()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    "表 " + slot.version() + "/" + slot.namespace() + " 的文件不存在：" + slot.path()
                            + "（这条版本线没落盘；本次装载只拒绝这一条，别的版本线不受影响）");
        }
        try {
            byte[] bytes = SymbolTable.bytesOf(slot.file());
            String actual = sha256(bytes);
            if (!slot.sha256().equals(actual)) {
                throw new TableRejected(XVersionCodes.TABLE_FINGERPRINT_MISMATCH,
                        slot.path() + " 的 sha256 = " + actual + "，自述写的是 " + slot.sha256()
                                + "：手上这份不是自述那一份，" + slot.version() + "/" + slot.namespace()
                                + " 的判定中止");
            }
            SymbolTable.Identity identity = new SymbolTable.Identity(
                    slot.version(), slot.namespace(), slot.sha256(), slot.classes(), slot.members(), slot.hierarchy());
            SymbolTable table = SymbolTable.read(slot.file(), identity, slot.coverage());
            if (table.classCount() != slot.classes()) {
                throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                        slot.path() + " 实际 " + table.classCount() + " 个类，自述写的是 " + slot.classes());
            }
            return new Loaded(table, slot.source());
        } catch (IOException error) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED,
                    "表 " + slot.version() + "/" + slot.namespace() + " 读不出来：" + slot.path() + "（" + error + "）");
        }
    }

    private static JsonNode requireArray(JsonNode parent, String key, String where) {
        JsonNode node = parent.get(key);
        if (node == null || !node.isArray()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": 缺少数组键「" + key + "」");
        }
        return node;
    }

    private static String requireText(JsonNode parent, String key, String where) {
        JsonNode node = parent.get(key);
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": 缺少字符串键「" + key + "」");
        }
        return node.asText();
    }

    private static int requireInt(JsonNode parent, String key, String where) {
        JsonNode node = parent.get(key);
        if (node == null || !node.isIntegralNumber()) {
            throw new TableRejected(XVersionCodes.TABLE_REJECTED, where + ": 缺少整数键「" + key + "」");
        }
        return node.asInt();
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("JVM 没有 SHA-256：这条不该发生", error);
        }
    }

    private static String key(String version, String namespace) {
        return version + '\u0000' + namespace;
    }
}
