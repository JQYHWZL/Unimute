package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 拒绝按**证据族**计数的那一行必须真的存在（审⑤ P10）。
 *
 * <p>缺陷原形：{@code UpstreamGate#evidenceKindOf} 只有冻结测试在调——「这条 {@code MOD_DEFECT}
 * 靠上游同一失败成立、还是靠身份表矛盾」这个区分在日志上没有出口，报表只能看到「模组缺陷 N 条」，
 * 而两者的处置完全不同（改模组 vs 换版本）。判据是对的，缺的是消费点。
 *
 * <p>本类钉住那条产品行本身：四种证据族各一，顺序固定、总数对得上；放行时四个 0 也要印出来
 * （零行是读数，不是「没有这一节」）。
 */
class UpstreamEvidenceFamiliesTest {

    @Test
    void eachEvidenceFamilyIsCountedSeparately() {
        LoadRefusal upstream = refusal(Refusals.MOD_METADATA_MISSING,
                new Attribution.SingleModArtifact("a", "fabric.mod.json", List.of("fabric.mod.json")), false);
        LoadRefusal identity = refusal(Refusals.TARGET_VERSION_MISMATCH,
                new Attribution.IdentityContradiction("b", "minecraft=\"[1.21,)\"", "minecraft=1.20.1"), false);
        LoadRefusal absent = refusal(Refusals.MOD_METADATA_MISSING,
                new Attribution.SingleModArtifact("c", "fabric.mod.json", List.of("fabric.mod.json")), true);
        LoadRefusal ours = refusal(Refusals.MOD_METADATA_MISSING,
                new Attribution.LoaderInternal("preflight", "索引没建好", true), false);

        String line = LoaderPipeline.evidenceFamilies(
                new LoaderPipeline.Verdict.Refused(List.of(upstream, identity, absent, ours), List.of()));

        assertEquals(
                "upstream-evidence upstream-oracle=1 identity-table=1 absent=1 not-a-mod-defect=1 total=4",
                line,
                "四种证据族各数各的、顺序按枚举：合成一个「模组缺陷数」就没人能据此决定改模组还是换版本");
    }

    @Test
    void aCleanVerdictStillPrintsTheLineWithZeros() {
        String line = LoaderPipeline.evidenceFamilies(new LoaderPipeline.Verdict.Planned(
                List.of(), null, List.of(), java.util.Map.of(), null));

        assertTrue(line.startsWith("upstream-evidence "), "放行时这一行也要有：零行是读数，不是「没有这一节」");
        assertTrue(line.endsWith("total=0"), "没有拒绝时总数是 0，不许缺席: " + line);
        assertTrue(line.contains("upstream-oracle=0") && line.contains("identity-table=0"),
                "四个族都要印出来，缺一个就会让读的人以为那一档不存在: " + line);
    }

    private static LoadRefusal refusal(String code, Attribution attribution, boolean residual) {
        return new LoadRefusal(code, "artifact", "CLS-006", "这条记录只说证据族怎么数，不参与被判", attribution, residual);
    }
}
