package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * T5-06：{@code --unimute-selfcheck} 的七行事实必须有用例守着。
 *
 * <h2>为什么这条值得单独写</h2>
 *
 * <p>那七行是「谁在起这个进程」的唯一轻量量具：类名、JVM、classpath 条目数、natives、启动层模块数、
 * 透传参数个数，以及被换掉的 {@code mainClass} 与若干命令行事实。它此前在 {@code src/test} 下
 * <b>零命中</b>——量具自己没人量，改了字面量、少了字段、退出码变了都不会红，而下一次有人拿它判
 * 「JVM 是不是以我们的入口起来的」时，读到的已经是一份悄悄变形的输出。
 *
 * <p>判据分两层：七行一条不许少（前缀 + 字段名，逐条点名）；退出码按约定是 {@code 0}
 * （自检不是判决、不是崩溃，进程必须自己退掉，不许落在 {@code headless} 那 120 秒硬上限上）。
 */
class SelfCheckReportTest {

    private record Result(int exit, String stdout, String stderr) {

        String all() {
            return stdout + "\n--- stderr ---\n" + stderr;
        }
    }

    @Test
    void theSelfCheckPrintsTheSevenFactsAndExitsZero(@TempDir Path scratch) throws Exception {
        Result result = run(scratch);

        assertEquals(0, result.exit(), "自检是正常退出（0），不是拒绝也不是崩溃：// " + result.all());
        assertFalse(result.all().contains("Exception in thread"),
                "自检里不许有异常漏出去：// " + result.all());

        List<String> entryLines = result.stdout().lines()
                .filter(line -> line.startsWith("UNIMUTE_ENTRY "))
                .toList();
        assertEquals(7, entryLines.size(), "自检的输出行数就是七行，不多不少：// " + result.all());

        assertTrue(hasFact(entryLines, "class=" + UnimuteEntry.class.getName()),
                "第一行要答「这个进程的入口是谁」：// " + entryLines);
        assertTrue(hasFact(entryLines, "java=") && hasFact(entryLines, " vm="),
                "JVM 那一行要同时带 java.version 与 vm.name：// " + entryLines);
        assertTrue(hasFact(entryLines, "classpathEntries="), "classpath 条目数：// " + entryLines);
        assertTrue(hasFact(entryLines, "natives="), "natives 路径：// " + entryLines);
        assertTrue(hasFact(entryLines, "bootModules="), "启动层模块数：// " + entryLines);
        assertTrue(hasFact(entryLines, "passThroughArguments=9"),
                "--headless 被摘掉、其余九个实参原样透传：// " + entryLines);
        assertTrue(hasFact(entryLines, "launchTarget=forgeclient") && hasFact(entryLines, " version=1.20.1")
                        && hasFact(entryLines, " gameDir=run") && hasFact(entryLines, " username=dev")
                        && hasFact(entryLines, " strict=false source=default"),
                "最后一行要答「被换掉的入口与命令行事实」：// " + entryLines);
    }

    private static boolean hasFact(List<String> lines, String fact) {
        return lines.stream().anyMatch(line -> line.contains(fact));
    }

    /** 自己起一个真 JVM：同一个类路径、同一个入口，只换参数。 */
    private static Result run(Path workingDirectory) throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java");
        List<String> command = new ArrayList<>(List.of(
                java.toString(),
                "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dfile.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"),
                UnimuteEntry.class.getName(),
                "--headless", "--unimute-selfcheck",
                "--launchTarget", "forgeclient",
                "--version", "1.20.1",
                "--gameDir", "run",
                "--username", "dev"));

        Path out = Files.createTempFile(workingDirectory, "selfcheck-stdout", ".log");
        Path err = Files.createTempFile(workingDirectory, "selfcheck-stderr", ".log");
        Process process = new ProcessBuilder(command)
                .directory(workingDirectory.toFile())
                .redirectOutput(out.toFile())
                .redirectError(err.toFile())
                .start();
        boolean finished = process.waitFor(120, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new AssertionError("自检子进程 120 秒还没退：这正是「退出语义归零」的形态之一，命令=" + command);
        }
        return new Result(process.exitValue(),
                new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
                new String(Files.readAllBytes(err), StandardCharsets.UTF_8));
    }
}
