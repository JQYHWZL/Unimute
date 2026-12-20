package dev.unimute.alias;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 别名表：可枚举、可导出、可查。**全仓只有这一份「哪种写法等于哪个语义」的判据。**
 *
 * <h2>为什么只许一处</h2>
 *
 * <p>转换侧（把模组写的 {@code c:iron_ingots} 换成宿主认的那一种）与判定侧（这段写法我们认不认、两种写法是不是
 * 同一个语义）如果各写一份对照，两处必然漂移：一处加了新行、另一处没加，症状是「转换过去了、判定说不认识」，
 * 或者反过来——同一次启动里同一条标签既是「已处理」又是「未收录」。所以两侧都只调 {@link #resolve} /
 * {@link #translate}，表外的任何地方不许出现 {@code c:} ↔ {@code forge:} 的对照。
 *
 * <h2>表是数据，不是分支</h2>
 *
 * <p>加一条别名 = 加一行数据（{@link ShippedAliases}），这里一行代码都不用动。反过来说，这里也不许出现
 * 「如果命名空间是 c 就……」这类特判——那等于把表又写了一遍。
 *
 * <h2>身份是四元组，不是写法</h2>
 *
 * <p>查表键是 {@code (kind, 作用域, 写法体系, 写法)}。作用域只对标签有意义（{@code items} / {@code blocks} / …），
 * 因为同一个 {@code c:wooden_barrels} 在两个注册表上各有一个；类与成员的作用域是空串。
 * 少了作用域这一维，造表时就会撞上「同一个写法指向两个不同语义」，而那是必须当场炸掉的形态。
 *
 * <h2>完整性在造表时验，不在查表时猜</h2>
 *
 * <p>同一个键出现两条、或同一个语义在同一体系里登记了两种写法，造表即抛：
 * 这两种形态都会让「查到一个确定答案」变成「查到哪一个」。
 */
public final class AliasTable {

    /** 查表键：kind + 作用域 + 写法体系 + 规范写法。 */
    private record Key(SemanticKind kind, String scope, AliasNotation notation, String spelling) {}

    private final List<AliasRow> rows;
    private final Map<Key, AliasRow> bySpelling;
    private final Map<String, List<AliasRow>> bySemantic;
    private final Map<SemanticKind, Integer> countByKind;

    private AliasTable(List<AliasRow> rows) {
        this.rows = List.copyOf(rows);
        this.bySpelling = index(this.rows);
        this.bySemantic = groupBySemantic(this.rows);
        Map<SemanticKind, Integer> counts = new LinkedHashMap<>();
        for (SemanticKind kind : SemanticKind.values()) {
            counts.put(kind, (int) this.rows.stream().filter(row -> row.kind() == kind).count());
        }
        this.countByKind = Map.copyOf(counts);
    }

    /**
     * 造一张表并逐条验完整性。
     *
     * @param rows 全部别名行（顺序不影响查询，导出时按 (kind, 作用域, notation, 写法) 排序）
     */
    public static AliasTable of(List<AliasRow> rows) {
        if (rows == null) {
            throw new IllegalArgumentException("rows 不许为 null（空表要给空 List）");
        }
        return new AliasTable(rows);
    }

    /** 随包发布的表。 */
    public static AliasTable catalog() {
        return Holder.TABLE;
    }

    private static final class Holder {
        private static final AliasTable TABLE = AliasTable.of(ShippedAliases.rows());
    }

    private static Map<Key, AliasRow> index(List<AliasRow> rows) {
        Map<Key, AliasRow> index = new HashMap<>();
        for (AliasRow row : rows) {
            Key key = new Key(row.kind(), row.scope(), row.notation(), row.spelling());
            AliasRow previous = index.putIfAbsent(key, row);
            if (previous != null) {
                throw new IllegalArgumentException(AliasCodes.TABLE_DUPLICATE + ": kind=" + row.kind().id()
                        + " scope=" + row.scope() + " notation=" + row.notation().id()
                        + " spelling=" + row.spelling()
                        + " 同时指向 " + previous.semantic() + " 与 " + row.semantic()
                        + "；同一个写法只能有一个语义");
            }
        }
        return Map.copyOf(index);
    }

    private static Map<String, List<AliasRow>> groupBySemantic(List<AliasRow> rows) {
        Map<String, List<AliasRow>> grouped = new LinkedHashMap<>();
        Map<String, Set<AliasNotation>> seen = new HashMap<>();
        for (AliasRow row : rows) {
            String slot = row.kind().id() + "\u0000" + row.scope() + "\u0000" + row.semantic();
            Set<AliasNotation> notations = seen.computeIfAbsent(slot, key -> new LinkedHashSet<>());
            if (!notations.add(row.notation())) {
                throw new IllegalArgumentException(AliasCodes.TABLE_AMBIGUOUS + ": kind=" + row.kind().id()
                        + " semantic=" + row.semantic() + " 在 " + row.notation().id()
                        + " 里登记了不止一种写法；同一语义在同一体系里只能有一种写法");
            }
            grouped.computeIfAbsent(slot, key -> new ArrayList<>()).add(row);
        }
        return Map.copyOf(grouped);
    }

    /** 全部行，按 (kind, 作用域, notation, 写法) 排序——导出与用例都读这一份，顺序是确定的。 */
    public List<AliasRow> rows() {
        List<AliasRow> sorted = new ArrayList<>(rows);
        sorted.sort((left, right) -> {
            int byKind = left.kind().compareTo(right.kind());
            if (byKind != 0) {
                return byKind;
            }
            int byScope = left.scope().compareTo(right.scope());
            if (byScope != 0) {
                return byScope;
            }
            int byNotation = left.notation().compareTo(right.notation());
            return byNotation != 0 ? byNotation : left.spelling().compareTo(right.spelling());
        });
        return List.copyOf(sorted);
    }

    public List<AliasRow> rows(SemanticKind kind) {
        return rows().stream().filter(row -> row.kind() == kind).toList();
    }

    public int size() {
        return rows.size();
    }

    public int size(SemanticKind kind) {
        return countByKind.getOrDefault(kind, 0);
    }

    /** 某个 kind 的全部语义 id，排序后返回（枚举用）。 */
    public List<String> semantics(SemanticKind kind) {
        Set<String> found = new TreeSet<>();
        for (AliasRow row : rows) {
            if (row.kind() == kind) {
                found.add(row.semantic());
            }
        }
        return List.copyOf(found);
    }

    /** 一个语义的全部行；没有就返回空表（「这个体系没有这种写法」由 {@link #translate} 判成未命中）。 */
    public List<AliasRow> rowsOf(SemanticKind kind, String scope, String semantic) {
        List<AliasRow> found = bySemantic.get(kind.id() + "\u0000" + scope + "\u0000" + semantic);
        return found == null ? List.of() : found;
    }

    /** 类与成员的查询（它们没有作用域）。标签必须走带作用域的重载。 */
    public AliasResolution resolve(SemanticKind kind, String spelling) {
        if (kind == SemanticKind.TAG) {
            throw new IllegalArgumentException("标签的身份是 (注册表, 写法)：还要给 scope（items/blocks/…），"
                    + "否则 c:wooden_barrels 在 items 与 blocks 上分不清");
        }
        return resolve(kind, "", spelling);
    }

    /**
     * 这一段写法认不认得。
     *
     * <p>顺序是硬的：<b>先判语法，再判覆盖范围，最后查表</b>。
     *
     * @param scope 标签是注册表 id（{@code items} / {@code blocks} / …）；类与成员给空串
     */
    public AliasResolution resolve(SemanticKind kind, String scope, String spelling) {
        if (scope == null) {
            throw new IllegalArgumentException("scope 不许为 null（类与成员给空串）");
        }
        Spelling.Verdict verdict = Spelling.check(kind, spelling);
        if (verdict instanceof Spelling.Verdict.Malformed malformed) {
            return new AliasResolution.Miss(new AliasMiss(kind, scope, spelling, AliasMissReason.MALFORMED,
                    malformed.detail()));
        }
        String canonical = ((Spelling.Verdict.Ok) verdict).canonical();
        AliasNotation notation = AliasNotation.notationOf(kind, canonical);
        if (notation == null) {
            // 排除理由写成短码：它进 tally 的 excluded_reasons: 那一栏，长句子会把读数挤掉。
            String because = kind == SemanticKind.TAG
                    ? "namespace-not-cross-loader"
                    : "package-prefix-not-covered";
            return new AliasResolution.NotAliased(kind, spelling, because);
        }
        AliasRow row = bySpelling.get(new Key(kind, scope, notation, canonical));
        if (row == null) {
            return new AliasResolution.Miss(new AliasMiss(kind, scope, spelling, AliasMissReason.NOT_IN_TABLE,
                    "体系 " + notation.id() + " 已覆盖，表里没有这一条"));
        }
        return new AliasResolution.Hit(row);
    }

    /** 类与成员的换算（没有作用域）。 */
    public AliasResolution translate(SemanticKind kind, String spelling, AliasNotation target) {
        if (kind == SemanticKind.TAG) {
            throw new IllegalArgumentException("标签的换算要知道注册表：请走 translate(kind, scope, spelling, target)");
        }
        return translate(kind, "", spelling, target);
    }

    /**
     * 把一段写法换成目标体系里的写法——<b>转换侧的唯一入口</b>。
     *
     * <p>它不自己再查一遍表：先走 {@link #resolve}（语法、覆盖范围、查表全在那一处），
     * 再按语义 id 找目标体系那一行。分开写两份，就会出现「转换认识、判定不认识」。
     *
     * @param target 目标写法体系；与源体系相同时返回同一行
     */
    public AliasResolution translate(SemanticKind kind, String scope, String spelling, AliasNotation target) {
        if (target == null) {
            throw new IllegalArgumentException("translate.target 不许为 null：没有目标体系就没有方向");
        }
        AliasResolution resolved = resolve(kind, scope, spelling);
        return switch (resolved) {
            case AliasResolution.Hit hit -> counterpart(kind, hit.row(), target);
            case AliasResolution.Miss miss -> miss;
            case AliasResolution.NotAliased none -> none;
        };
    }

    private AliasResolution counterpart(SemanticKind kind, AliasRow source, AliasNotation target) {
        for (AliasRow row : rowsOf(kind, source.scope(), source.semantic())) {
            if (row.notation() == target) {
                return new AliasResolution.Hit(row);
            }
        }
        return new AliasResolution.Miss(new AliasMiss(kind, source.scope(), source.spelling(),
                AliasMissReason.NO_COUNTERPART,
                "语义 " + source.semantic() + " 在 " + target.id() + " 的写法体系里没有登记（依据见 "
                        + source.basis().evidence() + "）"));
    }

    /**
     * 导出：一段稳定的 TSV 文本，带表头与每一行的来源依据。
     *
     * <p>表头里 {@code rows=} 与各 kind 的条数是<b>自证</b>：导出的文件被别的线程/脚本读走时，
     * 「这份表覆盖了什么」不必靠读代码去猜。
     */
    public String export() {
        List<AliasRow> sorted = rows();
        StringBuilder text = new StringBuilder();
        text.append("# unimute-alias-table/1\n");
        text.append("# rows=").append(sorted.size())
                .append(" tag=").append(size(SemanticKind.TAG))
                .append(" class=").append(size(SemanticKind.CLASS))
                .append(" member=").append(size(SemanticKind.MEMBER))
                .append('\n');
        text.append("# 列：kind\tscope\tnotation\tspelling\tsemantic\tspec\tversion\tevidence\n");
        for (AliasRow row : sorted) {
            text.append(row.exportLine()).append('\n');
        }
        return text.toString();
    }
}
