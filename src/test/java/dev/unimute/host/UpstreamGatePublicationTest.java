package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.UpstreamLedger;
import dev.unimute.failure.UpstreamOracle;
import dev.unimute.preflight.InjectionTargetRegistry;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 判决出门前的上游对照闸：同一件真实形态的制品，唯一变量是「有没有上游对照记录」。
 *
 * <p>这条用例跑的是产品那条路（{@link LoaderPipeline#load}），不是转换器单元：一个 {@code MOD_DEFECT}
 * 在转换器里成立、在判决出口被降级，正是这道闸要的形态——转换器只回答「缺陷位置在不在制品内部」，
 * 「上游是不是也跑不通」只能由对照记录回答。
 *
 * <p>三条用例覆盖三种结局：没有对照 → 记我方；有对照但上游跑通 → 记我方；有对照且上游失败并带证据 → 记模组。
 * 只写最后一条等于把闸钉成常量，前两条分支就永远没人走过。
 */
class UpstreamGatePublicationTest {

    @Test
    void withoutAnUpstreamRecordTheArtifactLevelDefectIsRecordedAsOurDebt(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.fabricModMissingVersion(directory);

        LoadRefusal refusal = onlyRefusal(new LoaderPipeline(), jar);

        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "没有上游对照时，制品级缺陷判决必须降级成我方债");
        assertTrue(refusal.detail().contains("未取到上游对照"), "理由里要留下降级的出处: " + refusal.detail());
    }

    @Test
    void anUpstreamRunOfTheSameArtifactMakesItOurDebt(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.fabricModMissingVersion(directory);
        LoaderPipeline pipeline = new LoaderPipeline();
        pipeline.useUpstreamLedger(UpstreamLedger.of(List.of(record(jar, UpstreamOracle.Outcome.RUNS, "Sound engine started"))));

        LoadRefusal refusal = onlyRefusal(pipeline, jar);

        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "上游跑通了同一件制品，缺陷只能在我们在这一侧");
        assertTrue(refusal.detail().contains("上游同一制品跑通"), refusal.detail());
    }

    @Test
    void anUpstreamFailureWithEvidenceKeepsTheDefectOnTheMod(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.fabricModMissingVersion(directory);
        LoaderPipeline pipeline = new LoaderPipeline();
        pipeline.useUpstreamLedger(UpstreamLedger.of(List.of(record(
                jar, UpstreamOracle.Outcome.FAILS, "crash-reports/crash-2026-12-20_095800-client.txt (Missing version)"))));

        LoadRefusal refusal = onlyRefusal(pipeline, jar);

        assertEquals(FailureKind.MOD_DEFECT, refusal.kind(), "上游同一制品同一失败在手上时，判决才能记给模组");
        assertTrue(refusal.detail().contains("crash-reports/crash-2026-12-20_095800-client.txt"), refusal.detail());
    }

    private static LoadRefusal onlyRefusal(LoaderPipeline pipeline, Path jar) throws IOException {
        InjectionTargetRegistry registry =
                IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK));
        LoaderPipeline.Verdict verdict = pipeline.load(List.of(jar), registry);
        LoaderPipeline.Verdict.Refused refused = assertInstanceOf(
                LoaderPipeline.Verdict.Refused.class, verdict, () -> "这件制品应当被拒绝，实际 " + verdict);
        assertEquals(1, refused.refusals().size(), "这件制品只有一条拒绝记录: " + refused.refusals());
        return refused.refusals().get(0);
    }

    private static UpstreamOracle record(Path jar, UpstreamOracle.Outcome outcome, String evidence) throws IOException {
        return new UpstreamOracle(
                jar.getFileName().toString(),
                sha256(jar),
                "fabric",
                "0.15.11",
                "1.20.1",
                "openjdk 21.0.13.1",
                "unimute-oracle/1",
                outcome,
                evidence,
                "2026-12-20T01:58:57Z");
    }

    private static String sha256(Path jar) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(jar)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("JDK 必须带 SHA-256", impossible);
        }
    }
}
