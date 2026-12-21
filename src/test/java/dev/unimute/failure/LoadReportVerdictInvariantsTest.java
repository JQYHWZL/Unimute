package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.unimute.failure.LoadReport.Artifact;
import dev.unimute.failure.LoadReport.Detail;
import dev.unimute.failure.LoadReport.Loader;
import dev.unimute.failure.LoadReport.StepStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「装上了但没这一维」不是「被拒绝」；「完全生效」不许靠换词绕过。
 *
 * <h2>两条要钉住的错</h2>
 *
 * <ol>
 *   <li><b>两个推导函数对同一输入给出相反结论</b>：`deriveVerdict` 在「没有正例」时给 {@code REFUSED}，
 *       而 `deriveDelivered` 在「没有正例也没有负例」时给 {@code UNKNOWN}。触发输入真实存在——一件只夹带库
 *       （明细只有 {@code CARRIED}）或压根没声明 mixin（只有 {@code NOT_APPLICABLE}）的制品，
 *       会被写成 {@code REFUSED}，而 {@code REFUSED} 的含义是**没进运行期**：那件其实装进去了。</li>
 *   <li><b>`FULLY_EFFECTIVE` 没有任何构造要求</b>：把一条缺口明细改成 {@code NOT_APPLICABLE}，
 *       任何一件都能走到「完全生效」。它必须至少有一条正例、且没有任何负例/缺口/未知。</li>
 * </ol>
 */
class LoadReportVerdictInvariantsTest {

    private static Detail detail(StepStatus status) {
        LoadReport.Kind kind = status.negative() ? LoadReport.Kind.GAP : LoadReport.Kind.INJECTION;
        return new Detail(kind, "bench.Host#tick", status, null, "synthetic");
    }

    @Test
    void onlyNotApplicableIsUnknownNotRefused() {
        List<Detail> details = List.of(detail(StepStatus.NOT_APPLICABLE));
        assertEquals(LoadReport.Verdict.UNKNOWN, Artifact.deriveVerdict(details),
                "没有正例也没有负例 ⇒ 算不清，不是拒绝（「这一维不存在」是正面事实）");
        assertEquals(LoadReport.Verdict.UNKNOWN, Artifact.deriveDelivered(details), "两条推导必须给同一个答案");
    }

    @Test
    void onlyCarriedIsUnknownNotRefused() {
        List<Detail> details = List.of(detail(StepStatus.CARRIED), detail(StepStatus.NOT_APPLICABLE));
        assertEquals(LoadReport.Verdict.UNKNOWN, Artifact.deriveVerdict(details),
                "只夹带库的件装进去了，只是没有可观察的一维：不许判 REFUSED");
        assertNotEquals(LoadReport.Verdict.REFUSED, Artifact.deriveVerdict(details), "REFUSED = 没进运行期");
    }

    @Test
    void refusedNeedsAtLeastOneNegativeDetail() {
        List<Detail> details = List.of(detail(StepStatus.REFUSED));
        assertEquals(LoadReport.Verdict.REFUSED, Artifact.deriveVerdict(details), "有反证才下拒绝");
        assertEquals(LoadReport.Verdict.PARTIALLY_EFFECTIVE, Artifact.deriveDelivered(details),
                "交出去了就不可能被拒：那是「带着缺口在里面跑」");
    }

    @Test
    void fullyEffectiveCannotBeConstructedWithoutAPositiveDetail() {
        assertThrows(IllegalArgumentException.class,
                () -> new Artifact("bench.jar", Loader.FORGE, LoadReport.Verdict.FULLY_EFFECTIVE,
                        List.of(detail(StepStatus.NOT_APPLICABLE))),
                "一条正例都没有却宣称完全生效：必须抛");
    }

    @Test
    void fullyEffectiveCannotBeConstructedWithAGap() {
        assertThrows(IllegalArgumentException.class,
                () -> new Artifact("bench.jar", Loader.FORGE, LoadReport.Verdict.FULLY_EFFECTIVE,
                        List.of(detail(StepStatus.APPLIED), detail(StepStatus.GAP))),
                "带着缺口却宣称完全生效：必须抛（缺口是债，不是通过）");
    }

    @Test
    void fullyEffectiveWithOnlyPositivesIsAllowed() {
        Artifact clean = new Artifact("bench.jar", Loader.FORGE, LoadReport.Verdict.FULLY_EFFECTIVE,
                List.of(detail(StepStatus.APPLIED)));
        assertEquals(LoadReport.Verdict.FULLY_EFFECTIVE, clean.verdict());
    }
}
