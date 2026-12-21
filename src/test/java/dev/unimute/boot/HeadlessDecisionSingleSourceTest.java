package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * T5-07：「这次要不要等人」只许有一个判据。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>失败页与启动进度屏认 {@link HeadlessMode#active()}（无屏幕<b>或</b>命令行要了 {@code --headless}），
 * 而选择窗与换皮包只认 {@code GraphicsEnvironment.isHeadless()}。后果在有显示器的机器上跑
 * {@code --headless} 时最具体：选择窗照样装进去（于是那一次启动卡在一个没人看的窗口上等回车），
 * 换皮包照样往游戏目录写 {@code options.txt}——玩家要的是「不等人」，拿到的是「悄悄改了游戏目录」。
 *
 * <p>修法：四处都问 {@code HeadlessMode.active()}，并让「不摆窗口」的证据行写出<b>是谁要求的</b>
 * （{@code source=--headless} 与 {@code source=isHeadless} 是两件事）。
 *
 * <p>用例起真子进程，因为它要的就是「进程里真的收到过 {@code --headless}」这一态；
 * 在测试 JVM 里打开这个开关会污染同进程的其它窗口用例。
 */
class HeadlessDecisionSingleSourceTest {

    private record Result(int exit, String stdout, String stderr) {}

    @Test
    void everyWindowJudgementFollowsTheOneHeadlessSwitch(@TempDir Path scratch) throws Exception {
        Result result = run(scratch);

        assertEquals(0, result.exit(), "探针正常退出：// " + result);

        assertTrue(result.stdout().contains("PROBE active=true requested=true source=--headless kept=2"),
                "HeadlessMode 自己那三格先说清楚：// " + result);
        assertTrue(result.stdout().contains("PROBE choice=false brand=false failure=false"),
                "四处判据必须在同一个开关上给出同一个答案（choice/brand 只认 isHeadless 时，"
                        + "有桌面的机器上这两格是 true）：// " + result);
        assertTrue(result.stdout().contains(
                        "UNIMUTE_LAUNCH_CHOICE installed=false reason=not-interactive source=--headless"),
                "「不装选择窗」要留一行证据，并写清是谁要求的：// " + result);
    }

    /** 自己起一个真 JVM：同一个类路径、同一个探针类。 */
    private static Result run(Path workingDirectory) throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java");
        List<String> command = new ArrayList<>(List.of(
                java.toString(),
                "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dfile.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"),
                HeadlessDecisionProbe.class.getName()));

        Path out = Files.createTempFile(workingDirectory, "headless-probe-stdout", ".log");
        Path err = Files.createTempFile(workingDirectory, "headless-probe-stderr", ".log");
        Process process = new ProcessBuilder(command)
                .directory(workingDirectory.toFile())
                .redirectOutput(out.toFile())
                .redirectError(err.toFile())
                .start();
        boolean finished = process.waitFor(120, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new AssertionError("探针 120 秒还没退，命令=" + command);
        }
        return new Result(process.exitValue(),
                new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
                new String(Files.readAllBytes(err), StandardCharsets.UTF_8));
    }
}
