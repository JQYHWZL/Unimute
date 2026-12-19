package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 「归类与自述相反」的机器判据：一条拒绝的自述里写着「我方债」，它就不许被归到模组头上。
 *
 * <p>由头是一次真实读数（judge-reports run {@code 49116695255}）：11 件被判
 * {@code REFUSED_MOD_DEPENDENCY}（按报表口径属于「非我方问题」），而同一行的 {@code detail} 结尾写着
 * 「它属于平台自带模块：本加载器还没提供这一块<b>（我方债）</b>」。一行里两个相反的结论，读者只能信一个，
 * 而通常信了错的那个——玩家会去找模组作者，可作者什么都没做错。
 *
 * <p>判据写成「文本 → 归因」的一致性检查，而不是「不许出现某个码」的黑名单：码会改名、会分家，
 * 而「自述说是我们的债，就必须归我们」这条永远查得出来。反例是本类第一条用例——
 * 它把那次读数的 detail 原文按旧形态（{@link Attribution.SingleModArtifact}）装配出来，
 * 判据必须报红；第二条用例证明产品当前那条路上不再出现这种形态。
 */
class DependencyAttributionConsistencyTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/fabric-api-base");

    /** 自述里承认「这是我方债」的字样：缺一不可地对应「归因必须是我方」。 */
    private static final List<String> OUR_DEBT_PHRASES = List.of("加载器侧缺口", "加载器侧的债", "本加载器还没提供");

    @Test
    void theRecordedContradictionIsCaughtByTheRule() {
        // 原样抄自 judge-reports run 49116695255（appleskin 那一行）的 detail 结尾。
        String detail = "模组 appleskin 声明必需依赖 fabric-api（范围 \"*\"），六档解析全部落空："
                + "没有任何制品提供 fabric-api，它属于平台自带模块：本加载器还没提供这一块（加载器侧缺口）";

        LoadRefusal contradictory = Refusals.refuse(new FailureClassifier.Draft(
                Refusals.DEPENDENCY_UNRESOLVABLE,
                "appleskin -> fabric-api",
                "CLS-006",
                detail,
                // 旧形态：话术说我方债，归因却挂在模组那一件制品上。
                new Attribution.SingleModArtifact(
                        "appleskin", "REQUIRED 依赖声明 fabric-api", List.of("fabric.mod.json#depends/fabric-api"))));

        assertEquals(FailureKind.MOD_DEFECT, contradictory.kind(),
                "这条用例的前提是「旧形态确实会归到模组侧」，否则它证明不了判据抓得住");
        assertTrue(contradiction(contradictory).isPresent(),
                "自述写着「我方债」却归到模组侧，判据必须把它抓出来: " + contradictory.kind());
    }

    @Test
    void theProductPathNeverCallsOurDebtAModDefect() {
        UmIr.Mod consumer = mod("appleskin", "2.5.2+mc1.20.1", required("fabric-api-base", ">=0.1.2"));

        DependencyGraph.Verdict verdict = DependencyGraph.resolve(List.of(consumer), completeSources(List.of(consumer)))
                .verdict();
        DependencyGraph.Verdict.Refused refused = (DependencyGraph.Verdict.Refused) verdict;

        for (LoadRefusal refusal : refused.refusals()) {
            assertTrue(contradiction(refusal).isEmpty(),
                    "产品产出的拒绝不许出现「归类与自述相反」: " + contradiction(refusal).orElse(""));
            if (refusal.kind() == FailureKind.MOD_DEFECT) {
                assertFalse(detailSaysOurDebt(refusal.detail()),
                        "归到模组侧的拒绝，detail 里不许出现我方债的字样: " + refusal.detail());
            }
        }
    }

    /** 判据本体：自述承认是我方债、而归因落在模组侧 → 返回违规说明。 */
    private static java.util.Optional<String> contradiction(LoadRefusal refusal) {
        boolean modSide = refusal.kind() == FailureKind.MOD_DEFECT || refusal.kind() == FailureKind.MOD_CONFLICT;
        if (modSide && detailSaysOurDebt(refusal.detail())) {
            return java.util.Optional.of("码 " + refusal.code() + " 归因 " + refusal.kind() + "，但 detail 自称我方债");
        }
        return java.util.Optional.empty();
    }

    private static boolean detailSaysOurDebt(String detail) {
        String text = detail == null ? "" : detail;
        for (String phrase : OUR_DEBT_PHRASES) {
            if (text.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private static DependencySources completeSources(List<UmIr.Mod> mods) {
        return new DependencySources(DependencySources.loadedOnly(mods).candidates(), Map.of(), true);
    }

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(modId, UmIr.DependencyKind.REQUIRED, range, ORIGIN);
    }

    private static UmIr.Mod mod(String modId, String version, UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(modId + ".jar", "0".repeat(56) + String.format("%08x", modId.hashCode()), 128L),
                new UmIr.Identity(modId, version, null),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }
}
