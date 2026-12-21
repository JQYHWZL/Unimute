package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * D1–D4 的端到端复现：真的起一个子 JVM，跑的就是 {@code dev.unimute.boot.UnimuteEntry} 自己。
 *
 * <h2>为什么必须起真进程</h2>
 *
 * <p>这四条缺陷有两条只在<b>进程出口</b>上看得见：退出码（{@code 3} vs {@code 1}/{@code 2}）与
 * stdout 上的判决行。单元测试碰不到 {@code System.exit}，也碰不到「兜底把异常折成崩溃」那条路——
 * 而那正是玩家与验收脚本唯一看得见的部分。修前这一组用例的读数：{@code exit=3}、
 * 两条 {@code UNIMUTE_LAUNCH_REFUSED}、零条 {@code REFUSED} 判决行。
 *
 * <p>子进程的工作目录钉在临时目录上：<b>修前那一版会把崩溃记录、{@code unimute-report.json}、
 * 玩家页写进进程当前目录</b>（{@code Path.of("")} 那一条），不许它落进仓库。
 */
class EntryChildProcessVerdictTest {

    private record Result(int exit, String stdout, String stderr) {

        boolean crashedInJvm() {
            return stdout.contains("Exception in thread \"main\"") || stderr.contains("Exception in thread \"main\"");
        }

        List<String> judgement() {
            return stdout.lines().filter(line -> line.strip().equals("REFUSED")).toList();
        }

        List<String> refusals() {
            return stdout.lines().filter(line -> line.startsWith("refusal ")).toList();
        }

        List<String> machineLines() {
            return stdout.lines().filter(line -> line.startsWith("UNIMUTE_LAUNCH_REFUSED")).toList();
        }
    }

    /**
     * 没有 {@code --gameDir}：**一条带码拒绝**（1），不是「加载器崩溃 3」，而且判决行在 stdout 上。
     */
    @Test
    void aMissingGameDirIsOneRefusalNotACrash(@TempDir Path scratch) throws Exception {
        Result result = run(scratch, "--headless");

        assertEquals(BootMain.EXIT_REFUSED, result.exit(),
                "没有 --gameDir 是「没有游戏目录」的拒绝，不是我们自己崩了。修前这里是 3 // " + result);
        assertFalse(result.crashedInJvm(), "兜底里又抛了一次，异常从 main 漏了出去 // " + result);

        assertEquals(1, result.judgement().size(), "判决行（首行 REFUSED）必须有一条 // " + result);
        assertEquals(1, result.refusals().size(), "一次失败只许有一条 refusal 明细 // " + result);
        assertTrue(result.refusals().get(0).startsWith("refusal BOOT/GAME_DIRECTORY_MISSING "),
                "码要指向具体那件事 // " + result.refusals().get(0));
        assertTrue(result.refusals().get(0).contains("subject=game-directory"),
                "subject 要说清拒绝的是哪个对象 // " + result.refusals().get(0));

        assertEquals(1, result.machineLines().size(),
                "脚本认的那句只能有一条：修前一次失败打了两条、两个码 // " + result);
        assertTrue(result.machineLines().get(0).contains("code=GAME_DIRECTORY_MISSING"),
                "两句判决说的是同一个码 // " + result.machineLines().get(0));
    }

    /**
     * 给了、但不是一条合法路径：**参数错（2）**，不是判决、也不是崩溃。
     *
     * <p>只有 Windows 有「非法路径字符」这一档：POSIX 上除 NUL 之外都是合法文件名，而 NUL 过不了命令行。
     */
    @Test
    void anUnparsableGameDirIsAnArgumentError(@TempDir Path scratch) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"),
                "POSIX 命令行上没有可构造的非法路径字符");

        Result result = run(scratch, "--headless", "--gameDir", "a<b");

        assertEquals(BootMain.EXIT_USAGE, result.exit(),
                "契约 §2：参数错是 2。修前这里是 3 // " + result);
        assertTrue(result.judgement().isEmpty(),
                "参数错不是判决：stdout 上不许出现 REFUSED，否则脚本会记成「被拒绝」 // " + result);
        assertTrue(result.refusals().isEmpty(), "参数错没有逐条拒绝明细 // " + result);
        assertTrue(result.machineLines().isEmpty(),
                "参数错不许冒用「带码拒绝」那句机器行，否则拒绝与参数错又合成一件事 // " + result);
        assertTrue(result.stderr().contains(BootCode.USAGE.text()),
                "人读那一份要说清哪条参数不成立 // " + result.stderr());
        assertTrue(result.stderr().contains("a<b"),
                "原文要贴出来，否则不知道是哪一段不对 // " + result.stderr());
        assertFalse(result.crashedInJvm(), "参数错不是崩溃 // " + result);
    }

    /** 自己起一个真 JVM：同一个类路径、同一份入口，只换参数。 */
    private static Result run(Path workingDirectory, String... arguments) throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java");
        // 子进程的 stdout 固定成 UTF-8：不指定时 Windows 控制台代码页会按 GBK 写，
        // 读回来的中文就成了非法 UTF-8 序列——而那些中文正是证据句本身。
        List<String> command = new java.util.ArrayList<>(List.of(
                java.toString(),
                "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dfile.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"),
                UnimuteEntry.class.getName()));
        command.addAll(List.of(arguments));

        Path out = Files.createTempFile(workingDirectory, "entry-stdout", ".log");
        Path err = Files.createTempFile(workingDirectory, "entry-stderr", ".log");
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(workingDirectory.toFile())
                .redirectOutput(out.toFile())
                .redirectError(err.toFile());
        Process process = builder.start();
        boolean finished = process.waitFor(120, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new AssertionError("子进程 120 秒还没退：这正是「退出语义归零」的形态之一，命令=" + command);
        }
        return new Result(process.exitValue(),
                new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
                new String(Files.readAllBytes(err), StandardCharsets.UTF_8));
    }
}
