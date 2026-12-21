package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 两条判决可信度的最小用例：收尾 flush 失败必须换成崩溃码、逐件行的 {@code state=} 必须取该件自己的结论。
 *
 * <p>两条都只改**一个变量**：前一条改「流会不会抛」，后一条改「这件自己有没有缺口」。
 * 判据写在 {@code LoaderMain} 里（{@link LoaderMain#flushOne} / {@link LoaderMain#stateOf}），
 * 不另起一份镜像实现——两个入口并存时，测试验的那条往往不是运行走的那条。
 */
class LoaderMainExitCodeIntegrityTest {

    /** 一个「flush 就抛」的输出流：模组把 stdout 换成自己的流时就是这个形态。 */
    private static PrintStream throwingOnFlush() {
        return new PrintStream(new OutputStream() {
            @Override
            public void write(int oneByte) {
                // 写入照常吞下：这一条只让 flush 抛，其余行为保持正常，唯一变量才成立。
            }

            @Override
            public void flush() {
                throw new IllegalStateException("flush 被替换的流拒了");
            }
        });
    }

    @Test
    void aFailingFlushTurnsTheExitCodeIntoACrashNotARefusal() {
        int refused = LoaderMain.EXIT_REFUSED;

        assertEquals(
                LoaderMain.EXIT_ERROR,
                LoaderMain.flushOne(throwingOnFlush(), refused, List.of("artifact.jar")),
                "收尾 flush 失败必须落到崩溃码：留在拒绝码上，外部脚本会把「我们崩了」读成「模组被拒绝」");
        assertEquals(
                refused,
                LoaderMain.flushOne(new PrintStream(OutputStream.nullOutputStream()), refused, List.of("artifact.jar")),
                "流正常时退出码不许被改：唯一变量是流会不会抛");
    }

    @Test
    void aMissingReportIsRecordedAndDoesNotRefuseTheLaunch() {
        LoadReportHandle.reset();
        List<String> lines = new java.util.ArrayList<>();

        java.util.Optional<dev.unimute.failure.LoadReport> available = HostLauncher.optionalReport(lines::add);

        assertEquals(java.util.Optional.empty(), available, "报告来源没登记时不许在取的那一步抛出去");
        assertEquals(1, lines.size(), "缺席要留且只留一行: " + lines);
        assertTrue(lines.get(0).startsWith("report-write skipped code="), lines.get(0));
    }

    @Test
    void everyVerdictLineCarriesItsOwnStateNotTheBatchWord() {
        LoaderPipeline.ArtifactOutcome clean =
                new LoaderPipeline.ArtifactOutcome("clean.jar", List.of("clean"), List.of(), List.of());
        LoaderPipeline.ArtifactOutcome withGaps =
                new LoaderPipeline.ArtifactOutcome("gaps.jar", List.of("gaps"), List.of(), List.of("一条缺口"));

        assertEquals("PASS", LoaderMain.stateOf(clean), "没有缺口、没被拒的件自己的结论就是 PASS");
        assertEquals(
                "LOADED_WITH_GAPS",
                LoaderMain.stateOf(withGaps),
                "同一批里另一件带缺口，不许把这一件的逐件行标成整批的那个词");
    }

    @Test
    void aRefusedArtifactSaysRefusedNotLoaded() {
        LoaderPipeline.ArtifactOutcome refused = new LoaderPipeline.ArtifactOutcome(
                "refused.jar",
                List.of("refused"),
                List.of(dev.unimute.failure.Refusals.refuse(new dev.unimute.failure.FailureClassifier.Draft(
                        dev.unimute.failure.Refusals.MOD_METADATA_MISSING,
                        "refused.jar",
                        "CLS-006",
                        "这件制品没有可用的描述符，本次不装载",
                        new dev.unimute.failure.Attribution.SingleModArtifact(
                                "refused.jar", "fabric.mod.json (schemaVersion=1)", List.of("fabric.mod.json#/id"))))),
                List.of());

        assertEquals(
                "REFUSED",
                LoaderMain.stateOf(refused),
                "被拒的件没进运行期：逐件行不许写 LOADED（那是「进了运行期」的说法）");
    }
}
