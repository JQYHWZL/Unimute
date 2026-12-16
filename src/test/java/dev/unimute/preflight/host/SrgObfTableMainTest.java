package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 读成员表的入口（{@code readMembers}）对**嵌套 jar** 必须停下来。
 *
 * <p>这条路只读外层条目：以前对 {@code .jar} 条目直接跳过，于是嵌套里的类与成员一条都不参与核对，
 * 而 provenance 里「客户端的类数」「核过的成员数」照旧写出来——跳过的东西变成了产品输入
 * （表与覆盖结论都按它写）。现在见到嵌套 jar 就带码拒绝。
 *
 * <p>两条方向：普通的客户端 jar 照旧读得出成员；带嵌套 jar 的那一件必须带码拒。
 * 走的是产品同一个方法，不另写一条测试专用的读法。
 */
class SrgObfTableMainTest {

    @Test
    void ordinaryClientJarIsReadable(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("client.jar");
        jar(jar, List.of("net/minecraft/class_1.class", "META-INF/MANIFEST.MF"));

        String printed = withCapturedStdout(
                () -> SrgObfTableMain.readMembers(jar, new TreeSet<>(List.of("net/minecraft/class_1"))));

        // 判的是产品自己那一行：wanted=1 说明要读的类在，found=1 说明真的解析出了成员表，
        // skipped=0 说明没有「要的类在 jar 里没有」。三个数一起才叫「读得动」。
        assertTrue(printed.contains("wanted=1 found=1 skipped=0"),
                "普通客户端 jar 必须读得出成员表，且不许有「要的类不在」的跳过，实际：" + printed);
    }

    @Test
    void nestedJarIsRefusedInsteadOfBeingSkipped(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("nested.jar");
        jar(jar, List.of("net/minecraft/class_1.class", "META-INF/jars/inner.jar"));

        SrgObfTableMain.NestedJarUnsupported refused = assertThrows(
                SrgObfTableMain.NestedJarUnsupported.class,
                () -> SrgObfTableMain.readMembers(jar, new TreeSet<>(List.of("net/minecraft/class_1"))),
                "嵌套 jar 里的成员读不到：不拒绝就会把「没看见」写成「核过了」");

        assertTrue(refused.getMessage().contains("META-INF/jars/inner.jar"),
                "理由要点名那个嵌套条目：" + refused.getMessage());
        assertEquals("SRG_OBF_TABLE_SCAN_NESTED_JAR", SrgObfTableMain.NESTED_JAR_CODE,
                "判决行上的码名是消费方的唯一线索，改名要同时改文档与脚本");
    }

    /** 捕获产品那一行（{@code readMembers} 把「要几条 / 读到几条 / 跳过几条」印在 stdout 上）。 */
    private static String withCapturedStdout(ThrowingRunnable body) throws IOException {
        java.io.PrintStream original = System.out;
        java.io.ByteArrayOutputStream sink = new java.io.ByteArrayOutputStream();
        System.setOut(new java.io.PrintStream(sink, true, java.nio.charset.StandardCharsets.UTF_8));
        try {
            body.run();
        } finally {
            System.setOut(original);
        }
        return sink.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private interface ThrowingRunnable {
        void run() throws IOException;
    }

    /**
     * 拒绝时必须**先出判决行、再退出**：退出码单独一个数分不清「拒绝 / 崩溃 / 参数错」，
     * 运维要能从 stdout 读到「码 + 哪一条」。这里按退出那一刻的快照判，不做事后推测。
     */
    @Test
    void theRefusalPrintsItsCodeBeforeExiting() {
        SrgObfTableMain.NestedJarUnsupported refused =
                new SrgObfTableMain.NestedJarUnsupported("artifact.jar", "META-INF/jars/inner.jar");
        java.io.ByteArrayOutputStream sink = new java.io.ByteArrayOutputStream();
        java.io.PrintStream out = new java.io.PrintStream(sink, true, java.nio.charset.StandardCharsets.UTF_8);
        java.util.concurrent.atomic.AtomicInteger exitCode = new java.util.concurrent.atomic.AtomicInteger();
        java.util.List<String> atExit = new java.util.ArrayList<>();

        SrgObfTableMain.failWith(refused, out, code -> {
            atExit.add(sink.toString(java.nio.charset.StandardCharsets.UTF_8));
            exitCode.set(code);
        });

        assertEquals(SrgObfTableMain.EXIT_REFUSED, exitCode.get(),
                "这一次是「被拒绝」，必须与做完（0）和参数错（2）分开");
        assertEquals(1, atExit.size(), "退出动作必须恰好发生一次");
        String printed = atExit.get(0);
        assertTrue(
                printed.startsWith("REFUSED " + SrgObfTableMain.NESTED_JAR_CODE + ": "),
                "退出那一刻 stdout 上必须已经有「REFUSED 码: 证据」这一行，实际：" + printed);
        assertTrue(printed.contains("META-INF/jars/inner.jar"),
                "判决行要点名是哪一条，读日志的人才知道少的是哪一件：" + printed);
    }

    private static void jar(Path file, List<String> entries) throws IOException {
        try (java.io.OutputStream out = Files.newOutputStream(file);
                java.util.jar.JarOutputStream jar = new java.util.jar.JarOutputStream(out)) {
            for (String entry : entries) {
                jar.putNextEntry(new java.util.jar.JarEntry(entry));
                jar.write(entry.endsWith(".class") ? classBytes() : new byte[] {1});
                jar.closeEntry();
            }
        }
    }

    private static byte[] classBytes() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(
                org.objectweb.asm.Opcodes.V17,
                org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "net/minecraft/class_1",
                null,
                "java/lang/Object",
                null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
