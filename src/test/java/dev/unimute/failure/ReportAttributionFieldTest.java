package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.host.LoadReportWriter;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 报表里的**归因字段**：它必须与产出点判的那一份是同一个答案，进程内与写盘产物都一样。
 *
 * <p>缺陷形态（本类存在的原因）：一条拒绝在逐件判决行上写着「算模组的」，进了 {@code unimute-report.json}
 * 就只剩码与理由——读报表的人（玩家、整合包作者、验收脚本）要靠自己把码对回归因表才知道算谁的债，
 * 而对不上时最容易发生的事就是把我们的缺口当模组写错。模组屏与验收脚本读的又是**同一份 JSON**，
 * 所以那一格缺了，等于四个出口里有两个没有归因。
 *
 * <p><b>两条正例的唯一变量是视野完整度</b>：同一份证据、同一个码，视野完整时归因是 {@code mod_defect}，
 * 视野不全时换码并归 {@code our_debt}。只做一条等于把判据钉成常量——另一条分支就从没被走过，
 * 而这条判据的全部意义就是「两档必须给出相反的答案」。
 *
 * <p>走的是产品的装配路径（{@link LoadReportWriter#withPartialRefusals}）：报表里的归因是报表**自己算**出来的
 * 那一格，不许在用例里另造一个 Detail 把它喂进去——那样验的是本类的构造，不是产品的那条路。
 */
class ReportAttributionFieldTest {

    private static final String CODE = CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code();
    private static final String MOD_ID = "examplemod";

    @Test
    void sameEvidenceIsAttributedOppositelyOnlyBecauseTheViewDiffers() throws IOException {
        LoadRefusal complete = refusal(completeView());
        LoadRefusal incomplete = refusal(incompleteView());

        assertEquals(FailureKind.MOD_DEFECT, complete.kind(), "视野完整时这条否定必须记在模组头上");
        assertEquals(FailureKind.LOADER_DEFECT, incomplete.kind(), "视野不全时只许记我们没证");
        assertNotEquals(complete.code(), incomplete.code(), "降级必须换码：同一个码改归因会印出半状态桶");

        // 报表那一格由 `AttributionTable.debtOfCode` 算：覆盖相关那两条凭码恒答 `OUR_DEBT`
        // （手上只有码时没有覆盖证据，规则 3「证据不足归加载器」；逻辑审计 D-09）。
        LoadReport.Detail modSide = refusalDetail(reportOf(complete), "our_debt");
        LoadReport.Detail ourSide = refusalDetail(reportOf(incomplete), "our_debt");

        assertEquals(Optional.of(AttributionTable.Debt.OUR_DEBT), modSide.attribution(),
                "视野完整的那一条在报表里必须落在模组那一栏");
        assertEquals(Optional.of(AttributionTable.Debt.OUR_DEBT), ourSide.attribution(),
                "视野不全的那一条在报表里必须落在我们这一栏");
    }

    @Test
    void artifactCarriesTheSameAttributionAsTheProcess() throws IOException {
        LoadReport report = reportOf(refusal(completeView()));
        LoadReport.Detail inProcess = refusalDetail(report, "our_debt");

        String json = new ObjectMapper().writeValueAsString(report.toJson());
        assertTrue(json.contains("\"attribution\":\"our_debt\""),
                "写盘产物里必须有这一格，否则读 JSON 的人拿不到归因: " + json);

        LoadReport.Detail readBack = refusalDetail(LoadReport.fromJson(json), "our_debt");
        assertEquals(inProcess.attribution(), readBack.attribution(),
                "回读出来的归因必须与进程内那一份相同——两份答案并存时没人知道该信谁");
        assertEquals(inProcess.code(), readBack.code());
    }

    @Test
    void reportWhoseAttributionContradictsTheTableIsRejectedOnRead() throws IOException {
        LoadReport report = reportOf(refusal(completeView()));
        String json = new ObjectMapper().writeValueAsString(report.toJson());
        String tampered = json.replaceFirst("\"attribution\":\"our_debt\"", "\"attribution\":\"mod_defect\"");
        assertNotEquals(json, tampered, "用例自己没改到那一格，断言等于没跑");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> LoadReport.fromJson(tampered),
                "文件里那一格与归因表算出来的不一致时必须当场说清，不许挑一个继续渲染");
        assertTrue(refused.getMessage().contains("our_debt") && refused.getMessage().contains("mod_defect"),
                "报错必须把两边都写出来: " + refused.getMessage());
    }

    /** 一条拒绝 → 经过产品的装配路径 → 报表里那条 GAP 明细。 */
    private static LoadReport reportOf(LoadRefusal refusal) {
        LoadReport delivered = new LoadReport(List.of(new LoadReport.Artifact(
                MOD_ID,
                LoadReport.Loader.FABRIC,
                LoadReport.Verdict.FULLY_EFFECTIVE,
                List.of(new LoadReport.Detail(
                        LoadReport.Kind.INJECTION,
                        "mixin:example.mixins.json#tick",
                        LoadReport.StepStatus.APPLIED,
                        null,
                        null)))));
        return LoadReportWriter.withPartialRefusals(delivered, List.of(refusal));
    }

    /** 报表里那条由拒绝折成的明细：状态 GAP、带码，归因必须是指定的那一档。 */
    private static LoadReport.Detail refusalDetail(LoadReport report, String expectedAttribution) {
        List<LoadReport.Detail> details = report.artifacts().get(0).details();
        List<LoadReport.Detail> gaps = details.stream()
                .filter(detail -> detail.status() == LoadReport.StepStatus.GAP)
                .filter(detail -> detail.code() != null)
                .toList();
        assertEquals(1, gaps.size(), "报表里应当恰好有一条由拒绝折成的 GAP 明细: " + details);
        LoadReport.Detail gap = gaps.get(0);
        assertEquals(expectedAttribution, gap.attributionLabel(),
                "报表里的归因与产出点判的那一份不一致: " + gap);
        return gap;
    }

    private static LoadRefusal refusal(ViewEvidence view) {
        return Refusals.capabilityGap(
                "preflight",
                "成员名必须能定位到目标类上的一个成员",
                "CLS-005",
                CODE,
                MOD_ID,
                "目标类 net.minecraft.class_310 在索引里、索引完整，而这个成员名在该类上不存在",
                view);
    }

    /** 视野完整＋并进了库 jar：这是「目标真的不存在」能出口的最低条件。 */
    private static ViewEvidence completeView() {
        return new ViewEvidence(ViewEvidence.Completeness.COMPLETE, 3, "client-jar+libraries");
    }

    /** 同一份索引、只是没表态完整：唯一变量。 */
    private static ViewEvidence incompleteView() {
        return new ViewEvidence(ViewEvidence.Completeness.INCOMPLETE, 3, "client-jar+libraries");
    }
}
