package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.depend.VersionRange;
import dev.unimute.paths.RepositoryRoot;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

/**
 * 自建映射表库的**第二阶段**：按用途分类的跨版本映射行 + 决策表，一个入口，读前核指纹。
 *
 * <h2>它补的是第一阶段缺的那一轴</h2>
 *
 * <p>{@link MappingLibrary} 回答「给我 (版本, 命名空间) 那张 tiny 表里的这个名字」。它答不出两件事：
 * <b>这个符号是干什么用的</b>（用途类别），以及<b>换版本时这一处变化我们怎么处理</b>（决策表）。
 * 段一没有这两轴时，跨版本处理只能套 1.20.1 的经验——而那种经验在 26.x 上不成立。
 *
 * <p>所以这一层的数据是两件东西，一起读、一起验：
 *
 * <ul>
 *   <li><b>映射行</b>（{@code <版本>-purpose-maps-<sha8>.tsv.gz}）：每行六列
 *       <i>用途类别 / 上游名 / 中间名 / 官方名 / 适用版本区间 / 来源</i>。上游名与中间名是哪个命名空间，
 *       由**表内的列声明行**回答（{@code # upstream=… middle=… official=…}，读前必须先出现），不由列位猜；
 *       列语义只声明这一处——{@code .properties} 里不再写第二份，两份说法迟早会分叉而没人发现；</li>
 *   <li><b>决策表</b>（{@code taxonomy.json}）：用途、变化模式，以及每一对 {@code (用途, 模式)} 的结局。
 *       查表顺序先具体后通配，默认结局是<b>拒绝</b>——没登记过的一对不放行。</li>
 * </ul>
 *
 * <h2>读前核指纹（这一条是硬的）</h2>
 *
 * <p>清单 {@code manifest.json} 记每份字节的 sha256（<b>未压缩内容</b>的指纹，与 {@code libs/maps} 同一口径）。
 * 逐份核对：不符 → {@link MappingTables#SHA_MISMATCH_CODE}；清单缺条目 → {@link MappingTables#UNPINNED_CODE}；
 * 清单本身取不到 → {@link MappingTables#ABSENT_CODE}。三种都不是「没有映射」，不许降级成空表——
 * 空表会让每一条查询都返回「这个符号不存在」，而那条结论会指控制品。
 *
 * <h2>查不到 ≠ 不存在；不唯一 = 歧义，不猜</h2>
 *
 * <p>{@link #find} 的四个结局分开是刻意的：{@link Query.Single} 命中；{@link Query.Ambiguous}
 * 两行以上都成立（挑一行就是把错误钉进读数）；{@link Query.Unproven} 版本区间判不了（我们说不清它算不算）；
 * {@link Query.Missing} 每条区间都判为不匹配——而它的 reason 会再说清是「这一版没有表」还是
 * 「这一版的表里没有这个符号」。
 *
 * <h2>数据在仓库里，不在发行物里</h2>
 *
 * <p>这两个文件目前住在 {@code libs/version-tables/crossversion/}（开发树），读取顺序：
 * {@code -D}{@value #DIR_PROPERTY} → {@code -Dunimute.repoRoot} → 按仓库标记向上找。
 * 发行物里还没有这份数据，所以这里**不**假装能读到：读不到就带码拒，并说清查过哪些位置。
 */
public final class PurposeMaps {

    /** 覆盖用系统属性：指向含 {@code manifest.json} 的目录（用例与工具用这条路）。 */
    public static final String DIR_PROPERTY = "unimute.crossversionDir";

    /** 开发树里的位置（相对仓库根）。 */
    public static final String DATA_DIR = "libs/version-tables/crossversion";

    /** 语义清单的文件名。 */
    public static final String MANIFEST_FILE = "manifest.json";

    /** 清单格式版本：字段改名就涨这个数，读不懂就拒绝，不猜。 */
    public static final int FORMAT_VERSION = 1;

    /** 信号没命中时的显式桶名（与决策表里那个用途同名）。 */
    public static final String UNCLASSIFIED = "unclassified";

    /** 查询里表示「用途不限」的写法：它只影响筛选，不影响结局。 */
    public static final String ANY_PURPOSE = "*";

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String REPO_MARKER = "contracts/clauses.json";

