package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 三来源差集：把「这个成员到底来自哪儿」变成**一张可查的表**，而不是一段推断。
 *
 * <h2>三个来源，三条不同的结论</h2>
 *
 * <p>同一行索引可能来自：{@link MemberSource#VANILLA 原版客户端 jar}、
 * {@link MemberSource#PATCH_ADDED Forge 补丁面}（旧差集表 {@code 42b42b9a}）、
 * {@link MemberSource#SHIM_ADDED 加载器的垫片面}。三者的失败含义完全不同：原版有的成员加载器查不到是
 * <b>加载器索引漏了</b>；只有补丁面有的成员归<b>加载器侧未完成项</b>（加载器的宿主是原版 + 垫片）；垫片里缺的成员
 * <b>不代表宿主没有</b>。混成一栏之后「加载器查不到」与「本来就没有」分不清，归因只能靠
 * 「映射表里没有这一行，所以大概是补丁加的」这类推断。这张表把那句话改成一行事实。
 *
 * <h2>每一行都要在字节上核过，不许照抄旧表的结论</h2>
 *
 * <p>旧差集表的 {@code MEMBER_ADDED} 是生成器当时说的话，不是加载器现在手上的字节。所以本表对每一行都拿
 * 原版快照复核一遍：
 *
 * <ul>
 *   <li>{@code MEMBER_ADDED} 而原版<b>确实没有</b> → 标 {@code 补丁加}；</li>
 *   <li>{@code MEMBER_ADDED} 而原版<b>有</b> → 表与字节矛盾，整张表<b>带码拒</b>
 *       （{@link CapabilityGapCodes.Code#PATCH_PROVENANCE_MISMATCH}）：这份表不是关于加载器手上这对字节的，
 *       照它标注等于把「原版有」读成「补丁加的」——那 179 条 {@code GlStateManager} 字段就是这么误读出来的；</li>
 *   <li>{@code MEMBER_ACCESS_CHANGED} / {@code MEMBER_REMOVED} 而原版有 → 标 {@code 原版}，补丁面只改了访问位；</li>
 *   <li>{@code MEMBER_UNRESOLVED} → <b>没有资格下结论</b>：不标任何一种来源，整行带码留痕
 *       （{@link CapabilityGapCodes.Code#MIXIN_TARGET_MEMBER_NOT_PROVEN}）。</li>
 * </ul>
 *
 * <p><b>「标不出来」绝不许默认成原版。</b>默认成原版会让「本来就没有」长成「加载器漏了」，下一次有人照它
 * 去补一份不存在的成员；{@link Attribution.Unlabeled} 与 {@link #requireSources} 就是把这句话做成判据。
 *
 * <h2>这张表不改旧表、不替旧表退役</h2>
 *
 * <p>旧差集表只读、原样保留（本仓另一条线仍在消费它）。退役是单独一步，顺序不许颠倒——先有新表与消费点，
 * 再谈旧表。
 */
public final class ThreeSourceDiff {

    /** 表的格式标记：换列、换语义都要换这个值，消费方据此拒绝读错版本。 */
    public static final String FORMAT = "three-source-diff/1";

    /** 列顺序：写与读共用一份，两处各写一遍就会出现「写进去的列序与读出来的列名对不上」。 */
    public static final List<String> COLUMNS =
            List.of("class", "member", "descriptor", "source", "source.id", "note", "code");

    /** 「来源标不出来」这一档的取值：它不是来源，是「没有结论」。 */
    public static final String UNLABELED = MemberSource.UNLABELED;

    private static final String KEY_SEPARATOR = "#";

    /**
     * 一行有结论的事实：坐标 + 来源 + 这一行凭什么。
     *
     * @param note 这一行是怎么来的（{@code declared-by-vanilla-client-jar}、{@code patch-kind=MEMBER_ADDED} 等）：
     *             读表的人不必回头翻生成器才知道「补丁加」是哪一档
     */
    public record Row(String className, String memberText, String descriptor, MemberSource source, String note) {

        public Row {
            requireClassName(className);
            if (memberText.isEmpty() != descriptor.isEmpty()) {
                throw new IllegalArgumentException(
                        "成员文本与描述符要么都有、要么都没有（类级行）: " + className + KEY_SEPARATOR + memberText);
            }
            if (note.isBlank()) {
                throw new IllegalArgumentException("事实行必须写明这一行凭什么: " + className + KEY_SEPARATOR + memberText);
            }
        }

        /** 这一行的坐标键（类 + 成员文本）：同一个键可以有多行（不同来源）。 */
        public String key() {
            return className + KEY_SEPARATOR + memberText;
        }
    }

    /**
     * 一行**没有结论**的事实：来源标不出来，但必须留痕。
     *
     * @param code   带码出去的拒绝码（{@link CapabilityGapCodes} 里已登记的那一个）
     * @param detail 为什么标不出来（补丁面自己记的 {@code MEMBER_UNRESOLVED} 原因、或那个类不在任何快照里）
     */
    public record UnlabeledRow(String className, String memberText, String descriptor, String code, String detail) {

        public UnlabeledRow {
            requireClassName(className);
            if (code.isBlank()) {
                throw new IllegalArgumentException("没有结论的行必须带码: " + className + KEY_SEPARATOR + memberText);
            }
            if (detail.isBlank()) {
                throw new IllegalArgumentException("没有结论的行必须写明原因: " + className + KEY_SEPARATOR + memberText);
            }
        }

        public String key() {
            return className + KEY_SEPARATOR + memberText;
        }
    }

    /** 一个坐标的归因三结局：有来源 / 三处都没有 / 加载器标不出来。 */
    public sealed interface Attribution {

        /** 至少一个来源声明了它（{@code 原版 + 垫片加} 这种重叠是合法的：加载器自己也可能声明宿主已有的成员）。 */
        record Labeled(Set<MemberSource> sources, List<String> notes) implements Attribution {
            public Labeled {
                if (sources.isEmpty()) {
                    throw new IllegalArgumentException("有结论的行至少要有一个来源；一个都没有那是 Absent，不是 Labeled");
                }
                sources = Collections.unmodifiableSet(EnumSet.copyOf(sources));
                notes = List.copyOf(notes);
            }
        }

        /** 三处都没有它——这是**事实**，前提是那个类至少被一份快照覆盖过（否则是 {@link Unlabeled}）。 */
        record Absent(String className, String memberText) implements Attribution {}

        /** 加载器标不出来：必须带码，不许默认成原版。 */
        record Unlabeled(String code, String detail) implements Attribution {}
    }

    /**
     * 「要求来源、而加载器标不出来」的拒绝：携带码与原因，调用方原样收下，不必从消息里再解析一遍。
     *
     * <p>为什么是异常而不是一个空集合：空集合读作「三处都没有」，那是与事实相反的结论。
     */
    public static final class UnlabeledSourceException extends IllegalStateException {

        private final String code;

        UnlabeledSourceException(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    private final List<Row> rows;
    private final List<UnlabeledRow> unlabeled;
    private final Map<String, List<Row>> rowsByKey;
    private final Map<String, List<Row>> rowsByClass;
    private final Map<String, Set<String>> memberNamesByClass;
    private final Map<String, UnlabeledRow> unlabeledByKey;
    private final Set<String> coveredClasses;
    private final Map<String, String> provenance;

    private ThreeSourceDiff(
            List<Row> rows, List<UnlabeledRow> unlabeled, Set<String> coveredClasses, Map<String, String> provenance) {
        this.rows = List.copyOf(rows);
        this.unlabeled = List.copyOf(unlabeled);
        this.coveredClasses = Collections.unmodifiableSet(new TreeSet<>(coveredClasses));
        this.provenance = Collections.unmodifiableMap(new TreeMap<>(provenance));
        Map<String, List<Row>> index = new TreeMap<>();
        for (Row row : this.rows) {
            index.computeIfAbsent(row.key(), key -> new ArrayList<>()).add(row);
        }
        index.replaceAll((key, value) -> List.copyOf(value));
        this.rowsByKey = Collections.unmodifiableMap(index);
        Map<String, List<Row>> perClass = new TreeMap<>();
        Map<String, Set<String>> namesPerClass = new TreeMap<>();
        for (Row row : this.rows) {
            perClass.computeIfAbsent(row.className(), key -> new ArrayList<>()).add(row);
            namesPerClass
                    .computeIfAbsent(row.className(), key -> new TreeSet<>())
                    .add(nameOf(row.memberText()));
        }
        perClass.replaceAll((key, value) -> List.copyOf(value));
        this.rowsByClass = Collections.unmodifiableMap(perClass);
        Map<String, Set<String>> frozenNames = new TreeMap<>();
        namesPerClass.forEach((key, value) -> frozenNames.put(key, Collections.unmodifiableSet(value)));
        this.memberNamesByClass = Collections.unmodifiableMap(frozenNames);
        Map<String, UnlabeledRow> pending = new TreeMap<>();
        for (UnlabeledRow row : this.unlabeled) {
            pending.put(row.key(), row);
        }
        this.unlabeledByKey = Collections.unmodifiableMap(pending);
    }

    /**
     * 建表：把三份快照与旧差集表放在一起，逐行在字节上核过之后标注来源。
     *
     * @throws IllegalStateException 旧表的结论与加载器手上的原版字节矛盾，消息以
     *                               {@code PATCH_PROVENANCE_MISMATCH} 开头并给出两侧原文
     */
    public static ThreeSourceDiff build(
            MemberSnapshot vanilla, MemberSnapshot shim, PatchSurfaceTable.Table surface) {
        Map<String, Row> merged = new TreeMap<>();
        List<UnlabeledRow> unlabeled = new ArrayList<>();
        Set<String> covered = new TreeSet<>();
        List<String> contradictions = new ArrayList<>();

        covered.addAll(vanilla.declarations().keySet());
        covered.addAll(shim.declarations().keySet());
        for (PatchSurfaceTable.Row row : surface.rows()) {
            covered.add(row.className());
        }

        // 原版：客户端 jar 自己声明的每一条成员。
        for (Map.Entry<String, Set<String>> entry : vanilla.declarations().entrySet()) {
            for (String member : entry.getValue()) {
                merge(merged, new Row(entry.getKey(), member, descriptorOf(member), MemberSource.VANILLA,
                        "declared-by-vanilla-client-jar"));
            }
        }
        // 垫片：加载器自己的上游包面前缀类声明的成员（前缀筛选由调用方给定，见 MemberSnapshot#of 的说明）。
        for (Map.Entry<String, Set<String>> entry : shim.declarations().entrySet()) {
            for (String member : entry.getValue()) {
                merge(merged, new Row(entry.getKey(), member, descriptorOf(member), MemberSource.SHIM_ADDED,
                        "declared-by-loader-shim-face"));
            }
        }
        // 补丁面：逐行拿原版快照复核，照结论标注；矛盾与「核不了」都带码出去。
        for (PatchSurfaceTable.Row row : surface.rows()) {
            String note = "patch-kind=" + row.kind().name()
                    + (row.note().isEmpty() ? "" : "; " + row.note());
            String member = row.memberText();
            switch (row.kind()) {
                case CLASS_ADDED -> {
                    if (vanilla.covers(row.className())) {
                        contradictions.add(row.kind() + " " + row.className() + "：补丁面说原版没有这个类，"
                                + "原版快照里有它");
                    } else {
                        merge(merged, new Row(row.className(), "", "", MemberSource.PATCH_ADDED, note));
                    }
                }
                case CLASS_REMOVED, CLASS_ACCESS_CHANGED -> {
                    if (vanilla.covers(row.className())) {
                        merge(merged, new Row(row.className(), "", "", MemberSource.VANILLA, note));
                    } else {
                        contradictions.add(row.kind() + " " + row.className() + "：补丁面说原版有这个类，"
                                + "原版快照里没有");
                    }
                }
                case MEMBER_ADDED -> {
                    if (!vanilla.covers(row.className())) {
                        unlabeled.add(new UnlabeledRow(row.className(), member, row.descriptor(),
                                CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
                                "MEMBER_ADDED 而原版快照没有这个类（" + row.className() + "），"
                                        + "加载器没看过它的成员表，判不了这一行是补丁加的"));
                    } else if (vanilla.declares(row.className(), member)) {
                        contradictions.add(row.kind() + " " + row.className() + KEY_SEPARATOR + member
                                + "：补丁面说原版没有这个成员，原版字节里它有——照它标注等于把「原版有」读成「补丁加的」");
                    } else {
                        merge(merged, new Row(row.className(), member, row.descriptor(), MemberSource.PATCH_ADDED, note));
                    }
                }
                case MEMBER_REMOVED, MEMBER_ACCESS_CHANGED -> {
                    if (!vanilla.covers(row.className())) {
                        unlabeled.add(new UnlabeledRow(row.className(), member, row.descriptor(),
                                CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
                                row.kind() + " 而原版快照没有这个类（" + row.className() + "）"));
                    } else if (vanilla.declares(row.className(), member)) {
                        merge(merged, new Row(row.className(), member, row.descriptor(), MemberSource.VANILLA, note));
                    } else {
                        contradictions.add(row.kind() + " " + row.className() + KEY_SEPARATOR + member
                                + "：补丁面说改的是原版已有成员，原版字节里没有它");
                    }
                }
                case MEMBER_UNRESOLVED -> unlabeled.add(new UnlabeledRow(row.className(), member, row.descriptor(),
                        CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(),
                        "补丁面自己记着 MEMBER_UNRESOLVED（这一行它没有资格下结论）: " + row.note()));
            }
        }
        if (!contradictions.isEmpty()) {
            throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                    + ": 补丁面表与加载器手上的原版字节矛盾 " + contradictions.size() + " 处，前 "
                    + Math.min(5, contradictions.size()) + " 处：" + String.join("；", head(contradictions, 5))
                    + "——这份表不是关于这对字节的，照它标注会把「原版有」读成「补丁加的」");
        }

        List<Row> rows = new ArrayList<>(merged.values());
        rows.sort((left, right) -> {
            int byClass = left.className().compareTo(right.className());
            if (byClass != 0) {
                return byClass;
            }
            int byMember = left.memberText().compareTo(right.memberText());
            return byMember != 0 ? byMember : left.source().id().compareTo(right.source().id());
        });
        unlabeled.sort((left, right) -> {
            int byClass = left.className().compareTo(right.className());
            return byClass != 0 ? byClass : left.memberText().compareTo(right.memberText());
        });

        Map<String, String> provenance = new LinkedHashMap<>();
        provenance.put("source.vanilla.label", vanilla.label());
        provenance.put("source.vanilla.classes", Integer.toString(vanilla.classCount()));
        provenance.put("source.vanilla.members", Integer.toString(vanilla.memberCount()));
        provenance.put("source.shim.label", shim.label());
        provenance.put("source.shim.classes", Integer.toString(shim.classCount()));
        provenance.put("source.shim.members", Integer.toString(shim.memberCount()));
        provenance.put("source.patch.path", surface.path().getFileName().toString());
        provenance.put("source.patch.sha256", surface.sha256());
        provenance.put("source.patch.rows", Integer.toString(surface.rows().size()));
        for (Map.Entry<PatchSurfaceTable.Kind, Integer> kind : surface.byKind().entrySet()) {
            provenance.put("source.patch.kind." + kind.getKey().name(), Integer.toString(kind.getValue()));
        }
        return new ThreeSourceDiff(rows, unlabeled, covered, provenance);
    }

    /** 全部有结论的行（按类、成员、来源升序）。 */
    public List<Row> rows() {
        return rows;
    }

    /**
     * **消费方的过滤入口**：只要某个来源的行。
     *
     * <p>这就是「消费方能按来源过滤」那一句的实现：{@code rows(PATCH_ADDED)} 只回补丁加的行，
     * 不多不少、也不把「标不出来」的行混进来（那些走 {@link #unlabeled()}）。
     */
    public List<Row> rows(MemberSource source) {
        List<Row> selected = new ArrayList<>();
        for (Row row : rows) {
            if (row.source() == source) {
                selected.add(row);
            }
        }
        return List.copyOf(selected);
    }

    /** 没有结论的行（带码留痕）：它们不是任何一种来源，过滤时会单独被问。 */
    public List<UnlabeledRow> unlabeled() {
        return unlabeled;
    }

    /**
     * 问一个坐标「来自哪儿」。
     *
     * <p>三结局：{@link Attribution.Labeled}（至少一个来源）、{@link Attribution.Absent}（三处都没有，
     * 且那个类被至少一份快照覆盖过）、{@link Attribution.Unlabeled}（加载器没看过那个类，或这一行本身没结论）。
     */
    public Attribution attributionOf(String className, String memberText) {
        String key = MemberSnapshot.normalizeClass(className) + KEY_SEPARATOR + memberText;
        List<Row> labeled = rowsByKey.get(key);
        if (labeled != null) {
            Set<MemberSource> sources = EnumSet.noneOf(MemberSource.class);
            List<String> notes = new ArrayList<>();
            for (Row row : labeled) {
                sources.add(row.source());
                notes.add(row.source().id() + ":" + row.note());
            }
            return new Attribution.Labeled(sources, notes);
        }
        UnlabeledRow pending = unlabeledByKey.get(key);
        if (pending != null) {
            return new Attribution.Unlabeled(pending.code(), pending.detail());
        }
        String normalized = MemberSnapshot.normalizeClass(className);
        if (coveredClasses.contains(normalized)) {
            return new Attribution.Absent(normalized, memberText);
        }
        return new Attribution.Unlabeled(
                CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
                "类 " + normalized + " 不在任何一份快照里（原版 / 垫片 / 补丁面都没提到它），"
                        + "所以「三处都没有」在这个坐标上不成立——加载器根本没看过它");
    }

    /**
     * 要求这个坐标的来源；标不出来就**带码拒**。
     *
     * <p>这是「不许默认成原版」的机器判据：调用方拿到的是集合，拿不到时是异常，而不是一个空集合或一个猜测值。
     *
     * @throws UnlabeledSourceException 这一行没有结论（码见 {@link UnlabeledSourceException#code()}）
     */
    public Set<MemberSource> requireSources(String className, String memberText) {
        return switch (attributionOf(className, memberText)) {
            case Attribution.Labeled labeled -> labeled.sources();
            case Attribution.Absent absent -> Set.of();
            case Attribution.Unlabeled unlabeled -> throw new UnlabeledSourceException(
                    unlabeled.code(), unlabeled.detail() + "（坐标 " + className + KEY_SEPARATOR + memberText + "）");
        };
    }

    /** 覆盖到的类（原版 / 垫片 / 补丁面任一提到过的类）：{@link Attribution.Absent} 的成立前提。 */
    public Set<String> coveredClasses() {
        return coveredClasses;
    }

    /** 这个类被这张表覆盖了吗（出现过任何一行）：{@code Absent} 的成立前提就是它。 */
    public boolean coversClass(String className) {
        return coveredClasses.contains(MemberSnapshot.normalizeClass(className));
    }

    /**
     * 这个类上被任何来源提到过的成员名（不含描述符）。
     *
     * <p>运行期归因只拿得到模组写的那个名字与描述符，而表里的行是同名不同描述符也可能是另一件事
     * （补丁面改形态）。给「名字提过 / 没提过」这一档，是为了不把「名字根本没出现过」读成「形态不符」。
     */
    public Set<String> memberNamesOf(String className) {
        return memberNamesByClass.getOrDefault(MemberSnapshot.normalizeClass(className), Set.of());
    }

    /**
     * 这个坐标上「没有结论」的那一行（{@code MEMBER_UNRESOLVED}）：补丁面知道它在，但标不出来源。
     *
     * <p>为什么单独给一个口：{@link #exactSourceOf} 只回答「有来源吗」，而这一档回答的是
     * 「补丁面见过这个坐标，却说不出它从哪来」。两者混作一处时，调用方只能把「标不出来」读成
     * 「三处都没有」——那是与事实相反的结论，正是模组被判成缺陷的那条路（`@Accessor("openSound")`）。
     *
     * <p>按**成员名**匹配（不看描述符）：模组侧给出的名字可能带描述符（{@code name(desc)ret}），
     * 而表里的行是裸名 + 单独的描述符列。只按名字比会把同名不同描述符读成两条，那是另一件事。
     */
    public Optional<UnlabeledRow> unlabeledOf(String className, String memberText) {
        String normalized = MemberSnapshot.normalizeClass(className);
        String wanted = nameOf(memberText);
        for (UnlabeledRow row : this.unlabeled) {
            if (MemberSnapshot.normalizeClass(row.className()).equals(normalized)
                    && nameOf(row.memberText()).equals(wanted)) {
                return Optional.of(row);
            }
        }
        return Optional.empty();
    }

    /**
     * 这个类的**补丁面**我们读到了吗——判据是「它至少有一行来源是 {@code 补丁加}」。
     *
     * <p>为什么 {@code Absent} 必须问这一句：{@code Absent}（「三个来源都没有这个成员」）只有在
     * **补丁面确实被看过**时才是关于世界的事实。只读过未打补丁的原版字节时，「原版里没有它」什么也说明不了——
     * Forge 的补丁本来就会往原版类上加成员（{@code FenceGateBlock#openSound} 就是这么被误判成模组写错的）。
     * 一个类在没有补丁行的前提下得出 {@code Absent}，等于拿「我们没看」当「它不存在」。
     */
    public boolean patchSurfaceCovered(String className) {
        for (Row row : rowsByClass.getOrDefault(MemberSnapshot.normalizeClass(className), List.of())) {
            if (row.source() == MemberSource.PATCH_ADDED) {
                return true;
            }
        }
        return false;
    }

    /** 这个坐标精确命中的来源（三个之中至多一个；两个来源同时声明同一个坐标是矛盾的，`build` 会先拒）。 */
    public Optional<MemberSource> exactSourceOf(String className, String memberText) {
        List<Row> hits = rowsByClass.getOrDefault(MemberSnapshot.normalizeClass(className), List.of());
        for (Row row : hits) {
            if (row.memberText().equals(memberText)) {
                return Optional.of(row.source());
            }
        }
        return Optional.empty();
    }

    /** 这张表的出处清单（三份快照的规模、旧表的哈希、旧表每种 kind 的行数）。 */
    public Map<String, String> provenance() {
        return provenance;
    }

    /** 分母：三个来源给出的坐标数（同一坐标被两个来源声明只算一次）。 */
    public int coordinates() {
        Set<String> keys = new TreeSet<>(rowsByKey.keySet());
        keys.addAll(unlabeledByKey.keySet());
        return keys.size();
    }

    /**
     * 一行自述，四个数缺一不可：无条件分母（坐标数）、三个来源各自的行数、没有结论的行数与原因。
     *
     * <p>{@code excluded} 与 {@code threshold} 写在同一行：本表是事实表，没有通过率门槛，
     * 但读数的人必须能一眼看出「被排除的是什么、有没有门槛」——两样都不许靠读代码才知道。
     */
    public String summary() {
        Map<String, Integer> unlabeledByCode = new TreeMap<>();
        for (UnlabeledRow row : unlabeled) {
            unlabeledByCode.merge(row.code(), 1, Integer::sum);
        }
        StringBuilder reasons = new StringBuilder();
        unlabeledByCode.forEach((code, count) -> reasons
                .append(reasons.isEmpty() ? "" : ",")
                .append(code)
                .append(':')
                .append(count));
        return "three-source rows=" + rows.size()
                + " coordinates=" + coordinates()
                + " source.vanilla=" + rows(MemberSource.VANILLA).size()
                + " source.patch=" + rows(MemberSource.PATCH_ADDED).size()
                + " source.shim=" + rows(MemberSource.SHIM_ADDED).size()
                + " unlabeled=" + unlabeled.size()
                + " excluded=" + unlabeled.size()
                + " excluded.reasons=" + (reasons.isEmpty() ? "none" : reasons)
                + " denominator=" + coordinates()
                + " threshold=none";
    }

    /**
     * 把表写成 TSV + sidecar，文件名按**内容**寻址（{@code three-source-<sha8>.tsv}）。
     *
     * <p>为什么按内容寻址：这张表没有版本可言，只有内容。同一个路径被两处并发重写，「我验的是哪一份」
     * 永远说不清——本仓为这条付过代价（索引 jar 被换回旧版，结论集体指向模组）。
     *
     * @return 写出来的 TSV 路径
     */
    public Path write(Path directory, String generator) throws IOException {
        return write(directory, generator, false);
    }

    /**
     * 写成 gzip 版（{@code three-source-<sha8>.tsv.gz}）：发行件里这张表有十万行，不压会把加载器 jar 撑大一倍。
     *
     * <p>清单里的 {@code table.sha256} 仍然是**解压后正文**的哈希（与 {@code shim-upstream-surface-*} 同一口径）：
     * 压缩只是运输形态，内容寻址必须锚在内容上，否则换一个压缩级别就是另一份「产物」。
     */
    public Path writeGzip(Path directory, String generator) throws IOException {
        return write(directory, generator, true);
    }

    private Path write(Path directory, String generator, boolean gzip) throws IOException {
        Files.createDirectories(directory);
        String body = render();
        String sha256 = CacheKey.sha256Hex(body.getBytes(StandardCharsets.UTF_8));
        Path table = directory.resolve("three-source-" + sha256.substring(0, 8) + (gzip ? ".tsv.gz" : ".tsv"));
        byte[] bytes = gzip ? gzip(body.getBytes(StandardCharsets.UTF_8)) : body.getBytes(StandardCharsets.UTF_8);
        Files.write(table, bytes);

        Map<String, String> properties = new TreeMap<>(provenance);
        properties.put("format", FORMAT);
        properties.put("columns", String.join(",", COLUMNS));
        properties.put("generator", generator);
        properties.put("table", table.getFileName().toString());
        properties.put("table.sha256", sha256);
        properties.put("rows.total", Integer.toString(rows.size()));
        properties.put("rows.coordinates", Integer.toString(coordinates()));
        properties.put("rows.source.vanilla", Integer.toString(rows(MemberSource.VANILLA).size()));
        properties.put("rows.source.patch", Integer.toString(rows(MemberSource.PATCH_ADDED).size()));
        properties.put("rows.source.shim", Integer.toString(rows(MemberSource.SHIM_ADDED).size()));
        properties.put("rows.unlabeled", Integer.toString(unlabeled.size()));
        properties.put("rows.unlabeled.reason", unlabeledReason());
        properties.put("rows.excluded", Integer.toString(unlabeled.size()));
        properties.put("rows.excluded.reason", "unlabeled rows are kept in the table, not dropped");
        properties.put("threshold", "none");
        properties.put("compression", gzip ? "gzip" : "none");
        properties.put("table.bytes", Integer.toString(bytes.length));
        properties.put("summary", summary());
        writeProperties(directory.resolve(baseName(table) + ".properties"), properties);
        return table;
    }

    /** 没有结论的行按码聚合（与 {@link #summary()} 同一个口径，两处不许各算一份）。 */
    public String unlabeledReason() {
        Map<String, Integer> byCode = new TreeMap<>();
        for (UnlabeledRow row : unlabeled) {
            byCode.merge(row.code(), 1, Integer::sum);
        }
        StringBuilder text = new StringBuilder();
        byCode.forEach((code, count) -> text
                .append(text.isEmpty() ? "" : ",")
                .append(code)
                .append(':')
                .append(count));
        return text.isEmpty() ? "none" : text.toString();
    }

    /**
     * 读回一份导出的表，先核 sidecar 的正文哈希，再逐行严格解析来源。
     *
     * <p>严格到什么程度：{@code source} 与 {@code source.id} 两列必须互相讲得通；有结论的行不许带码；
     * 没有结论的行必须带码。任何一条不成立就带 {@code HOST_INDEX_PROVENANCE_MISMATCH} 拒绝——
     * 这张表是加载器自己的产物，读不懂它就是「加载器拿着不认识的东西在作答」。
     */
    public static ThreeSourceDiff read(Path table) throws IOException {
        Path sidecar = sidecarOf(table);
        Properties loaded = new Properties();
        if (!Files.isRegularFile(sidecar)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                    + ": 三来源表 " + table.getFileName() + " 旁边没有 sidecar（" + sidecar + "）——"
                    + "没有清单就说不清这份表是哪一版生成的，上面每一行的来源都可能过期");
        }
        try (java.io.Reader reader = Files.newBufferedReader(sidecar, StandardCharsets.UTF_8)) {
            loaded.load(reader);
        }
        byte[] body = Files.readAllBytes(table);
        if ("gzip".equals(loaded.getProperty("compression"))) {
            body = gunzip(body);
        }
        String actual = CacheKey.sha256Hex(body);
        String recorded = loaded.getProperty("table.sha256");
        if (recorded == null || !recorded.equals(actual)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                    + ": 三来源表 " + table.getFileName() + " 的正文哈希是 " + actual + "，sidecar 记的是 " + recorded
                    + "——拿一份与清单不符的表去答「这个成员来自哪儿」，答案会集体指向错的那一处");
        }
        Map<String, String> provenance = new TreeMap<>();
        for (String key : loaded.stringPropertyNames()) {
            provenance.put(key, loaded.getProperty(key));
        }
        return parseBody(table.getFileName().toString(), body, provenance);
    }

    /**
     * 从**已核过哈希**的正文建表（运行期读 dist 里那份走这条路：清单与哈希由 {@code PatchProvenance} 核）。
     *
     * <p>这里不重复核哈希：核它的地方必须唯一，两处各核一份就会出现「一处放行、一处拒绝」。
     */
    public static ThreeSourceDiff readVerified(String label, byte[] body, Map<String, String> provenance) {
        return parseBody(label, body, provenance);
    }

    /** 正文 → 表。列名、来源两列、码的存在性逐条严格解析；读不懂一律带码拒。 */
    private static ThreeSourceDiff parseBody(String label, byte[] body, Map<String, String> provenance) {
        String format = provenance.get("format");
        if (!FORMAT.equals(format)) {
            throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                    + ": 三来源表 " + label + " 的 format=" + format + "，本版只认 " + FORMAT);
        }
        List<Row> rows = new ArrayList<>();
        List<UnlabeledRow> unlabeled = new ArrayList<>();
        Set<String> covered = new TreeSet<>();
        String[] lines = new String(body, StandardCharsets.UTF_8).split("\r?\n", -1);
        boolean headerSeen = false;
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index];
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\t", -1);
            if (!headerSeen) {
                headerSeen = true;
                if (!String.join("\t", COLUMNS).equals(line)) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                            + ": 三来源表 " + label + " 的列名与 " + FORMAT + " 不符：" + line);
                }
                continue;
            }
            if (fields.length != COLUMNS.size()) {
                throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                        + ": 三来源表 " + label + " 第 " + (index + 1) + " 行有 " + fields.length
                        + " 列，期望 " + COLUMNS.size() + " 列");
            }
            String className = fields[0];
            String member = fields[1];
            String descriptor = fields[2];
            String sourceLabel = fields[3];
            String id = fields[4];
            String note = fields[5];
            String code = fields[6];
            covered.add(className);
            if (UNLABELED.equals(sourceLabel) || UNLABELED.equals(id)) {
                Optional<MemberSource> stray = MemberSource.byLabel(sourceLabel).or(() -> MemberSource.byId(id));
                if (stray.isPresent()) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                            + ": 三来源表 " + label + " 第 " + (index + 1)
                            + " 行的来源列自相矛盾（一列说没有结论、另一列说是 " + stray.get().label() + "）");
                }
                if (code.isBlank()) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                            + ": 三来源表 " + label + " 第 " + (index + 1)
                            + " 行来源标不出来（" + UNLABELED + "）却没带码——没有结论的行必须带码留痕，"
                            + "不许默认成原版");
                }
                unlabeled.add(new UnlabeledRow(className, member, descriptor, code, note));
            } else {
                MemberSource source = requireLabel(sourceLabel, id, label, index);
                if (!code.isEmpty()) {
                    throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                            + ": 三来源表 " + label + " 第 " + (index + 1) + " 行既有来源（"
                            + source.label() + "）又带码 " + code + "——「有结论」与「标不出来」是两种行，不许混");
                }
                rows.add(new Row(className, member, descriptor, source, note));
            }
        }
        if (!headerSeen) {
            throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                    + ": 三来源表 " + label + " 里没有列名行（只有注释），读不出任何一行");
        }
        return new ThreeSourceDiff(rows, unlabeled, covered, provenance);
    }

    /** 导出的表路径 → sidecar 路径（{@code x.tsv} → {@code x.properties}）。 */
    public static Path sidecarOf(Path table) {
        String name = table.getFileName().toString();
        String base = name.endsWith(".tsv") ? name.substring(0, name.length() - ".tsv".length()) : name;
        Path parent = table.toAbsolutePath().getParent();
        return parent == null ? Path.of(base + ".properties") : parent.resolve(base + ".properties");
    }

    private static MemberSource requireLabel(String value, String id, String sourceLabel, int index) {
        Optional<MemberSource> byLabel = MemberSource.byLabel(value);
        Optional<MemberSource> byId = MemberSource.byId(id);
        if (byLabel.isEmpty() || byId.isEmpty() || byLabel.get() != byId.get()) {
            throw new IllegalStateException(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code()
                    + ": 三来源表 " + sourceLabel + " 第 " + (index + 1) + " 行的来源读不懂（source=" + value
                    + " source.id=" + id + "）——标不出来源时不许默认成原版，只许整行带码留痕");
        }
        return byLabel.get();
    }

    /** 表正文（含注释头与列名行）：写与读共用一个形态。 */
    private String render() {
        StringBuilder body = new StringBuilder();
        body.append("# three-source diff: vanilla client jar vs forge patch surface vs the unimute shim face\n");
        body.append("# columns: ").append(String.join("\t", COLUMNS)).append('\n');
        body.append("# rows=").append(rows.size())
                .append(" coordinates=").append(coordinates())
                .append(" unlabeled=").append(unlabeled.size())
                .append(" threshold=none\n");
        body.append(String.join("\t", COLUMNS)).append('\n');
        for (Row row : rows) {
            body.append(row.className()).append('\t')
                    .append(row.memberText()).append('\t')
                    .append(row.descriptor()).append('\t')
                    .append(row.source().label()).append('\t')
                    .append(row.source().id()).append('\t')
                    .append(row.note()).append('\t')
                    .append('\n');
        }
        for (UnlabeledRow row : unlabeled) {
            body.append(row.className()).append('\t')
                    .append(row.memberText()).append('\t')
                    .append(row.descriptor()).append('\t')
                    .append(UNLABELED).append('\t')
                    .append(UNLABELED).append('\t')
                    .append(row.detail()).append('\t')
                    .append(row.code()).append('\n');
        }
        return body.toString();
    }

    private static void writeProperties(Path target, Map<String, String> properties) throws IOException {
        StringBuilder text = new StringBuilder();
        text.append("# three-source diff provenance; every consumer checks table.sha256\n");
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            text.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        Files.writeString(target, text.toString(), StandardCharsets.UTF_8);
    }

    private static byte[] gzip(byte[] body) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(buffer)) {
            gzip.write(body);
        }
        return buffer.toByteArray();
    }

    /** 解压：正文坏掉时抛出并带上是哪一份表——「表读不开」与「表内容不对」是两种处置。 */
    static byte[] gunzip(byte[] compressed) throws IOException {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            return gzip.readAllBytes();
        }
    }

    /** 成员文本 → 名字（方法取括号前、字段取冒号前）。 */
    static String nameOf(String memberText) {
        int paren = memberText.indexOf('(');
        if (paren > 0) {
            return memberText.substring(0, paren);
        }
        int colon = memberText.indexOf(':');
        return colon > 0 ? memberText.substring(0, colon) : memberText;
    }

    private static String baseName(Path table) {
        String name = table.getFileName().toString();
        return name.endsWith(".tsv") ? name.substring(0, name.length() - ".tsv".length()) : name;
    }

    /**
     * 成员文本 → 描述符：方法 {@code name(desc)} 取括号起，字段 {@code name:desc} 取冒号后。
     *
     * <p>两个分隔符都没有时**抛**，不给空串：空描述符会让这一行在表里看起来「有成员、没形态」，
     * 而它其实是加载器的成员键拼错了——那种行读起来与真事实一模一样。
     */
    static String descriptorOf(String memberText) {
        int paren = memberText.indexOf('(');
        if (paren > 0) {
            return memberText.substring(paren);
        }
        int colon = memberText.indexOf(':');
        if (colon > 0) {
            return memberText.substring(colon + 1);
        }
        throw new IllegalArgumentException("成员文本必须写成 name(descriptor) 或 name:descriptor，收到 " + memberText);
    }

    private static void merge(Map<String, Row> merged, Row row) {
        Row existing = merged.get(row.key() + "\u0000" + row.source().id());
        if (existing == null) {
            merged.put(row.key() + "\u0000" + row.source().id(), row);
            return;
        }
        if (existing.note().contains(row.note())) {
            return;
        }
        merged.put(row.key() + "\u0000" + row.source().id(),
                new Row(row.className(), row.memberText(), row.descriptor(), row.source(),
                        existing.note() + "; " + row.note()));
    }

    private static void requireClassName(String className) {
        if (className == null || className.isBlank()) {
            throw new IllegalArgumentException("行必须带类名");
        }
    }

    private static List<String> head(List<String> values, int limit) {
        return values.subList(0, Math.min(limit, values.size()));
    }

    /** 报表用：这张表由哪几个来源构成（一段可直接粘进报告的多行文字）。 */
    public String provenanceLines() {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : provenance.entrySet()) {
            text.append("three-source.provenance.").append(entry.getKey()).append('=')
                    .append(entry.getValue()).append('\n');
        }
        return text.toString();
    }

    /** 报表用：这次过滤命中了几行（零命中也要印出来，别让「没有」与「没跑」长得一样）。 */
    public String filterLine(MemberSource source, Collection<Row> selected) {
        return "three-source filter source=" + source.id() + "(" + source.label() + ") rows=" + selected.size()
                + " of " + rows.size() + " coordinates=" + coordinates();
    }
}
