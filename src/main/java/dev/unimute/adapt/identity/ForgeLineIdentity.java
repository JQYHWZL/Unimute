package dev.unimute.adapt.identity;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.List;

/**
 * 1.20.1 的「Forge 线」身份作答与它唯一的观测行。
 *
 * <h2>两件不同的事：我们**答**什么，与字节**说**什么</h2>
 *
 * <p>{@link #isForge()} 答 {@code true}，{@link #isNeoForge()} 答 {@code false}——这是**垫片的答复**：
 * 我们提供的 API 面只有 {@code net.minecraftforge}（Forge 线），1.20.1 的 NeoForge（47.x）是 Forge 47.x 的
 * 分叉，描述符、包名、依赖 id 全部沿用 Forge 那套（逐字段对照见 {@code docs/real-mod-corpus.md}）。
 * 答 {@code isNeoForge()=true} 会把模组推进 {@code net.neoforged.*} 那条分支，而那条分支上的类型我们一个都没实现，
 * 结果是运行期深处的 {@code NoClassDefFoundError}。
 *
 * <p><b>这两个无参布尔回答不了「这一件到底是 Forge 还是 NeoForge」</b>——它们没有输入。所以逐件判定放在
 * {@link #judge(Evidence)}：调用方（{@code convert/LoaderClaims}）把制品的字节观测交进来，判定给出
 * {@link Verdict}。**判定与答复分开**，是为了让「我们答了 Forge」不再等于「我们判过它是 Forge」。
 *
 * <h2>三条候选，以及为什么还需要一条 Forge 侧的正判据</h2>
 *
 * <p>1.20.1 上 Forge 与 NeoForge 共用 {@code META-INF/mods.toml}，所以「是不是 NeoForge」只能靠三条候选：
 * {@code META-INF/neoforge.mods.toml}、{@code @Mod} 注解所在的包、{@code net/neoforged/**} 引用面。
 *
 * <p>三条都不中时**不许默认成 Forge**（那是把「没判过」印成「判过」）。但只写「三条不中即不确定」会把
 * 每一件普通 Forge 制品都判成不确定——而它们的字节里明明有 {@code net/minecraftforge/**} 引用，
 * 那是这一侧唯一不能被 NeoForge 伪造的正判据（1.20.1 的 NeoForge 也写这个包，但它属于 Forge 线，
 * 我们答 Forge 对它是正确的：我们给的就是这条 API 面）。所以判据是两岸对称的：
 *
 * <ol>
 *   <li>{@code neoforge.mods.toml} 被选中 ⇒ {@link Verdict#NEOFORGE}；</li>
 *   <li>字节里有 NeoForge 专有面（{@code net.neoforged} 的 {@code @Mod}，或任何 {@code net/neoforged} 引用）
 *       而我们按 Forge 装载 ⇒ {@link Verdict#AMBIGUOUS}——这件在全仓的记账归 {@code convert/ForgeLineGap}
 *       （它按「引用面」逐件记 {@code LOADER_FAMILY_AMBIGUOUS}）；</li>
 *   <li>有 {@code net/minecraftforge/**} 引用 ⇒ {@link Verdict#FORGE}；</li>
 *   <li>一条都不中（零 API 引用的纯声明制品）⇒ {@link Verdict#AMBIGUOUS}，带码
 *       {@value #AMBIGUOUS_CODE}，由本类给出那一行——这种件 {@code ForgeLineGap} 看不见（它要求引用数 &gt; 0），
 *       两处互补而不是各记一次。</li>
 * </ol>
 *
 * <h2>观测行</h2>
 *
 * <p>「分不清 Forge 还是 NeoForge」这件事本身不进拒绝，但它必须留痕，而且要**可复算**：
 * 逐件行 {@link Judgement#line(String)} 给 verdict、decisive 判据与三条候选各自的读数；
 * 批量行 {@link #observationLine(List, List)} 给两个数——推定 forge-line 的件数 N、其中引用了身份查询符号的件数 M，
 * 以及逐个制品名。M 按**引用**计，不区分是否可达（见 {@code NeoForgeIdentityReferences} 的说明）。
 */
public final class ForgeLineIdentity {

    /** 写进日志与记录表的家族标签。 */
    public static final String FAMILY = "forge-line";

    /** 分不清 Forge 与 NeoForge 时的码（加载器自己的问题：1.20.1 上我们没有区分手段）。 */
    public static final String AMBIGUOUS_CODE = CapabilityGapCodes.Code.LOADER_FAMILY_AMBIGUOUS.code();

    private ForgeLineIdentity() {}

    /** 1.20.1 的 Forge 线制品：是 Forge 家族。 */
    public static boolean isForge() {
        return true;
    }

