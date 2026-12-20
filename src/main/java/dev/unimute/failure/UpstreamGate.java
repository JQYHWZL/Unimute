package dev.unimute.failure;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * 「模组缺陷」这个判决的唯一闸门：<b>能指向上游同一制品的同一失败，才许记 {@code MOD_DEFECT}</b>。
 *
 * <p>为什么要有这道闸：单制品证据只能证明「缺陷位置落在制品内部」，证明不了「上游也跑不通」。
 * 同一件制品上游跑得通、我们跑不通，那是我们的债；把它记成模组缺陷，玩家看到的是「模组坏了」，
 * 而真正该修的是我们。这正是本项目明令禁止的那一类错——把我们的债记给模组。
 *
 * <p>判定顺序固定，每一步都要求具体证据：
 *
 * <ol>
 *   <li>本来就不是 {@code MOD_DEFECT}：原样放行（这道闸只管这一种判决）。</li>
 *   <li>取不到制品内容哈希：改记加载器缺陷——连「哪件制品」都对不上，谈不上对照。</li>
 *   <li>该制品没有上游对照记录：改记加载器缺陷，理由里写明「未取到上游对照」。</li>
 *   <li>对照记录缺 provenance（五键任一）：改记加载器缺陷，理由里点出缺哪几项。</li>
 *   <li>上游那一发是 {@code RUNS}：改记加载器缺陷，理由里写明「上游跑通，缺陷在我们这一侧」。</li>
 *   <li>上游 {@code FAILS} 但没有具体证据行：改记加载器缺陷——「崩了」不是证据，「哪一行 / 哪个退出码」才是。</li>
 *   <li>上游 {@code FAILS} 且有证据：判决成立，理由里附上游身份与证据原文，供任何人复核。</li>
 * </ol>
 *
 * <p>改记的形态统一是 {@link FailureClassifier#CODE_ATTRIBUTION_UNPROVEN} + {@code CLS-004} + residual，
 * 与「归因证据不足」走同一个码与同一条条款——那本来就是同一个意思：手上没有足以定责的证明。
 * 原失败码、原条款、原对象全部原样保留在理由里，所以降级之后仍然查得回是哪一条失败。
 *
 * <p>为什么不留「按配置可放宽」的开关：放宽的唯一用途是让报表好看，而这张表存在的意义
 * 恰恰是让不应该好看的东西不好看。
 */
public final class UpstreamGate {

    /** 闸门在理由里自称的组件名。 */
    public static final String COMPONENT = "upstream-control";

    /** 被破坏的不变量，写成可复述的命题。 */
    public static final String INVARIANT = "凡判 MOD_DEFECT 必须能指向上游同一制品的同一失败，否则记加载器缺陷";

    /** 理由里的固定标记：这一条是「未取到上游对照」降级来的。审计按它 grep。 */
    public static final String CONTROL_ABSENT = "UPSTREAM_CONTROL_ABSENT";

    /**
     * 证据种类：{@code MOD_DEFECT} 成立靠的是哪一种证明。
     *
     * <p>两档<b>分开计数</b>（2026-12-20 主导者裁定）：上游同一失败是「模组在上游也跑不通」，
     * 身份表矛盾是「它要的版本我们根本不是」。两者对玩家的动作完全不同（改模组 vs 换版本），
     * 合成一个「模组缺陷数」就没人能据此做决定。
     */
    public enum EvidenceKind {
        /** 上游对照记录的同一制品同一失败：{@code evidence=upstream-oracle}。 */
        UPSTREAM_ORACLE("upstream-oracle"),
        /** 制品声明与我们自己的身份表直接矛盾：{@code evidence=identity-table}。 */
        IDENTITY_TABLE("identity-table"),
        /** 既没有上游对照、也不是身份矛盾：这一条不许记成模组缺陷。 */
        ABSENT("absent"),
        /** 本来就不是 {@code MOD_DEFECT}：这一档不参与两种证据的计数。 */
        NOT_A_MOD_DEFECT("not-a-mod-defect");

        private final String label;

        EvidenceKind(String label) {
            this.label = label;
        }

        /** 报表那一格的原样写法：{@code upstream-oracle} / {@code identity-table} / …。 */
        public String label() {
            return label;
        }
    }

    /**
     * 这条拒绝成立靠的是哪一种证据。
     *
     * <p>判法是**类型**的，不是读理由里的字符串：证据形态由 {@link Attribution} 的哪个记录表达，
     * 与「失败形态由 code 表达、责任由 kind() 表达」是同一条设计。
     */
    public static EvidenceKind evidenceKindOf(LoadRefusal refusal) {
        if (refusal.attribution() instanceof Attribution.IdentityContradiction) {
            return EvidenceKind.IDENTITY_TABLE;
        }
        if (refusal.attribution().kind() != FailureKind.MOD_DEFECT) {
            return EvidenceKind.NOT_A_MOD_DEFECT;
        }
        return refusal.residualAttribution() ? EvidenceKind.ABSENT : EvidenceKind.UPSTREAM_ORACLE;
    }

    private UpstreamGate() {}

    /**
     * 对一条拒绝记录施加闸门。
     *
     * @param refusal        原本的拒绝记录
     * @param artifactSha256 该记录所属制品的内容哈希；调用方取不到时传空
     * @param ledger         本轮的对照记录集合
     */
    public static LoadRefusal publish(LoadRefusal refusal, Optional<String> artifactSha256, UpstreamLedger ledger) {
        if (refusal.attribution().kind() != FailureKind.MOD_DEFECT) {
            return refusal;
        }
        if (refusal.attribution() instanceof Attribution.IdentityContradiction) {
            // 第二类证据（2026-12-20 主导者裁定）：{@code evidence=identity-table}。
            // 「它声明 {@code minecraft="[1.21,)"} 而我们答 1.20.1」是两句摆在一起就有结论的矛盾，
            // 不存在「上游也许跑得通」这个疑点——上游同样装不上。所以它不需要上游对照，也不被降级。
            // 边界：只认声明直接矛盾这一种形态，靠 {@link Attribution.IdentityContradiction} 的类型守住，
            // 不是靠理由里的措辞，所以「我们觉得它不合理」写不成这一种。
            return refusal;
        }
        String sha = artifactSha256.orElse("");
        if (sha.isBlank()) {
            return downgrade(refusal, "未取到上游对照（" + CONTROL_ABSENT + "）：该拒绝记录对不上制品内容哈希，无法确认对照的是同一件制品");
        }
        Optional<UpstreamOracle> found = ledger.forArtifact(sha);
        if (found.isEmpty()) {
            return downgrade(refusal, "未取到上游对照（" + CONTROL_ABSENT + "）：制品 sha256=" + sha
                    + " 在上游那一侧没有运行记录，按规则改记加载器缺陷");
        }
        UpstreamOracle oracle = found.get();
        // 判据读布尔形态（`UpstreamOracle#provenanceComplete()`），缺失项只用来写给读的人看：
        // 同一件事不许在这里再写一遍 `!missing.isEmpty()`——两份判据迟早有一份先改。
        if (!oracle.provenanceComplete()) {
            return downgrade(refusal, "上游对照缺 provenance（" + CONTROL_ABSENT + "）：记录缺少 "
                    + oracle.missingProvenance()
                    + "，缺 provenance 的记录不参与判决，按规则改记加载器缺陷");
        }
        if (oracle.outcome() == UpstreamOracle.Outcome.RUNS) {
            return downgrade(refusal, "上游同一制品跑通（" + oracle.identityLine()
                    + "）：上游那一发是 RUNS，缺陷在加载器这一侧，按规则改记加载器缺陷");
        }
        if (oracle.evidence().isBlank()) {
            return downgrade(refusal, "上游对照 FAILS 但没有具体证据（" + CONTROL_ABSENT + "，"
                    + oracle.identityLine() + "）：只有结论没有证据行，不足以指向同一失败");
        }
        return confirm(refusal, oracle);
    }

    /** 批量形态：逐条过闸，保持顺序与条数不变（上游「全集」的语义不能被闸门改掉）。 */
    public static List<LoadRefusal> publishAll(
            List<LoadRefusal> refusals, Function<String, Optional<String>> shaOfSubject, UpstreamLedger ledger) {
        List<LoadRefusal> gated = new ArrayList<>(refusals.size());
        for (LoadRefusal refusal : refusals) {
            gated.add(publish(refusal, shaOfSubject.apply(refusal.subject()), ledger));
        }
        return gated;
    }

    /** 判决成立：原码、原条款、原对象、原证据形态一概不动，只把上游那一发的身份与证据附在理由末尾。 */
    private static LoadRefusal confirm(LoadRefusal refusal, UpstreamOracle oracle) {
        String detail = refusal.detail()
                + "；上游对照 FAILS（"
                + oracle.identityLine()
                + "，oracle "
                + oracle.oracleVersion()
                + "）："
                + oracle.evidence();
        return new LoadRefusal(
                refusal.code(), refusal.subject(), refusal.clause(), detail, refusal.attribution(), false);
    }

    /**
     * 降级：<b>原码与原条款一律不动</b>，只把归因换成加载器缺陷并标 residual，理由末尾写清为什么。
     *
     * <p>为什么不许把码折成 {@code ATTRIBUTION_UNPROVEN}：那个伞码把「元数据缺字段」「依赖缺失」
     * 「Mixin 类不存在」折成同一个数，报表按码聚合时就再也看不出这批制品各自坏在哪——
     * 而「具体码必须原样出来」是本仓明令的口径。责任归属由 {@code kind()} 表达，
     * 失败形态由 {@code code()} 表达，两者本来就是两条轴。
     */
    private static LoadRefusal downgrade(LoadRefusal refusal, String reason) {
        String detail = refusal.detail()
                + "；"
                + reason
                + "（原判 "
                + refusal.code()
                + "／"
                + refusal.attribution().kind()
                + "，条款 "
                + refusal.clause()
                + "，对象 "
                + refusal.subject()
                + "）";
        return new LoadRefusal(
                refusal.code(),
                refusal.subject(),
                refusal.clause(),
                detail,
                new Attribution.LoaderInternal(COMPONENT, INVARIANT, true),
                true);
    }
}
