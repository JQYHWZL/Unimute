package dev.unimute.failure;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 主仪表的三桶：<b>加载器自己的问题 / 模组缺陷 / 冲突</b>。跑批产物逐件带其中一桶，或明确标「没有」。
 *
 * <h2>为什么在五桶之外再折一份</h2>
 *
 * <p>{@link RefusalTally.Bucket} 是<b>记账口径</b>（缺口与自缺陷要分开印，因为对玩家说的话不一样）；
 * 仪表要回答的是另一个问题：「这一轮里有多少件是因为<b>我们</b>没过」。两个问题共用一个枚举时，
 * 报表侧每次都要自己决定「缺口算不算我们的」——那就是每个报表各写一次判据。
 * 折法只在这里写一次，产物、统计命令、用例都读它。
 *
 * <h2>折法（无默认分支：新增一档必须在这里表态）</h2>
 *
 * <pre>
 *   CAPABILITY_GAP       -> 加载器自己的问题        能力缺口是我们没做到
 *   LOADER_SELF_DEFECT   -> 加载器自己的问题        我们做了但做错了
 *   LOADER_DEFECT        -> 加载器自己的问题        加载器自身不变量被破坏
 *   MOD_DEFECT           -> 模组缺陷
 *   MOD_CONFLICT         -> 冲突
 *   ENVIRONMENT          -> 加载器自己的问题        见 of(CodeLabels.Owner) 的理由
 * </pre>
 *
 * <h2>为什么「加载器自己的问题」不会因为难件被拒而虚低</h2>
 *
 * <p>项目的策略是「不支持就带码拒绝」，于是任何一件难啃的模组只要被我们拒掉，就不会再出现在通过率里；
 * 如果它的拒绝还能被记成「模组缺陷」，主仪表就会随着语料变难而<b>变好</b>——这正是主仪表被换掉的原因。
 * 本类用两条判据把这个方向堵死：
 *
 * <ol>
 *   <li><b>证据不足一律算我们的</b>：残余归因（{@link FailureClassifier#ownerOf} 的默认档）是
 *       {@link CodeLabels.Owner#LOADER_DEBT}，所以「我们说不清是谁的问题」不会变成「模组的问题」；</li>
 *   <li><b>两张表打架时也算我们的</b>：同一个码，产出点算出的归属与 {@link RefusalTally#bucketOf}
 *       的统计桶折成三桶后如果不一致，说明我们自己的记账互相矛盾（至少一处是我们的错），
 *       此时一律落 {@link #OUR_DEBT} 并记 {@link Verdict#disagreements()}——<b>不许</b>挑那个对我们有利的桶。</li>
 * </ol>
 */
public enum DashboardBucket {

    /** 加载器债：能力缺口、加载器做错了、加载器自身不变量被破坏。 */
    OUR_DEBT("加载器债"),
    /** 模组缺陷：制品自己的描述或代码不合规范。 */
    MOD_DEFECT("模组缺陷"),
    /** 冲突：两件制品撞车。 */
    CONFLICT("冲突");

    /** 产物里的取值（中文桶名，与仪表文档、报表一致；脚本按它计件）。 */
    private final String label;

    DashboardBucket(String label) {
        this.label = label;
    }

    /** 产物里印的那个词。 */
    public String label() {
        return label;
    }

    /**
     * 一件制品的归因结论。
     *
     * @param bucket       三桶之一；{@link Optional#empty()} 表示这件制品<b>干净通过</b>（没有债、没有拒绝）
     * @param disagreements 这件制品里「产出点归属」与「码表统计桶」打架的拒绝条数；非 0 说明记账有错，
     *                      桶已按 {@link #OUR_DEBT} 记，但这个数要能被报表看见
     */
    public record Verdict(Optional<DashboardBucket> bucket, int disagreements) {
        public Verdict {
            Objects.requireNonNull(bucket, "verdict.bucket 必须显式给出「没有桶」用 Optional.empty()");
            if (disagreements < 0) {
                throw new IllegalArgumentException("归因不一致条数不得为负: " + disagreements);
            }
        }
    }

    /**
     * 一条拒绝记录 → 三桶之一，并报出两张表是否打架。
     *
     * <p>两个来源都要读，不能只读一个：
     * <ul>
     *   <li>{@link FailureClassifier#ownerOf} 是<b>产出点</b>手上的 {@link Attribution} 算出来的真归属
     *       （残余 → 加载器自己的问题）；</li>
     *   <li>{@link RefusalTally#bucketOf} 是<b>码表</b>侧的统计桶（含「能力缺口优先」这条口径）。</li>
     * </ul>
     * 只读前者会漏掉码表里的缺口登记；只读后者会让「产出点明明说了是我们的、码表却登记成模组的」
     * 这条错被记到模组头上。两者不一致时取加载器自己的问题并留痕。
     */
    public static Verdict of(LoadRefusal refusal) {
        Objects.requireNonNull(refusal, "归因必须有拒绝记录：null 不是「没有归属」");
        CodeLabels.Owner produced = FailureClassifier.ownerOf(refusal.attribution())
                .orElseThrow(() -> new IllegalStateException(
                        "码 " + refusal.code() + " 的产出点算不出归属，仪表无法分桶"));
        DashboardBucket fromProduction = of(produced);
        DashboardBucket fromTally = of(RefusalTally.bucketOf(refusal));
        if (fromProduction != fromTally) {
            return new Verdict(Optional.of(OUR_DEBT), 1);
        }
        return new Verdict(Optional.of(fromProduction), 0);
    }

    /**
     * 一件制品 → 三桶之一。
     *
     * <p>判据顺序固定，且**缺口优先于拒绝**：一件制品带着缺口（{@code gaps>0}）就是我们的债，
     * 哪怕它同时被一条模组缺陷拒绝——两笔账都在，仪表只数「这一件里有没有我们的债」，
     * 有就是有。反过来（挑模组缺陷那一桶）会把我们的缺口藏进「非我方原因」。
     *
     * <p>多条拒绝落在不同桶时按 {@link #OUR_DEBT} → {@link #CONFLICT} → {@link #MOD_DEFECT} 取第一个：
     * 顺序不是审美，方向是「宁可高估我们的债」。冲突排在模组缺陷前面，是因为冲突要两边都在场才算，
     * 单看一件制品时「冲突」比「这件自己写坏了」更保守。
     */
    public static Verdict ofArtifact(List<LoadRefusal> refusals, int gaps) {
        Objects.requireNonNull(refusals, "制品拒绝列表不得为空引用；没有拒绝时传空列表");
        if (gaps < 0) {
            throw new IllegalArgumentException("缺口数不得为负: " + gaps);
        }
        int disagreements = 0;
        Set<DashboardBucket> present = new java.util.LinkedHashSet<>();
        for (LoadRefusal refusal : refusals) {
            Verdict one = of(refusal);
            disagreements += one.disagreements();
            one.bucket().ifPresent(present::add);
        }
        if (gaps > 0) {
            return new Verdict(Optional.of(OUR_DEBT), disagreements);
        }
        for (DashboardBucket candidate : List.of(OUR_DEBT, CONFLICT, MOD_DEFECT)) {
            if (present.contains(candidate)) {
                return new Verdict(Optional.of(candidate), disagreements);
            }
        }
        return new Verdict(Optional.empty(), disagreements);
    }

    /** 码表归属（六档）→ 仪表三桶。无默认分支：新增一档必须在这里表态。 */
    public static DashboardBucket of(CodeLabels.Owner owner) {
        return switch (owner) {
            case LOADER_DEBT, LOADER_DEFECT, ENVIRONMENT -> OUR_DEBT;
            case MOD_DEFECT -> MOD_DEFECT;
            case MOD_CONFLICT -> CONFLICT;
            case OBSERVATION -> throw new IllegalStateException(
                    "观察类不进任何拒绝桶：它不影响加载，也就不能出现在仪表的分母里");
        };
    }

    /**
     * 统计桶（五档）→ 仪表三桶。无默认分支。
     *
     * <p>为什么 {@link RefusalTally.Bucket#CAPABILITY_GAP} 与 {@link RefusalTally.Bucket#LOADER_SELF_DEFECT}
     * 都进加载器自己的问题：对<b>仪表</b>而言两者是同一件事（这一件没过、原因在我们），分开是记账与措辞的需要，
     * 不是仪表的需要。把它们并进「模组缺陷」才是把债洗掉。
     */
    public static DashboardBucket of(RefusalTally.Bucket bucket) {
        Objects.requireNonNull(bucket, "统计桶不得为空");
        return switch (bucket) {
            case CAPABILITY_GAP, LOADER_SELF_DEFECT, LOADER_DEFECT -> OUR_DEBT;
            // 环境缺件同样按既有口径进「加载器自己的问题」：仪表只回答「这一件是不是因我们而没过」，
            // 宁可高估我们的债；它与「通过率分子」是两条轴，后者由报表口径把这一档挡在分子之外。
            case ENVIRONMENT -> OUR_DEBT;
            case MOD_DEFECT -> MOD_DEFECT;
            case MOD_CONFLICT -> CONFLICT;
        };
    }
}
