package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionDetails;
import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 探测<b>既不是通过也不是债</b>：它不把制品推成 {@code PARTIALLY_EFFECTIVE}，也不进「本次放弃了什么」，
 * 但必须有一行日志与一列计数（`soft_probe=`）。
 *
 * <p>与冻结用例 {@code LoadReportSkippedVerdictTest} 的分工：那一条钉的是「真的少了一处功能」
 * （{@code SKIPPED}）该判部分生效；本一条钉的是「只是探了一下」不该被判成债。
 */
class SoftProbeDoesNotBecomeDebtTest {

    private static LoadReport.Detail applied() {
        return new LoadReport.Detail(LoadReport.Kind.INJECTION, "tick()V", LoadReport.StepStatus.APPLIED, null, null);
    }

    private static LoadReport.Detail probe() {
        return new LoadReport.Detail(LoadReport.Kind.INJECTION, "com.othermod.Hook#attach()V",
                LoadReport.StepStatus.SOFT_PROBE, "SOFT_PROBE",
                "目标是 OTHER_MOD 命名空间，模组用 @Pseudo 声明了可以缺");
    }

    @Test
    void probeDoesNotDegradeTheVerdict() {
        LoadReport.Artifact artifact = new LoadReport.Artifact("examplemod.jar", LoadReport.Loader.FABRIC,
                LoadReport.Artifact.deriveVerdict(List.of(applied(), probe())), List.of(applied(), probe()));

        assertEquals(LoadReport.Verdict.FULLY_EFFECTIVE, artifact.verdict(),
                "探了一下没装的模组，什么也没少：判部分生效就是把探测算成我方债");
    }

    @Test
    void probeIsNotListedInWhatWeGaveUp() {
        LoadReport.Artifact artifact = new LoadReport.Artifact("examplemod.jar", LoadReport.Loader.FABRIC,
                LoadReport.Artifact.deriveVerdict(List.of(applied(), probe())), List.of(applied(), probe()));

        String abandoned = String.join("\n", new LoadReport(List.of(artifact)).abandonedLines());
        assertFalse(abandoned.contains("com.othermod.Hook"), "探测不进「本次放弃了什么」：" + abandoned);
        assertTrue(abandoned.contains("全部生效"), abandoned);
    }

    private static InjectionEngine.LedgerEntry zeroMatch() {
        return new InjectionEngine.LedgerEntry(
                "com.example.mixin.ClientMixin", "Inject", "INJECT", "net.minecraft.class_310", "tick()V",
                "@At(\"INVOKE\")", "", InjectionEngine.Status.SKIPPED,
                // code 位在前、site 位在后：放反了会让 code 变成空串，于是它退回 SKIPPED，测的就不是这一档了。
                LedgerCodes.AT_TARGET_ABSENT_IN_METHOD, "",
                "零匹配，按上游宽容放行（require=0：没有计数要求，零匹配不算失败）");
    }

    @Test
    void zeroMatchSkipBecomesASoftProbeDetail() {
        LoadReport.Detail detail = InjectionDetails.of(new InjectionEngine.Outcome(Map.of(), List.of(zeroMatch()))).get(0);
        assertEquals(LoadReport.StepStatus.SOFT_PROBE, detail.status(),
                "require=0 零匹配是上游容许的探测：记 SKIPPED 会把它算成「放弃了一处功能」");
    }

    @Test
    void otherSkipsStaySkipped() {
        InjectionEngine.LedgerEntry genuine = new InjectionEngine.LedgerEntry(
                "com.example.mixin.ClientMixin", "Inject", "INJECT", "net.minecraft.class_310", "tick()V",
                "@At(\"HEAD\")", "", InjectionEngine.Status.SKIPPED, "",
                LedgerCodes.HANDLER_ABSENT, "处理器方法不在混入类里，这条注入无处落地");
        LoadReport.Detail detail = InjectionDetails.of(new InjectionEngine.Outcome(Map.of(), List.of(genuine))).get(0);
        assertEquals(LoadReport.StepStatus.SKIPPED, detail.status(),
                "别的跳过是真放弃，不许一起搬进探测");
    }
}
