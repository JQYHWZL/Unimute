package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「推进」与「卡死」必须在输出上不同形。
 *
 * <p>真实事故：玩家贴截图说「卡在 1/7」，真相是接缝在 `MAPPINGS_ABSENT` 处拒绝了，而界面一个字都没说——
 * 那一格 `1/7` 是白送的：`ARGUMENTS` 在窗口建好时就被记成已确认，它不代表任何工作完成。
 *
 * <p>判据三条，两个方向都做：
 *
 * <ol>
 *   <li>{@code confirmed} 只在该格有可核对证据时 +1；窗口建好不是证据（无证据时是 {@code 0 of 7}）；</li>
 *   <li>每格进入打 {@code phase=begin}、确认打 {@code phase=confirmed}，两行都带 {@code elapsed_ms=}；</li>
 *   <li>不动时的心跳打 {@code phase=heartbeat}，与「推进」那一行逐字不同——日志读者据此分「慢」与「卡死」。</li>
 * </ol>
 */
class PhaseEvidenceTest {

    private static final String ARGS_EVIDENCE = "UNIMUTE_ARGS gameArgs=12 version=1.20.1 gameDir=. mods=0";

    @Test
    void argumentsIsNotConfirmedByOpeningTheSplash() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (BootProgress progress = progress(buffer)) {
            List<String> lines = progressLines(buffer);
            assertEquals(1, lines.size(), "打开界面只该宣告「正在做第一格」，不该确认任何一格：" + lines);
            assertTrue(lines.get(0).contains("step=ARGUMENTS"), lines.get(0));
            assertTrue(lines.get(0).contains("phase=begin"), lines.get(0));
            assertTrue(lines.get(0).contains("confirmed=0"), "没有证据就不许有确认：" + lines.get(0));
        }
    }

    @Test
    void evidenceConfirmsTheStepAndAnnouncesTheNextOne() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (BootProgress progress = progress(buffer)) {
            progress.feedStdoutLine(ARGS_EVIDENCE);
            List<String> lines = progressLines(buffer);
            assertTrue(lines.stream().anyMatch(line -> line.contains("step=ARGUMENTS")
                            && line.contains("phase=confirmed") && line.contains("confirmed=1")),
                    "证据到了就该确认那一格：" + lines);
            assertTrue(lines.stream().anyMatch(line -> line.contains("step=CLASS_TABLE")
                            && line.contains("phase=begin")),
                    "确认之后要宣告下一格正在做：" + lines);
        }
    }

    @Test
    void everyProgressLineCarriesElapsedMillis() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (BootProgress progress = progress(buffer)) {
            progress.feedStdoutLine(ARGS_EVIDENCE);
            progress.heartbeatTick();
            List<String> lines = progressLines(buffer);
            assertFalse(lines.isEmpty(), "一行进度都没有");
            for (String line : lines) {
                assertTrue(line.contains("elapsed_ms="), "进度行必须带时间：" + line);
            }
        }
    }

    /**
     * 这一条是整组的判据本身：**卡住与推进逐字不同**。
     *
     * <p>推进的那一路会出现 {@code phase=confirmed}；卡住的那一路一条都不会有，只有心跳在报同一格。
     * 两者若长得一样，日志读者（和截图里的玩家）就只能靠猜。
     */
    @Test
    void stuckAndProgressingDoNotLookAlike() {
        ByteArrayOutputStream stuck = new ByteArrayOutputStream();
        try (BootProgress progress = progress(stuck)) {
            progress.heartbeatTick();
            progress.heartbeatTick();
        }
        ByteArrayOutputStream moving = new ByteArrayOutputStream();
        try (BootProgress progress = progress(moving)) {
            progress.feedStdoutLine(ARGS_EVIDENCE);
            progress.feedStdoutLine("injection-class-table 1234 (host=1200 libraries=3)");
        }

        List<String> stuckLines = progressLines(stuck);
        List<String> movingLines = progressLines(moving);

        assertTrue(stuckLines.stream().noneMatch(line -> line.contains("phase=confirmed")),
                "卡住时不该有任何确认行：" + stuckLines);
        assertTrue(stuckLines.stream().anyMatch(line -> line.contains("phase=heartbeat")),
                "卡住时心跳必须报同一格：" + stuckLines);
        assertTrue(movingLines.stream().anyMatch(line -> line.contains("step=CLASS_TABLE")
                        && line.contains("phase=confirmed")),
                "推进时必须出现下一格的确认行：" + movingLines);
        assertFalse(stuckLines.equals(movingLines), "两种形态不许长得一样");
    }

    private static BootProgress progress(ByteArrayOutputStream buffer) {
        return BootProgress.headless(new PrintStream(buffer, true, StandardCharsets.UTF_8));
    }

    private static List<String> progressLines(ByteArrayOutputStream buffer) {
        return List.of(buffer.toString(StandardCharsets.UTF_8).strip().split("\n")).stream()
                .filter(line -> line.startsWith("UNIMUTE_PROGRESS step="))
                .toList();
    }
}
