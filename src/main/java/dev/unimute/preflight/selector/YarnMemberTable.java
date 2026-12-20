package dev.unimute.preflight.selector;

import dev.unimute.preflight.host.MappingTables;
import java.io.IOException;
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
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * yarn ↔ intermediary 的**可枚举对照表**（类级 + 成员级），由 Fabric 官方 yarn 发布物的 tiny v2 表原样读入。
 *
 * <h2>数据来源与版本（可复算、可引用）</h2>
 *
 * <p>本类只认 yarn 官方发布物 {@code net.fabricmc:yarn:1.20.1+build.10:v2} 里的
 * {@code mappings/mappings.tiny}。那份 jar 的 sha256 是
 * {@code 5444b470f35b892862908bb27314c0b5b325369fd60896d8d809e635d5371bea}，表内 tiny 的 sha256 随文件一起
 * 记在 {@code libs/maps/yarn-intermediary-<sha8>.properties} 里。仓库里那份表由
 * {@code pub} 提取脚本原样落盘（零派生），文件名末尾 8 位就是内容 sha256 的前 8 位，
 * {@code verifyMapSnapshots} 同一套自证口径可以直接核它。
 *
 * <p><b>硬规矩：不许从 mojmap 反推 yarn 名。</b>两套命名体系是两份独立的人工命名，反推只会造出第三种名字。
 * 这份表只从 yarn 自己的 tiny 来，方向由表头写死：{@code tiny 2 0 intermediary named}。
 *
 * <h2>为什么读的是 tiny 而不是别人生成的 tsv</h2>
 *
 * <p>tiny v2 的成员行同时带着 intermediary 名与 yarn 名，一张表就够答两件事（类级与成员级），
 * 而且它是上游字节，任何中间格式都要多一次派生、多一次「派生错了」的机会。仓库里既有的
 * {@code YarnMemberAliasTableMain} 就是这张表的导出器：它经由本类的 {@link #parse} / {@link #exportRows()}
 * 写出发行包读的四列 tsv（**一个实现、一种格式**，不再有第二份 tiny 解析）。
 *
 * <h2>能力边界（写出来而不是省略）</h2>
 *
 * <ul>
 *   <li>只建 {@code interchange ↔ named} 两列；tiny 里第三个命名空间（如果有）不读，也不猜；</li>
 *   <li>成员键是「宿主（intermediary）owner + yarn 成员名 + intermediary 描述符」：
 *       描述符只有一份（tiny v2 的成员行只带 ns0 那一套），而 ns0 必须是 {@code intermediary}——
 *       别的顺序直接拒绝，不静默换列；</li>
 *   <li>同名多描述符时按描述符定位；没给描述符时返回全部候选，**不替调用方挑一条**。</li>
 * </ul>
 *
 * <p>表缺席是合法状态（开发树没带、发行物按策略没打）：{@link #shared()} 返回空，调用方按「这一处我不翻」
 * 继续，绝不把「没有表」写成「成员不存在」。
 */
public final class YarnMemberTable {

    /** 显式指定 yarn 表（tiny v2 文件或含 {@code mappings/mappings.tiny} 的 jar）。 */
    public static final String PROPERTY = "unimute.yarnMappings";

    /** 表头里两个命名空间的名字：判据只认这两个词，不认别名。 */
    public static final String INTERMEDIARY = "intermediary";

    public static final String NAMED = "named";

    private static final String TINY_HEADER = "tiny";

    private static final String TINY_VERSION = "2";

    /**
     * 一条成员对照。
     *
     * @param intermediaryName 宿主命名空间里的成员名（{@code method_14161} / {@code field_12955}）
     * @param descriptor       描述符，命名空间是 **intermediary**（tiny v2 只给这一份）
     */
    public record Member(String intermediaryName, String descriptor) {

        public Member {
            if (intermediaryName == null || intermediaryName.isBlank()) {
                throw new IllegalArgumentException("yarn 成员对照的宿主名不得为空");
            }
            if (descriptor == null || descriptor.isBlank()) {
                throw new IllegalArgumentException("yarn 成员对照的描述符不得为空");
            }
        }

        /** 宿主侧成员键：{@code name+descriptor}（方法）或 {@code name:descriptor}（字段），与索引同一写法。 */
        public String member() {
            return descriptor.startsWith("(") ? intermediaryName + descriptor : intermediaryName + ":" + descriptor;
        }
    }

    /**
     * 这张表的自述：从哪来、几行、多少条跳过、内容指纹是多少。
     *
     * <p>{@code unnamedMembers} 是 tiny 里「yarn 没给名字」的成员行数。它们不是缺口，但**必须计数**：
     * 少算了却不报数，读的人分不清「这张表里没有这一条」与「生成时被静默丢掉」。
     */
    public record Provenance(String label, String namespaces, int classRows, int memberRows, int unnamedMembers,
            int commentRows, String sha256) {

        public String line() {
            return "yarn-table label=" + label
                    + " namespaces=" + namespaces
                    + " classes=" + classRows
                    + " members=" + memberRows
                    + " unnamed=" + unnamedMembers
                    + " comments=" + commentRows
                    + " sha256=" + sha256;
        }
    }

    private final Map<String, String> namedToIntermediary;
    private final Map<String, String> intermediaryToNamed;
    private final Map<String, List<Member>> byDescriptor;
    private final Map<String, List<Member>> byName;
    private final Provenance provenance;

    private YarnMemberTable(
            Map<String, String> namedToIntermediary,
            Map<String, String> intermediaryToNamed,
            Map<String, List<Member>> byDescriptor,
            Map<String, List<Member>> byName,
            Provenance provenance) {
        this.namedToIntermediary = Map.copyOf(namedToIntermediary);
        this.intermediaryToNamed = Map.copyOf(intermediaryToNamed);
        this.byDescriptor = Map.copyOf(byDescriptor);
        this.byName = Map.copyOf(byName);
        this.provenance = provenance;
    }

    /**
     * 解析一份 tiny v2 文本。
     *
     * @param label 诊断用的出处（文件名或资源名），不参与解析
     */
    public static YarnMemberTable parse(String text, String label) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("yarn 表为空: " + label);
        }
        List<String> lines = text.lines().toList();
        String[] header = lines.get(0).split("\t", -1);
        if (header.length < 5 || !TINY_HEADER.equals(header[0]) || !TINY_VERSION.equals(header[1])) {
            throw new IllegalArgumentException("不是 tiny v2 表（需为 tiny\\t2\\t…）: " + label + " 首行=" + lines.get(0));
        }
        int intermediaryColumn = indexOf(header, INTERMEDIARY);
        int namedColumn = indexOf(header, NAMED);
        if (intermediaryColumn < 0 || namedColumn < 0) {
            throw new IllegalArgumentException("yarn 表头缺命名空间（需要 " + INTERMEDIARY + " 与 " + NAMED
                    + "）: " + label + " 首行=" + lines.get(0));
        }
        if (intermediaryColumn != 3) {
            // tiny v2 的成员描述符只有 ns0 那一套；ns0 不是 intermediary 时描述符不是宿主坐标，
            // 用它建键会得到一张「查得到但落不到宿主」的表。拒绝并说清，不静默换列。
            throw new IllegalArgumentException("yarn 表的 ns0 必须是 " + INTERMEDIARY + "（描述符所在列），实际是 "
                    + header[3] + ": " + label);
        }
        int classColumn = 1 + (namedColumn - 3);
        int memberColumn = 2 + (namedColumn - 3);
        int memberIntermediaryColumn = 2 + (intermediaryColumn - 3);

        Map<String, String> namedToIntermediary = new LinkedHashMap<>();
        Map<String, String> intermediaryToNamed = new LinkedHashMap<>();
        Map<String, List<Member>> byDescriptor = new LinkedHashMap<>();
        Map<String, List<Member>> byName = new LinkedHashMap<>();
        String ownerIntermediary = "";
        String ownerNamed = "";
        int classRows = 0;
        int memberRows = 0;
        int unnamed = 0;
        int comments = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String body = line.startsWith("\t") ? line.substring(1) : line;
            String[] parts = body.split("\t", -1);
            switch (parts[0]) {
                case "c" -> {
                    // tiny v2 的类注释写成「缩进一层 + c + 文本」（yarn 官方表里带 javadoc），
                    // 它不是类行：列数不足就当注释计数跳过，不许把它读成一个叫 "Holding a single..." 的类。
                    if (parts.length <= classColumn) {
                        comments++;
                        continue;
                    }
                    ownerIntermediary = parts[1];
                    ownerNamed = parts[classColumn];
                    namedToIntermediary.put(ownerNamed, ownerIntermediary);
                    intermediaryToNamed.put(ownerIntermediary, ownerNamed);
                    classRows++;
                }
                case "m", "f" -> {
                    if (ownerIntermediary.isEmpty()) {
                        throw new IllegalStateException("成员行出现在任何类行之前（第 " + (index + 1) + " 行）: " + label);
                    }
                    requireColumns(parts, Math.max(memberColumn, 2), index, line, label);
                    String named = parts[memberColumn];
                    if (named.isBlank()) {
                        unnamed++;
                        continue;
                    }
                    String descriptor = parts[1];
                    Member member = new Member(parts[memberIntermediaryColumn], descriptor);
                    byDescriptor.computeIfAbsent(key(ownerIntermediary, named, descriptor), ignored -> new ArrayList<>())
                            .add(member);
                    byName.computeIfAbsent(key(ownerIntermediary, named), ignored -> new ArrayList<>())
                            .add(member);
                    memberRows++;
                }
                default -> {
                    // tiny v2 的参数行（p）与扩展行不携带「成员名 → 成员名」的事实，显式跳过。
                }
            }
        }
        if (classRows == 0) {
            throw new IllegalArgumentException("yarn 表里一个类行都没有: " + label);
        }
        Provenance provenance = new Provenance(label,
                header[3] + "," + header[4],
                classRows, memberRows, unnamed, comments,
                sha256(text.getBytes(StandardCharsets.UTF_8)));
        return new YarnMemberTable(
                namedToIntermediary, intermediaryToNamed, byDescriptor, byName, provenance);
    }

    /** 从 tiny v2 文件读；{@code .jar} 时取 {@code mappings/mappings.tiny}。 */
    public static YarnMemberTable fromFile(Path path) throws IOException {
        if (path.getFileName().toString().endsWith(".jar")) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(path.toFile())) {
                java.util.zip.ZipEntry entry = zip.getEntry("mappings/mappings.tiny");
                if (entry == null) {
                    throw new IllegalArgumentException("jar 里没有 mappings/mappings.tiny: " + path);
                }
                try (java.io.InputStream stream = zip.getInputStream(entry)) {
                    return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), path.toString());
                }
            }
        }
        return parse(Files.readString(path, StandardCharsets.UTF_8), path.toString());
    }

    /**
     * 本次进程可用的 yarn 表：显式属性优先，其次开发树 {@code libs/maps/}，都没有就是空。
     *
     * <p><b>缺席是一个值</b>：开发树没带表、发行物按策略没打表，都不该让整次加载失败；调用方按
     * 「这一处我不翻」继续，而不是把「没有表」写成「成员不存在」。
     */
    public static Optional<YarnMemberTable> shared() {
        return Shared.LOADED.table();
    }

    /**
     * 表缺席时的原因（表在时是空串）。
     *
     * <p>为什么要把这一句单独交出去：表缺席时调用方会退回原文核对，**那正是最容易变成「静默」的一步**。
     * 有了这一句，日志里能写「退回原文是因为没有表 / 表被换过 / 清单没登记」，而不是只留一个空。
     */
    public static String sharedAbsence() {
        return Shared.LOADED.absence();
    }

    /** 一次加载的结局：有表，或「没有表 + 为什么」。 */
    private record Loaded(Optional<YarnMemberTable> table, String absence) {}

    /** 延迟持有：一次进程只读一次表，读到什么就是什么（不在热路径上重读 6 MB）。 */
    private static final class Shared {

        private static final Loaded LOADED = loadShared();
    }

    private static Loaded loadShared() {
        String explicit = System.getProperty(PROPERTY, "").trim();
        if (!explicit.isEmpty()) {
            return new Loaded(Optional.of(readOrFail(Path.of(explicit))), "");
        }
        return fromTables();
    }

    /**
     * 从**随仓映射表的唯一读取口**取这张表：先发行物（classpath），再显式开发开关（{@code unimute.repoRoot}），
     * 都没有就带码说明。
     *
     * <p>不再自己扫目录：`MappingTables` 已经统一了「从哪儿读、怎么核 sha、多份不猜」这三件事，
     * 这里再写一份就成了第二条读法——两张表被读成两种版本的形态在本仓已经出现过。
     */
    private static Loaded fromTables() {
        try {
            return switch (MappingTables.find("yarn-intermediary-")) {
                case MappingTables.Resolution.Hit hit -> new Loaded(
                        Optional.of(parse(hit.found().text(), hit.found().label())), "");
                case MappingTables.Resolution.Absent absent -> new Loaded(Optional.empty(),
                        absent.code() + ": " + absent.detail());
            };
        } catch (IOException unreadable) {
            throw new IllegalStateException("取 yarn 表失败（" + unreadable.getClass().getSimpleName()
                    + ": " + unreadable.getMessage() + "）", unreadable);
        }
    }

    private static YarnMemberTable readOrFail(Path path) {
        try {
            return fromFile(path);
        } catch (IOException unreadable) {
            throw new IllegalStateException("yarn 表给了路径却读不出来：" + path + "（"
                    + unreadable.getClass().getSimpleName() + ": " + unreadable.getMessage() + "）", unreadable);
        }
    }

    /** 这张表的自述（类行数 / 成员行数 / 跳过数 / sha256）。 */
    public Provenance provenance() {
        return provenance;
    }

    /** 一个类名的宿主（intermediary）写法；yarn 名与宿主名都接（宿主名原样返回）。 */
    public Optional<String> intermediaryClass(String anyName) {
        String internal = normalize(anyName);
        return Optional.ofNullable(namedToIntermediary.get(internal))
                .or(() -> Optional.of(internal).filter(intermediaryToNamed::containsKey));
    }

    /** 一个宿主类名的 yarn 写法；表里没有这个类时为空（不猜）。 */
    public Optional<String> namedClass(String intermediaryName) {
        return Optional.ofNullable(intermediaryToNamed.get(normalize(intermediaryName)));
    }

    /**
     * 按「宿主 owner + yarn 成员名 + 描述符」查宿主成员名。
     *
     * @param ownerIntermediary 目标类的宿主（intermediary）内部名；给 yarn 名也认
     * @param namedMember       yarn 成员名（{@code centerIndicesToUpgrade}）
     * @param descriptor        描述符，intermediary 命名空间；空串表示「只有名字」
     * @return 唯一命中；同名多描述符而没给描述符时为空——不替调用方挑一条
     */
    public Optional<Member> member(String ownerIntermediary, String namedMember, String descriptor) {
        return intermediaryClass(ownerIntermediary).flatMap(owner -> {
            if (descriptor == null || descriptor.isBlank()) {
                List<Member> candidates = byName.getOrDefault(key(owner, namedMember), List.of());
                return candidates.size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();
            }
            List<Member> candidates = byDescriptor.getOrDefault(key(owner, namedMember, descriptor), List.of());
            return candidates.stream().distinct().findFirst().filter(only -> candidates.stream()
                    .map(Member::intermediaryName).distinct().count() == 1);
        });
    }

    /**
     * 描述符里的类名按本表换到宿主（intermediary）命名空间；表里没有的类型原样保留
     * （它可能是 JDK / 库类型，两边本来就同名）。
     *
     * <p>为什么换描述符也要在这类里：真实制品的描述符常常「类名已经翻过、描述符没翻」，
     * 只按原文建键会一条都命中不了。表里没有的类型不动，是判据边界，不是兜底。
     */
    public String descriptorInIntermediary(String descriptor) {
        return java.util.Optional.ofNullable(descriptor).filter(text -> !text.isEmpty()).map(text -> {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("L([^;]+);").matcher(text);
            StringBuilder out = new StringBuilder();
            while (matcher.find()) {
                String type = matcher.group(1);
                matcher.appendReplacement(out,
                        java.util.regex.Matcher.quoteReplacement("L" + intermediaryClass(type).orElse(type) + ";"));
            }
            matcher.appendTail(out);
            return out.toString();
        }).orElse("");
    }

    /** 只给名字时的全部候选（同名重载），按描述符升序；空表示表里没有这一条。 */
    public List<Member> members(String ownerIntermediary, String namedMember) {
        return intermediaryClass(ownerIntermediary)
                .map(owner -> List.copyOf(byName.getOrDefault(key(owner, namedMember), List.of())))
                .orElse(List.of());
    }

    /**
     * 把整张表导成**发行包读的那一种**行格式：成员级四列、无表头、按整行升序。
     *
     * <pre>
     *   &lt;namedOwner&gt; \t &lt;namedMember&gt; \t &lt;descriptor&gt; \t &lt;intermediaryMember&gt;
     * </pre>
     *
     * <p>格式只有这一份：产出方是 {@code preflight/host/YarnMemberAliasTableMain}（它把这些行写成
     * {@code yarn-member-alias-<sha8>.tsv} 并附 provenance），读端是发行包的清单与 {@code PatchProvenance}。
     * 类级行不进这份导出——消费方按成员行查，曾经那套 {@code C\t} / {@code M\t} 两段格式一个读者都没有，
     * 两种格式并存的那段时间里「可导出」在两个地方各有一个意思，谁也没法拿它复算。
     *
     * <p>「可导出」不是装饰：没有这一格，别人复算「哪 7 条真的靠 yarn 表翻案」就只能重写一遍解析。
     * 用 {@link TreeSet} 收集整行，重复行自然合并、输出与调用顺序无关（确定性）。
     */
    public List<String> exportRows() {
        Set<String> rows = new TreeSet<>();
        new TreeMap<>(byDescriptor).forEach((key, members) -> {
            String[] parts = key.split("\u0000", -1);
            for (Member member : members) {
                rows.add(parts[0] + "\t" + parts[1] + "\t" + parts[2] + "\t" + member.intermediaryName());
            }
        });
        return List.copyOf(rows);
    }

    private static int indexOf(String[] header, String namespace) {
        for (int index = 3; index < header.length; index++) {
            if (namespace.equals(header[index])) {
                return index;
            }
        }
        return -1;
    }

    private static void requireColumns(String[] parts, int needed, int lineIndex, String line, String label) {
        if (parts.length <= needed) {
            throw new IllegalArgumentException("tiny 表第 " + (lineIndex + 1) + " 行列数不足（需要 " + (needed + 1)
                    + " 列）: " + label + " 行=" + line);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 不含 SHA-256", missing);
        }
    }

    private static String normalize(String className) {
        return className.replace('.', '/');
    }

    private static String key(String owner, String namedMember) {
        return owner + '\u0000' + namedMember;
    }

    private static String key(String owner, String namedMember, String descriptor) {
        return owner + '\u0000' + namedMember + '\u0000' + descriptor;
    }
}
