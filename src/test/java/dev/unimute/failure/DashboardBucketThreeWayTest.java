package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 主仪表三桶的可执行证据：造三件分别落在三桶的制品，断言逐件归因与整批统计都对。
 *
 * <p>还要钉住「我方债不会因为难件被拒而虚低」这条：产出点的归因证据不完整（残余）而码表把它登记成
 * 模组缺陷时，桶必须落我方债并留一条 `disagreements`——否则「不支持就带码拒绝」的策略会让主仪表
 * 随着语料变难而变好，而这正是它被换掉的原因。
 */
class DashboardBucketThreeWayTest {

    private static LoadRefusal ourDebt() {
        return new LoadRefusal(
                Refusals.STAGE_OUTCOME_UNKNOWN,
                "stage=PLAN",
                "CLS-018",
                "阶段结果落在未知档：本次加载的判决无法成形，按加载器自身问题记账",
                new Attribution.LoaderInternal("phase-machine", "每条阶段转移都必须给出已知结果", true),
                false);
    }

    private static LoadRefusal modDefect() {
        return new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "example-mod",
                "CLS-006",
                "制品缺少可读的模组描述符：声明面无法建立，转换无从开始",
                new Attribution.SingleModArtifact(
                        "example-mod", "fabric.mod.json schema", List.of("fabric.mod.json")),
                false);
    }

    private static LoadRefusal conflict() {
        return new LoadRefusal(
                Refusals.REGISTRY_DUPLICATE,
                "minecraft:stone",
                "CLS-001",
                "两件模组注册了同一个注册项 id：各自单独都能用，装在一起才撞车",
                new Attribution.ConflictWitness(
                        List.of("alpha", "beta"), Map.of("alpha", true, "beta", true)),
                false);
    }

    @Test
    void threeArtifactsLandInThreeBuckets() {
        assertEquals(DashboardBucket.OUR_DEBT, DashboardBucket.of(ourDebt()).bucket().orElseThrow());
        assertEquals(DashboardBucket.MOD_DEFECT, DashboardBucket.of(modDefect()).bucket().orElseThrow());
        assertEquals(DashboardBucket.CONFLICT, DashboardBucket.of(conflict()).bucket().orElseThrow());
    }

    @Test
    void censusCountsPiecesAndRatios() {
        List<DashboardCensus.Item> items = List.of(
                new DashboardCensus.Item("alpha.jar", DashboardBucket.ofArtifact(List.of(ourDebt()), 0)),
                new DashboardCensus.Item("beta.jar", DashboardBucket.ofArtifact(List.of(modDefect()), 0)),
                new DashboardCensus.Item("gamma.jar", DashboardBucket.ofArtifact(List.of(conflict()), 0)),
                new DashboardCensus.Item("delta.jar", DashboardBucket.ofArtifact(List.of(), 0)));

        DashboardCensus census = DashboardCensus.of(items);
        assertEquals(4, census.artifacts(), "分母是全部已判决件，含干净通过");
        assertEquals(1, census.clean(), "零拒绝零缺口的那件是干净通过，不进任何一桶");
        assertEquals(1, census.ourDebt());
        assertEquals(1, census.modDefect());
        assertEquals(1, census.conflict());
        assertEquals(0, census.disagreements());
        assertEquals(0.25, census.ourDebtRatio(), "我方债率 = 1/4，分母含干净通过");
        assertTrue(census.line().contains("our_debt_ratio=0.25"), census.line());
    }

    @Test
    void gapsAreOurDebtEvenWhenTheArtifactAlsoCarriesAModDefect() {
        DashboardBucket.Verdict verdict = DashboardBucket.ofArtifact(List.of(modDefect()), 3);
        assertEquals(DashboardBucket.OUR_DEBT, verdict.bucket().orElseThrow(),
                "带缺口的件是我们的债：缺口不许因为同时有模组缺陷而被藏进别人的桶");
    }

    @Test
    void insufficientEvidenceIsOurDebtAndIsCounted() {
        LoadRefusal residual = new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "example-mod",
                "CLS-004",
                "归因证据不完整：说不清是模组写坏了还是我们没做，按不确定默认拒绝",
                new Attribution.LoaderInternal("failure-classifier", "说不清责任时不许推给模组", false),
                true);

        DashboardBucket.Verdict verdict = DashboardBucket.of(residual);
        assertEquals(DashboardBucket.OUR_DEBT, verdict.bucket().orElseThrow(),
                "证据不足一律算我们的：这正是「我方债不会虚低」的那条判据");
        // 2026-12-21：分桶口径改成「以最终归属为准」（`RefusalTally` 不再拿归因表否决记录自己的 kind），
        // 于是这条记录的产出点（LoaderInternal）与统计桶（LOADER_DEFECT）**不再打架**——`disagreements()` 因此是 0。
        // 原来断言 1 钉的是那张矛盾；矛盾被修掉了，用例改成钉「不再矛盾」，另配一条真正矛盾的记录在下面。
        assertEquals(0, verdict.disagreements(), "两边已经一致（都算我方），不该再报矛盾");

        LoadRefusal contradictory = new LoadRefusal(
                CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code(),
                "example-mod",
                "CLS-005",
                "产出点写着模组缺陷，而同一个码在归因表里算我方债",
                new Attribution.SingleModArtifact("example-mod", "成员必须存在", java.util.List.of("mixin.json:3")),
                false);
        DashboardBucket.Verdict conflicting = DashboardBucket.of(contradictory);
        assertEquals(DashboardBucket.OUR_DEBT, conflicting.bucket().orElseThrow(),
                "两张表打架时一律落我方债，不许挑对我们有利的那个");
        assertEquals(1, conflicting.disagreements(), "矛盾本身要能被报表看见");
    }

    @Test
    void emptyInputIsNotAZeroRatio() {
        DashboardCensus empty = DashboardCensus.of(List.of());
        assertEquals(0, empty.artifacts());
        assertTrue(empty.line().contains("our_debt_ratio=未取到"), "分母为 0 记未取到，不许记 0.0");
        assertThrows(IllegalStateException.class, empty::ourDebtRatio);
    }
}
