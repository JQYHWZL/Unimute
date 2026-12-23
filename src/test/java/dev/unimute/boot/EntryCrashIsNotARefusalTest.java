package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * D-03：**崩溃档不许冒充拒绝**（父进程也不许按拒绝认）。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>入口在崩溃档上照样印 {@code UNIMUTE_LAUNCH_REFUSED code=…}，而 {@code BootMain} 的
 * {@code DecisionWatch#judgementLine()} 又优先认这一行。于是一次 {@code exit=3} 的崩溃，
 * 到了父进程那里被报成 {@code EXIT_REFUSED}（{@code 1}）——外部报表于是把「加载器崩了」
 * 记成「模组被拒」，两者要查的地方完全相反。2026-11 那次真实事故就是这个形状。
 *
 * <h2>两条判据（唯一变量是「子进程是崩了还是拒了」）</h2>
 *
 * <ol>
 *   <li><b>崩溃档不印拒绝标记</b>：stdout 上不许出现 {@code UNIMUTE_LAUNCH_REFUSED}
 *       （它是父进程与外部脚本共用的「这是拒绝」的标记）；</li>
 *   <li><b>父进程按崩溃处置</b>：{@code BootMain.run} 必须返回 {@code EXIT_CHILD_FAILED}，
 *       且 stderr 有 {@code CHILD_CRASH} 与子进程自己报的崩溃行——不是 {@code CHILD_REFUSED}。</li>
 * </ol>
 */
class EntryCrashIsNotARefusalTest {

    @Test
    void aCrashedChildIsNotReportedAsARefusal(@TempDir Path directory)
            throws IOException, InterruptedException, java.net.URISyntaxException {
        LaunchLayout layout = layout(directory);
        Path testClasses = Path.of(EntryCrashIsNotARefusalTest.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int exit = BootMain.run(new String[] {
                "run", "--meta", layout.metaRoot().toString(),
                "--game-dir", layout.gameDirectory().toString(),
                "--java", layout.javaExecutable().toString(),
                "--version", "1.20.1",
                "--entry", CrashChild.class.getName(),
                "--entry-jar", testClasses.toString(),
                "--timeout", "90"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        String stdout = out.toString(StandardCharsets.UTF_8);
        String stderr = err.toString(StandardCharsets.UTF_8);

        assertEquals(BootMain.EXIT_CHILD_FAILED, exit,
                "子 JVM 崩了报的必须是 3（加载器崩溃），不许折成 1（拒绝）// stdout=" + stdout + " // stderr=" + stderr);
        assertTrue(stderr.contains("CHILD_CRASH"), "父进程那一侧要说「它崩了」// stderr=" + stderr);
        assertFalse(stderr.contains("CHILD_REFUSED"), "不许把崩溃写成「按条款拒绝」// stderr=" + stderr);
        assertFalse(stdout.contains("refusal CHILD/"),
                "父进程补的判决行是拒绝档的东西，崩溃这一档不许出现 // stdout=" + stdout);
        assertTrue(stderr.contains("UNIMUTE_CRASH"), "子进程自己报的崩溃行要原样带进父进程的证据 // stderr=" + stderr);
    }

    /** 一个最小 meta 布局：版本 json 里 mainClass 是原版，子 JVM 的入口由 {@code --entry} 换掉。 */
    private static LaunchLayout layout(Path directory) throws IOException {
        Path meta = directory.resolve("meta");
        Path versionDirectory = Files.createDirectories(meta.resolve("versions/1.20.1"));
        Files.writeString(versionDirectory.resolve("1.20.1.json"), """
                {
                  "id": "1.20.1",
                  "mainClass": "net.minecraft.client.main.Main",
                  "assetIndex": { "id": "5" },
                  "javaVersion": { "component": "java-runtime-test", "majorVersion": 17 },
                  "libraries": [],
                  "arguments": {
                    "jvm": [ "-cp", "${classpath}" ],
                    "game": [ "--username", "${auth_player_name}" ]
                  }
                }
                """);
        Files.writeString(versionDirectory.resolve("1.20.1.jar"), "version-jar");
        Path natives = Files.createDirectories(meta.resolve("natives/1.20.1"));
        Files.writeString(natives.resolve("lwjgl.dll"), "native");
        Path assets = Files.createDirectories(meta.resolve("assets"));
        Path gameDirectory = Files.createDirectories(directory.resolve("run"));
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path javaExecutable = Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
        return new LaunchLayout(meta, javaExecutable, gameDirectory, assets, LaunchLayout.Auth.offlinePlaceholder());
    }
}
