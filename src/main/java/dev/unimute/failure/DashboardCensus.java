package dev.unimute.failure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 一批制品的仪表口径统计：三桶件数与「加载器自己的问题率」。产物头部那一行与统计命令读的是同一份事实。
 *
 * <p>为什么件数而不是拒绝条数：主仪表问的是「45 件里有几件是我们的债」。一件制品可能背五条拒绝、
 * 也可能背零条只有缺口，按条数算会让一个多报错码的制品顶五件——分母是件，分子必须也是件。
 *
 * <p>三条不变量（构造即校验）：
 * <ul>
 *   <li>{@link #artifacts()} 恒等于 {@link #clean()} + 三桶之和；</li>
 *   <li>没有判决的件不进本类——「没跑起来」既不是通过、也不是任何一桶（{@code 未取到} 不许折成 0）；</li>
 *   <li>{@link #ourDebtRatio()} 的分母是<b>全部</b>判决件（含干净通过），不是「非通过件」：
 *       换成后一种口径，我们拒得越多分母越小，比率反而好看。</li>
 * </ul>
 */
public record DashboardCensus(
        int clean, int ourDebt, int modDefect, int conflict, int disagreements) {

    public DashboardCensus {
        if (clean < 0 || ourDebt < 0 || modDefect < 0 || conflict < 0 || disagreements < 0) {
            throw new IllegalArgumentException("仪表计数不得为负: clean=" + clean + " ourDebt=" + ourDebt
                    + " modDefect=" + modDefect + " conflict=" + conflict + " disagreements=" + disagreements);
        }
    }

    /** 一件已判决的制品：名字 + 归因结论。 */
    public record Item(String artifact, DashboardBucket.Verdict verdict) {
        public Item {
            Objects.requireNonNull(artifact, "item.artifact 不得为空");
            Objects.requireNonNull(verdict, "item.verdict 不得为空");
            if (artifact.isBlank()) {
                throw new IllegalArgumentException("item.artifact 不得为空白");
            }
        }
    }

    /**
     * 按件统计。
     *
     * @throws IllegalArgumentException 列表为空引用或含空元素
     */
    public static DashboardCensus of(List<Item> items) {
        Objects.requireNonNull(items, "制品列表不得为空引用");
        int clean = 0;
        int disagreements = 0;
        Map<DashboardBucket, Integer> counts = new EnumMap<>(DashboardBucket.class);
        for (DashboardBucket bucket : DashboardBucket.values()) {
            counts.put(bucket, 0);
        }
        for (Item item : items) {
            Objects.requireNonNull(item, "制品列表不得含空元素：一件没判决的制品要写「未判决」，不是空指针");
            disagreements += item.verdict().disagreements();
            if (item.verdict().bucket().isEmpty()) {
                clean++;
                continue;
            }
            counts.merge(item.verdict().bucket().orElseThrow(), 1, Integer::sum);
        }
        return new DashboardCensus(
                clean, counts.get(DashboardBucket.OUR_DEBT), counts.get(DashboardBucket.MOD_DEFECT),
                counts.get(DashboardBucket.CONFLICT), disagreements);
    }

    /** 已判决的件数。 */
    public int artifacts() {
        return clean + ourDebt + modDefect + conflict;
    }

    /** 三桶 → 件数；顺序固定为 {@link DashboardBucket} 的声明顺序。 */
    public Map<DashboardBucket, Integer> byBucket() {
        Map<DashboardBucket, Integer> counts = new EnumMap<>(DashboardBucket.class);
        counts.put(DashboardBucket.OUR_DEBT, ourDebt);
        counts.put(DashboardBucket.MOD_DEFECT, modDefect);
        counts.put(DashboardBucket.CONFLICT, conflict);
        return Collections.unmodifiableMap(counts);
    }

    /**
     * 加载器自己的问题率 = 加载器自己的问题件数 ÷ 已判决件数；零件时抛（分母为 0 的比率不是 0，是「未取到」）。
     *
     * <p>返回值保留四位小数，避免报表侧各写一次格式化把同一个数印成两种精度。
     */
    public double ourDebtRatio() {
        if (artifacts() == 0) {
            throw new IllegalStateException("没有已判决的制品，加载器债率不可计算：分母为 0 不是 0.0");
        }
        return Math.round(ourDebt * 10000.0 / artifacts()) / 10000.0;
    }

    /** 产物里那一行：字段名与统计命令解析的是同一批。 */
    public String line() {
        Map<DashboardBucket, Integer> counts = byBucket();
        return "attrib-summary artifacts=" + artifacts()
                + " clean=" + clean
                + " our_debt=" + counts.get(DashboardBucket.OUR_DEBT)
                + " mod_defect=" + counts.get(DashboardBucket.MOD_DEFECT)
                + " conflict=" + counts.get(DashboardBucket.CONFLICT)
                + " disagreements=" + disagreements
                + " our_debt_ratio=" + (artifacts() == 0 ? "未取到" : Double.toString(ourDebtRatio()));
    }

    /** 逐件一行：{@code attrib <件> <桶> disagreements=<n>}；脚本按这里切字段，不按中文重算。 */
    public static String artifactLine(String artifact, DashboardBucket.Verdict verdict) {
        Objects.requireNonNull(verdict, "逐件归因行必须拿到 verdict");
        String bucket = verdict.bucket().map(DashboardBucket::label).orElse("none");
        return "attrib " + artifact + " bucket=" + bucket + " disagreements=" + verdict.disagreements();
    }

    /** 按件顺序渲染整批（逐件行 + 汇总行）。 */
    public static List<String> lines(List<Item> items) {
        List<String> out = new ArrayList<>();
        for (Item item : items) {
            out.add(artifactLine(item.artifact(), item.verdict()));
        }
        out.add(of(items).line());
        return List.copyOf(out);
    }
}
