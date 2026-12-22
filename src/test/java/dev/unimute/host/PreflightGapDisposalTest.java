package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 同一个缺口在预检的两条分支上必须得到同一个结局（审④ ⑬）。
 *
 * <p>缺陷原形：预检有两条处置分支，只有前一条（缺口轮）带 {@code admitsAsGap} 判据；后一条
 * （「预检整批拒绝」那条）直接把被指认的制品摘掉。于是同一件制品、同一个缺口，判决取决于
 * 「同批里有没有别人的问题」：缺口单独出现时继续加载，和别人的问题混在一起时整件被摘——
 * 玩家的模组时有时无，而两次日志里的码一模一样。
 *
 * <p>判据钉住「处置只写一处」：{@link LoaderPipeline#dropOrRecord} 对缺口只记债、不动制品；
 * 对制品级拒绝才摘件。混合批次（缺口 + 别人的问题）是原形现场，单列一条。
 */
class PreflightGapDisposalTest {

    @Test
    void aGapKeepsTheArtifactAndRecordsADebt() {
        LoaderPipeline pipeline = new LoaderPipeline();
        List<UmIr.Mod> survivors = new ArrayList<>(List.of(mod("examplemod", "examplemod.jar")));
        List<LoadRefusal> refusals = new ArrayList<>();

        LoaderPipeline.Disposal disposal =
                pipeline.dropOrRecord(gapRefusal("examplemod"), survivors, refusals);

        assertTrue(disposal.gap(), "承载「写法我们不支持」的码必须走缺口那一档");
        assertEquals(1, survivors.size(), "缺口是债，制品必须留在运行期");
        assertTrue(refusals.isEmpty(), "缺口不进 preflightRefusals——那会把一件正常制品判成被拒");
        assertFalse(pipeline.unmappedDebts().isEmpty(), "缺口必须留一行债，否则玩家看不到少了什么");
    }

    @Test
    void anArtifactLevelRefusalDropsOnlyTheBlamedArtifact() {
        LoaderPipeline pipeline = new LoaderPipeline();
        List<UmIr.Mod> survivors = new ArrayList<>(
                List.of(mod("examplemod", "examplemod.jar"), mod("othermod", "othermod.jar")));
        List<LoadRefusal> refusals = new ArrayList<>();

        LoaderPipeline.Disposal disposal =
                pipeline.dropOrRecord(modBrokenRefusal("examplemod"), survivors, refusals);

        assertFalse(disposal.gap(), "模组自身的缺陷不是缺口");
        assertEquals(Optional.of("examplemod"), disposal.blamed());
        assertEquals(List.of("othermod"), survivors.stream().map(mod -> mod.mod().id()).toList(),
                "只许摘被指认的那一件");
        assertEquals(1, refusals.size(), "摘掉的这件要进 preflightRefusals，否则报表里它消失了");
    }

    @Test
    void anUnblamedRefusalIsHandedBackToTheCaller() {
        LoaderPipeline pipeline = new LoaderPipeline();
        List<UmIr.Mod> survivors = new ArrayList<>(List.of(mod("examplemod", "examplemod.jar")));
        List<LoadRefusal> refusals = new ArrayList<>();
        // 归因取**安装侧**：它既不是「我方债」（{@code LoaderInternal} 会被判成缺口），
        // 也不是单件制品/冲突见证，所以 {@code blamedModOf} 与 {@code admitsAsGap} 都给否——
        // 这正是「归不到具体制品」的那一档。
        LoadRefusal unblamed = new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "预检",
                "CLS-006",
                "这件制品的元数据在预检里被判缺字段，但记录没有指认任何一件制品",
                new Attribution.EnvironmentFact("examplemod", "fabric-api", "装进同一个加载集合即可"),
                false);

        LoaderPipeline.Disposal disposal = pipeline.dropOrRecord(unblamed, survivors, refusals);

        assertFalse(disposal.gap());
        assertTrue(disposal.blamed().isEmpty(), "归不到具体制品时必须交回调用方，不许就地挑一个摘掉");
        assertEquals(1, survivors.size(), "没点名就一件都不许摘");
        assertTrue(refusals.isEmpty());
    }

    /**
     * 原形现场：同一批里既有缺口、又有别人的问题。修复前这条分支会把**两个**制品都摘掉。
     */
    @Test
    void aGapNextToSomeoneElsesProblemIsStillAGap() {
        LoaderPipeline pipeline = new LoaderPipeline();
        List<UmIr.Mod> survivors = new ArrayList<>(
                List.of(mod("examplemod", "examplemod.jar"), mod("othermod", "othermod.jar")));
        List<LoadRefusal> refusals = new ArrayList<>();

        for (LoadRefusal refusal : List.of(gapRefusal("examplemod"), modBrokenRefusal("othermod"))) {
            pipeline.dropOrRecord(refusal, survivors, refusals);
        }

        assertEquals(List.of("examplemod"), survivors.stream().map(mod -> mod.mod().id()).toList(),
                "缺口那一件必须留着：它的结局不许取决于同批里有没有别人的问题");
        assertEquals(1, refusals.size(), "被摘的只有写坏的那一件");
    }

    private static LoadRefusal gapRefusal(String modId) {
        return new LoadRefusal(
                dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_SLICE_UNSUPPORTED.code(),
                "com.example.mixin.ExampleMixin#tick",
                "CLS-006",
                "这条 @Slice 的形态我们还不解释，那一处注入点不落地，制品其余部分照跑",
                new Attribution.SingleModArtifact(modId, "mixins[0]", List.of("ExampleMixin.java:12")),
                false);
    }

    private static LoadRefusal modBrokenRefusal(String modId) {
        return new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "com.example.mixin.ExampleMixin#tick",
                "CLS-006",
                "这件制品的注入目标在制品里不存在，是模组自己写错了目标类",
                new Attribution.SingleModArtifact(modId, "mixins[0]", List.of("ExampleMixin.java:12")),
                false);
    }

    private static UmIr.Mod mod(String modId, String fileName) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, "0".repeat(63) + "1", 512L),
                new UmIr.Identity(modId, "1.0.0", modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
