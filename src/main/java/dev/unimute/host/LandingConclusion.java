package dev.unimute.host;

import java.util.Objects;

/**
 * 落地程度（{@code FULLY_EFFECTIVE} / {@code PARTIALLY_EFFECTIVE}）的**唯一判据**，以及它那一行台账的原文。
 *
 * <p>为什么值得单独一个类：这条判断此前是 {@code LoaderMain.runHost} 里的一行内联布尔，
 * 要触达它得跑整批装配（转换 → 预检 → 注入 → 宿主加载器 → 入口点），于是「注入拒绝进不进结论」
 * 这件事一条用例都没有——而 W9 的真实现象正是它漏了：同一份日志里并存
 * {@code injection applied=0 located=0 refused=56} 与 {@code verdict FULLY_EFFECTIVE gaps=0}，
 * 56 条注入一处都没落下，结论却说「完全生效」。
 *
 * <p>三条输入，缺一不可（P9：计划期债务也必须进来）：
 *
 * <ul>
 *   <li>{@code gaps}：宿主没承载的声明条数（{@code HostRunner.Report#gaps().size()}）；</li>
 *   <li>{@code injectionRefused}：注入记录表里被拒的条数（{@code InjectionWiring.Applied#refused()}）；</li>
 *   <li>{@code planDebts}：**计划期**记下的债（{@code LoaderPipeline#unmappedDebts().size()}）——
 *       它此前没进这张表，于是报表可以显示「完全生效」而预检阶段早就为同一件制品记了债。
 *       三条轴上是同一件事：**任何一条非零，都说明有我们没做到的部分**。</li>
 * </ul>
 *
 * <p><b>三者都是我方的债</b>（我们还没做到），不是模组写错，所以它们只让结论落到
 * {@code PARTIALLY_EFFECTIVE}——绝不落 {@code REFUSED}：这些制品已经进了运行期，
 * 「没进运行期」与「进了但有缺口」是两条轴，混起来会把债记成拒绝、把拒绝记成债。
 */
public record LandingConclusion(int gaps, int injectionRefused, int planDebts) {

    /** 无缺口、无注入拒绝、无计划期债务：这一次真的完全生效。 */
    public static final String FULLY_EFFECTIVE = "FULLY_EFFECTIVE";
    /** 进了运行期但有缺口（含注入拒绝与计划期债务）：带着债继续跑，不算通过。 */
    public static final String PARTIALLY_EFFECTIVE = "PARTIALLY_EFFECTIVE";

    public LandingConclusion {
        if (gaps < 0) {
            throw new IllegalArgumentException("缺口条数不可能为负: " + gaps);
        }
        if (injectionRefused < 0) {
            throw new IllegalArgumentException("注入拒绝条数不可能为负: " + injectionRefused);
        }
        if (planDebts < 0) {
            throw new IllegalArgumentException("计划期债务条数不可能为负: " + planDebts);
        }
    }

    /**
     * 判据本体。
     *
     * @param gaps              {@code report.gaps().size()}
     * @param injectionRefused  {@code injection.refused()}
     * @param planDebts         {@code pipeline.unmappedDebts().size()}
     */
    public static LandingConclusion of(int gaps, int injectionRefused, int planDebts) {
        return new LandingConclusion(gaps, injectionRefused, planDebts);
    }

    /** 这一次的落地程度：三处缺口任一非零就只能说「部分生效」。 */
    public boolean fullyEffective() {
        return gaps == 0 && injectionRefused == 0 && planDebts == 0;
    }

    /** 结论名（{@link #FULLY_EFFECTIVE} 或 {@link #PARTIALLY_EFFECTIVE}）。 */
    public String verdict() {
        return fullyEffective() ? FULLY_EFFECTIVE : PARTIALLY_EFFECTIVE;
    }

    /**
     * 启动摘要里那一行的原文：结论 + 三个数原样带出；有注入拒绝时补一句人话，
     * 否则玩家会把「部分生效」读成模组写坏了（那是我们的债）。
     */
    public String line() {
        Objects.requireNonNull(verdict(), "verdict");
        return "verdict " + verdict()
                + " gaps=" + gaps + " injection-refused=" + injectionRefused + " plan-debts=" + planDebts
                + (injectionRefused == 0 ? "" : "（注入拒绝属于加载器缺口：还没做到，不是模组写错）");
    }
}
