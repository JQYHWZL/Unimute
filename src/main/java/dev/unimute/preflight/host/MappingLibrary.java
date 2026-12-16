package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * 自建映射表库的**第一阶段**：一个入口 + 四个查询，后端只有 tiny。
 *
 * <h2>它替掉的是什么</h2>
 *
 * <p>此前「哪张表给哪个版本、哪个命名空间」这件事散在四处：{@code SrgMapping} 按文件名前缀试、
 * {@code ClassNamespaceProjection} 按另一个前缀试、{@code LoaderMain} 从命令行收、{@code MappingProfile.sources}
 * 声明了却没人读。于是「档案说用 A 表、命令行给 B 表」不报错。这里把「给我 (版本, 命名空间)」收成一个入口：
 *
 * <pre>{@code
 * MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");
 * library.project("mojmap", "intermediary", "net/minecraft/client/Minecraft");
 * }</pre>
 *
 * <h2>表自足：查询不接受「命名空间清单」这类喂料</h2>
 *
 * <p>调用方只说「查这个命名空间里的这个名字」，命名空间集合、覆盖前缀、行数全部由表自己给出：
 * 命名空间读表头、覆盖前缀与行数由类行现算。清单（{@code libs/maps/manifest.json}）只负责三件表里读不出来的事——
 * <b>这张表属于哪个版本</b>、<b>它该是哪一对命名空间</b>、<b>它的 sha256 是多少</b>。
 *
 * <p>{@code rows} 与 {@code coverage} 两栏的逐项一致由 {@code MappingManifestTest} 在构建期钉住；
 * 运行期只核 sha256 与表头命名空间（这两条决定「选中的是不是这份数据」，错了就该停）。
 *
 * <h2>为什么只有 tiny 一个后端</h2>
 *
 * <p>tiny 是「两个命名空间对照」，version-table 是「单命名空间符号清单」——语义不同，不许用一个接口假装它们一样
 * （{@code libs/version-tables/} 的后端放第二批）。所以这个类只认 tiny v2 表头，读到别的东西是坏表，不是「另一种表」。
 *
 * <h2>查不到 ≠ 不存在</h2>
 *
 * <p>查询返回空只说明**这张表里没有这一行**。要回答「目标真的不存在」还是「我们根本没看过那个包」，
 * 用 {@link #coverage(String, String)}：{@link Coverage#UNCOVERED} 那一侧的否定不能当成事实。
 */
public final class MappingLibrary {

    /** 语义清单的文件名（与 {@code libs/maps/*.tiny} 同目录，发行物里同在 {@code META-INF/unimute/maps/}）。 */
    public static final String MANIFEST_FILE = "manifest.json";

    /** 清单格式版本：字段改名就要涨这个数，读不懂就拒绝，不猜。 */
    public static final int FORMAT_VERSION = 1;

    /** 本类认的唯一后端。版本表后端是另一种语义，见类注释。 */
    public static final String BACKEND = "tiny-v2";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String version;
    private final Table table;

    private MappingLibrary(String version, Table table) {
        this.version = version;
        this.table = table;
    }

    /**
     * 按「版本 + 命名空间」打开一张表。
     *
     * <p>选择规则写死，不许猜：清单里**命名空间集合完全相同**的那一行优先；没有完全相同的，才取唯一一张
     * 包含全部所需命名空间的表；有多张、或一张都没有，都拒绝并列出清单里到底有什么。
     *
     * @throws MappingTables.MissingTableException 清单里没有这个组合（{@value MappingTables#ABSENT_CODE}）
     * @throws MappingTables.RefusedException      表的实际字节与清单登记的 sha256 不符
     *                                             （{@value MappingTables#SHA_MISMATCH_CODE}）
     */
    public static MappingLibrary open(String version, String... namespaces) throws IOException {
        if (namespaces.length == 0) {
            throw new IllegalArgumentException(
                    "open 至少要一个命名空间：命名空间决定取哪张表，空集只能靠猜");
        }
        MappingTables.Found manifest = MappingTables.findNamed(MANIFEST_FILE)
                .orElseThrow(() -> new MappingTables.MissingTableException(
                        MappingTables.ABSENT_CODE,
                        "libs/maps/" + MANIFEST_FILE + " 读不到：没有语义清单就无从知道「哪个版本用哪张表」，"
                                + "而按文件名猜正是这条改造要消掉的做法"));
        List<Entry> entries = parse(manifest.text(), manifest.label());
        Entry selected = select(entries, version, List.of(namespaces));
        return new MappingLibrary(version, load(selected));
    }

    /** 这个库服务的目标 Minecraft 版本。 */
    public String version() {
        return version;
    }

    /** 本库的后端；第一阶段恒为 {@value #BACKEND}。 */
    public String backend() {
        return BACKEND;
    }

    /** 选中那张表的语义 + 事实（清单里写的与表里数的）。 */
    public TableFact table() {
        return table.fact();
    }

    /**
     * 某个类在某个命名空间里的写法；表里没有就是空。
     *
     * <p>入参点分与斜杠都收，返回**斜杠形态**（与 tiny 表内容、与 JVM 内部名同一个约定）；
     * 点分形态由调用方自己转，转换只该有一处。
     */
    public Optional<String> classIn(String namespace, String className) {
        String internal = canonical(className);
        return table.classesIn(namespace).contains(internal) ? Optional.of(internal) : Optional.empty();
    }

    /**
     * 类名从一个命名空间投到另一个；表里没有这个类就是空。
     *
     * <p>{@code from}/{@code to} 必须同时出现在这张表的表头里，否则抛
     * {@link IllegalArgumentException}（{@code NAMESPACE_PAIR_ABSENT}）——「这一对不存在」与
     * 「这个类没映射」是两种事，折成一个空值会让下游把缺表读成缺名字。
     */
    public Optional<String> project(String from, String to, String className) {
        String internal = canonical(className);
        table.requireKnown(from);
        table.requireKnown(to);
        return table.views.projectClass(from, to, internal);
    }

    /**
     * 某个类在某个命名空间里登记过的成员；表里没有这个类就是空表。
     *
     * <p>名字与描述符都是该命名空间的写法，种类由描述符形态判定（{@code (} 开头是方法）——
     * tiny 的 {@code m}/{@code f} 行本来就是靠这个分的，而按 {@code pair()} 装出来的表两种成员共用一份 map。
     */
    public List<MemberFact> members(String namespace, String className) {
        return table.membersIn(namespace, canonical(className));
    }

    /**
     * 这个前缀在不在表的覆盖范围里。
     *
     * <p>{@link Coverage#UNCOVERED} 的意思只有一个：**我们没看过那个包**，所以从这张表里查不到东西不构成
     * 「它不存在」的证据。这正是 {@code ViewCoverage} 三档里的第三档，不许折进「不存在」。
     */
    public Coverage coverage(String namespace, String prefix) {
        return table.covers(namespace, canonical(prefix)) ? Coverage.COVERED : Coverage.UNCOVERED;
    }

    /** 这个命名空间里量到的包根（升序）；{@code ""} 表示该侧保留上游混淆名、没有包结构。 */
    public List<String> coverageRoots(String namespace) {
        return table.coverageRoots(namespace);
    }

    /** 一行自述：读日志的人要能看出「这次查的是哪一份字节」。 */
    public String describe() {
        TableFact fact = table.fact();
        return "mapping-library backend=" + BACKEND + " version=" + version
                + " table=" + fact.file() + " sha256=" + fact.sha256()
                + " namespaces=" + String.join(",", fact.namespaces())
                + " rows.classes=" + fact.classes() + " rows.members=" + fact.members()
                + " coverage=" + String.join(",", fact.coverage());
    }

    /** 覆盖判定两态。没有第三态「部分覆盖」——那等于替调用方猜这一格的否定有多硬。 */
    public enum Coverage {
        COVERED,
        UNCOVERED
    }

    /** 一条成员事实：两个字段都是请求的那个命名空间的写法。 */
    public record MemberFact(String name, String descriptor, HostNameMappings.MemberKind kind) {}

    /** 一张表的自述：清单给的语义 + 表里现数的事实。 */
    public record TableFact(
            String file,
            String sha256,
            List<String> namespaces,
            String from,
            String to,
            List<String> coverage,
            int classes,
            int members,
            String source) {

        public TableFact {
            namespaces = List.copyOf(namespaces);
            coverage = List.copyOf(coverage);
        }
    }

    private static String canonical(String name) {
        return name.replace('.', '/');
    }

    // ── 清单 ────────────────────────────────────────────────────────────────────────────

    /** 清单里的一行；只装「表里读不出来」的语义与入口信息。 */
    private record Entry(
            String file,
            String sha256,
            String version,
            List<String> namespaces,
            String from,
            String to,
            String source) {}

    private static List<Entry> parse(String text, String label) {
        JsonNode root;
        try {
            root = JSON.readTree(text);
        } catch (IOException malformed) {
            throw new IllegalStateException("语义清单 " + label + " 不是合法 JSON：" + malformed, malformed);
        }
        int formatVersion = root.path("formatVersion").asInt(-1);
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalStateException("语义清单 " + label + " 的 formatVersion=" + formatVersion
                    + "，本类只认 " + FORMAT_VERSION + "：读不懂就不猜");
        }
        List<Entry> entries = new ArrayList<>();
        Set<String> files = new LinkedHashSet<>();
        for (JsonNode node : root.path("tables")) {
            Entry entry = entry(node, label);
            if (!files.add(entry.file())) {
                throw new IllegalStateException(
                        "语义清单 " + label + " 里 " + entry.file() + " 登记了两遍：同一份文件只该有一行");
            }
            entries.add(entry);
        }
        if (entries.isEmpty()) {
            throw new IllegalStateException("语义清单 " + label + " 里一张表都没有：清单在但没有内容，等于没有清单");
        }
        return List.copyOf(entries);
    }

    private static Entry entry(JsonNode node, String label) {
        List<String> namespaces = textList(node, "namespaces", label);
        if (namespaces.size() < 2) {
            throw new IllegalStateException("语义清单 " + label + " 的一行 namespaces=" + namespaces
                    + "：tiny 表至少两个命名空间，少于两个不是这张表");
        }
        return new Entry(
                text(node, "file", label),
                text(node, "sha256", label),
                text(node, "version", label),
                namespaces,
                text(node, "from", label),
                text(node, "to", label),
                node.path("source").path("generator").asText(""));
    }

    private static String text(JsonNode node, String field, String label) {
        String value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IllegalStateException("语义清单 " + label + " 有一行缺 " + field + "：" + node);
        }
        return value;
    }

    private static List<String> textList(JsonNode node, String field, String label) {
        List<String> values = new ArrayList<>();
        node.path(field).forEach(value -> values.add(value.asText("")));
        if (values.isEmpty() || values.stream().anyMatch(String::isBlank)) {
            throw new IllegalStateException("语义清单 " + label + " 有一行的 " + field + " 是空的：" + node);
        }
        return List.copyOf(values);
    }

    /** 选择规则见 {@link #open}；「不猜」在这里落地。 */
    private static Entry select(List<Entry> entries, String version, List<String> namespaces) {
        Set<String> wanted = new LinkedHashSet<>(namespaces);
        List<Entry> sameVersion = entries.stream().filter(entry -> entry.version().equals(version)).toList();
        List<Entry> exact = sameVersion.stream()
                .filter(entry -> new LinkedHashSet<>(entry.namespaces()).equals(wanted))
                .toList();
        if (exact.size() == 1) {
            return exact.get(0);
        }
        if (exact.size() > 1) {
            throw new IllegalStateException("语义清单里有两行命名空间完全相同（" + files(exact)
                    + "）：同一版本同一组命名空间只该有一张表");
        }
        List<Entry> containing = sameVersion.stream()
                .filter(entry -> entry.namespaces().containsAll(wanted))
                .toList();
        if (containing.size() == 1) {
            return containing.get(0);
        }
        if (!containing.isEmpty()) {
            throw new IllegalStateException("语义清单里有多张表都含 " + wanted + "（" + files(containing)
                    + "）：不猜哪一张，请把命名空间写全到刚好一对");
        }
        throw new MappingTables.MissingTableException(
                MappingTables.ABSENT_CODE,
                "语义清单 " + MANIFEST_FILE + " 里没有版本 " + version + " 且同时含 " + wanted + " 的表；"
                        + "清单里登记过的版本=" + versions(entries) + "，"
                        + (sameVersion.isEmpty()
                                ? "这个版本一行都没有"
                                : "这个版本的表=" + files(sameVersion)));
    }

    private static List<String> files(List<Entry> entries) {
        return entries.stream().map(Entry::file).toList();
    }

    private static List<String> versions(List<Entry> entries) {
        Set<String> versions = new TreeSet<>();
        entries.forEach(entry -> versions.add(entry.version()));
        return List.copyOf(versions);
    }

    /** 选中的那一行 → 可查的表：先取到字节、再核 sha256、再核表头命名空间与清单一致。 */
    private static Table load(Entry entry) throws IOException {
        MappingTables.Resolution resolution = MappingTables.find(entry.file());
        if (!(resolution instanceof MappingTables.Resolution.Hit hit)) {
            throw new MappingTables.MissingTableException(
                    MappingTables.ABSENT_CODE,
                    "清单登记的 " + entry.file() + " 取不到：" + ((MappingTables.Resolution.Absent) resolution).detail());
        }
        String actual = MappingTables.sha256(hit.found().content());
        if (!actual.equalsIgnoreCase(entry.sha256())) {
            throw new MappingTables.RefusedException(
                    MappingTables.SHA_MISMATCH_CODE,
                    "表 " + entry.file() + " 的实际 sha256=" + actual + "，清单 " + MANIFEST_FILE
                            + " 写的是 " + entry.sha256() + "：清单与字节对不上时，任何按这张表算出来的名字都不可信");
        }
        HostNameMappings.NamespaceViews views =
                HostNameMappings.fromTinyV2AllPairs(hit.found().text(), hit.found().label());
        if (!views.namespaces().equals(entry.namespaces())) {
            throw new IllegalStateException("清单 " + MANIFEST_FILE + " 说 " + entry.file() + " 的命名空间是 "
                    + entry.namespaces() + "，表头实际是 " + views.namespaces()
                    + "：清单按表头选表，两者不符时选出来的那一张可能是另一对列");
        }
        return new Table(entry, views);
    }

    // ── 一张表 ──────────────────────────────────────────────────────────────────────────

    /** 选中的那张表：查询内部用的类名集合与成员索引按需建一次。 */
    private static final class Table {

        private final Entry entry;
        private final HostNameMappings.NamespaceViews views;
        private final Map<String, Set<String>> classesByNamespace = new LinkedHashMap<>();
        private final Map<String, List<String>> rootsByNamespace = new LinkedHashMap<>();
        private final Map<String, Map<String, List<MemberFact>>> membersByNamespaceOwner = new LinkedHashMap<>();

        private Table(Entry entry, HostNameMappings.NamespaceViews views) {
            this.entry = entry;
            this.views = views;
        }

        private TableFact fact() {
            return new TableFact(
                    entry.file(),
                    entry.sha256(),
                    views.namespaces(),
                    entry.from(),
                    entry.to(),
                    coverageRoots(entry.to()),
                    classesIn(entry.from()).size(),
                    memberCount(),
                    entry.source());
        }

        private void requireKnown(String namespace) {
            if (!views.knowsNamespace(namespace)) {
                throw new IllegalArgumentException("NAMESPACE_UNKNOWN: 表 " + entry.file() + " 的表头只有 "
                        + views.namespaces() + "，没有 " + namespace);
            }
        }

        private Set<String> classesIn(String namespace) {
            requireKnown(namespace);
            synchronized (classesByNamespace) {
                return classesByNamespace.computeIfAbsent(namespace, this::readClassNames);
            }
        }

        private Set<String> readClassNames(String namespace) {
            List<String> others = views.namespaces().stream().filter(other -> !other.equals(namespace)).toList();
            Set<String> names = new TreeSet<>();
            for (String other : others) {
                views.pair(namespace, other)
                        .ifPresent(pair -> names.addAll(pair.classTable().keySet()));
            }
            return Set.copyOf(names);
        }

        private List<String> coverageRoots(String namespace) {
            requireKnown(namespace);
            synchronized (rootsByNamespace) {
                return rootsByNamespace.computeIfAbsent(namespace, key -> {
                    Set<String> roots = new TreeSet<>();
                    classesIn(key).forEach(name -> roots.add(root(name)));
                    return List.copyOf(roots);
                });
            }
        }

        private boolean covers(String namespace, String prefix) {
            String wanted = prefix.endsWith("/") ? prefix : prefix + "/";
            return coverageRoots(namespace).stream()
                    .anyMatch(root -> root.isEmpty() || wanted.startsWith(root) || root.startsWith(wanted));
        }

        private List<MemberFact> membersIn(String namespace, String className) {
            requireKnown(namespace);
            Map<String, List<MemberFact>> byOwner;
            synchronized (membersByNamespaceOwner) {
                byOwner = membersByNamespaceOwner.computeIfAbsent(namespace, this::readMembers);
            }
            return byOwner.getOrDefault(className, List.of());
        }

        /** 一次索引：按 owner 归并成员。{@code pair()} 把同一份成员表同时喂给 methods 与 fields，所以按 (名字, 描述符) 去重。 */
        private Map<String, List<MemberFact>> readMembers(String namespace) {
            List<String> others = views.namespaces().stream().filter(other -> !other.equals(namespace)).toList();
            Map<String, Map<String, MemberFact>> merged = new LinkedHashMap<>();
            for (String other : others) {
                views.pair(namespace, other).ifPresent(pair -> {
                    for (HostNameMappings.MemberEntry member : pair.memberEntries()) {
                        merged.computeIfAbsent(member.owner(), owner -> new LinkedHashMap<>())
                                .putIfAbsent(member.name() + "|" + member.descriptor(), new MemberFact(
                                        member.name(),
                                        member.descriptor(),
                                        kindOf(member.descriptor())));
                    }
                });
            }
            Map<String, List<MemberFact>> byOwner = new LinkedHashMap<>();
            merged.forEach((owner, members) -> byOwner.put(
                    owner,
                    members.values().stream()
                            .sorted(Comparator.comparing(MemberFact::name).thenComparing(MemberFact::descriptor))
                            .toList()));
            return byOwner;
        }

        private int memberCount() {
            Map<String, List<MemberFact>> all = readMembers(entry.from());
            int total = 0;
            for (List<MemberFact> members : all.values()) {
                total += members.size();
            }
            return total;
        }
    }

    /** 描述符形态就是 tiny 的 {@code m}/{@code f} 判别：方法带括号，字段是一个类型描述符。 */
    private static HostNameMappings.MemberKind kindOf(String descriptor) {
        return descriptor.startsWith("(") ? HostNameMappings.MemberKind.METHOD : HostNameMappings.MemberKind.FIELD;
    }

    /** 包根：两段为限（够把 {@code net/minecraft/} 与 {@code net/fabricmc/} 分开），无包名记 {@code ""}。 */
    private static String root(String internalName) {
        String[] parts = internalName.split("/");
        if (parts.length <= 1) {
            return "";
        }
        return parts.length == 2 ? parts[0] + "/" : parts[0] + "/" + parts[1] + "/";
    }
}
