package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 素材完整度只改<b>归因</b>，不改<b>结局</b>：两种情形都拒绝启动，但码、归因与证据行不同。
 *
 * <p>口径（2026-12-20 裁定，覆盖 2026-12-13 的「素材不全继续加载」）：必需依赖缺失一律拒绝启动——
 * 上游加载器遇到「requires X which is missing」也拒绝，而不是带着缺口跑。
 *
 * <p>两个方向都必须钉住：
 *
 * <ul>
 *   <li><b>素材不全</b> → {@code Refused}/{@code DEPENDENCY_UNRESOLVABLE}/{@code LOADER_DEFECT}：
 *       「我们没看全」是我们的债，理由行以 {@code inventory=incomplete} 开头并点名没参与判定的两档；</li>
 *   <li><b>素材完整</b> → {@code Refused}/{@code DEPENDENCY_MISSING}/{@code ENVIRONMENT}：
 *       六档都看过还找不到，那是这次装的件不全（安装侧事实），不是制品写错（CLS-001 四档）。</li>
 * </ul>
 *
 * <p>类名沿用旧名是 2026-12-20 之前的口径；断言已按新口径翻过来，两者不许再各说一套。
 */
class InventoryCompletenessChangesOnlyTheAttributionTest {

    private static final String MISSING = "mezz_config";

    @Test
    void incompleteInventoryRefusesAsOurDebtAndNamesItself() {
        UmIr.Mod mod = mod("s5probe", MISSING);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(
                List.of(mod),
                new DependencySources(
                        DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), false));

        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class,
                outcome.verdict(),
                () -> "必需依赖缺失一律拒绝启动（2026-12-20），归因是我方债：素材不全不等于能带着洞跑：" + outcome);
        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_UNRESOLVABLE,
                refused.refusals().get(0).code(),
                "素材不全不许用「缺依赖」那枚码：" + refused.refusals());
        assertEquals(FailureKind.LOADER_DEFECT, refused.refusals().get(0).kind(),
                "没看全是我们的事，不是模组写错：" + refused.refusals());
        assertTrue(
                refused.refusals().get(0).detail().startsWith("inventory=incomplete"),
                "理由行必须点名「素材不全」，否则读的人会以为我们查全了："
                        + refused.refusals().get(0).detail());
    }

    @Test
    void completeInventoryStillRefusesAMissingRequiredDependency() {
        UmIr.Mod mod = mod("s5probe", MISSING);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(
                List.of(mod),
                new DependencySources(
                        DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), true));

        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class,
                outcome.verdict(),
                () -> "六档都看过还找不到，仍然是缺依赖：" + outcome);
        loadRefusalLike(refused);
    }

    /** 码与性质一起钉：只钉码会放过「性质从安装侧翻成我方债/模组缺陷」这种更贵的回归。 */
    private static void loadRefusalLike(DependencyGraph.Verdict.Refused refused) {
        assertEquals(
                DependencyGraph.CODE_DEPENDENCY_MISSING,
                refused.refusals().get(0).code(),
                "完整素材下缺依赖的码是 DEPENDENCY_MISSING：" + refused.refusals());
        assertEquals(
                FailureKind.ENVIRONMENT,
                refused.refusals().get(0).kind(),
                "归因必须是安装侧缺件，既不是我们的债、也不是模组写错：" + refused.refusals());
        assertFalse(refused.refusals().get(0).detail().isBlank(), "理由不许空：" + refused.refusals());
    }

    private static UmIr.Mod mod(String id, String missing) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, "1.0.0", id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(new UmIr.Dependency(
                        missing,
                        UmIr.DependencyKind.REQUIRED,
                        ">=0.6.10 <1.0.0",
                        new UmIr.Origin("fabric", id + ".jar!/fabric.mod.json", "/depends/" + missing))),
                List.of());
    }
}
