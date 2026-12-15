package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.arbitration.ArbitrationFinding;
import dev.unimute.host.arbitration.ArbitrationSummary;
import dev.unimute.host.arbitration.Arbitrator;
import dev.unimute.host.arbitration.CompatFamilies;
import dev.unimute.host.arbitration.DependencyClosure;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 写方（{@code host/arbitration} 的 {@code ArbitrationSummary.playerLines}）与读方
 * （启动屏的 {@link SplashArbitration}）之间的**格式契约**。
 *
 * <h2>为什么要有这一条</h2>
 *
 * <p>两边一直是「一处写、一处读」，契约只活在一次实测里：写方每条结论落五行
 * （{@code N. <header>} + {@code what:} / {@code why:} / {@code do:} / {@code sides:}），
 * 读方按结构取「几条」与「第一条」。写方少一个字段、或多一行头，读方此前只会把它当成「有内容的说明」
 * 照摆——屏上是「5 条」还是「1 条」全看行数，谁也不知道两边已经不是同一版。
 *
 * <p>所以这里直接**调写方那个函数**取真实产出（不是抄一份字面量进来），喂给读方：
 *
 * <ol>
 *   <li>正例：写方一个发现 → 读方认出 {@code ITEMS}、数出 1 条、落盘后读到 {@code PRESENT}；</li>
 *   <li>反例：写方旧一版（少 {@code sides:} 那一行）→ 读方必须落 {@code LEGACY_FORMAT}，
 *       既不许当成空，也不许静默通过，更不许抛；</li>
 *   <li>干净态：写方没有发现时那单独一行 → 仍然是 {@code PRESENT}，条数是 0。</li>
 * </ol>
 */
class SplashArbitrationFormatTest {

    /** 写方的真实产出：调它自己的函数，不抄字面量（抄一份就等于把契约钉在抄本上）。 */
    private static List<String> writerOutputWithOneFinding() {
        return ArbitrationSummary.playerLines(new Arbitrator.Result(List.of(oneFinding()), List.of()),
                ArbitrationSummary.Text.EN);
    }

    private static ArbitrationFinding oneFinding() {
        return new ArbitrationFinding(
                ArbitrationFinding.Kind.FAMILY_EXCLUSIVE,
                CompatFamilies.Severity.CRITICAL,
                "render-backend",
                "two render backends are installed",
                "both rewrite the chunk pipeline",
                List.of("evidence"),
                "keep one side",
                dev.unimute.failure.AttributionTable.Debt.MOD_CONFLICT,
                List.of(
                        new ArbitrationFinding.Side("a", "sodium", List.of("sodium"), List.of("sodium.jar"),
                                DependencyClosure.dependents(List.of("sodium"), List.of())),
                        new ArbitrationFinding.Side("b", "embeddium", List.of("embeddium"),
                                List.of("embeddium.jar"),
                                DependencyClosure.dependents(List.of("embeddium"), List.of()))),
                ArbitrationFinding.Options.CHOOSE_ONE,
                "fingerprint");
    }

    @Test
    void theWriterOutputIsTheShapeTheScreenKnows() {
        List<String> lines = writerOutputWithOneFinding();
        assertEquals(5, lines.size(), "写方一条结论应当落五行，实际: " + lines);
        assertEquals(SplashArbitration.Shape.ITEMS, SplashArbitration.shapeOf(lines),
                "读方认不出写方的形状: " + lines);
        assertEquals(1, SplashArbitration.items(lines),
                "一条结论必须数成 1 条（按行数算会说成 5 条）: " + lines);
    }

    @Test
    void theWriterOutputIsReadBackAsPresent(@TempDir Path gameDirectory) throws IOException {
        List<String> lines = writerOutputWithOneFinding();
        Files.writeString(gameDirectory.resolve(SplashArbitration.SUMMARY_FILE),
                String.join(System.lineSeparator(), lines), StandardCharsets.UTF_8);

        List<String> log = new ArrayList<>();
        SplashArbitration.Snapshot snapshot = SplashArbitration.read(gameDirectory, log::add);

        assertEquals(SplashArbitration.Status.PRESENT, snapshot.status(),
                "写方产出的文件必须被读成 PRESENT，实际 " + snapshot.status() + "，台账: " + log);
        assertEquals(1, SplashArbitration.items(snapshot.lines()), "读回来仍要数成 1 条: " + snapshot.lines());
        assertTrue(log.isEmpty(), "正例不该落任何缺陷台账: " + log);
    }

    @Test
    void anOlderWriterShapeIsReportedAsADifferentBuild(@TempDir Path gameDirectory) throws IOException {
        List<String> full = writerOutputWithOneFinding();
        List<String> older = new ArrayList<>(full.subList(0, full.size() - 1));
        assertTrue(older.get(older.size() - 1).strip().startsWith("do:"),
                "这个反例是「少了 sides: 那一行」的旧写方，前置条件不对: " + older);

        assertEquals(SplashArbitration.Shape.UNRECOGNIZED, SplashArbitration.shapeOf(older),
                "少一个字段的旧格式必须被判「不认识」，而不是当成有内容: " + older);

        Files.writeString(gameDirectory.resolve(SplashArbitration.SUMMARY_FILE),
                String.join(System.lineSeparator(), older), StandardCharsets.UTF_8);
        List<String> log = new ArrayList<>();
        SplashArbitration.Snapshot snapshot = SplashArbitration.read(gameDirectory, log::add);

        assertEquals(SplashArbitration.Status.LEGACY_FORMAT, snapshot.status(),
                "写方与界面不是同一版时要落 LEGACY_FORMAT（不是 EMPTY、不是 UNREADABLE、更不是抛）");
        assertFalse(snapshot.lines().isEmpty(),
                "内容读到了就要带出来（屏上要能看见写方到底写了什么），不许静默成空");
        assertTrue(log.stream().anyMatch(line -> line.contains("arbitration=shape-unknown")),
                "这一档必须留下台账行，否则「形状不认识」在日志里不存在: " + log);
    }

    @Test
    void theCleanLineIsPresentWithZeroFindings(@TempDir Path gameDirectory) throws IOException {
        List<String> clean = ArbitrationSummary.playerLines(new Arbitrator.Result(List.of(), List.of()),
                ArbitrationSummary.Text.EN);
        assertEquals(1, clean.size(), "没有发现时写方只落一行 clean: " + clean);
        assertEquals(SplashArbitration.Shape.CLEAN, SplashArbitration.shapeOf(clean), "clean 行不是 ITEMS: " + clean);
        assertEquals(0, SplashArbitration.items(clean), "clean 行不该被数成一条结论: " + clean);

        Files.writeString(gameDirectory.resolve(SplashArbitration.SUMMARY_FILE),
                String.join(System.lineSeparator(), clean), StandardCharsets.UTF_8);
        SplashArbitration.Snapshot snapshot = SplashArbitration.read(gameDirectory, line -> { });

        assertEquals(SplashArbitration.Status.PRESENT, snapshot.status(),
                "干净态是「写了且没问题」，不是「没写」: " + snapshot.status());
        assertEquals(0, SplashArbitration.items(snapshot.lines()), "干净态的条数是 0: " + snapshot.lines());
    }
}
