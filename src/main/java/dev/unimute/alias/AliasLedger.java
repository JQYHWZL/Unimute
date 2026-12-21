package dev.unimute.alias;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 别名查询的记录表：<b>每一次查询都进这里，未命中必然留下一行。</b>
 *
 * <h2>为什么查询要经过记录表，而不是让调用方自己判完再记</h2>
 *
 * <p>「未命中必须留一行」如果靠调用方自觉，就会有第三个调用方忘了写。这里的做法是：调用方只调
 * {@link #resolve} / {@link #translate}，<b>这两条路里就带着记录</b>；返回值仍然是三档结局，
 * 谁想拿结果做事就按分支处理。漏记在结构上不可能发生。
 *
 * <h2>命中率怎么报，才不会自己骗自己</h2>
 *
 * <p>{@link #tally()} 一定同时给三样：
 * <ol>
 *   <li><b>无条件分母</b> {@code considered=}：递进来查的每一条都算，包括我们后来排除的；</li>
 *   <li><b>被排除件数</b> {@code excluded=} 与排除理由分布：原版命名空间、模组自有包名这些根本不在
 *       别名范围内，把它们留在分母里是为了不让「我们只挑了认得的来算」这种口径出现；</li>
 *   <li><b>在范围内的分母</b> {@code in_scope_denominator=}：给第二个比率，读者能看出排除影响了多少。</li>
 * </ol>
 *
 * <p>只报其中一个的报表一律不完整：只报 {@code considered} 会把原版的量算成我们的失败，
 * 只报 {@code in_scope} 则是自己划分母——那正是「无条件分母」要防的事。
 *
 * <p>去重：同一个 (kind, 原文, 原因) 只留一条记录（查询可能每帧发生），但<b>计数仍按次</b>——
 * 记录表是给人读的，计数是给比率用的，两件事不该因为去重而互相污染。
 */
public final class AliasLedger {

    private final AliasTable table;
    private final List<AliasMiss> misses = new ArrayList<>();
    private final Set<String> missKeys = new LinkedHashSet<>();
    private final Map<AliasMissReason, Integer> missesByReason = new EnumMap<>(AliasMissReason.class);
    private final Map<String, Integer> excludedByReason = new LinkedHashMap<>();
    private int considered;
    private int hit;
    private int excluded;

    public AliasLedger(AliasTable table) {
        if (table == null) {
            throw new IllegalArgumentException("ledger.table 不许为 null（没有表就没有可查的东西）");
        }
        this.table = table;
    }

    /** 随包那张表的记录。 */
    public static AliasLedger catalog() {
        return new AliasLedger(AliasTable.catalog());
    }

    public AliasTable table() {
        return table;
    }

    /** 查一次并记录（标签要给注册表：同一个写法在两个注册表上各有一个）。 */
    public AliasResolution resolve(SemanticKind kind, String scope, String spelling) {
        AliasResolution resolution = table.resolve(kind, scope, spelling);
        record(resolution);
        return resolution;
    }

    /** 类与成员的查询（没有作用域）。 */
    public AliasResolution resolve(SemanticKind kind, String spelling) {
        AliasResolution resolution = table.resolve(kind, spelling);
        record(resolution);
        return resolution;
    }

    /** 换一次写法并记录（方向：{@code spelling} 所在体系 → {@code target}）。 */
    public AliasResolution translate(SemanticKind kind, String scope, String spelling, AliasNotation target) {
        AliasResolution resolution = table.translate(kind, scope, spelling, target);
        record(resolution);
        return resolution;
    }

    /** 类与成员的换算（没有作用域）。 */
    public AliasResolution translate(SemanticKind kind, String spelling, AliasNotation target) {
        AliasResolution resolution = table.translate(kind, spelling, target);
        record(resolution);
        return resolution;
    }

    private void record(AliasResolution resolution) {
        considered++;
        switch (resolution) {
            case AliasResolution.Hit hit -> this.hit++;
            case AliasResolution.Miss miss -> {
                missesByReason.merge(miss.miss().reason(), 1, Integer::sum);
                if (missKeys.add(miss.miss().key())) {
                    misses.add(miss.miss());
                }
            }
            case AliasResolution.NotAliased notAliased -> {
                excluded++;
                excludedByReason.merge(notAliased.because(), 1, Integer::sum);
            }
        }
    }

    /** 未命中行（去重后，按首次出现顺序）。 */
    public List<String> lines() {
        List<String> lines = new ArrayList<>(misses.size());
        for (AliasMiss miss : misses) {
            lines.add(miss.line());
        }
        return List.copyOf(lines);
    }

    /** 记下来的未命中（结构化形态；记录表之外还要按原因聚合时读它）。 */
    public List<AliasMiss> misses() {
        return List.copyOf(misses);
    }

    public int considered() {
        return considered;
    }

    public int hit() {
        return hit;
    }

    public int missed() {
        return considered - hit - excluded;
    }

    public int excluded() {
        return excluded;
    }

    public Map<AliasMissReason, Integer> missesByReason() {
        return Map.copyOf(missesByReason);
    }

    public Map<String, Integer> excludedByReason() {
        return Map.copyOf(excludedByReason);
    }

    /**
     * 两行读数：一次查询的全貌。
     *
     * <p>第一行是绝对数（四种结局各多少、未命中按原因分栏、排除按理由分栏）；
     * 第二行是两个比率，<b>无条件分母与在范围内分母并列</b>。分母为 0 时比率写 {@code n/a}，
     * 不写 0%——「一条都没查」与「一条都没命中」是两件事。
     */
    public String tally() {
        StringBuilder counts = new StringBuilder("alias-tally considered=").append(considered)
                .append(" hit=").append(hit)
                .append(" miss=").append(missed())
                .append(" malformed=").append(reasonCount(AliasMissReason.MALFORMED))
                .append(" not_in_table=").append(reasonCount(AliasMissReason.NOT_IN_TABLE))
                .append(" no_counterpart=").append(reasonCount(AliasMissReason.NO_COUNTERPART))
                .append(" excluded=").append(excluded)
                .append(" excluded_reasons:").append(reasons(excludedByReason));
        int inScope = considered - excluded;
        return counts + "\n"
                + "alias-hit-rate hit=" + hit
                + " considered=" + considered
                + " rate=" + rate(hit, considered)
                + " in_scope_denominator=" + inScope
                + " in_scope_rate=" + rate(hit, inScope)
                + " excluded=" + excluded
                + " excluded_reasons:" + reasons(excludedByReason);
    }

    private int reasonCount(AliasMissReason reason) {
        return missesByReason.getOrDefault(reason, 0);
    }

    private static String reasons(Map<String, Integer> byReason) {
        if (byReason.isEmpty()) {
            // 「没有排除」要自己说 0：空着一栏，读者分不出「没排除」与「没数」。
            return "-";
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Integer> entry : byReason.entrySet()) {
            if (!text.isEmpty()) {
                text.append(", ");
            }
            text.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return text.toString();
    }

    private static String rate(int numerator, int denominator) {
        if (denominator <= 0) {
            return "n/a（分母为 0：一条都没查，比率没有意义）";
        }
        return String.format(Locale.ROOT, "%.1f%%", 100.0 * numerator / denominator);
    }
}
