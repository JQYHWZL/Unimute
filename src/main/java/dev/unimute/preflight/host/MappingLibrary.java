package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
public final class MappingLibrary implements MappingQueries {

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
        return switch (find(version, namespaces)) {
            case Resolution.Hit hit -> hit.library();
            case Resolution.Absent absent -> throw new MappingTables.MissingTableException(
                    absent.code(), absent.detail());
        };
    }

    /**
     * 「打开」的两态：命中，或缺席（带码 + 证据）。
     *
     * <p>缺席为什么是值而不是异常：它是**这次没有表**这个事实，不是程序出错。消费方（SRG 合成链、类级投影）
     * 对它的结局是「如实记一笔、然后按没有投影继续走」，而 try/catch 会把这个结局伪装成「异常被吞」——
     * 本仓的静态检查（SC002/SC004）正是靠这一点抓「静默降级」，所以这里把两态做成类型。
     * **字节与清单对不上**不走这条路：那是加载器缺陷，照样抛（{@code RefusedException}）。
     */
    public sealed interface Resolution {

        record Hit(MappingLibrary library) implements Resolution {}

        record Absent(String code, String detail) implements Resolution {}
    }

    /**
     * 一张**由调用方交进来的**表是什么来历：我们声明过的那一份 / 外部表 / 名字对得上但字节被换过 / 根本不在。
     *
     * <p>为什么要有它：命令行入口（{@code --mappings}）收的是**玩家自己的表**（Fabric 安装目录里的
     * {@code mappings.tiny}），它的字节永远不会等于我们随仓的那份。拿它去对档案 sha 等于把「玩家用自己表」
     * 判成错误——那是误杀；但也不能让它静默进来，否则「给错表不报错」那条裂缝又开了。
     *
     * <p>所以按<b>内容寻址</b>分四档，每档各自是一个值：
     *
     * <ul>
     *   <li>{@link Supplied.Declared}：sha256 与清单里某一条相同——**就是**我们声明的那份（哪怕文件被改过名）；</li>
     *   <li>{@link Supplied.Replaced}：文件名与清单某一-条相同、字节不同——有人换过或改坏了它，不许当声明表用；</li>
     *   <li>{@link Supplied.External}：清单里没有它的字节——外部表，**不核过不等于「没有」**，也不等于「已核」；</li>
     *   <li>{@link Supplied.Missing}：文件不在。</li>
     * </ul>
     *
     * <p>清单本身取不到时不猜：一律 {@link Supplied.External}（无从声称它是我们的）。
     */
    public static Supplied classify(Path table) throws IOException {
        if (!Files.isRegularFile(table)) {
            return new Supplied.Missing();
        }
        String actual = MappingTables.sha256(Files.readAllBytes(table));
        java.util.Optional<List<Entry>> entries = manifestOrEmpty();
        // 版本目录里的表由**同目录的清单**声明（`libs/version-tables/maps-<version>/manifest.json`）：
        // 只查主清单会把它们一律判成「外部表」，于是同一个文件经 `--table` 与经 `--version` 两条入口
        // 得到两种描述——两个数并存时，谁都能挑一个对外说。
        java.util.Optional<List<Entry>> local = siblingManifest(table);
        if (local.isPresent()) {
            entries = java.util.Optional.of(local.get());
        }
        if (entries.isEmpty()) {
            return new Supplied.External(actual);
        }
        for (Entry entry : entries.get()) {
            if (entry.sha256().equalsIgnoreCase(actual)) {
                return new Supplied.Declared(entry.file(), entry.sha256(), entry.namespaces());
            }
        }
        String name = table.getFileName().toString();
        for (Entry entry : entries.get()) {
            if (entry.file().equals(name)) {
                return new Supplied.Replaced(entry.file(), entry.sha256(), actual);
            }
        }
        return new Supplied.External(actual);
    }

    /** 表所在目录里的清单（版本目录形态）；没有就是空。 */
    private static java.util.Optional<List<Entry>> siblingManifest(Path table) throws IOException {
        Path directory = table.toAbsolutePath().getParent();
        Path manifest = directory == null ? null : directory.resolve(MANIFEST_FILE);
        if (manifest == null || !java.nio.file.Files.isRegularFile(manifest)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(parse(
                java.nio.file.Files.readString(manifest, java.nio.charset.StandardCharsets.UTF_8),
                manifest.toString()));
    }

    /** {@link #classify} 的四档；每一档的后续动作不同，所以是类型不是布尔。 */
    public sealed interface Supplied {

        /** 内容就是清单里声明的那一份。 */
        record Declared(String file, String sha256, List<String> namespaces) implements Supplied {

            public Declared {
                namespaces = List.copyOf(namespaces);
            }
        }

        /** 外部传入的表：清单里没有它的字节。 */
        record External(String sha256) implements Supplied {}

        /** 名字对得上、字节对不上：它声称是我们那份，却不是。 */
        record Replaced(String file, String declaredSha256, String actualSha256) implements Supplied {}

        /** 文件不在。 */
        record Missing() implements Supplied {}
    }

    /** 按版本打开的两态版本；缺席返回 {@link Resolution.Absent}，不抛。 */
    public static Resolution find(String version, String... namespaces) throws IOException {
        java.util.Optional<List<Entry>> entries = manifestOrEmpty();
        if (entries.isEmpty()) {
            // 主清单读不到时先问版本目录：1.20.1 之外的表与清单都在 `libs/version-tables/maps-<version>/` 下，
            // 只在主清单里找会让新版本整批落「表不存在」。
            java.util.Optional<MappingLibrary> versionLocal = loadVersionLocal(version, List.of(namespaces));
            if (versionLocal.isPresent()) {
                return new Resolution.Hit(versionLocal.get());
            }
            return new Resolution.Absent(MappingTables.ABSENT_CODE, MANIFEST_MISSING);
        }
        java.util.Optional<Chosen> selected = lookup(entries.get(), version, List.of(namespaces));
        if (selected.isEmpty()) {
            // 按版本分目录的清单（`libs/version-tables/<版本>/maps/manifest.json`）：1.20.1 之外的表
            // 不在 `libs/maps` 那一层（那一层有「顶层只允许一张 official-mojmap-intermediary-*.tiny」的
            // 冻结不变量），所以版本键也要在版本目录里找一次，否则新版本的 AT 会整批落「表不存在」。
            java.util.Optional<MappingLibrary> versionLocal = loadVersionLocal(version, List.of(namespaces));
            if (versionLocal.isPresent()) {
                return new Resolution.Hit(versionLocal.get());
            }
            return new Resolution.Absent(MappingTables.ABSENT_CODE,
                    absenceDetail(entries.get(), version, List.of(namespaces)));
        }
        Chosen chosen = selected.get();
        if (!chosen.entry().file().equals(chosen.preferred().file())) {
            String notice = "mapping-library table=fallback requested=" + chosen.preferred().file()
                    + " used=" + chosen.entry().file()
                    + " reason=declared-but-not-shipped —— 清单首选那份没随这个发行物打进去，"
                    + "退到同版本里另一张含同一组命名空间的表";
            System.out.println(notice);
            FALLBACKS.add(notice);
        }
        return new Resolution.Hit(new MappingLibrary(version, load(chosen.entry())));
    }

    /**
     * 不给版本号的入口：**清单里只有一个版本声明了这组命名空间**时才用，其它情况一律拒绝。
     *
     * <p>为什么需要它：{@code convert} 那一栏的消费方（SRG 两表合成链、官方名→intermediary 类级投影）
     * 在调用点拿不到目标版本——它们按制品逐个跑，版本是装配层的事。此前它们靠「文件名前缀唯一」来选表，
     * 那正是这条改造要消掉的「按名字猜」。这里把猜测换成一条判据：**清单里只有一版这么声明，才认那一版**；
     * 多版声明就列出来拒绝，因为「挑一版」在数据层是没有依据的。
     */
    static MappingLibrary openDeclared(String... namespaces) throws IOException {
        return switch (findDeclared(namespaces)) {
            case Resolution.Hit hit -> hit.library();
            case Resolution.Absent absent -> throw new MappingTables.MissingTableException(
                    absent.code(), absent.detail());
        };
    }

    /** 按「清单里唯一声明了这组命名空间的那一版」打开的两态版本；缺席返回 {@link Resolution.Absent}，不抛。 */
    public static Resolution findDeclared(String... namespaces) throws IOException {
        java.util.Optional<List<Entry>> maybeEntries = manifestOrEmpty();
        if (maybeEntries.isEmpty()) {
            return new Resolution.Absent(MappingTables.ABSENT_CODE, MANIFEST_MISSING);
        }
        List<Entry> entries = maybeEntries.get();
        Set<String> wanted = new LinkedHashSet<>(List.of(namespaces));
        Set<String> versions = new TreeSet<>();
        for (Entry entry : entries) {
            if (entry.namespaces().containsAll(wanted)) {
                versions.add(entry.version());
            }
        }
        if (versions.size() != 1) {
            return new Resolution.Absent(
                    MappingTables.ABSENT_CODE,
                    versions.isEmpty()
                            ? "语义清单 " + MANIFEST_FILE + " 里没有任何一张表同时含 " + wanted
                                    + "；清单登记过的版本=" + versions(entries)
                            : "语义清单 " + MANIFEST_FILE + " 里 " + versions + " 这几个版本都声明了 " + wanted
                                    + "：不给版本号就无法定哪一版");
        }
        return find(versions.iterator().next(), namespaces);
    }

    private static String absenceDetail(List<Entry> entries, String version, List<String> namespaces) {
        return "语义清单 " + MANIFEST_FILE + " 里没有版本 " + version + " 且同时含 " + namespaces + " 的表；"
                + "清单登记过的版本=" + versions(entries) + "，这个版本的表=" + files(
                        entries.stream().filter(entry -> entry.version().equals(version)).toList());
    }

    /**
     * 语义清单：找不到是**一个值**（空），读到了但读不懂/不合格式才是异常。
     *
     * <p>这一格必须与「表缺席」同一个结局：没有清单时同样无从选表，消费方该拿到的是
     * {@link Resolution.Absent}（带码），而不是一个异常——异常会被下游当成「我们崩了」，
     * 而定性应当是「这次没有可用的表」。
     */
    private static java.util.Optional<List<Entry>> manifestOrEmpty() throws IOException {
        return MappingTables.findNamed(MANIFEST_FILE)
                .map(found -> parse(found.text(), found.label()));
    }

    private static List<Entry> manifestEntries() throws IOException {
        return manifestOrEmpty().orElseThrow(() -> new MappingTables.MissingTableException(
                MappingTables.ABSENT_CODE, MANIFEST_MISSING));
    }

    private static final String MANIFEST_MISSING =
            "libs/maps/" + MANIFEST_FILE + " 读不到：没有语义清单就无从知道「哪个版本用哪张表」，"
                    + "而按文件名猜正是这条改造要消掉的做法";

    /** 这个库服务的目标 Minecraft 版本。 */
    public String version() {
        return version;
    }

    /** 本库的后端；第一阶段恒为 {@value #BACKEND}。 */
    @Override
    public String backend() {
        return BACKEND;
    }

    /** 这个后端认得哪些命名空间：直接取表头（表自己说，不由调用方喂）。 */
    @Override
    public List<String> namespaces() {
        return table.views.namespaces();
    }

    /** 某个命名空间里认得哪些类名（后端自检与覆盖统计用）。 */
    @Override
    public Set<String> classNames(String namespace) {
        return table.classesIn(namespace);
    }

    /** 选中那张表的语义 + 事实（清单里写的与表里数的）。 */
    public TableFact table() {
        return table.fact();
    }

    /**
     * 选中那张表的**解析视图**（tiny 后端的唯一解析实现：{@code fromTinyV2AllPairs}）。
     *
     * <p>给「要把两张表联结起来」的消费方（SRG 的两表合成链）用：它需要按源命名空间取成员行，
     * 而四个查询是「按类问」的，表达不了一次跨两表的联结。给视图而不是给原文，是为了不让消费方
     * 再写一份 tiny 解析——这一栏本来就有六份，改造的目的就是减，不是加。
     */
    public HostNameMappings.NamespaceViews views() {
        return table.views;
    }

    /**
     * 某个类在某个命名空间里的写法；表里没有就是空。
     *
     * <p>入参点分与斜杠都收，返回**斜杠形态**（与 tiny 表内容、与 JVM 内部名同一个约定）；
     * 点分形态由调用方自己转，转换只该有一处。
     */
    @Override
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
    @Override
    public Optional<String> project(String from, String to, String className) {
        String internal = canonical(className);
        table.requireKnown(from);
        table.requireKnown(to);
        return table.views.projectClass(from, to, internal);
    }

    /**
     * 成员名从一个命名空间投到另一个：**名字 + 描述符缺一不可**。
     *
     * <p>只按名字或只按描述符定位成员会命中同描述符的另一条（私有助手、lambda 体与公开实现同签名是常态），
     * 而落点错一处的症状是「注入成功、打在没人走的方法里」——所以这条查询的入参是四件套，
     * 少一件就没有答案，不是「宽松一点也行」。
     *
     * <p>实现只有一份：{@code NamespaceViews.projectMethod}（{@code preflight/host} 那一栏的成员级唯一实现）。
     * 类名与描述符都接受点分或斜杠形态，返回的是**目标命名空间的斜杠形态**。
     */
    public Optional<String> project(
            String from, String to, String owner, String memberName, String descriptor) {
        table.requireKnown(from);
        table.requireKnown(to);
        return table.views.projectMethod(from, to, canonical(owner), memberName, descriptor);
    }

    /**
     * 不带 owner 的成员查询：按 (名字, 描述符) 在全表里找，**唯一才回答**。
     *
     * <p>给「手上只有 SRG 名与描述符、没有声明类」的消费方（shim 生成器、refmap 裸名）用。
     * 三条结局各自是值：唯一命中 / 确实没有 / 多条不猜——折成一个空值会让「同名多条」被读成「不存在」，
     * 而这两件事的后续动作相反。
     */
    public BareMember lookupBare(String from, String to, String memberName, String descriptor) {
        table.requireKnown(from);
        table.requireKnown(to);
        List<String> candidates = table.bareCandidates(from, to, memberName, descriptor);
        if (candidates.isEmpty()) {
            return new BareMember.Absent(memberName, descriptor);
        }
        return candidates.size() == 1
                ? new BareMember.Unique(candidates.get(0))
                : new BareMember.Ambiguous(List.copyOf(candidates));
    }

    /** 无 owner 成员查询的三态。没有第四态（没有「部分命中」这种东西）。 */
    public sealed interface BareMember {

        /** 全表只有一条对得上。 */
        record Unique(String target) implements BareMember {}

        /** 表里没有这一条（覆盖判据见 {@link #coverage}：UNCOVERED 时这个否定不构成证据）。 */
        record Absent(String name, String descriptor) implements BareMember {}

        /** 同名 + 同描述符多条：不猜，原样交回调用方。 */
        record Ambiguous(List<String> candidates) implements BareMember {

            public Ambiguous {
                candidates = List.copyOf(candidates);
            }
        }
    }

    /**
     * 某个类在某个命名空间里登记过的成员；表里没有这个类就是空表。
     *
     * <p>名字与描述符都是该命名空间的写法，种类由描述符形态判定（{@code (} 开头是方法）——
     * tiny 的 {@code m}/{@code f} 行本来就是靠这个分的，而按 {@code pair()} 装出来的表两种成员共用一份 map。
     */
    @Override
    public List<MemberFact> members(String namespace, String className) {
        return table.membersIn(namespace, canonical(className));
    }

    /**
     * 这个前缀在不在表的覆盖范围里。
     *
     * <p>{@link Coverage#UNCOVERED} 的意思只有一个：**我们没看过那个包**，所以从这张表里查不到东西不构成
     * 「它不存在」的证据。这正是 {@code ViewCoverage} 三档里的第三档，不许折进「不存在」。
     */
    @Override
    public Coverage coverage(String namespace, String prefix) {
        return table.coverage(namespace, canonical(prefix));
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

    /**
     * 覆盖判定的**证据**：不只一个布尔。
     *
     * <p>为什么必须有这几个数：{@code COVERED} 会被读成「全 jar 都看过了」，而实际只比了这一块。
     * 于是裁定「不存在」时，读的人分不清「真的没有」与「我们只看了这个前缀」。把裁剩多少写出来，
     * 那句话才有凭据——判据不能只有一个布尔，这是本仓记过很多次的那条。
     *
     * @param namespace    调用方问的那一侧
     * @param prefix       规范化后的入参（{@code /} 分隔）
     * @param root         实锤命中的包根；未覆盖时为空串
     * @param area         两态，没有第三态「部分覆盖」——那等于替调用方猜这一格的否定有多硬
     * @param classesBySide 本表**每个**命名空间落在 {@code root} 下的类数（左/右两侧各一个数）
     * @param paired        其中两侧都有对照行的条数（{@code root} 之外的不算）
     */
    public record Coverage(
            String namespace,
            String prefix,
            String root,
            Area area,
            java.util.Map<String, Integer> classesBySide,
            int paired) {

        public Coverage {
            classesBySide = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(classesBySide));
        }

        /** 一行自述：{@code coverage=COVERED prefix=net/minecraft/ root=net/minecraft/ classes={mojmap=7095, intermediary=7405} paired=7423}。 */
        public String describe() {
            return "coverage=" + area + " prefix=" + (prefix.isEmpty() ? "(root)" : prefix)
                    + " root=" + (root.isEmpty() ? "(none)" : root)
                    + " classes=" + classesBySide + " paired=" + paired;
        }
    }

    /** 覆盖两态。 */
    public enum Area {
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

    /**
     * 本次启动发生过的「清单首选那份没随包」记录（去重升序）。**启动摘要**读它，不只日志读——
     * 玩家有权知道「这次用的是哪张表」，否则「表对不对」只能靠翻日志。
     */
    private static final List<String> FALLBACKS = java.util.Collections.synchronizedList(new ArrayList<>());

    /** 启动摘要用：本次启动的退表记录（去重、升序）。 */
    public static List<String> fallbackNotices() {
        synchronized (FALLBACKS) {
            return List.copyOf(new TreeSet<>(FALLBACKS));
        }
    }

    /** 测试复位：这是进程内状态，两向用例必须各自从干净状态起跑（同 {@code MappingTables.resetForTest}）。 */
    static void resetNoticesForTest() {
        FALLBACKS.clear();
    }

    /** 选中的那一条，以及**按清单首选**的那一条（两者不同 = 首选那份没随仓，已退到另一张）。 */
    private record Chosen(Entry entry, Entry preferred) {}

    /**
     * 选择规则见 {@link #open}；「不猜」在这里落地。多个同样好的候选仍然抛（那是我们的数据自相矛盾）。
     *
     * <p>首选算出来之后还要问一句**这一份在不在这里**（{@link MappingTables#hasNamed}）：清单是语义，
     * 发行物按策略只打一部分表。首选那份没打进去时退到同版本里另一张**真的在**、且含同一组命名空间的表，
     * 并把这件事印出来；一张都不在就把首选原样交回，让 {@code load} 点着它的名字报缺席。
     */
    private static java.util.Optional<Chosen> lookup(
            List<Entry> entries, String version, List<String> namespaces) throws IOException {
        Set<String> wanted = new LinkedHashSet<>(namespaces);
        List<Entry> sameVersion = entries.stream().filter(entry -> entry.version().equals(version)).toList();
        List<Entry> exact = sameVersion.stream()
                .filter(entry -> new LinkedHashSet<>(entry.namespaces()).equals(wanted))
                .toList();
        if (exact.size() == 1) {
            return settle(exact.get(0), sameVersion, wanted);
        }
        if (exact.size() > 1) {
            throw new IllegalStateException("语义清单里有两行命名空间完全相同（" + files(exact)
                    + "）：同一版本同一组命名空间只该有一张表");
        }
        List<Entry> containing = sameVersion.stream()
                .filter(entry -> entry.namespaces().containsAll(wanted))
                .toList();
        if (containing.size() == 1) {
            return settle(containing.get(0), sameVersion, wanted);
        }
        if (!containing.isEmpty()) {
            throw new IllegalStateException("语义清单里有多张表都含 " + wanted + "（" + files(containing)
                    + "）：不猜哪一张，请把命名空间写全到刚好一对");
        }
        return java.util.Optional.empty();
    }

    /** 首选那份在不在这里；不在就退到同版本里另一张**真的在**且含同一组命名空间的表。 */
    private static java.util.Optional<Chosen> settle(
            Entry preferred, List<Entry> sameVersion, Set<String> wanted) throws IOException {
        if (MappingTables.hasNamed(preferred.file())) {
            return java.util.Optional.of(new Chosen(preferred, preferred));
        }
        for (Entry candidate : sameVersion) {
            if (candidate.file().equals(preferred.file()) || !candidate.namespaces().containsAll(wanted)) {
                continue;
            }
            if (MappingTables.hasNamed(candidate.file())) {
                return java.util.Optional.of(new Chosen(candidate, preferred));
            }
        }
        return java.util.Optional.of(new Chosen(preferred, preferred));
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
    /** 版本目录清单的位置：`libs/version-tables/<版本>/maps/manifest.json`。 */
    private static final String VERSION_MANIFEST_DIR = "libs/version-tables/";

    /**
     * 版本目录的**根**：与 {@link MappingTables} 那套位置开关同一个来源（{@code -Dunimute.repoRoot}，
     * 缺省即工作目录），不另起一份。
     *
     * <p>为什么必须同源：这里原先直接写死相对路径，于是 {@code -Dunimute.repoRoot} 对**这一条**读取无效——
     * 测试把根指到临时目录之后，这一条仍会去读真实仓库里的 `libs/version-tables/<版本>/maps/manifest.json`，
     * 拿到一张它根本不该看见的表。症状是「清单里没有这一版」的用例反而命中了一张真表
     * （`MappingLibraryTest#anUndeclaredVersionIsRefusedWithWhatTheManifestActuallyHas` 就是这么红的），
     * 而产品侧同样分不清「这一版没有表」与「读的是另一个根」。
     */
    /**
     * 版本分目录表的根：**与 {@link MappingTables} 同一个根**。
     *
     * <p>为什么必须同源：{@code -D}{@link MappingTables#REPO_ROOT_PROPERTY} 是「这次把仓库当成哪里」的唯一开关，
     * {@code MappingTables} 认它、这里原先不认，于是同一份夹具里「主清单指向临时目录、版本目录指向真实仓库」——
     * 一次查询两个来源，结果既不可复现也不算隔离（实测：未声明的版本仍会命中真实仓库里那张表，于是「没有档案
     * 的表必须拒绝」这条判据在夹具里永远不触发）。
     */
    private static Path versionTablesRoot() {
        String configured = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        Path root = configured != null && !configured.isBlank()
                ? Path.of(configured)
                : dev.unimute.paths.RepositoryRoot.find("contracts/clauses.json")
                        .map(dev.unimute.paths.RepositoryRoot.Found::root)
                        .orElseGet(() -> Path.of(".").toAbsolutePath());
        return root.resolve(VERSION_MANIFEST_DIR);
    }

    /**
     * 在**版本目录**里按版本 + 命名空间找表；找不到返回空（由调用方按「表不存在」拒绝，不静默退回 identity）。
     *
     * <p>码分两种结局：目录/清单不在 → {@link MappingTables#ABSENT_CODE}（我们没做这一版）；
     * 清单在、但里面没有同时含这组命名空间的表 → 同一码但 detail 说清「表在、不覆盖」，
     * 因为那时退回 identity 会让整批 SRG 成员看似「解析成功」其实是原样透传。
     */
    private static java.util.Optional<MappingLibrary> loadVersionLocal(String version, List<String> namespaces)
            throws IOException {
        // 叠层顺序固定 `shared → 分区`：共用清单放 `shared/maps/`，分区只放差异。
        // 每次读取都打一行自证（used 与 missing 同时出现），否则「这一版没有表」与
        // 「这一版用的是 shared 那张」在报表上长得一样，而修法相反。
        Path root = versionTablesRoot();
        // 层清单只有一处实现（VersionTableLayers）：`shared` 先、版本目录覆盖；版本目录不存在就只读 shared。
        java.util.List<Path> layers = VersionTableLayers.versionLayerDirectories(root, version, "maps");
        java.util.List<Path> manifests = new java.util.ArrayList<>();
        for (Path layer : layers) {
            manifests.add(layer.resolve(MANIFEST_FILE));
        }
        List<String> labels = new ArrayList<>();
        labels.add("shared/maps");
        if (layers.size() > 1) {
            labels.add(version + "/maps");
        }
        Path manifest = null;
        List<String> usedLayers = new ArrayList<>();
        List<String> missingLayers = new ArrayList<>();
        for (int index = 0; index < manifests.size(); index++) {
            if (java.nio.file.Files.isRegularFile(manifests.get(index))) {
                manifest = manifests.get(index);
                usedLayers.add(labels.get(index));
            } else {
                missingLayers.add(labels.get(index));
            }
        }
        System.out.println("TABLE_LAYERS version=" + version + " category=maps"
                + " used=" + String.join(",", usedLayers)
                + " missing=" + String.join(",", missingLayers));
        if (manifest == null) {
            return java.util.Optional.empty();
        }
        List<Entry> entries = parse(java.nio.file.Files.readString(manifest, java.nio.charset.StandardCharsets.UTF_8),
                manifest.toString());
        java.util.Optional<Chosen> chosen = lookup(entries, version, namespaces);
        if (chosen.isEmpty()) {
            throw new MappingTables.MissingTableException(MappingTables.ABSENT_CODE,
                    "版本目录清单 " + manifest + " 里没有同时含 " + namespaces + " 且 version=" + version
                            + " 的表（它声明了 " + versions(entries) + "）：这一版有表、但不覆盖这组命名空间，"
                            + "退回 identity 会让整批成员看似解析成功而其实是原样透传");
        }
        Entry entry = chosen.get().entry();
        Path file = manifest.getParent().resolve(entry.file());
        return java.util.Optional.of(new MappingLibrary(version, loadAt(entry, file)));
    }

    /** 与 {@link #load(Entry)} 同一套核对（sha256 + 表头命名空间），只是字节从给定路径读而不是从库目录找。 */
    private static Table loadAt(Entry entry, Path file) throws IOException {
        if (!java.nio.file.Files.isRegularFile(file)) {
            throw new MappingTables.MissingTableException(MappingTables.ABSENT_CODE,
                    "版本目录清单登记的 " + entry.file() + " 取不到：" + file);
        }
        byte[] content = java.nio.file.Files.readAllBytes(file);
        String actual = MappingTables.sha256(content);
        if (!actual.equalsIgnoreCase(entry.sha256())) {
            throw new MappingTables.RefusedException(MappingTables.SHA_MISMATCH_CODE,
                    "表 " + entry.file() + " 的实际 sha256=" + actual + "，清单写的是 " + entry.sha256()
                            + "：清单与字节对不上时，按它算出来的名字都不可信");
        }
        HostNameMappings.NamespaceViews views = HostNameMappings.fromTinyV2AllPairs(
                new String(content, java.nio.charset.StandardCharsets.UTF_8), file.toString());
        if (!views.namespaces().equals(entry.namespaces())) {
            throw new IllegalStateException("清单说 " + entry.file() + " 的命名空间是 " + entry.namespaces()
                    + "，表头实际是 " + views.namespaces() + "：按表头选表，两者不符时选出来的可能是另一对列");
        }
        return new Table(entry, views);
    }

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
        private final Map<String, List<HostNameMappings.MemberEntry>> rowsByPair = new java.util.concurrent.ConcurrentHashMap<>();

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

        /**
         * 覆盖判定的证据组装：先定命中的包根，再按**这个根**数两侧各有多少类、其中多少真的成对。
         *
         * <p>计数只按命中的根裁（不是整张表）：这正是「先裁再比」——不裁的集合差会把第三方库算成新增。
         */
        Coverage coverage(String namespace, String prefix) {
            String wanted = prefix.endsWith("/") ? prefix : prefix + "/";
            java.util.Optional<String> matched = coverageRoots(namespace).stream()
                    .filter(root -> root.isEmpty() || wanted.startsWith(root) || root.startsWith(wanted))
                    .findFirst();
            if (matched.isEmpty()) {
                return new Coverage(namespace, prefix, "", Area.UNCOVERED, java.util.Map.of(), 0);
            }
            String root = matched.get();
            java.util.Map<String, Integer> bySide = new java.util.LinkedHashMap<>();
            for (String side : views.namespaces()) {
                int count = 0;
                for (String name : classesIn(side)) {
                    if (under(root, name)) {
                        count++;
                    }
                }
                bySide.put(side, count);
            }
            int paired = 0;
            for (String name : pairOf(entry.from(), entry.to()).classTable().keySet()) {
                if (under(root, name)) {
                    paired++;
                }
            }
            return new Coverage(namespace, prefix, root, Area.COVERED, bySide, paired);
        }

        private HostNameMappings pairOf(String from, String to) {
            return views.pair(from, to).orElseThrow(() -> new IllegalStateException(
                    "表 " + entry.file() + " 没有 " + from + "→" + to + " 这一对（表头只有 " + views.namespaces() + "）"));
        }

        /** 空根 = 该侧没有包结构（混淆名），此时整张表都算在这个前缀下。 */
        private static boolean under(String root, String name) {
            return root.isEmpty() || name.startsWith(root);
        }

        private List<MemberFact> membersIn(String namespace, String className) {
            requireKnown(namespace);
            Map<String, List<MemberFact>> byOwner;
            synchronized (membersByNamespaceOwner) {
                byOwner = membersByNamespaceOwner.computeIfAbsent(namespace, this::readMembers);
            }
            return byOwner.getOrDefault(className, List.of());
        }

        /** 全表按 (名字, 描述符) 找目标名；走的是 {@code pair()} 的成员对照，不另建索引。 */
        private List<String> bareCandidates(String from, String to, String memberName, String descriptor) {
            List<String> found = new ArrayList<>();
            for (HostNameMappings.MemberEntry row : rowsOfPair(from, to)) {
                if (row.name().equals(memberName) && row.descriptor().equals(descriptor)) {
                    found.add(row.mappedName());
                }
            }
            found.sort(java.util.Comparator.naturalOrder());
            return List.copyOf(new java.util.LinkedHashSet<>(found));
        }

        /**
         * 一对命名空间的成员行，按 (owner, 名字, 描述符) 去重：{@code pair()} 把同一份成员表同时喂给
         * methods 与 fields，同一行会出现两次——描述符形态就是这两类成员的区别。
         */
        private List<HostNameMappings.MemberEntry> rowsOfPair(String from, String to) {
            return rowsByPair.computeIfAbsent(from + '\u0000' + to, key -> {
                Map<String, HostNameMappings.MemberEntry> distinct = new java.util.LinkedHashMap<>();
                for (HostNameMappings.MemberEntry row : pairOf(from, to).memberEntries()) {
                    distinct.putIfAbsent(row.owner() + ' ' + row.name() + ' ' + row.descriptor(), row);
                }
                return List.copyOf(distinct.values());
            });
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
