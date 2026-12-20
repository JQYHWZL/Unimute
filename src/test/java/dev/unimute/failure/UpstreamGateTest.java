package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 上游对照闸：{@code MOD_DEFECT} 只有在能指向上游同一制品的同一失败时才成立。
 *
 * <p>为什么这一族用例必须成对写：判据的两头都会错。放得太松，我们把「上游跑得通、我们跑不通」记成
 * 模组缺陷——那是把我们的债记给模组，玩家看到的是「模组坏了」；收得太紧，上游真的崩了也不许我们说
 * 「这是模组的缺陷」，于是所有真缺陷都被记成我们的，永远不会派回模组作者。所以每条用例都只动一个变量：
 * 上游记录的有无、outcome、provenance 完整性、证据行有无。
 */
class UpstreamGateTest {

    private static final String SHA = "76133efe92aea907cf75562d9e26517deb170e2580e1ecd4979da2c8902de782";

    @Test
    void modDefectWithoutAnyUpstreamControlIsRecordedAsOurDebt() {
        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), UpstreamLedger.empty());

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind(), "没有上游对照时不许说这是模组的缺陷");
        assertEquals(MOD_CODE, gated.code(), "降级只换责任归属，不折码：具体码必须原样出来");
        assertEquals("CLS-005", gated.clause(), "条款也不动，否则复核者回不到原判据");
        assertTrue(gated.residualAttribution(), "降级后必须是残余分支，否则抑制了报表的最强信号");
        assertTrue(gated.detail().contains(UpstreamGate.CONTROL_ABSENT), "理由里必须留可 grep 的标记: " + gated.detail());
        assertTrue(gated.detail().contains(MOD_CODE), "原失败码必须原样留在理由里: " + gated.detail());
    }

    @Test
    void upstreamRunningTheSameArtifactMakesTheDefectOurs() {
        UpstreamLedger ledger = UpstreamLedger.of(List.of(record(UpstreamOracle.Outcome.RUNS, "Sound engine started")));

        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), ledger);

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind(), "上游跑通就是我们自己的债，不许记给模组");
        assertTrue(gated.detail().contains("上游同一制品跑通"), "理由要写明上游那一发的结局: " + gated.detail());
    }

    @Test
    void recordWithoutProvenanceDoesNotParticipateInTheVerdict() {
        UpstreamOracle incomplete = new UpstreamOracle(
                "lithium-fabric-mc1.20.1-0.11.4.jar", SHA, "fabric", "0.15.11", "1.20.1", "", "oracle/1",
                UpstreamOracle.Outcome.FAILS, "Exception in thread \"main\"", "2026-12-20T01:00:00Z");

        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), UpstreamLedger.of(List.of(incomplete)));

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind(), "缺 provenance 的记录不参与判决");
        assertTrue(gated.detail().contains("jdkVersion"), "理由必须点出缺的是哪一项: " + gated.detail());
    }

    @Test
    void upstreamFailureWithoutAnEvidenceLineIsNotEvidence() {
        UpstreamLedger ledger = UpstreamLedger.of(List.of(record(UpstreamOracle.Outcome.FAILS, "")));

        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), ledger);

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind(), "「上游崩了」这句话本身不是证据，证据必须是能复核的那一行");
    }

    @Test
    void upstreamFailureWithEvidenceKeepsTheModDefectAndCarriesTheEvidence() {
        UpstreamLedger ledger = UpstreamLedger.of(List.of(
                record(UpstreamOracle.Outcome.FAILS, "crash-reports/crash-2026-12-20.txt: NoSuchMethodError Lithium")));

        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), ledger);

        assertEquals(FailureKind.MOD_DEFECT, gated.kind(), "上游同一制品同一失败在手上时，判决成立");
        assertEquals(MOD_CODE, gated.code(), "成立时不许换码");
        assertFalse(gated.residualAttribution(), "有上游证据就不是残余分支");
        assertTrue(gated.detail().contains("NoSuchMethodError Lithium"), "上游证据原文必须能被读到: " + gated.detail());
        assertTrue(gated.detail().contains(SHA), "上游身份里要带制品哈希，读者才能确认对照的是同一件: " + gated.detail());
    }

    @Test
    void aRecordForAnotherArtifactIsNotAControl() {
        UpstreamOracle other = new UpstreamOracle(
                "sodium.jar", "f".repeat(64), "fabric", "0.15.11", "1.20.1", "openjdk 21.0.13.1", "oracle/1",
                UpstreamOracle.Outcome.FAILS, "crash", "2026-12-20T01:00:00Z");

        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.of(SHA), UpstreamLedger.of(List.of(other)));

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind(), "另一件制品崩了不能当这一件的对照");
    }

    @Test
    void refusalsThatAreNotModDefectsPassThroughUntouched() {
        LoadRefusal ours = Refusals.refuse(new FailureClassifier.Draft(
                Refusals.MOD_METADATA_MISSING,
                "probe.jar",
                "CLS-005",
                "fabric.mod.json 整份缺失，制品因此无法进入装载集合",
                new Attribution.LoaderInternal("fabric-converter", "描述文件缺失必须可被判据识别", true)));

        assertSame(ours, UpstreamGate.publish(ours, Optional.of(SHA), UpstreamLedger.empty()), "这道闸只管 MOD_DEFECT");
    }

    @Test
    void missingArtifactHashIsItsOwnReasonNotASilentPass() {
        LoadRefusal gated = UpstreamGate.publish(modDefect(), Optional.empty(), UpstreamLedger.empty());

        assertEquals(FailureKind.LOADER_DEFECT, gated.kind());
        assertTrue(gated.detail().contains("对不上制品内容哈希"), "理由要说清是「对不上」而不是「没跑过」: " + gated.detail());
    }

    private static final String MOD_CODE = Refusals.MOD_METADATA_MISSING_FIELD;

    private static LoadRefusal modDefect() {
        return Refusals.refuse(new FailureClassifier.Draft(
                MOD_CODE,
                "lithium-fabric-mc1.20.1-0.11.4.jar",
                "CLS-005",
                "fabric.mod.json 缺必填字段 version，制品因此无法进入装载集合",
                new Attribution.SingleModArtifact(
                        "lithium",
                        "fabric.mod.json schema",
                        List.of("fabric.mod.json#/version"))));
    }

    private static UpstreamOracle record(UpstreamOracle.Outcome outcome, String evidence) {
        return new UpstreamOracle(
                "lithium-fabric-mc1.20.1-0.11.4.jar",
                SHA,
                "fabric",
                "0.15.11",
                "1.20.1",
                "openjdk 21.0.13.1",
                "unimute-oracle/1",
                outcome,
                evidence,
                "2026-12-20T01:58:57Z");
    }
}
