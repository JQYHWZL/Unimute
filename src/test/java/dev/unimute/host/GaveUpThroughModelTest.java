package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.unimute.host.builtin.LoadOutcomeModel;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.MixinPreflight;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 三节的**唯一数据入口**是 {@code LoadOutcomeModel#gaveUp}，渲染只有 {@code StartupGaveUp#lines()} 一处。
 *
 * <h2>这条用例防的是什么</h2>
 *
 * <p>同一个摘要被两处各算一份，症状是「启动摘要说 11 条、Mods 屏说 9 条」——两份报表不一致时，
 * 读的人不知道该信哪一份，而两处都会各自看起来「有据可查」。所以判据写成**逐字相同**：
 * 经模型入口拿到的对象渲染出来的行，必须与直接构造的完全相同，一条不差。
 *
 * <p>另一半是「空态也是数据」：没有计划时（整批被拒那一路）也必须渲染出三节的标题与「0 条」说明行，
 * 不许因为空就什么都不打——静默与「这次真的没有」在日志里是同一个形态。
 */
class GaveUpThroughModelTest {

    @Test
    void theModelEntryPointRendersExactlyWhatTheComposerRenders() {
        MixinPreflight.Plan plan = new MixinPreflight.Plan(
                Map.of(),
                List.of(new MixinPreflight.OptionalMixinInapplicable(
                        "com/example/examplemod/mixin/ExampleMixin",
                        "net/minecraft/class_1921#method_1()V",
                        "examplemod",
                        new UmIr.Origin("fabric", "examplemod.mixins.json", "/mixins/0"),
                        "stage=CONFIG；" + MixinPreflight.Plan.CONDITIONAL_SKIP_MARKER + "：目标类不在制品与索引里")),
                List.of());

        List<String> viaModel = LoadOutcomeModel.gaveUp(Optional.of(plan)).lines();
        List<String> direct = StartupGaveUp.of(Optional.of(plan)).lines();

        assertEquals(direct, viaModel, "经模型入口与直接构造必须逐字相同——两份渲染就是两份数的起点");
        assertFalse(viaModel.isEmpty(), "三节至少要打出三个标题行");
    }

    @Test
    void withoutAPlanTheSectionsStillPrintTheirEmptyStates() {
        List<String> lines = LoadOutcomeModel.gaveUp(Optional.empty()).lines();

        assertEquals(StartupGaveUp.of(Optional.empty()).lines(), lines, "空态也必须走同一条渲染");
        assertTrueHasEmptyState(lines);
    }

    private static void assertTrueHasEmptyState(List<String> lines) {
        boolean pluginEmpty = lines.stream()
                .anyMatch(line -> line.startsWith("plugin-gated 0 条："));
        org.junit.jupiter.api.Assertions.assertTrue(pluginEmpty,
                "没有计划时 plugin-gated 必须打「0 条」说明行，不许静默: " + lines);
    }
}
