package dev.unimute.host;

import dev.unimute.host.ShimSurfaceBaseline.Member;
import dev.unimute.host.ShimSurfaceDiff.Kind;
import dev.unimute.host.ShimSurfaceDiff.Row;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 缺口表 {@code libs/shim-surface/shim-surface-gaps.tsv} 的读取口：**每一条差异必须有一行处置**。
 *
 * <p>处置四态，写死在这里，写错一个字就抛而不是默认放行：
 *
 * <ul>
 *   <li>{@code fill}：还没处置——就是工作队列，闸门因此红；</li>
 *   <li>{@code deferred}：分派给某条线程（必须写 owner），在它手上做；</li>
 *   <li>{@code declared-gap}：现在不做，必须写码与一句「为什么现在不做」；</li>
 *   <li>{@code keep}：只用于 {@code EXTRA}——这个成员是我们实现必需的，必须写一句为什么模组不会链接它。</li>
 * </ul>
 *
 * <p>类级行（{@code absent-class} / {@code own-class}，以及 {@code declared-gap}）只登记、不判红：它们回答
 * 「上游哪些类型我们整类没有」，是下一阶段按包补垫片类的工作面，与本轮「成员面」那条闸门分开。
 * **分开不等于不算**——两栏都逐条列出。
 *
 * <p>为什么类级也收 {@code declared-gap}：一整族类可以按裁定「不做」，理由写清（例如
 * {@code common/ticket/**} 这一族要先建五个前置类，主动押后）。只收 {@code absent-class} 的话，
 * 这种裁定在表里无处落地——标记文件写了、生成器也照着写了，读表的口却抛异常，闸门红在格式上而不是事实上。
 *
 * <p>反垃圾桶的两道机器约束：①每一行都必须对得上一条**当前真实存在**的差异（{@code 过期行}会红，
 * 所以补完成员必须同时删行）；②{@code declared-gap}/{@code deferred}/{@code keep} 的 reason 不能为空。
 */
final class ShimSurfaceGapTable {

    static final String FILE = "libs/shim-surface/shim-surface-gaps.tsv";

    /**
     * 类形状那一维的缺口表（{@code extends} / {@code implements} / {@code final} / {@code abstract} /
     * {@code interface}）：成员面比不出这一维，而这一维错了会在**链接期**炸（模组 {@code extends} 我们的
     * {@code final} 类 → {@code VerifyError}；上游异常父类不同 → 模组 {@code catch} 抓不到；
     * 上游接口没声明 → {@code instanceof}/强转落空）。
     *
     * <p>两张表由同一个生成器产出（{@code tools/shim-surface/shim-surface.py}），读口在这里**合成一张**：
     * 处置、反垃圾桶、过期行三道机器约束对两维是同一条判据，分开读会出现「一维有 owner 一维没有」那种账。
     * 表的列与主表同形（13 列），形状行把 {@code aspect} 放 {@code member} 列、把
     * {@code ours => upstream} 放 {@code descriptor} 列——两侧都留在行里，过期判据才判得动。
     */
    static final String SHAPE_FILE = "libs/shim-surface/shim-surface-shapes.tsv";

    /**
     * 形状差异的 {@code aspect} 取值。前四个是生成器的原文写法，{@code extends} 在表里叫
     * {@code super}（生成器读的是 {@code ClassReader#getSuperName}，列名就叫 {@code super}）；
     * {@code implements+} 是「我们多声明的接口」（更宽，仅记录）。
     *
     * <p>白名单而不是「任意字符串」：写错一个字母的 aspect 会让那一行**看起来**登记过、
     * 实际谁也不认（{@code final} 写成 {@code fina1} 就是一条永远不红的行）。
     */
    static final Set<String> SHAPE_ASPECTS = Set.of("interface", "final", "abstract", "super", "implements", "implements+");

    /** 形状行里两个取值的分隔符：{@code ours => upstream}。两半相等就是一条过期行（那一维已经对齐了）。 */
    static final String SHAPE_ARROW = "=>";

    static final String FILL = "fill";

    static final String DEFERRED = "deferred";

    static final String DECLARED_GAP = "declared-gap";

    static final String KEEP = "keep";

    /** 多出来的成员里「上游真没有、我们实现需要」的那一档：保留，但必须写清为什么模组不会链接到它。 */
    static final String INTENTIONAL = "intentional";

    /**
     * 「上游有两个形制、我们必须都答」那一档：例如 mixin 0.8.5 是 {@code (String, Selector, String)}、
     * 0.8.7 是 {@code (String, Specifier, String)}。并存是兼容，不是冲突。
     *
     * <p>三档含义必须分开：{@link #INTENTIONAL} 上游没有、我们必需；{@link #INTENTIONAL_DUAL} 上游有两个形制、
     * 我们都答；{@link #FILL} 该改成上游那一条。含义合并了，下一个人就分不清哪一条是债。
     */
    static final String INTENTIONAL_DUAL = "intentional-dual";

    static final String ABSENT_CLASS = "absent-class";

    static final String OWN_CLASS = "own-class";

    private static final Set<String> DISPOSITIONS =
            Set.of(FILL, DEFERRED, DECLARED_GAP, KEEP, INTENTIONAL, INTENTIONAL_DUAL, ABSENT_CLASS, OWN_CLASS);

    /** 一行处置。{@code kind} 是表里的 kind 列（MEMBER/CLASS），与差异栏不是一回事。 */
    record Entry(String kind, String owner, String member, String descriptor, String disposition, String code,
            String ownerThread, String criterion, String reason, int line, int refs) {

        boolean isClassRow() {
            return "CLASS".equals(kind);
        }

        /** 类形状行：{@code member} 是 aspect，{@code descriptor} 是 {@code ours => upstream}。 */
        boolean isShapeRow() {
            return "CLASS-SHAPE".equals(kind);
        }

        /** 形状行「我们那一侧」的原文。 */
        String ours() {
            return shapeHalf(0);
        }

        /** 形状行「上游那一侧」的原文。 */
        String upstream() {
            return shapeHalf(1);
        }

        private String shapeHalf(int index) {
            if (!isShapeRow()) {
                throw new IllegalStateException(FILE + " 第 " + line + " 行不是类形状行: " + key());
            }
            String[] halves = descriptor.split(java.util.regex.Pattern.quote(SHAPE_ARROW), -1);
            if (halves.length != 2) {
                throw new IllegalStateException(SHAPE_FILE + " 第 " + line + " 行的 ours/upstream 必须是两半（"
                        + SHAPE_ARROW + " 分隔）: " + descriptor);
            }
            return halves[index].strip();
        }

        String key() {
            if (isShapeRow()) {
                return "CLASS-SHAPE\t" + owner + "\t" + member + "\t" + descriptor;
            }
            return isClassRow() ? "CLASS\t" + owner : "MEMBER\t" + owner + "\t" + member + "\t" + descriptor;
        }
    }

    private final Map<String, Entry> rows;

    private ShimSurfaceGapTable(Map<String, Entry> rows) {
        this.rows = rows;
    }

    /** 反例用例的入口：同一个判决代码路径，喂一张只存在于用例里的表。 */
    static ShimSurfaceGapTable ofForTest(Map<String, Entry> rows) {
        return new ShimSurfaceGapTable(new LinkedHashMap<>(rows));
    }

    Map<String, Entry> rows() {
        return Map.copyOf(rows);
    }

    int count(String disposition) {
        return (int) rows.values().stream().filter(entry -> entry.disposition().equals(disposition)).count();
    }

    /** 当前差异对应的处置行：{@code MEMBER} 行按「类+成员名+描述符」找，类级按类名找。 */
    Optional<Entry> find(Row row) {
        return switch (row.kind()) {
            case MISSING, EXTRA -> Optional.ofNullable(rows.get("MEMBER\t" + row.owner() + "\t"
                    + row.member().name() + "\t" + row.member().descriptor()));
            case ABSENT_CLASS, OWN_CLASS -> Optional.ofNullable(rows.get("CLASS\t" + row.owner()));
        };
    }

    /** 表里一行对应的差异是否真的存在：不存在就是过期行，会掩盖「已经补上了却还登记着缺口」。 */
    boolean representsExistingRow(Entry entry, Set<String> existingKeys) {
        return existingKeys.contains(entry.key());
    }

    /** 读两张表（成员面 + 类形状面）合成一张；形状表**必须存在**，缺了就等于这一维没人看。 */
    static ShimSurfaceGapTable read(Path repo) {
        ShimSurfaceGapTable members = readFile(repo, FILE, false);
        ShimSurfaceGapTable shapes = readFile(repo, SHAPE_FILE, true);
        Map<String, Entry> rows = new LinkedHashMap<>(members.rows);
        for (Entry entry : shapes.rows.values()) {
            Entry previous = rows.put(entry.key(), entry);
            if (previous != null) {
                throw new IllegalStateException(SHAPE_FILE + " 第 " + entry.line() + " 行与 " + FILE + " 第 "
                        + previous.line() + " 行重复: " + entry.key());
            }
        }
        return new ShimSurfaceGapTable(rows);
    }

    private static ShimSurfaceGapTable readFile(Path repo, String relative, boolean shapes) {
        Path file = repo.resolve(relative);
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(new IOException("读不到缺口表 " + file
                    + "：闸门的判据就在那张表里，表不在就不能判「已登记」", unreadable));
        }
        Map<String, Entry> rows = new LinkedHashMap<>();
        int lineNumber = 0;
        for (String line : lines) {
            lineNumber++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] columns = line.split("\t", -1);
            if (columns.length != 13) {
                throw new IllegalStateException(relative + " 第 " + lineNumber + " 行不是 13 列（实际 " + columns.length
                        + " 列）: " + line);
            }
            // 形状行把 ours/upstream 两个取值都收进 descriptor：过期判据要看「两侧是不是已经相等」。
            String descriptor = shapes ? columns[4] + " " + SHAPE_ARROW + " " + columns[5] : columns[4];
            Entry entry = new Entry(columns[0], columns[1], columns[3], descriptor, columns[8], columns[9],
                    columns[10], columns[11], columns[12], lineNumber, parseRefs(columns[6], lineNumber));
            validate(entry);
            Entry previous = rows.put(entry.key(), entry);
            if (previous != null) {
                throw new IllegalStateException(relative + " 第 " + lineNumber + " 行与第 " + previous.line()
                        + " 行重复（同一个类+成员+描述符只能有一行处置）: " + entry.key());
            }
        }
        return new ShimSurfaceGapTable(rows);
    }

    /** refs 列是 45 件 1.20.1 语料的引用面计数；解析不出来就抛，不当 0。 */
    private static int parseRefs(String text, int lineNumber) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException notANumber) {
            throw new IllegalStateException(FILE + " 第 " + lineNumber + " 行的 refs 列不是整数: " + text, notANumber);
        }
    }

    /** 反例用例的入口：同一条判决，喂一条只存在于用例里的行。 */
    static void validateForTest(Entry entry) {
        validate(entry);
    }

    private static void validate(Entry entry) {
        if (!DISPOSITIONS.contains(entry.disposition())) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行的处置 " + entry.disposition()
                    + " 不是四态之一 " + new TreeSet<>(DISPOSITIONS));
        }
        if (!"MEMBER".equals(entry.kind()) && !"CLASS".equals(entry.kind()) && !"CLASS-SHAPE".equals(entry.kind())) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行的 kind 只有 MEMBER/CLASS/CLASS-SHAPE: "
                    + entry.kind());
        }
        if (entry.isShapeRow()) {
            validateShape(entry);
        }
        if (entry.isClassRow() && !Set.of(ABSENT_CLASS, OWN_CLASS, DECLARED_GAP).contains(entry.disposition())) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行是类级行，处置只能是 "
                    + ABSENT_CLASS + "/" + OWN_CLASS + "/" + DECLARED_GAP + ": " + entry.disposition());
        }
        if (!entry.isClassRow() && Set.of(ABSENT_CLASS, OWN_CLASS).contains(entry.disposition())) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行是成员行，不能用类级处置 "
                    + entry.disposition());
        }
        if (entry.disposition().equals(DEFERRED) && entry.ownerThread().isBlank()) {
            throw new IllegalStateException(FILE + " 第 " + entry.line()
                    + " 行标了 deferred 却没有 owner 线程：分派不出去的行等于没人做");
        }
        if (Set.of(FILL, DEFERRED, DECLARED_GAP, KEEP).contains(entry.disposition()) && entry.reason().isBlank()) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行处置 " + entry.disposition()
                    + " 必须写一句理由：没有理由的登记就是把表当垃圾桶");
        }
        if (Set.of(FILL, DEFERRED).contains(entry.disposition())
                && (entry.ownerThread().isBlank() || entry.criterion().isBlank())) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行处置 " + entry.disposition()
                    + " 必须带 owner（线程码或 unassigned）与判据（什么时候能补）：分派不出去又说不清何时做，"
                    + "这一行等于没人管");
        }
        if (entry.disposition().equals(DECLARED_GAP) && entry.code().isBlank()) {
            throw new IllegalStateException(FILE + " 第 " + entry.line() + " 行 declared-gap 必须带码");
        }
    }

    /** 按处置计数，报表里与三栏条数一起贴：单看条数分不清「在做」与「登记为不做」。 */
    String tallyLine() {
        Map<String, Integer> tally = new TreeMap<>();
        for (Entry entry : rows.values()) {
            tally.merge(entry.disposition(), 1, Integer::sum);
        }
        return tally.toString();
    }

    static String memberKey(String owner, Member member) {
        return "MEMBER\t" + owner + "\t" + member.name() + "\t" + member.descriptor();
    }

    static String classKey(String owner) {
        return "CLASS\t" + owner;
    }

    static final String BASELINE_FILE = "libs/shim-surface/shim-surface-fill-baseline.txt";

    /** 棘轮的两种结果：涨（红）与落后（只提醒）。 */
    record Ratchet(List<String> growth, List<String> stale) {

        boolean holds() {
            return growth.isEmpty();
        }

        String staleLine() {
            return stale.isEmpty() ? "" : "ratchet stale: " + String.join("；", stale)
                    + "（下次维护批请下调 libs/shim-surface/shim-surface-fill-baseline.txt）";
        }
    }

    /**
     * 棘轮：**只拦涨**。
     *
     * <p>{@code > 基线} = 新增缺口或新增多余成员，红。{@code < 基线} = 有人把缺口补掉了，**放行**，
     * 只打一行 {@code ratchet stale} 提醒下次维护批把基线降下来。
     *
     * <p>为什么不是「必须相等」：每一次补成员都会让计数变小，若「变小也红」，任何补成员的 PR 都必须
     * 与基线重生同批——那是结构性死锁（UNIM-133 的 #387 就撞在上面）。提醒负责让基线不落后，
     * 红负责拦住新增；两件事分开，谁都不用等谁。
     */
    static Ratchet ratchet(Map<String, Integer> current, Map<String, Integer> baseline) {
        List<String> growth = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> keys = new TreeSet<>(baseline.keySet());
        keys.addAll(current.keySet());
        for (String key : keys) {
            Integer expected = baseline.get(key);
            Integer actual = current.get(key);
            if (expected == null) {
                growth.add(key + " 在 " + BASELINE_FILE + " 里没有这一项（实际 " + actual + "）：新增一栏就得进基线");
            } else if (actual == null) {
                growth.add(key + "=" + expected + " 在基线里，但本次算不出来");
            } else if (actual > expected) {
                growth.add(key + " 从 " + expected + " 涨到 " + actual + "：新增缺口，先处置再改基线");
            } else if (actual < expected) {
                stale.add(key + " baseline=" + expected + " actual=" + actual);
            }
        }
        return new Ratchet(growth, stale);
    }

    static Map<String, Integer> readBaseline(Path repo) {
        Path file = repo.resolve(BASELINE_FILE);
        Map<String, Integer> baseline = new TreeMap<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(new IOException("读不到棘轮基线 " + file, unreadable));
        }
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals <= 0) {
                throw new IllegalStateException(BASELINE_FILE + " 的行必须是 key=value: " + line);
            }
            baseline.put(line.substring(0, equals).strip(), Integer.parseInt(line.substring(equals + 1).strip()));
        }
        if (baseline.isEmpty()) {
            throw new IllegalStateException(BASELINE_FILE + " 是空的：没有基线就没有棘轮");
        }
        return baseline;
    }

    /**
     * 类形状行的额外判据。
     *
     * <p>三条，缺一条这一维就会退化成注释：
     *
     * <ol>
     *   <li>{@code aspect} 必须在白名单里（写错一个字母的行永远不红，等于没登记）；</li>
     *   <li>处置只能是 {@code fill}/{@code deferred}/{@code declared-gap}/{@code intentional}/
     *       {@code intentional-dual}——类级的 {@code absent-class}/{@code own-class} 在形状行上没有含义
     *       （「这个类整类没有」不是一条形状差异）；</li>
     *   <li>{@code ours} 与 {@code upstream} 必须**不同**：两侧相等说明这一维已经对齐，那一行就是过期行
     *       （生成器重跑会把它们删掉；手改表留下的会在这里红）。</li>
     * </ol>
     */
    private static void validateShape(Entry entry) {
        if (!SHAPE_ASPECTS.contains(entry.member())) {
            throw new IllegalStateException(SHAPE_FILE + " 第 " + entry.line() + " 行的 aspect 不在白名单 "
                    + new TreeSet<>(SHAPE_ASPECTS) + ": " + entry.member());
        }
        if (!Set.of(FILL, DEFERRED, DECLARED_GAP, INTENTIONAL, INTENTIONAL_DUAL).contains(entry.disposition())) {
            throw new IllegalStateException(SHAPE_FILE + " 第 " + entry.line() + " 行是形状行，处置只能是 "
                    + FILL + "/" + DEFERRED + "/" + DECLARED_GAP + "/" + INTENTIONAL + "/" + INTENTIONAL_DUAL
                    + ": " + entry.disposition());
        }
        if (entry.ours().equals(entry.upstream())) {
            throw new IllegalStateException(SHAPE_FILE + " 第 " + entry.line() + " 行是过期行：ours 与 upstream 都是 "
                    + entry.ours() + "，这一维已经对齐，删掉它（或重跑生成器）");
        }
    }

    /** 按处置计数，报表里与三栏条数一起贴：单看条数分不清「在做」与「登记为不做」。 */
    static Map<String, Integer> dispositionTally(Map<String, Entry> rows) {
        Map<String, Integer> tally = new TreeMap<>();
        for (Entry entry : rows.values()) {
            tally.merge(entry.disposition(), 1, Integer::sum);
        }
        return tally;
    }

    static Map<String, Integer> kindTally(List<Row> rows, Kind kind) {
        Map<String, Integer> byPackage = new TreeMap<>();
        for (Row row : rows) {
            if (row.kind() != kind) {
                continue;
            }
            String[] parts = row.owner().split("/");
            String bucket = parts.length > 3 ? parts[0] + "/" + parts[1] + "/" + parts[2] : row.owner();
            byPackage.merge(bucket, 1, Integer::sum);
        }
        return byPackage;
    }
}
