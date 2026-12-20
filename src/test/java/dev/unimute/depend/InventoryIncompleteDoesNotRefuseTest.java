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
 * 素材不全（{@code inventory=incomplete}）时**不整批拒**：记一行、继续加载。
 *
 * <p>裁定来源：项目经理 2026-12-13 ——「{@code inventory=incomplete} 一出现，归因必定是我方债；
 * 不许当模组缺陷拒整批」。理由与实情一致：我们没把全场的提供方算全，不是模组写错；玩家多装一件就把
 * 整批打死，代价远高于我们带着一条已知缺口继续跑并在摘要里点名。
 *
 * <p>两个方向都必须钉住：
 *
 * <ul>
 *   <li><b>素材不全</b> → {@code Accepted}，且解析记录里有一条 `logged` 行点名 {@code inventory=incomplete}；
 *       这条行必须带着「为什么不阻断」和「补什么才能重判」，否则它只是噪音；</li>
 *   <li><b>素材完整</b> → 仍然 {@code Refused}/{@code DEPENDENCY_MISSING}/{@code ENVIRONMENT}：
 *       六档都看过还找不到，只有「这次装的件不全」这一种意思，绝不放宽；性质是安装侧，不是制品写错
 *       （2026-12-20 裁定，CLS-001 四档）。</li>
 * </ul>
 */
class InventoryIncompleteDoesNotRefuseTest {

    private static final String MISSING = "mezz_config";

    @Test
    void incompleteInventoryIsALoggedRowInsteadOfABatchRefusal() {
        UmIr.Mod mod = mod("s5probe", MISSING);

        DependencyGraph.Outcome outcome = DependencyGraph.resolve(
                List.of(mod),
                new DependencySources(
                        DependencySources.loadedOnly(List.of(mod)).candidates(), Map.of(), false));

        assertInstanceOf(
                DependencyGraph.Verdict.Accepted.class,
                outcome.verdict(),
                () -> "素材不全时不许整批拒（我方债 + 继续加载）：" + outcome);
        DependencyGraph.Resolution row = outcome.resolutions().stream()
                .filter(candidate -> candidate.dependencyId().equals(MISSING))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺的那条依赖必须留一行解析记录：" + outcome.resolutions()));
        assertTrue(row.logged(), "这一行必须进摘要（logged=true），否则玩家看不到我们放弃了什么：" + row);
        assertTrue(
                row.basis().contains("inventory=incomplete"),
                "行里必须点名「素材不全」这个事实，否则读的人会以为我们查全了：" + row.basis());
        assertTrue(
                row.basis().contains("不阻断"),
                "还要写清本次不阻断加载——这是这条例外存在的全部理由：" + row.basis());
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
        LoadRefusalLike(refused);
    }

    /** 码与性质一起钉：只钉码会放过「性质从安装侧翻成我方债/模组缺陷」这种更贵的回归。 */
    private static void LoadRefusalLike(DependencyGraph.Verdict.Refused refused) {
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
