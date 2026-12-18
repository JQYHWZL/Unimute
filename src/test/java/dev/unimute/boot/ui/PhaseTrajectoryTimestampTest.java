package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 粗粒度轨迹行必须带时间：**「慢」与「卡死」不许同形**。
 *
 * <p>这条轨迹原先不带任何时间信息，于是「走到注入后卡住」与「正在注入」在日志里逐字相同——
 * 玩家贴截图说「卡在 1/7」，我们能拿出的证据只有人肉复现。时间基准与 {@code step=} 那族共用
 * 同一个（{@code elapsedMillis()}），两族行放在一起读时不会各说一个数。
 *
 * <p>断言落在「有这一栏且单调不减」，不钉具体毫秒：钉了会把用例变成时钟的镜子。
 */
class PhaseTrajectoryTimestampTest {

    @Test
    void everyTrajectoryLineCarriesElapsedMillisAndItNeverGoesBackwards() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (BootProgress progress = BootProgress.headless(new PrintStream(buffer, true, StandardCharsets.UTF_8))) {
            progress.advance(BootPhase.ARTIFACTS, "example.jar", 1, 3);
            progress.advance(BootPhase.METADATA, "example.jar", 2, 3);
            progress.advance(BootPhase.CONVERT, "example.jar", 3, 3);
        }

        List<String> lines = List.of(buffer.toString(StandardCharsets.UTF_8).strip().split("\n")).stream()
                .filter(line -> line.startsWith("UNIMUTE_PROGRESS phase="))
                .toList();
        assertTrue(lines.size() == 3, "三行轨迹，实际：" + lines);

        long previous = -1;
        for (String line : lines) {
            int at = line.indexOf(" elapsed_ms=");
            assertTrue(at > 0, "轨迹行没有 elapsed_ms：" + line);
            long millis = Long.parseLong(line.substring(at + " elapsed_ms=".length()).trim());
            assertTrue(millis >= previous, "时间倒退：" + line + "（上一行 " + previous + "ms）");
            previous = millis;
        }
    }
}
