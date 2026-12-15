package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 产品路径要落 {@code <gameDir>/unimute-arbitration.txt}：界面「本次启动说明」那一格读的就是它。
 *
 * <p>此前唯一的写方是 {@code LoaderMain} 这条验收入口，而产品走 {@link HostLauncher}——
 * 文件从不存在，界面于是永远显示「loader wrote no status」，那句话读起来像「加载器没说话」。
 * 这条用例钉住的是「写方在产品路径上」这一点：{@code assemble} 调的就是这个方法。
 */
class ArbitrationFileOnProductPathTest {

    @TempDir
    Path gameDir;

    @Test
    void writesTheSameSummaryFileTheSplashReads() throws Exception {
        List<String> gameArgs = List.of("--gameDir", gameDir.toString(), "--version", "1.20.1");
        List<String> out = new ArrayList<>();

        HostLauncher.writeArbitrationFile(gameArgs, List.of(), List.of(), out::add);

        Path file = gameDir.resolve("unimute-arbitration.txt");
        assertTrue(Files.isRegularFile(file), "产品路径没有落裁决摘要文件: " + file);

        List<String> lines = Files.readAllLines(file, StandardCharsets.US_ASCII);
        assertFalse(lines.isEmpty(), "裁决摘要写成了空文件——界面读到的会是「没有内容」而不是「没有发现」");

        String ledger = out.stream().filter(line -> line.startsWith("arbitration file=")).findFirst()
                .orElseThrow(() -> new AssertionError("没有打出 arbitration file= 台账行，取到的输出: " + out));
        assertTrue(ledger.contains(file.toString()),
                "台账行指的文件与真正落盘的不是同一个: " + ledger);
        assertEquals(1, out.stream().filter(line -> line.startsWith("arbitration file=")).count(),
                "同一次启动只许落一份、只许记一行，取到的输出: " + out);
    }
}
