package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 版本 json 展开成库清单时，**每一条库都要说得出它去哪了**；缺件默认拒绝产出。
 *
 * <p>此前这一段对「不是可合并的 artifact」与「在库根下找不到」的条目直接 {@code continue}，
 * 而 {@code declared} 取自「并进去的条数」——于是 declared 永远等于 resolved、coverage 永远 COMPLETE。
 * 缺了三件库和一件都不缺在报表上长得一模一样，下游把这些类读成「这一版本来就没有」，回头去怪模组。
 *
 * <p>四条：①缺件默认按拒绝产出（码 + 人话 + exit 1）；②{@code tolerate} 是显式宽松档，缺件进台账、
 * 覆盖结论说 INCOMPLETE；③库真在的时候 declared/resolved 都是 1；④分类器变体（natives）按规则排除，
 * 它会出现在 excluded-by-rule 里，而不是被算成「缺件」。
 */
class HostIndexJarMainLibraryInventoryTest {

    private static final String LIBRARY = "com.example:liba:1.0.0";
    private static final String LIBRARY_PATH = "com/example/liba/1.0.0/liba-1.0.0.jar";

    /**
     * 版本清单点的版本不在库里、但同一 {@code group:artifact} 的**更高版本**在：按 CI 拉库脚本的同一条规则归位。
     *
     * <p>真实形态：1.20.1 清单点 {@code gson:2.10}，拉库脚本「同一 group:artifact 只留最高版本」留下的是
     * {@code 2.10.1} 并打了 {@code library-skip reason=duplicate-version}。只按坐标要路径，就把这条**按规则
     * 故意不取**的库判成缺件——同一份判断写成了两处，整次索引生成直接拒绝（CI 实测 exit=1）。
     */
    @Test
    void aHigherResolvedVersionStandsInForTheDeclaredOne(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));
        writeJar(root.resolve("com/example/liba/1.0.1/liba-1.0.1.jar"), "com/example/liba/Thing.class");

        String stdout = run(directory, root, "refuse", LIBRARY);

        assertTrue(stdout.contains("library-list substituted coordinate=com.example:liba"),
                "归位这件事必须逐条打印出来，读者才知道并进去的不是清单上那一版：" + stdout);
        assertFalse(stdout.contains("library-list missing"),
                "有更高版本可归位时不许记成缺件：" + stdout);
        assertTrue(stdout.contains("libraries.declared=1 libraries.resolved=1"),
                "归位后这一条仍在分母里、也算解析到了：" + stdout);
        assertTrue(stdout.contains("coverage=HOST_COMPLETE"), "没有真缺件才允许说 COMPLETE：" + stdout);
    }

    /**
     * 调用方给了台账（CI 走这条）时，**缺件由那份台账判**，这一侧不再自己拒。
     *
     * <p>真实形态：netty 的 {@code linux-aarch_64} 变体在版本 json 里带着 {@code downloads.artifact.path}
     * （所以按「有 artifact 就是我们的目标」进分母），但本机库根下没有它，拉库脚本把它按规则排除并记
     * {@code excluded-by-rule}。这一侧照坐标再判一次缺件，整次索引生成就会拒绝——同一份判断两处实现。
     */
    @Test
    void aCallerSuppliedLedgerDecidesMissingInsteadOfUs(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));
        writeJar(root.resolve(LIBRARY_PATH), "com/example/liba/Thing.class");
        Path ledger = directory.resolve("caller-ledger.tsv");
        Files.writeString(
                ledger,
                "coordinate\tstatus\treason\tpath\n"
                        + "com.example:liba\tincluded\t\t" + LIBRARY_PATH + "\n"
                        + "io.netty:netty-transport-native-epoll\texcluded-by-rule\tnatives-platform\t\n",
                StandardCharsets.UTF_8);

        String stdout = runWithLedger(directory, root, ledger);

        assertTrue(stdout.contains("libraries.manifest=present"), "台账必须被读进来：" + stdout);
        assertTrue(stdout.contains("coverage=HOST_COMPLETE"),
                "调用方的台账说没有缺件（natives 属规则内排除），这一侧不许改判：" + stdout);
        assertTrue(stdout.contains("excluded-by-rule=1"), "排除的那一条要能被读到：" + stdout);
    }

    /** 缺件仍然必须拒：整个 group:artifact 一个版本都没有、且没有调用方台账时，不许靠「归位」蒙混过去。 */
    @Test
    void missingLibraryRefusesToProduceAnIndex(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));

        HostIndexJarMain.LibraryPathUnresolved refused = assertThrows(
                HostIndexJarMain.LibraryPathUnresolved.class,
                () -> run(directory, root, "refuse", LIBRARY),
                "缺一件库 = 索引少一整片类：默认必须拒绝产出，而不是打一行日志继续");

        assertTrue(refused.getMessage().contains("com.example:liba"),
                "理由要点名缺的是哪个坐标：" + refused.getMessage());
        assertTrue(refused.getMessage().contains(LIBRARY_PATH), "理由要点名它在版本清单里写的路径：" + refused.getMessage());
        assertFalse(Files.exists(directory.resolve("index.jar")), "拒绝时不许留下半成品产物");
    }

    @Test
    void toleratingAMissingLibraryRecordsItSoCoverageCannotClaimComplete(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));

        String stdout = run(directory, root, "tolerate", LIBRARY);

        assertTrue(stdout.contains("libraries.manifest=present included=0 missing=1"),
                "缺的那一条必须落在台账的 missing 一档：" + stdout);
        assertTrue(stdout.contains("coverage=HOST_INCOMPLETE declared=1 resolved=0"),
                "declared 必须包含缺的那一条，否则 declared 与 resolved 双双等于「并进去的条数」，等于自己给自己作证：" + stdout);
    }

    @Test
    void aPresentLibraryIsCountedOnBothSides(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));
        writeJar(root.resolve(LIBRARY_PATH), "com/example/liba/Thing.class");

        String stdout = run(directory, root, "refuse", LIBRARY);

        assertTrue(stdout.contains("libraries.declared=1 libraries.resolved=1"),
                "库真在的时候两个数都该是 1：" + stdout);
        assertTrue(stdout.contains("coverage=HOST_COMPLETE"), "没有缺件才允许说 COMPLETE：" + stdout);
    }

    /** 分类器变体（{@code :natives-windows}）按规则排除：它进 excluded-by-rule，不许被算成缺件。 */
    @Test
    void classifierVariantIsExcludedByRuleNotCountedAsMissing(@TempDir Path directory) throws IOException {
        Path root = Files.createDirectories(directory.resolve("libs"));
        writeJar(root.resolve(LIBRARY_PATH), "com/example/liba/Thing.class");

        String stdout = run(directory, root, "refuse", LIBRARY, "com.example:liba:1.0.0:natives-windows");

        assertTrue(stdout.contains("missing=0"), "natives 不是缺件，不许进分母：" + stdout);
        assertTrue(stdout.contains("excluded-by-rule=1"), "排除了几条要能被读到：" + stdout);
        assertTrue(stdout.contains("natives-or-classifier-variant=1"), "排除的理由也要能被读到：" + stdout);
        assertTrue(stdout.contains("coverage=HOST_COMPLETE"), "只排除规则内的条目时覆盖仍是完整的：" + stdout);
    }

    private static String run(Path directory, Path libraryRoot, String missingLibraries, String... libraries)
            throws IOException {
        Path[] inputs = inputs(directory, libraryRoot, libraries);
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        int code = HostIndexJarMain.run(
                new String[] {
                    inputs[0].toString(),
                    "intermediary",
                    inputs[1].toString(),
                    directory.resolve("index.jar").toString(),
                    "--library-version-json",
                    inputs[2].toString(),
                    "--library-root",
                    libraryRoot.toString(),
                    "--missing-libraries",
                    missingLibraries
                },
                new PrintStream(sink, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        assertEquals(HostIndexJarMain.EXIT_PLANNED, code, "这一路必须做完：" + sink);
        return sink.toString(StandardCharsets.UTF_8);
    }

    /** 同一份最小制品，但把调用方的台账也传进去（CI 就是这样跑的）。 */
    private static String runWithLedger(Path directory, Path libraryRoot, Path ledger) throws IOException {
        Path[] inputs = inputs(directory, libraryRoot, LIBRARY);
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        int code = HostIndexJarMain.run(
                new String[] {
                    inputs[0].toString(),
                    "intermediary",
                    inputs[1].toString(),
                    directory.resolve("index.jar").toString(),
                    "--library-version-json",
                    inputs[2].toString(),
                    "--library-root",
                    libraryRoot.toString(),
                    "--library-manifest",
                    ledger.toString()
                },
                new PrintStream(sink, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        assertEquals(HostIndexJarMain.EXIT_PLANNED, code, "这一路必须做完：" + sink);
        return sink.toString(StandardCharsets.UTF_8);
    }

    /** 夹具三件：客户端 jar、映射表、版本 json。{@code run} 与 {@code runWithLedger} 共用。 */
    private static Path[] inputs(Path directory, Path libraryRoot, String... libraries) throws IOException {
        Path classes = directory.resolve("classes");
        HostIndexNamespaceAliasTest.writeClass(classes, "net/minecraft/class_100", "method_1()V");
        Path clientJar = classJar(directory.resolve("client.jar"), classes);
        Path naming = directory.resolve("naming.tiny");
        Files.writeString(
                naming,
                String.join("\n", "tiny\t2\t0\tofficial\tintermediary", "c\ta\tnet/minecraft/class_100"),
                StandardCharsets.UTF_8);
        Path versionJson = directory.resolve("version.json");
        StringBuilder json = new StringBuilder("{\"id\":\"1.20.1\",\"libraries\":[");
        for (int index = 0; index < libraries.length; index++) {
            if (index > 0) {
                json.append(',');
            }
            json.append("{\"name\":\"").append(libraries[index]).append("\"}");
        }
        json.append("]}");
        Files.writeString(versionJson, json.toString(), StandardCharsets.UTF_8);
        Files.createDirectories(libraryRoot);
        return new Path[] {clientJar, naming, versionJson};
    }

    private static Path classJar(Path jarFile, Path classesRoot) throws IOException {
        try (java.io.OutputStream out = Files.newOutputStream(jarFile);
                java.util.jar.JarOutputStream jar = new java.util.jar.JarOutputStream(out);
                java.util.stream.Stream<Path> files = Files.walk(classesRoot)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .sorted()
                    .toList()) {
                jar.putNextEntry(new java.util.jar.JarEntry(
                        classesRoot.relativize(file).toString().replace(java.io.File.separatorChar, '/')));
                jar.write(Files.readAllBytes(file));
                jar.closeEntry();
            }
        }
        return jarFile;
    }

    /** 一个只装一个类的库 jar：够 {@code mergeLibrarySources} 并进去就行。 */
    private static void writeJar(Path file, String entry) throws IOException {
        Files.createDirectories(file.getParent());
        try (java.io.OutputStream out = Files.newOutputStream(file);
                java.util.jar.JarOutputStream jar = new java.util.jar.JarOutputStream(out)) {
            jar.putNextEntry(new java.util.jar.JarEntry(entry));
            org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
            writer.visit(
                    org.objectweb.asm.Opcodes.V17,
                    org.objectweb.asm.Opcodes.ACC_PUBLIC,
                    "com/example/liba/Thing",
                    null,
                    "java/lang/Object",
                    null);
            writer.visitEnd();
            jar.write(writer.toByteArray());
            jar.closeEntry();
        }
    }
}
