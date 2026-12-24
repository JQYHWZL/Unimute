package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 「Mods 屏能渲出一件有缺口的模组并显示原因」：数据只从 {@link LoadReport} 来，不另算一遍。
 *
 * <p>判据逐条对齐任务的四栏：
 *
 * <ol>
 *   <li><b>来源格式</b>：每件制品的 loader（{@code FORGE}/{@code FABRIC}/…）必须出现在行里与详情里；</li>
 *   <li><b>加载状态</b>：{@code PARTIALLY_EFFECTIVE} 要写清是「加载器能力缺口」，不是笼统的「通过」；</li>
 *   <li><b>缺口/拒绝原因</b>：码、subject、人话原因三样都要出现在这一件的损失清单里；</li>
 *   <li><b>我们自己没做到什么</b>：该件计入 {@link LoadOutcomeModel#gaps()}（「我方债」），
 *       并在折行后**一个字符都不少**——被截掉的正好是原因那一段。</li>
 * </ol>
 */
class ModsScreenGapReasonTest {

    private static final String GAP_CODE = "MIXIN_SLICE_UNSUPPORTED";
    private static final String GAP_SUBJECT = "@Slice(from, to) 两端都没写";
    private static final String GAP_REASON = "切片端点没有被我们承载，这一处注入没有落下去";

    private static LoadReport reportWithOneGapMod() {
        return new LoadReport(List.of(
                new LoadReport.Artifact(
                        "create-1.20.1-6.0.8.jar",
                        LoadReport.Loader.FORGE,
                        LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                        List.of(
                                new LoadReport.Detail(LoadReport.Kind.INJECTION,
                                        "net.minecraft.class_310#method_1551",
                                        LoadReport.StepStatus.APPLIED, null, null),
                                new LoadReport.Detail(LoadReport.Kind.GAP,
                                        GAP_SUBJECT,
                                        LoadReport.StepStatus.GAP,
                                        GAP_CODE,
                                        GAP_REASON)),
                        LoadReport.Identity.unknown())));
    }

    @Test
    void theScreenShowsOneGapModWithItsLoaderStatusAndReason() {
        LoadOutcomeModel model = LoadOutcomeModel.from(Optional.of(reportWithOneGapMod()));

        assertEquals(1, model.rows().size(), "一件制品占一行");
        LoadOutcomeModel.Row row = model.rows().get(0);
        assertEquals("FORGE", row.loader(), "来源格式必须写出来");
        assertTrue(row.status().contains("PARTIALLY_EFFECTIVE"), "加载状态必须写出来：" + row.status());
        assertTrue(row.status().contains("加载器能力缺口"),
                "带缺口的件必须写明是加载器能力缺口，不许写成 PASS：" + row.status());

        assertEquals(1, row.losses().size(), "一条缺口就是一条损失（APPLIED 那条不算）");
        String loss = row.losses().get(0);
        assertTrue(loss.contains(GAP_CODE), "原因里必须有码：" + loss);
        assertTrue(loss.contains(GAP_SUBJECT), "原因里必须有 subject：" + loss);
        assertTrue(loss.contains(GAP_REASON), "原因里必须有人话：" + loss);
        assertEquals(1, model.gaps(), "这一条计入「我们自己没做到什么」");
        assertEquals(0, model.refused(), "带缺口仍然加载了：不是 REFUSED");
    }

    @Test
    void theRowLineCarriesEveryColumnInOneLine() {
        LoadOutcomeModel model = LoadOutcomeModel.from(Optional.of(reportWithOneGapMod()));

        String line = model.rows().get(0).line();
        assertTrue(line.startsWith("create-1.20.1-6.0.8.jar [FORGE] "), "行首是 制品 [来源格式] 状态：" + line);
        assertTrue(line.contains("← " + GAP_CODE), "损失挂在状态后面：" + line);
        assertTrue(line.contains(GAP_REASON), "人话原因必须在行里：" + line);
    }

    @Test
    void wrappingTheReasonOntoANarrowScreenKeepsEveryCharacter() {
        LoadOutcomeModel model = LoadOutcomeModel.from(Optional.of(reportWithOneGapMod()));

        List<String> wrapped = model.displayLines(text -> text.length(), 24);
        String joined = String.join("", wrapped);
        assertTrue(wrapped.size() > 1, "窄屏上这一行必须折成多行，而不是一行塞不下：" + wrapped);
        assertFalse(joined.contains("…"),
                "屏幕侧不许用省略号截断原因（被截掉的正好是「缺什么、为什么」）：" + wrapped);
        assertTrue(joined.replace(" ", "").contains(GAP_REASON.replace(" ", "")),
                "折行后原因的人话一个字符都不少：" + wrapped);
        assertTrue(joined.replace(" ", "").contains(GAP_CODE), "折行后码也必须还在：" + wrapped);
    }
}