    /** 一行映射：六列，与生成器的列顺序一一对应。 */
    public record Row(String purpose, String upstream, String intermediary, String official, String versions, String source) {

        public Row {
            purpose = require(purpose, "purpose");
            upstream = require(upstream, "upstream");
            versions = require(versions, "versions");
            source = require(source, "source");
            intermediary = intermediary == null ? "" : intermediary;
            official = official == null ? "" : official;
        }
    }

    /** 一次查询的四个结局：命中 / 歧义 / 判不了 / 没有。 */
    public sealed interface Query {

        /** 恰好一行成立。 */
        record Single(Row row) implements Query {}

        /** 两行以上都成立：不挑，交回给调用方。 */
        record Ambiguous(List<Row> candidates, String reason) implements Query {
            public Ambiguous {
                candidates = List.copyOf(candidates);
            }
        }

        /** 版本区间或命名空间判不了：既不能说有，也不能说没有。 */
        record Unproven(String reason) implements Query {}

        /** 所有区间都判为不匹配：reason 会区分「这一版没有表」与「这一版的表里没有这个符号」。 */
        record Missing(String reason) implements Query {}
    }

    /** 一对 (用途, 模式) 的结局：四条，和决策表的 {@code outcomes} 一一对应。 */
    public sealed interface Decision {

        /** 结局 id，与决策表里的 {@code outcomes[].id} 同一套词。 */
        String id();

        /** 决策表里给这一对写的理由原文：报表要能原样带走，不许由调用方另编一句。 */
        String reason();

        /** 沿用：两版之间没有要处理的差异。 */
        record Carried(String purpose, String mode, String reason) implements Decision {
            public String id() {
                return "carry";
            }
        }

        /** 按证据映射：每处要落一行证据；证据不唯一时落到 {@code split}。 */
        record EvidenceRequired(String purpose, String mode, String reason) implements Decision {
            public String id() {
                return "evidence";
            }
        }

        /** 要签字：没有人工签字过的映射行就不动。 */
        record SignedRequired(String purpose, String mode, String reason) implements Decision {
            public String id() {
                return "signed";
            }
        }

        /** 不放行。 */
        record Refused(String purpose, String mode, String reason) implements Decision {
            public String id() {
                return "refuse";
            }
        }
    }

    private final String directory;
    private final Map<String, List<Row>> rowsByRange;
    private final Set<String> purposes;
    private final Set<String> modes;
    private final Map<String, PolicyRow> policy;
    private final PolicyRow fallback;
    private final int verified;
    private final int declared;
    private final int tables;

    private PurposeMaps(
            String directory,
            Map<String, List<Row>> rowsByRange,
            Set<String> purposes,
            Set<String> modes,
            Map<String, PolicyRow> policy,
            PolicyRow fallback,
            int verified,
            int declared,
            int tables) {
        this.directory = directory;
        this.rowsByRange = rowsByRange;
        this.purposes = purposes;
        this.modes = modes;
        this.policy = policy;
        this.fallback = fallback;
        this.verified = verified;
        this.declared = declared;
        this.tables = tables;
    }

    /**
     * 表被清单钉住了（字节确实是我们声明的那份），但内容不是这一层读得懂的形态：行不成形、清单代次不对、
     * 决策表里同一个键写了两遍。
     *
     * <p>为什么单独一个类型：这三种都不是「字节与清单不符」（{@code MAPPING_TABLE_SHA_MISMATCH} 说的是那件事），
     * 也不是「清单没登记」（{@code MAPPING_TABLE_UNPINNED}）。合成一个码，读报表的人就分不清该重下数据、
     * 还是该查我们的生成器。归我方：这一层的生成器与格式都是我们定的。
     */
    public static final class MalformedDataException extends IllegalStateException {

        public MalformedDataException(String detail) {
            super(detail);
        }
    }

    /** 决策表里的一行：只看结局与理由，用途/模式本身是键。 */
    private record PolicyRow(String outcome, String reason) {}

