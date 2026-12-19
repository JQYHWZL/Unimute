package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * {@link InjectionDetails} 的三条判据：不聚合、零条不算生效、拒绝必带码。
 *
 * <p>这些用例钉的是报表口径而不是注入变换本身：报表替我们撒谎比少一个功能更难查。
 */
class InjectionDetailsTest {

    private static InjectionEngine.LedgerEntry entry(
            String mixin, String target, String member, InjectionEngine.Status status, String code, String detail) {
        return new InjectionEngine.LedgerEntry(
                mixin, "Inject", "INJECT", target, member, "HEAD", "", status, code, "", detail);
    }

    @Test
    void everyLedgerRowBecomesItsOwnReportRow() {
        InjectionEngine.Outcome outcome = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.A", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.REFUSED,
                        "HANDLER_ABSENT", "Mixin 类里没有处理器 onTick()V"),
                entry("m.B", "net.minecraft.class_310", "render(Z)V", InjectionEngine.Status.REFUSED,
                        "AT_TARGET_ABSENT_IN_METHOD", "方法里没有那条调用"),
                entry("m.C", "net.minecraft.class_310", "stop()V", InjectionEngine.Status.APPLIED, "", "写入 x")));

        List<LoadReport.Detail> details = InjectionDetails.of(outcome);

        assertEquals(3, details.size(), "三条注入失败就是三行，不许合并成一条");
        assertEquals(
                List.of("net.minecraft.class_310#render(Z)V", "net.minecraft.class_310#stop()V",
                        "net.minecraft.class_310#tick()V"),
                details.stream().map(LoadReport.Detail::subject).sorted().toList());
        LoadReport.Detail applied = details.stream()
                .filter(detail -> detail.subject().equals("net.minecraft.class_310#stop()V"))
                .findFirst()
                .orElseThrow();
        assertEquals(LoadReport.StepStatus.APPLIED, applied.status());
        assertNull(applied.code(), "生效的条目不该带码");
        assertTrue(applied.detail().contains("m.C"), applied.detail());
    }

    @Test
    void emptyLedgerIsUnknownNotEverythingApplied() {
        List<LoadReport.Detail> details =
                InjectionDetails.of(new InjectionEngine.Outcome(Map.of(), List.of()));

        assertEquals(1, details.size());
        assertEquals(LoadReport.StepStatus.UNKNOWN, details.get(0).status(), "零条记录必须是「没算」");
        assertTrue(details.get(0).detail().contains("台账是空的"), details.get(0).detail());
        assertEquals(
                LoadReport.Verdict.UNKNOWN,
                LoadReport.Artifact.deriveVerdict(details),
                "报表结论不能把「没算」当成「全部生效」");
    }

    @Test
    void locatedRowKeepsItsCodeAndSaysWhyItDidNotLand() {
        InjectionEngine.Outcome outcome = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.D", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.LOCATED,
                        "ARG_TRANSFORM_UNIMPLEMENTED", "注入点已定位，但没有对应的字节码改写")));

        LoadReport.Detail detail = InjectionDetails.of(outcome).get(0);

        assertEquals(LoadReport.StepStatus.LOCATED, detail.status());
        assertEquals("ARG_TRANSFORM_UNIMPLEMENTED", detail.code(), "定位到了却没落，码必须留着");
        assertEquals(
                LoadReport.Verdict.REFUSED,
                LoadReport.Artifact.deriveVerdict(List.of(detail)),
                "只有一条没落的记录时不能算出「生效」");
    }

    @Test
    void refusalWithoutCodeIsAnErrorInsteadOfAPass() {
        InjectionEngine.Outcome outcome = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.E", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.REFUSED, "", "没有码")));

        IllegalStateException thrown =
                assertThrows(IllegalStateException.class, () -> InjectionDetails.of(outcome));
        assertTrue(thrown.getMessage().contains("没有码"), thrown.getMessage());
    }

    @Test
    void anUnregisteredCodeDegradesWithItsRawCodeAndLeavesATrace() {
        InjectionEngine.Outcome outcome = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.G", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.REFUSED,
                        "NOT_A_REGISTERED_CODE", "这条注入没落地")));

        // 不抛：抛会把「一条注入的账没登记」放大成「整份报告退化」——同轮其它制品的判决会一起消失。
        LoadReport.Detail detail = InjectionDetails.of(outcome).get(0);

        assertEquals(LoadReport.StepStatus.REFUSED, detail.status(), "判决本身仍然是拒绝");
        assertEquals("NOT_A_REGISTERED_CODE", detail.code(), "原码必须留着——聚合时还要按它找到这一条");
        assertTrue(detail.detail().contains("未登记的码"), "降级要留痕，点名是哪个码没登记: " + detail.detail());
    }

    @Test
    void aLocalsCaptureFailureDoesNotTakeDownTheWholeReport() {
        InjectionEngine.Outcome broken = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.H", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.REFUSED,
                        "INJECT_LOCALS_FAIL_EXCEPTION", "locals 捕获失败，按 CAPTURE_FAILEXCEPTION 停在变换期"),
                entry("m.H", "net.minecraft.class_310", "tick()V", InjectionEngine.Status.APPLIED, "", "")));
        InjectionEngine.Outcome healthy = new InjectionEngine.Outcome(Map.of(), List.of(
                entry("m.I", "net.minecraft.class_96", "tick()V", InjectionEngine.Status.APPLIED, "", "")));

        // 两条各自转换：一条注入失败不许把另一件的报表一起带走。
        List<LoadReport.Detail> brokenDetails = InjectionDetails.of(broken);
        List<LoadReport.Detail> healthyDetails = InjectionDetails.of(healthy);

        assertEquals(2, brokenDetails.size(), "同一份台账里另一条 APPLIED 仍要出报表: " + brokenDetails);
        assertEquals(LoadReport.StepStatus.APPLIED, healthyDetails.get(0).status(),
                "别的制品的判决不受这条 locals 失败影响");
        assertEquals("INJECT_LOCALS_FAIL_EXCEPTION", brokenDetails.get(0).code(),
                "这个码现在已登记，走的是正常路径（不带「未登记」痕）");
        assertFalse(brokenDetails.get(0).detail().contains("未登记的码"),
                "登记之后不该再有降级痕: " + brokenDetails.get(0).detail());
    }

    @Test
    void skippedOptionalTargetIsReportedAsSkipped() {
        InjectionEngine.Outcome outcome = new InjectionEngine.Outcome(Map.of(), List.of(
                new InjectionEngine.LedgerEntry("m.F", "Inject", "INJECT", "dev.other.ClientClass", "tick()V",
                        "HEAD", "", InjectionEngine.Status.SKIPPED, "SKIPPED_OPTIONAL_TARGET", "",
                        "目标类缺席，但 Mixin 用 @Pseudo 声明了可选")));

        LoadReport.Detail detail = InjectionDetails.of(outcome).get(0);

        assertEquals(LoadReport.StepStatus.SKIPPED, detail.status(), "可选目标缺席是跳过，不是生效也不是拒绝");
        assertEquals("SKIPPED_OPTIONAL_TARGET", detail.code());
    }
}
