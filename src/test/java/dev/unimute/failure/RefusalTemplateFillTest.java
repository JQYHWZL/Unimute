package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.report.RefusalTemplate;
import dev.unimute.host.report.RefusalViews;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 模板占位符的两向判据：<b>填得满就把具体名字说出来；填不满就退到通用句，绝不把 {@code {…}} 漏给玩家</b>。
 *
 * <p>为什么「退场」不是选项：用户视图整段消失等于又一次静默，而这条线要收的就是「玩家看不到人话」的账。
 * 所以填不满时原因退 {@code NEUTRAL_CAUSE}、动作按归属退两句之一，模板缺哪一格只写进开发者视图
 * （{@code template-unfilled: {dependency}}）。
 */
class RefusalTemplateFillTest {

    @Test
    void aFullyFilledTemplateNamesTheConcreteThing() {
        RefusalTemplate.Filled filled = RefusalTemplate.fill(
                "这件模组要求 {dependency} 必须存在，而这次没有装上。",
                "把 {dependency} 装上，或去掉这条必需依赖。",
                Map.of("dependency", "touhou_little_maid"),
                CodeLabels.Owner.MOD_DEFECT);

        assertTrue(filled.reason().contains("touhou_little_maid"), filled.reason());
        assertTrue(filled.action().contains("touhou_little_maid"), filled.action());
        assertTrue(filled.unfilled().isEmpty(), "填满时不许有未填记号");
        assertTrue(filled.templateNote().isEmpty(), "填满时开发者视图不该有 template-unfilled 行");
    }

    @Test
    void anUnfilledTemplateFallsBackToGenericSentencesWithoutBraces() {
        RefusalTemplate.Filled filled = RefusalTemplate.fill(
                "这件模组要求 {dependency} 必须存在。",
                "把 {dependency} 装上。",
                Map.of(),
                CodeLabels.Owner.MOD_DEFECT);

        assertEquals(RefusalTemplate.NEUTRAL_CAUSE, filled.reason());
        assertEquals(RefusalTemplate.ACTION_SEND_EVIDENCE, filled.action());
        assertFalse(filled.reason().contains("{"), "原因段里不许留记号：" + filled.reason());
        assertFalse(filled.action().contains("{"), "动作段里不许留记号：" + filled.action());
        assertEquals("template-unfilled: {dependency}", filled.templateNote().orElseThrow());
    }

    @Test
    void ourOwnDebtFallsBackToNoOperation() {
        RefusalTemplate.Filled filled = RefusalTemplate.fill(
                "加载器这边还没做到 {thing}。", "等我们修好。", Map.of(), CodeLabels.Owner.LOADER_DEBT);

        assertEquals(RefusalTemplate.ACTION_NO_OP, filled.action(), "我方债的动作兜底是「无需操作」");
        assertTrue(filled.templateNote().orElseThrow().contains("{thing}"), "缺的记号要写进开发者视图");
    }

    @Test
    void aPlaceholderTemplateWithNoFactsNeverReachesThePlayerWithBraces() {
        // 造一条**带占位符**的模板：这才是「玩家面会不会漏 {」的真形态。
        // 之前这条判据只能证明「已登记的模板恰好没有占位符」，那天来一条带 {mod} 的就会原样印给玩家。
        CodeLabels.Label label = new CodeLabels.Label(
                Refusals.DEPENDENCY_MISSING,
                CodeLabels.Owner.MOD_DEFECT,
                "这个模组要求 {dependency} 必须存在，而这次没有装上。",
                "把 {dependency} 装上，或去掉这条必需依赖。",
                "CLS-006");

        RefusalViews.User user = RefusalViews.of(
                        label, "maid__solmaid-1.1.1-1.20.1.jar", "缺依赖", "查过加载集合 1 件", Map.of())
                .user()
                .orElseThrow();

        String text = String.join("\n", user.lines());
        assertFalse(text.contains("{"), "玩家面绝不许出现 {…}：" + text);
        assertEquals(3, user.lines().size(), "三段仍在（填不满退通用句，不退场）：" + text);
        assertTrue(text.contains(RefusalTemplate.NEUTRAL_CAUSE), "原因段退到通用句：" + text);
        assertTrue(text.contains(RefusalTemplate.ACTION_SEND_EVIDENCE), "动作段退到兜底句：" + text);
    }

    @Test
    void aPlaceholderTemplateWithFactsNamesTheThing() {
        CodeLabels.Label label = new CodeLabels.Label(
                Refusals.DEPENDENCY_MISSING,
                CodeLabels.Owner.MOD_DEFECT,
                "这个模组要求 {dependency} 必须存在，而这次没有装上。",
                "把 {dependency} 装上，或去掉这条必需依赖。",
                "CLS-006");

        RefusalViews.User user = RefusalViews.of(
                        label, "maid__solmaid-1.1.1-1.20.1.jar", "缺依赖", "查过加载集合 1 件",
                        Map.of("dependency", "touhou_little_maid"))
                .user()
                .orElseThrow();

        assertTrue(String.join("\n", user.lines()).contains("touhou_little_maid"), user.lines().toString());
    }

    @Test
    void theRendererKeepsThreeSectionsAndLeaksNoBraces() {
        LoadRefusal refusal = new LoadRefusal(
                Refusals.DEPENDENCY_MISSING,
                "maid__solmaid-1.1.1-1.20.1.jar",
                CodeLabels.require(Refusals.DEPENDENCY_MISSING).clause(),
                "模组 solmaid 声明必需依赖 touhou_little_maid，但本次加载集合里没有任何制品提供它",
                new Attribution.SingleModArtifact("solmaid", "fabric.mod.json", List.of("fabric.mod.json#/depends")),
                false);

        RefusalViews.User user = RefusalViews.of(refusal, "查过加载集合 1 件", Map.of("dependency", "touhou_little_maid"))
                .user()
                .orElseThrow();

        assertEquals(3, user.lines().size(), "三段仍在：" + user.lines());
        assertFalse(String.join("\n", user.lines()).contains("{"), "用户视图里不许留记号：" + user.lines());
    }
}
