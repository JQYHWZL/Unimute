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
 * 扫一张制品时，**嵌套 jar 必须让它停下来**，而不是被当成「这个 jar 里没有类」。
 *
 * <p>这个入口（{@code scanJar} / {@code readMembers}）只读外层条目。以前对 {@code .jar} 条目直接跳过：
 * 嵌套里的类引用一条都不参与解析，报表却照样给出「引用 N 条、未解析 0 条」——跳过的东西变成了产品输入。
 * 现在只有外层条目全读得完才产出，见到嵌套 jar 就带码拒绝（退出码 1、判决行在 stdout）。
 *
 * <p>正反两条都在这里：普通 jar 照旧扫得动并把「非 class 条目」数出来；带嵌套 jar 的那一件必须带码拒。
 */
class MojmapIntermediaryTableMainTest {

    @Test
    void ordinaryJarIsScannedAndNonClassEntriesAreCounted(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("ordinary.jar");
        jar(jar, List.of("fixture/Good.class", "META-INF/MANIFEST.MF"));

        MojmapIntermediaryTableMain.Scan scan = MojmapIntermediaryTableMain.scanJar(jar);

        // 这个入口收的是**引用到的类型**，不是「条目里的类名」：解析到那个 class 条目才会读到它的父类引用。
        assertTrue(scan.classes().contains("java/lang/Object"),
                "普通 jar 里的类必须被解析到（它的父类引用会进结果），实际：" + scan.classes());
        int nonClassEntries = nonClassEntryCount(jar);
        assertTrue(nonClassEntries >= 1, "夹具里必须真有非 class 条目，否则下面那条断言是空转");
        assertEquals(nonClassEntries, scan.skippedEntries(),
                "非 class 条目要逐条数出来——「扫过了没算」与「压根没扫」必须分得开");
    }

    @Test
    void nestedJarIsRefusedInsteadOfBeingSkipped(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("nested.jar");
        jar(jar, List.of("fixture/Good.class", "META-INF/jars/inner.jar"));

        MojmapIntermediaryTableMain.NestedJarUnsupported refused = assertThrows(
                MojmapIntermediaryTableMain.NestedJarUnsupported.class,
                () -> MojmapIntermediaryTableMain.scanJar(jar),
                "嵌套 jar 里的类读不到：不拒绝就会把「没看见」写成「没有」");

        assertTrue(refused.getMessage().contains("META-INF/jars/inner.jar"),
                "理由要点名那个嵌套条目，读日志的人才知道少的是哪一件：" + refused.getMessage());
        assertEquals("MOJMAP_TABLE_SCAN_NESTED_JAR", MojmapIntermediaryTableMain.NESTED_JAR_CODE,
                "判决行上的码名是消费方的唯一线索，改名要同时改文档与脚本");
    }

    /**
     * 拒绝时必须**先出判决行、再退出**：退出码单独一个数分不清「拒绝 / 崩溃 / 参数错」，
     * 运维要能从 stdout 读到「码 + 哪一条」。这里按退出那一刻的快照判，不做事后推测。
     */
    @Test
    void theRefusalPrintsItsCodeBeforeExiting() {
        MojmapIntermediaryTableMain.NestedJarUnsupported refused =
                new MojmapIntermediaryTableMain.NestedJarUnsupported("artifact.jar", "META-INF/jars/inner.jar");
        java.io.ByteArrayOutputStream sink = new java.io.ByteArrayOutputStream();
        java.io.PrintStream out = new java.io.PrintStream(sink, true, java.nio.charset.StandardCharsets.UTF_8);
        java.util.concurrent.atomic.AtomicInteger exitCode = new java.util.concurrent.atomic.AtomicInteger();
        java.util.List<String> atExit = new java.util.ArrayList<>();

        MojmapIntermediaryTableMain.failWith(refused, out, code -> {
            atExit.add(sink.toString(java.nio.charset.StandardCharsets.UTF_8));
            exitCode.set(code);
        });

        assertEquals(MojmapIntermediaryTableMain.EXIT_REFUSED, exitCode.get(),
                "这一次是「被拒绝」，必须与做完（0）和参数错（2）分开");
        assertEquals(1, atExit.size(), "退出动作必须恰好发生一次");
        String printed = atExit.get(0);
        assertTrue(
                printed.startsWith("REFUSED " + MojmapIntermediaryTableMain.NESTED_JAR_CODE + ": "),
                "退出那一刻 stdout 上必须已经有「REFUSED 码: 证据」这一行，实际：" + printed);
        assertTrue(printed.contains("META-INF/jars/inner.jar"),
                "判决行要点名是哪一条，读日志的人才知道少的是哪一件：" + printed);
    }

    /** 造一个 jar：{@code .class} 条目写真实类字节，其余条目写空内容（够 zip 用即可）。 */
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

    /** 期望值从**这个 jar 的内容**数出来（{@code JarOutputStream} 会自己补目录条目，写死 1 就是假红）。 */
    private static int nonClassEntryCount(Path jar) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            return (int) zip.stream().filter(entry -> !entry.getName().endsWith(".class")).count();
        }
    }

    private static byte[] classBytes() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(
                org.objectweb.asm.Opcodes.V17,
                org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "fixture/Good",
                null,
                "java/lang/Object",
                null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
