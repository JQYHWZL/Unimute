package dev.unimute.inject;

import dev.unimute.failure.LedgerCodes;
import dev.unimute.failure.LoadReport;
import dev.unimute.failure.ObservationCodes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 零匹配是**探测**，不是放弃：它要留一行可复核的观察，但不进「本次加载我们放弃了什么」那一节。
 *
 * <p>口径（2026-12-23 改）：上游允许「不写 require 就零匹配也不报错」，那是上游的宽容而不是我们的缺口——
 * 上一版把这一行记成 {@code SKIPPED} 并写进放弃清单，等于替玩家宣布「我们丢了功能」。现在记
 * {@link LoadReport.StepStatus#SOFT_PROBE} + 观察码 {@link ObservationCodes#SOFT_PROBE}：
 * 一行照留（谁探了什么、为什么放过都在），但既不进放弃清单，也不把结论拉成「部分生效」。
 *
 * <p>不变式同时**收紧**：{@code SKIPPED} 与 {@code SOFT_PROBE} 都必须写理由——理由为空就抛，
 * 因为那时摘要只能印「有意跳过：由 … 声明」，玩家看到少了一处功能却不知道原因，那就是静默少做。
 */
class ZeroMatchSkipReachesAbandonedSummaryTest {

    private static InjectionEngine.LedgerEntry zeroMatchSkipped(String detail) {
        return new InjectionEngine.LedgerEntry(
                "com.example.mixin.ClientMixin",
                "Inject",
                "INJECT",
                "net.minecraft.class_310",
                "tick()V",
                "@At(\"INVOKE\")",
                "",
                InjectionEngine.Status.SKIPPED,
                LedgerCodes.AT_TARGET_ABSENT_IN_METHOD,
                "",
                detail);
    }

    private static final String REASON =
            "零匹配，按上游宽容放行：这条注入没有声明 require（上游缺省 0 = 没有计数要求），"
                    + "注入点在 tick()V 里一处都没匹配；功能缺席这件事记在这一行上，不静默";

    @Test
    void zeroMatchIsASoftProbeObservationAndNotInTheAbandonedSummary() {
        LoadReport.Detail detail =
                InjectionDetails.of(new InjectionEngine.Outcome(Map.of(), List.of(zeroMatchSkipped(REASON)))).get(0);

        assertEquals(LoadReport.StepStatus.SOFT_PROBE, detail.status(),
                "零匹配是上游容许的探测，不是「我们放弃了」");
        assertEquals(ObservationCodes.SOFT_PROBE, detail.code(),
                "这一档报的是观察码（第四族、必须登记），不是产出点那条台账码");
        assertTrue(detail.detail().contains("零匹配"), detail.detail());
        assertTrue(detail.detail().contains("宽容放行"), detail.detail());

        LoadReport report = new LoadReport(List.of(new LoadReport.Artifact(
                "example-mod.jar",
                LoadReport.Loader.FABRIC,
                LoadReport.Artifact.deriveVerdict(List.of(detail)),
                List.of(detail))));

        assertEquals(LoadReport.Verdict.UNKNOWN, LoadReport.Artifact.deriveVerdict(List.of(detail)),
                "只有一条软探测时既没有正例也没有反证：算不清，不是「部分生效」，更不是拒绝");

        List<String> lines = report.abandonedLines();
        assertFalse(lines.stream().anyMatch(line -> line.contains("net.minecraft.class_310#tick()V")),
                "软探测不进「本次放弃了什么」那一节，实际: " + lines);
    }

    @Test
    void skipOrObservationWithoutAReasonCannotReachTheSummary() {
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> InjectionDetails.of(new InjectionEngine.Outcome(Map.of(), List.of(zeroMatchSkipped("")))));

        assertTrue(thrown.getMessage().contains("跳过或观察都必须写理由"), thrown.getMessage());
    }
}
