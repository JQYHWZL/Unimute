package dev.unimute.host.arbitration;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * 仲裁结论 → **带码的拒绝记录**：
 * {@code CRITICAL_DEPENDENCY_CONFLICT} 的唯一产出点。
 *
 * <h2>这个码此前只活在 javadoc 里</h2>
 *
 * <p>{@code DomainLedger} 的类头写着「它必须与 {@code CRITICAL_DEPENDENCY_CONFLICT} 共用同一份事实」，
 * 但全仓**没有任何地方产出这个码**：{@code RefusalTableAlignmentGuardTest} 的 {@code OPEN} 清单里
 * 它一直挂在 {@code REGISTERED_ONLY} 那一栏。于是「同一领域两份权威实现」这件事，
 * 在 CLI 上会以 {@code LAUNCH_CHOICE_UNAVAILABLE} 收场——那个码说的是「问不到玩家」，
 * 不是「有两个模组抢同一个领域」。两者对读者是完全不同的两句话。
 *
 * <h2>为什么只有领域双权威出这个码</h2>
 *
 * <p>「关键依赖冲突」在本仓库有一个确切形状：**两件制品各持一套权威实现，而我们桥接不了**
 * （{@code bridgeable=false}）。这正是 {@link ArbitrationFinding.Kind#DOMAIN_CONFLICT} 的判据
 * （{@code DomainLedger} 只读 {@code contracts/domain-ledgers.json}）。
 * 其它几类结论各有自己的归宿：家族互斥/全局影响是「玩家选留谁」（{@code CHOOSE_ONE} /
 * {@code KEEP_IT_OR_GAMEPLAY}），缺依赖是 {@code DEPENDENCY_MISSING} 一族。
 * 把它们并进这个码，等于让报表按码聚合时把「两套实现打架」与「少装了一个前置」印成同一件事。
 *
 * <h2>拒绝行必须点名两边</h2>
 *
 * <p>用户口径（冲突类一律不降级）：**显式拒绝 + 停止 + 显示**，而且必须是人能看懂的一行：
 * 哪个**完整 id**、和谁冲突。所以 {@code subject} 是领域 id，{@code detail} 逐侧写出
 * {@code id / modIds / artifacts}——三样齐全才叫「点名」，只写一句「有冲突」等于没说。
 */
public final class ArbitrationRefusals {

    /**
     * 这条结论属于「关键依赖冲突」时要用的码。
     *
     * <p>引用常量而不是裸串：{@code RefusalTableAlignmentGuardTest} 按「常量被引用」认产出点，
     * 而裸串会让报表按码聚合时落进「其它」。
     */
    static final String CODE = Refusals.CRITICAL_DEPENDENCY_CONFLICT;

    /** 冲突类拒绝引用的条款：与转换期未承载声明的整件拒绝同一条（CLS-006 管「声明」，CLS-002 管失败与拒绝要带记录）。 */
    private static final String CLAUSE = "CLS-002";

    private ArbitrationRefusals() {}

    /**
     * 全部「关键依赖冲突」的拒绝记录，按结论顺序。
     *
     * @param findings 仲裁结论（只要 {@code DOMAIN_CONFLICT} 那几类会产出记录，其余原样跳过）
     */
    public static List<LoadRefusal> criticalDependencyConflicts(List<ArbitrationFinding> findings) {
        List<LoadRefusal> refusals = new ArrayList<>();
        for (ArbitrationFinding finding : findings) {
            criticalDependencyConflict(finding).ifPresent(refusals::add);
        }
        return List.copyOf(refusals);
    }

    /**
     * 一条结论是不是「关键依赖冲突」；是就给出带码的拒绝记录。
     *
     * @param finding 仲裁结论
     * @return 非领域双权威时为 {@link Optional#empty()}（别的码各有归宿，不在这里混）
     */
    public static Optional<LoadRefusal> criticalDependencyConflict(ArbitrationFinding finding) {
        if (finding.kind() != ArbitrationFinding.Kind.DOMAIN_CONFLICT) {
            return Optional.empty();
        }
        List<String> sides = new ArrayList<>();
        for (ArbitrationFinding.Side side : finding.sides()) {
            sides.add(side.id() + "=" + side.label()
                    + " modIds=" + String.join(",", side.modIds())
                    + " artifacts=" + String.join(",", side.artifacts()));
        }
        String detail = "领域 " + finding.subject() + " 上两份权威实现同时在用，而加载器不能桥接它们："
                + String.join(" | ", sides)
                + "。冲突类一律不降级——显式拒绝并停在这里，被打包件见 " + String.join(" ",
                        new TreeSet<>(finding.sides().stream()
                                .flatMap(side -> side.artifacts().stream())
                                .toList()))
                + "；请移除其中一个实现，或改装配它的附属。证据：" + String.join("；", finding.evidence());
        // 走宿主唯一的冲突失败汇：它负责把「可重算的最小见证」装进归因（ConflictWitness），
        // 那是本项目给冲突类定的举证门槛——没有见证的冲突会被降级成加载器缺陷。
        List<String> participants = finding.sides().stream()
                .flatMap(side -> side.modIds().stream())
                .distinct()
                .toList();
        return Optional.of(dev.unimute.host.HostFailure
                .refuseConflict(CODE, CLAUSE, detail, participants)
                .asRefusal());
    }
}