    /**
     * 打开这个库：读清单 → 逐份核 sha256 → 解析决策表与映射行。
     *
     * @throws IOException 清单或数据读不动
     * @throws MappingTables.RefusedException 指纹不符 / 清单缺条目 / 清单缺席（三种码见类注释）
     */
    public static PurposeMaps open() throws IOException {
        Path directory = dataDirectory();
        Path manifestPath = directory.resolve(MANIFEST_FILE);
        if (!Files.isRegularFile(manifestPath)) {
            throw new MappingTables.MissingTableException(
                    MappingTables.ABSENT_CODE,
                    "取不到跨版本映射清单 " + manifestPath + "：没有清单就无从知道「哪份字节是判据的输入」，"
                            + "而拿一份来路不明的表作答，结论会整批指向模组");
        }
        JsonNode manifest = JSON.readTree(Files.readString(manifestPath, StandardCharsets.UTF_8));
        int format = manifest.path("formatVersion").asInt(-1);
        if (format != FORMAT_VERSION) {
            throw new MalformedDataException(
                    "跨版本映射清单的 formatVersion=" + format + "，本构建只认 " + FORMAT_VERSION
                            + "：用旧构建的代码读新构建的清单，键名对不上时错误会落在别处");
        }

        int verified = 0;
        int declared = 0;
        JsonNode taxonomyDocument = null;
        List<Path> tableFiles = new ArrayList<>();
        Set<String> declaredTables = new TreeSet<>();
        for (JsonNode document : manifest.path("documents")) {
            Path file = directory.resolve(document.path("file").asText());
            verify(file, document.path("sha256").asText());
            verified++;
            declared++;
            if (document.path("file").asText().equals("taxonomy.json")) {
                taxonomyDocument = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        for (JsonNode table : manifest.path("tables")) {
            String name = table.path("file").asText();
            Path file = directory.resolve(name);
            verify(file, table.path("sha256").asText());
            String sidecar = table.path("properties").asText("");
            if (!sidecar.isBlank()) {
                verify(directory.resolve(sidecar), table.path("properties.sha256").asText());
                verified++;
                declared++;
            }
            verified++;
            declared++;
            declaredTables.add(name);
            tableFiles.add(file);
        }
        requireEveryTableIsDeclared(directory, declaredTables);
        if (taxonomyDocument == null) {
            throw new MappingTables.RefusedException(
                    MappingTables.UNPINNED_CODE,
                    "清单里没有登记 taxonomy.json：决策表是这一层的一半，缺了它只能查「哪一行」却答不出「怎么处理」"
                            + "（查过的目录：" + directory + "）");
        }

        Map<String, PolicyRow> policy = new LinkedHashMap<>();
        JsonNode policyArray = taxonomyDocument.path("policy");
        for (JsonNode row : policyArray) {
            String key = row.path("purpose").asText() + "/" + row.path("mode").asText();
            PolicyRow previous = policy.put(key, new PolicyRow(
                    row.path("outcome").asText(), row.path("reason").asText()));
            if (previous != null) {
                throw new MalformedDataException(
                        "决策表里 " + key + " 出现两次：两行都算数时，谁准没有来源");
            }
        }
        JsonNode defaultRow = taxonomyDocument.path("resolution").path("default");
        PolicyRow fallback = new PolicyRow(
                defaultRow.path("outcome").asText("refuse"), defaultRow.path("reason").asText("没有登记过这一对"));

        Set<String> purposes = new TreeSet<>();
        for (JsonNode purpose : taxonomyDocument.path("purposes")) {
            purposes.add(purpose.path("id").asText());
        }
        Set<String> modes = new TreeSet<>();
        for (JsonNode mode : taxonomyDocument.path("modes")) {
            modes.add(mode.path("id").asText());
        }

        Map<String, List<Row>> rowsByRange = new LinkedHashMap<>();
        for (Path table : tableFiles) {
            for (Row row : readRows(table)) {
                rowsByRange.computeIfAbsent(row.versions(), ignored -> new ArrayList<>()).add(row);
            }
        }
        PurposeMaps maps = new PurposeMaps(directory.toString(), rowsByRange, purposes, modes, policy, fallback,
                verified, declared, tableFiles.size());
        System.out.println(maps.selfProof());
        return maps;
    }

    /**
     * 按「版本 + 用途 + 上游名」查一行。
     *
     * @param purpose {@value #ANY_PURPOSE} 表示用途不限（用于「这个名字属于哪一用途」这类问法）
     */
    public Query find(String version, String purpose, String upstream) {
        String wanted = canonical(upstream);
        List<Row> hits = new ArrayList<>();
        List<String> unprovenRanges = new ArrayList<>();
        boolean covered = false;
        for (Map.Entry<String, List<Row>> group : rowsByRange.entrySet()) {
            VersionRange.Match match = VersionRange.evaluate(group.getKey(), version);
            if (match == VersionRange.Match.UNCERTAIN) {
                unprovenRanges.add(group.getKey());
                continue;
            }
            if (match != VersionRange.Match.MATCHES) {
                continue;
            }
            covered = true;
            for (Row row : group.getValue()) {
                if (!ANY_PURPOSE.equals(purpose) && !row.purpose().equals(purpose)) {
                    continue;
                }
                if (row.upstream().equals(wanted)) {
                    hits.add(row);
                }
            }
        }
        if (hits.size() == 1 && unprovenRanges.isEmpty()) {
            return new Query.Single(hits.get(0));
        }
        if (hits.size() > 1) {
            return new Query.Ambiguous(hits, "同一个 (版本 " + version + "、用途 " + purpose + "、名字 " + wanted
                    + ") 有 " + hits.size() + " 行都成立：挑一行就是把错误钉进读数，先查是不是两张表同时声明了这一段");
        }
        if (!unprovenRanges.isEmpty()) {
            return new Query.Unproven("版本 " + version + " 落在这些适用区间上判不了：" + unprovenRanges
                    + "（已命中 " + hits.size() + " 行）——判不了的区间里可能还有同一个名字的另一行，"
                    + "所以命中一行也不够；「判不了」不是「没有」");
        }
        if (covered) {
            return new Query.Missing("版本 " + version + " 的表里有 " + rowCount() + " 行，但没有 (用途 "
                    + purpose + "、名字 " + wanted + ") 这一行；表覆盖的版本=" + versions());
        }
        return new Query.Missing("没有一张表声明覆盖版本 " + version + "（表覆盖的版本=" + versions()
                + "）：这是「加载器没做这一版」，不是「这个符号不存在」");
    }

    /**
     * 这个名字在这一版属于哪个用途。**只有一个用途才回答**；零个或两个以上都给 {@value #UNCLASSIFIED}。
     *
     * <p>为什么两个以上也给 unclassified 而不是抛：这个问法是给报表与工具用的，它需要一个总能用的答案；
     * 但答案必须诚实——「说不清」就是 {@value #UNCLASSIFIED}，不许挑一个看起来对的。
     */
    public String purposeOf(String version, String upstream) {
        return switch (find(version, ANY_PURPOSE, upstream)) {
            case Query.Single single -> single.row().purpose();
            case Query.Ambiguous ignored -> UNCLASSIFIED;
            case Query.Unproven ignored -> UNCLASSIFIED;
            case Query.Missing ignored -> UNCLASSIFIED;
        };
    }

    /**
     * 这一对 (用途, 模式) 怎么处理：先查具体行，再查通配行，都没有就是清单里的默认结局（拒绝）。
     *
     * <p>用途或模式本身不在决策表里时直接拒绝：那不是「一个没见过的取值」，是「有人拿了一份不是同一代的表」。
     */
    public Decision decide(String purpose, String mode) {
        if (!purposes.contains(purpose)) {
            return new Decision.Refused(purpose, mode,
                    "决策表里没有这个用途：" + purpose + "（登记过的=" + purposes + "）");
        }
        if (!modes.contains(mode)) {
            return new Decision.Refused(purpose, mode,
                    "决策表里没有这个变化模式：" + mode + "（登记过的=" + modes + "）");
        }
        PolicyRow row = policy.get(purpose + "/" + mode);
        if (row == null) {
            row = policy.get(ANY_PURPOSE + "/" + mode);
        }
        if (row == null) {
            row = fallback;
        }
        return outcomeOf(purpose, mode, row);
    }

    private Decision outcomeOf(String purpose, String mode, PolicyRow row) {
        return switch (row.outcome()) {
            case "carry" -> new Decision.Carried(purpose, mode, row.reason());
            case "evidence" -> new Decision.EvidenceRequired(purpose, mode, row.reason());
            case "signed" -> new Decision.SignedRequired(purpose, mode, row.reason());
            case "refuse" -> new Decision.Refused(purpose, mode, row.reason());
            default -> throw new MalformedDataException(
                    "决策表里的结局没登记：" + row.outcome() + "（只认 carry/evidence/signed/refuse）");
        };
    }

    /** 表里声明覆盖的版本区间（去重、排序）：报「我们做了哪几版」用。 */
    public List<String> versions() {
        return List.copyOf(new TreeSet<>(rowsByRange.keySet()));
    }

    /** 全部映射行（不可变快照）：覆盖统计与报表用，调用方改不动。 */
    public List<Row> rows() {
        List<Row> all = new ArrayList<>();
        for (List<Row> rows : rowsByRange.values()) {
            all.addAll(rows);
        }
        return List.copyOf(all);
    }

    /** 映射行总数。 */
    public int rowCount() {
        int total = 0;
        for (List<Row> rows : rowsByRange.values()) {
            total += rows.size();
        }
        return total;
    }

    /** 决策表里登记过的用途。 */
    public List<String> purposes() {
        return List.copyOf(purposes);
    }

    /** 决策表里登记过的变化模式。 */
    public List<String> modes() {
        return List.copyOf(modes);
    }

    /** 数据目录（诊断用）：读的是哪一份数据，写得出来才谈得上复算。 */
    public String directory() {
        return directory;
    }

    /** 自证行：{@code purpose-maps rows=<n> tables=<k> verified=<v>/<d> versions=<…>}。 */
    public String selfProof() {
        return "purpose-maps rows=" + rowCount()
                + " tables=" + tables
                + " verified=" + verified + "/" + declared
                + " versions=" + versions();
    }

    // ------------------------------------------------------------------ 读取与核对

    private static Path dataDirectory() {
        String configured = System.getProperty(DIR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String repoRoot = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        Path base = repoRoot != null && !repoRoot.isBlank()
                ? Path.of(repoRoot)
                : RepositoryRoot.find(REPO_MARKER).map(RepositoryRoot.Found::root).orElseGet(() -> Path.of(""));
        return base.resolve(DATA_DIR);
    }

    /** 一份字节的指纹必须与清单登记的一致：不符即拒，不许「先用着」。 */
    private static void verify(Path file, String declaredSha) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new MappingTables.MissingTableException(
                    MappingTables.ABSENT_CODE,
                    "清单登记的 " + file.getFileName() + " 取不到（" + file + "）：清单说不发货、磁盘上没有，"
                            + "两边只能有一边说真话");
        }
        String actual = sha256(readContent(file));
        if (declaredSha == null || declaredSha.isBlank()) {
            throw new MappingTables.RefusedException(
                    MappingTables.UNPINNED_CODE,
                    "清单里的 " + file.getFileName() + " 没有 sha256：表进了数据目录却没登记，"
                            + "读的人无从判断拿的是哪一份");
        }
        if (!declaredSha.equalsIgnoreCase(actual)) {
            throw new MappingTables.RefusedException(
                    MappingTables.SHA_MISMATCH_CODE,
                    file.getFileName() + " 的字节与清单登记的不符（清单 " + head(declaredSha)
                            + " 实际 " + head(actual) + "）：拿着过期或被换掉的表作答，"
                            + "结论会整批落在另一个命名空间上");
        }
    }

    /** 指纹的头几个字符：拒绝理由要能读，而截断绝不能自己成为新的崩溃点（短 sha 也照印）。 */
    private static String head(String digest) {
        return digest.length() <= 12 ? digest : digest.substring(0, 12) + "…";
    }

    /**
     * 数据目录里有、清单里没登记的表：拒绝。
     *
     * <p>反方向也要核：清单登记了却缺文件是一种问题（{@link #verify}），目录里多出一张没人认领的表是另一种——
     * 那意味着有人放了一份判据输入却没说它是什么，而它不进这份清单就不会被任何 sha 保护。
     */
    private static void requireEveryTableIsDeclared(Path directory, Set<String> declared) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (java.util.stream.Stream<Path> listing = Files.list(directory)) {
            List<String> extra = listing.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".tsv") || name.endsWith(".tsv.gz"))
                    .filter(name -> !declared.contains(name))
                    .sorted()
                    .toList();
            if (!extra.isEmpty()) {
                throw new MappingTables.RefusedException(
                        MappingTables.UNPINNED_CODE,
                        "数据目录里有 " + extra.size() + " 张表没在清单里登记：" + extra
                                + "——没登记的表不受任何指纹保护，重跑 "
                                + "python tools/version-table/crossversion-manifest.py 或者把它移走");
            }
        }
    }

    private static byte[] readContent(Path file) throws IOException {
        if (!file.getFileName().toString().endsWith(".gz")) {
            return Files.readAllBytes(file);
        }
        try (InputStream raw = Files.newInputStream(file);
                GZIPInputStream gzip = new GZIPInputStream(raw)) {
            return gzip.readAllBytes();
        }
    }

    private static List<Row> readRows(Path file) throws IOException {
        List<Row> rows = new ArrayList<>();
        String text = new String(readContent(file), StandardCharsets.UTF_8);
        boolean bindingsSeen = false;
        int line = 0;
        for (String raw : text.split("\n", -1)) {
            line++;
            if (raw.startsWith(COLUMN_DECLARATION)) {
                bindingsOf(raw, file);
                bindingsSeen = true;
                continue;
            }
            if (raw.isBlank() || raw.startsWith("#")) {
                continue;
            }
            if (!bindingsSeen) {
                throw new MalformedDataException(file.getFileName() + " 的行出现在列声明之前："
                        + COLUMN_DECLARATION + " 这一行必须先在。没有它，读的人只能按列位猜哪一列是上游名——"
                        + "而这个仓库因为「拿列位当命名空间」已经错过一次");
            }
            String[] columns = raw.split("\t", -1);
            if (columns.length != 6) {
                throw new MalformedDataException(
                        file.getFileName() + " 第 " + line + " 行是 " + columns.length + " 列，"
                                + "而这一层每行六列（用途/上游名/中间名/官方名/适用版本区间/来源）："
                                + "列数对不上时任何按列取值的代码都会取到隔壁那一列");
            }
            rows.add(new Row(columns[0], columns[1], columns[2], columns[3], columns[4], columns[5]));
        }
        if (rows.isEmpty()) {
            throw new MalformedDataException(
                    file.getFileName() + " 里一行映射都没有：空表的后果是每一条查询都返回「这个符号不存在」，"
                            + "而那条结论会指控制品");
        }
        return List.copyOf(rows);
    }

    /** 列声明的前缀：数据自己说「这三列分别是什么命名空间」，读侧据此绑定，不按列位猜。 */
    private static final String COLUMN_DECLARATION = "# upstream=";

    /**
     * 解析列声明，并要求它说的就是我们读得懂的那三套名字。
     *
     * <p>为什么读行之前硬性要求它：列错位不会报错——它只会让每条查询查的是隔壁那一列的名字，
     * 报表上全是「目标不存在」，而那会把责任指向模组。声明与读侧期望不一致时，停。
     */
    private static void bindingsOf(String declaration, Path file) {
        Map<String, String> declared = new LinkedHashMap<>();
        for (String token : declaration.substring(1).trim().split("\\s+")) {
            int equals = token.indexOf('=');
            if (equals > 0) {
                declared.put(token.substring(0, equals), token.substring(equals + 1));
            }
        }
        String upstream = declared.getOrDefault("upstream", "");
        String middle = declared.getOrDefault("middle", "");
        String official = declared.getOrDefault("official", "");
        if (!upstream.equals("mojmap") || !middle.equals("intermediary") || !official.equals("official")) {
            throw new MalformedDataException(file.getFileName() + " 的列声明是「" + declaration
                    + "」：这一层只认 upstream=mojmap middle=intermediary official=official。"
                    + "三列换位不报错，只会让每条查询查的是隔壁那一列的名字");
        }
    }

    private static String canonical(String name) {
        return name.replace('.', '/');
    }

    private static String require(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new MalformedDataException("映射行的 " + what + " 是空的：六列里除中间名/官方名外不许空");
        }
        return value;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }

}