    /**
     * 1.20.1 的 Forge 线制品：**不答 NeoForge**。
     *
     * <p>理由见类注释：我们只提供 Forge 线 API 面，答 {@code true} 会把模组推进未实现的 {@code net.neoforged} 面。
     * 这个答复说的是「垫片怎么回」，不是「字节判出什么」——后者见 {@link #judge(Evidence)}。
     */
    public static boolean isNeoForge() {
        return false;
    }

    /** 逐件判定：这一件落在 Forge 线的哪一侧，还是分不清。 */
    public enum Verdict {
        FORGE,
        NEOFORGE,
        AMBIGUOUS;

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 判据名。写进摘要行：读的人可以拿它对同一份输入复算。 */
    public enum Cue {
        /** 选中的声明就是 {@code META-INF/neoforge.mods.toml}。 */
        NEOFORGE_DESCRIPTOR,
        /** 制品里有 {@code net.neoforged} 的 {@code @Mod} 注解类。 */
        NEOFORGE_MOD_ANNOTATION,
        /** 制品里有 {@code net/neoforged/**} 引用（含反射串）。 */
        NEOFORGED_REFERENCES,
        /** 制品里有 {@code net/minecraftforge/**} 引用。 */
        MINECRAFTFORGE_API,
        /** 一条都没中。 */
        NONE;

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 一件制品的字节观测。**只装读数，不装结论**：判定在 {@link #judge(Evidence)} 一处做。
     *
     * @param neoforgeDescriptorChosen   {@code META-INF/neoforge.mods.toml} 被实质化并选中
     * @param neoforgeModAnnotationClasses 带 {@code Lnet/neoforged/fml/common/Mod;} 的类数
     * @param neoforgedReferences        引用 {@code net/neoforged/**} 的类数（含反射串）
     * @param minecraftforgeReferences   引用 {@code net/minecraftforge/**} 的类数
     */
    public record Evidence(
            boolean neoforgeDescriptorChosen,
            int neoforgeModAnnotationClasses,
            int neoforgedReferences,
            int minecraftforgeReferences) {

        public Evidence {
            if (neoforgeModAnnotationClasses < 0 || neoforgedReferences < 0 || minecraftforgeReferences < 0) {
                throw new IllegalArgumentException("引用数不可能是负数：" + neoforgeModAnnotationClasses + "/"
                        + neoforgedReferences + "/" + minecraftforgeReferences
                        + "；负数只可能是扫描本身出了错，不许当成「零引用」");
            }
        }

        /** 三条 NeoForge 候选是否全落空。 */
        public boolean everyNeoForgeCueIsSilent() {
            return !neoforgeDescriptorChosen && neoforgeModAnnotationClasses == 0 && neoforgedReferences == 0;
        }
    }

    /**
     * 判定结果：结论 + 它靠哪条判据 + 原始读数 + 一句依据（写进摘要）。
     *
     * <p>{@code isForge()}/{@code isNeoForge()} 是**判定的答复**，与无参那一对（垫片的答复）是两件事：
     * 不确定时两个都答 {@code false}——不确定不许被印成某一侧。
     */
    public record Judgement(Verdict verdict, Cue decisive, Evidence evidence, String basis) {

        public Judgement {
            if (verdict != Verdict.AMBIGUOUS && decisive == Cue.NONE) {
                throw new IllegalArgumentException("有结论却没有判据：" + verdict + " decisive=NONE");
            }
        }

        public boolean isForge() {
            return verdict == Verdict.FORGE;
        }

        public boolean isNeoForge() {
            return verdict == Verdict.NEOFORGE;
        }

        /**
         * 这一件要不要由本类自己给出 {@code LOADER_FAMILY_AMBIGUOUS} 行。
         *
         * <p>只在「三条候选全落空且零 {@code net/minecraftforge} 引用」时为真：有 {@code net/neoforged} 引用的那一档
         * 由 {@code convert/ForgeLineGap} 记账（它要的是引用数 &gt; 0），两处各管一段，同一件不会记两次。
         */
        public boolean emitsGapCode() {
            return verdict == Verdict.AMBIGUOUS && decisive == Cue.NONE;
        }

        /** 逐件身份行：{@code identity family=forge-line …}，判据与三个读数都在行里。 */
        public String line(String artifact) {
            return "identity family=" + FAMILY
                    + " artifact=" + artifact
                    + " verdict=" + verdict.label()
                    + " decisive=" + decisive.label()
                    + " isForge=" + isForge()
                    + " isNeoForge=" + isNeoForge()
                    + " candidates=neoforge-descriptor:" + present(evidence.neoforgeDescriptorChosen())
                    + ",neoforge-mod-annotations:" + evidence.neoforgeModAnnotationClasses()
                    + ",net-neoforged-classes:" + evidence.neoforgedReferences()
                    + ",net-minecraftforge-classes:" + evidence.minecraftforgeReferences()
                    + " basis=" + basis;
        }

        /** 不确定时的带码行（只在 {@link #emitsGapCode()} 为真时调用）。 */
        public String gapLine(String artifact) {
            if (!emitsGapCode()) {
                throw new IllegalStateException(
                        "这一件的记账不归本类（verdict=" + verdict + " decisive=" + decisive + "）："
                                + "有 net/neoforged 引用的那一档由 convert/ForgeLineGap 产出");
            }
            return AMBIGUOUS_CODE + " artifact=" + artifact
                    + " reason=三条 NeoForge 候选（META-INF/neoforge.mods.toml、net.neoforged 的 @Mod、"
                    + "net/neoforged 引用面）全落空，制品里也没有任何 net/minecraftforge 引用："
                    + "字节分不出 Forge 与 NeoForge：本次按 Forge 线继续，并按加载器侧记这一笔"
                    + " classes=" + classes();
        }

        private int classes() {
            return evidence.neoforgedReferences() + evidence.minecraftforgeReferences();
        }

        private static String present(boolean value) {
            return value ? "present" : "absent";
        }
    }

    /**
     * 判定一件制品的 Forge 线细分。判据顺序与理由见类注释；**任何一条都不中就是 {@link Verdict#AMBIGUOUS}**，
     * 不许默认成 Forge。
     */
    public static Judgement judge(Evidence evidence) {
        if (evidence.neoforgeDescriptorChosen()) {
            return new Judgement(Verdict.NEOFORGE, Cue.NEOFORGE_DESCRIPTOR, evidence,
                    "选中的声明是 META-INF/neoforge.mods.toml（1.20.2 起的 NeoForge 描述符），这件是 NeoForge");
        }
        if (!evidence.everyNeoForgeCueIsSilent()) {
            if (evidence.neoforgeModAnnotationClasses() > 0) {
                return new Judgement(Verdict.AMBIGUOUS, Cue.NEOFORGE_MOD_ANNOTATION, evidence,
                        "制品里有 " + evidence.neoforgeModAnnotationClasses()
                                + " 个类的 @Mod 来自 net.neoforged，而本次按 Forge 装载：这一件的记账归 ForgeLineGap");
            }
            return new Judgement(Verdict.AMBIGUOUS, Cue.NEOFORGED_REFERENCES, evidence,
                    "制品里有 " + evidence.neoforgedReferences()
                            + " 个类引用 net/neoforged（1.20.1 的 Forge 线制品一处都不该有），而本次按 Forge 装载："
                            + "这一件的记账归 ForgeLineGap");
        }
        if (evidence.minecraftforgeReferences() > 0) {
            return new Judgement(Verdict.FORGE, Cue.MINECRAFTFORGE_API, evidence,
                    "制品里有 " + evidence.minecraftforgeReferences()
                            + " 个类引用 net/minecraftforge，且没有任何 NeoForge 专有面：这件就是 Forge 线");
        }
        return new Judgement(Verdict.AMBIGUOUS, Cue.NONE, evidence,
                "三条 NeoForge 候选全落空，且零 net/minecraftforge 引用：字节分不出 Forge 与 NeoForge");
    }

    /**
     * 制品级观测行：两个数都要可复算，后接逐个制品名。
     *
     * @param forgeLineArtifacts 本次推定走 Forge 线的制品名（按调用方给的顺序原样列出）
     * @param identityReferrers  其中引用了身份查询符号的制品名（必须是 {@code forgeLineArtifacts} 的子集）
     */
    public static String observationLine(List<String> forgeLineArtifacts, List<String> identityReferrers) {
        for (String referrer : identityReferrers) {
            if (!forgeLineArtifacts.contains(referrer)) {
                throw new IllegalArgumentException(
                        "引用者必须是推定件的子集，否则两个数对不上: " + referrer + " 不在 " + forgeLineArtifacts);
            }
        }
        String names = forgeLineArtifacts.isEmpty() ? "（无）" : String.join(", ", forgeLineArtifacts);
        return "身份推定 family=" + FAMILY + "：推定 " + forgeLineArtifacts.size() + " 件走 Forge 线身份"
                + "（1.20.1 的 Forge 与 NeoForge 共用 mods.toml，制品里无 net/neoforged 判据）"
                + "，其中 " + identityReferrers.size() + " 件引用了身份查询符号"
                + "（按引用计，未区分是否可达）：" + names;
    }

}
