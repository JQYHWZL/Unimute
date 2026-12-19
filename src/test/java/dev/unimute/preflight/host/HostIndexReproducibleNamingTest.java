package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 索引产物**可复算**：同一输入连续生成两次，文件名与 sha256 都必须相同，且日志里的 sha 就是盘上字节的 sha。
 *
 * <p>这一格此前是三处独立的失守，三种都是「产物说得出、复算不出来」：
 *
 * <ol>
 *   <li><b>按内容寻址之后又原地改写</b>：库清单与来源身份是在产物按 sha 命名**之后**写进去的，
 *       字节变了、名字没变；日志里因此出现过两行不同的 {@code sha256=}，而名字里的 sha 不指向实际字节；</li>
 *   <li><b>并库路径把临时文件名当 stem</b>：投影器的输入是 {@code host-index-sources-<随机>.jar}，
 *       产物名于是变成 {@code host-index-sources-xxxxxxx-intermediary-<sha8>.jar}——同一输入两次生成两个名字；</li>
 *   <li><b>来源身份写的是合成源</b>：{@code source.jar.sha256} 记的是那份临时 jar，消费方拿真 client jar 的 sha 比必然对不上。</li>
 * </ol>
 *
 * <p>判据不是「看起来一样」，而是三个可以当场重算的值：名字（stem 与 sha8）、盘上字节的 sha256、
 * 日志里的 {@code sha256=} 行。三者两两相等才算过。
 */
class HostIndexReproducibleNamingTest {

    private static final String LIBRARY = "com.example:liba:1.0.0";
    private static final String LIBRARY_PATH = "com/example/liba/1.0.0/liba-1.0.0.jar";

    /**
     * 并库（CI 恒走这条）两次生成：名字相同、字节相同、日志只有一行 sha、名字里的 sha8 就是字节的 sha8。
     *
     * <p>这条同时钉住 H5：名字的 stem 必须是**真 client jar**，随机临时名只许留在内部。
     */
    @Test
    void theSameInputTwiceLandsInTheSameNameAndTheSameBytes(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);
        Path first = Files.createDirectories(directory.resolve("first"));
        Path second = Files.createDirectories(directory.resolve("second"));

        String firstLog = generate(fixture, first);
        String secondLog = generate(fixture, second);

        Path firstJar = onlyJar(first);
        Path secondJar = onlyJar(second);
        String firstName = firstJar.getFileName().toString();
        assertEquals(
                firstName,
                secondJar.getFileName().toString(),
                "同一输入两次生成必须是同一个名字。名字里一旦混进随机临时名，「这份内容叫什么」就没有答案：\n"
                        + firstLog + "\n---\n" + secondLog);
        assertFalse(
                firstName.contains("host-index-sources-"),
                "stem 必须是真 client jar：临时名只许出现在内部，不许进产物名 " + firstName);
        assertTrue(
                firstName.startsWith("client-intermediary-"),
                "stem 取自真 client jar（client.jar → client），实际 " + firstName);
        assertEquals(
                HostIndexJarBuilder.sha256(firstJar),
                HostIndexJarBuilder.sha256(secondJar),
                "同一输入两次生成必须逐字节相同，否则「盘上那份是哪一版」无从判断");
        // 发布时间同样进确定性：条目时间若取当前时刻，两次生成的字节就不同。
        assertTrue(firstJar.getFileName().toString().endsWith(
                        "-" + HostIndexJarBuilder.sha256(firstJar).substring(0, 8) + ".jar"),
                "名字里的 sha8 必须就是实际字节的 sha8：" + firstName);
    }

    /** 日志里的 sha 与实际字节一致，且只有**一行**：两行不同的 sha 让人无法判断哪一个是这份产物。 */
    @Test
    void theLogReportsExactlyOneShaAndItIsTheShaOfTheBytesOnDisk(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);
        Path output = Files.createDirectories(directory.resolve("out"));

        String log = generate(fixture, output);
        Path jar = onlyJar(output);

        List<String> reported = startingWith(log, "sha256=");
        assertEquals(
                1,
                reported.size(),
                "产物路径与 sha 各只许印一次；两行 sha256= 是「按内容寻址之后又原地改写」留下的痕迹：\n" + log);
        assertEquals(
                HostIndexJarBuilder.sha256(jar),
                reported.get(0).substring("sha256=".length()),
                "日志里的 sha 必须就是盘上这份字节的 sha（名字也是按它算的）");
        assertEquals(
                jar.toAbsolutePath().normalize(),
                Path.of(startingWith(log, "jar=").get(0).substring("jar=".length()))
                        .toAbsolutePath()
                        .normalize(),
                "日志里说的产物就是盘上这一份");
    }

    /**
     * 调用方指定文件名时同样成立（这条路上名字与内容寻址无关，但日志里的 sha 仍必须是事后字节）。
     *
     * <p>{@code --alias} 的固定名副本与按内容寻址那份必须逐字节相同——它是两条路共用的「同一份索引」承诺。
     */
    @Test
    void aCallerChosenFileNameStillReportsTheShaOfTheRewrittenBytes(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);
        Path indexJar = directory.resolve("index.jar");
        Path alias = directory.resolve("fixed").resolve("client-intermediary-fixed.jar");
        Files.createDirectories(alias.getParent());

        String log = generate(fixture, indexJar, "--alias", alias.toString());
        Path product = Path.of(startingWith(log, "jar=").get(0).substring("jar=".length()));

        assertEquals(
                HostIndexJarBuilder.sha256(product),
                startingWith(log, "sha256=").get(0).substring("sha256=".length()),
                "显式文件名这条路上，provenance 是在写完产物之后补的：报出去的 sha 必须按补完之后的字节重算：\n" + log);
        assertEquals(
                HostIndexJarBuilder.sha256(product),
                HostIndexJarBuilder.sha256(alias),
                "固定名的字节必须与按内容寻址那份逐字节相同");
        assertEquals(
                HostIndexJarBuilder.ProvenanceState.PRESENT,
                HostIndexJarBuilder.provenanceState(alias),
                "固定名副本必须自证得出处，否则消费方读到的是一份说不出是谁写的索引");
    }

    /**
     * 来源身份必须指向真 client jar：并库时投影器的输入是合成源，它的名字与 sha 都只属于内部。
     *
     * <p>这一条同时是 {@code scripts/host-index.sh} 的 provenance 自证（{@code source.jar.sha256 == client.jar 的 sha}）
     * 能过的前提；写成合成源时那条自证必然红，而症状是「我们生成的索引自己读不了」。
     */
    @Test
    void provenanceCreditsTheRealClientJarNotTheSyntheticMergeSource(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);
        Path output = Files.createDirectories(directory.resolve("out"));

        generate(fixture, output);
        Map<String, String> provenance = HostIndexJarBuilder.verifyProvenance(onlyJar(output));

        assertEquals("client.jar", provenance.get("source.jar"),
                "来源 jar 名必须是真 client jar：" + provenance);
        assertEquals(HostIndexJarBuilder.sha256(fixture.clientJar()), provenance.get("source.jar.sha256"),
                "来源 sha 必须是真 client jar 的字节：" + provenance);
        assertEquals("1", provenance.get("source.libraries.declared"), "库清单两格随产物走：" + provenance);
        assertEquals("1", provenance.get("source.libraries.resolved"), "库清单两格随产物走：" + provenance);
    }

    /**
     * 生成器指纹盖住**整个生成器包**，而不只是构建器自己那一个 class。
     *
     * <p>只哈希 {@code HostIndexJarBuilder} 时，改映射或投影判据、指纹一动不动，旧索引继续判 {@code provenance=present}，
     * 于是「这一版本来就没有这个成员」被当成结论、集体指向模组——这个项目为它付过代价。所以判据要能当场复算：
     * ①清单里必须有参与生成的那几个类；②指纹 = 这份清单的摘要；③少盖一个类就是另一个指纹。
     */
    @Test
    void theGeneratorFingerprintCoversEveryClassOfTheGeneratorPackage() throws IOException {
        Map<String, String> components = HostIndexJarBuilder.generatorComponents();

        for (String participant : List.of(
                "HostIndexJarBuilder.class",
                "HostClassIndex.class",
                "HostMemberProjection.class",
                "HostNameMappings.class",
                "HostSrgMappings.class",
                "ModProjectionTables.class")) {
            assertTrue(components.containsKey(participant),
                    "指纹必须盖住参与生成的 " + participant + "，实际盖了 " + components.keySet());
        }
        assertTrue(components.size() >= 20,
                "只盖住少数几个类就等于没盖：实际 " + components.size() + " 个");
        assertTrue(components.keySet().stream().noneMatch(name -> name.endsWith("Test.class")),
                "测试类的包名与产品相同，不许跟着进指纹：改了测试就等于把所有索引判成过期");

        assertEquals(
                digestOf(components),
                HostIndexJarBuilder.generatorFingerprint(),
                "指纹必须能由这张表复算出来——复算不出来的是「一个看起来像指纹的数」");
        Map<String, String> withoutOne = new TreeMap<>(components);
        String dropped = withoutOne.keySet().stream()
                .filter(name -> name.startsWith("HostMemberProjection"))
                .findFirst()
                .orElseThrow();
        withoutOne.remove(dropped);
        assertNotEquals(
                HostIndexJarBuilder.generatorFingerprint(),
                digestOf(withoutOne),
                "少盖一个类必须是另一个指纹：旧行为（只哈希构建器自己）正是「少盖了一批」的那一侧");
    }

    /**
     * 少盖一个类的指纹必须被拒：拿着它写的索引不能当基准。
     *
     * <p>这与上面那条是同一个判据的两个方向——一条证明指纹覆盖够宽，一条证明不够宽时**消费方真的拒**，
     * 而不是把过期索引读成 {@code present} 继续用。
     */
    @Test
    void anIndexWhoseFingerprintMissesAClassIsRefused(@TempDir Path directory) throws IOException {
        Path output = Files.createDirectories(directory.resolve("out"));
        Fixture fixture = fixture(directory);
        Path jar = HostIndexJarBuilder.project(
                        fixture.clientJar(),
                        output.resolve("index.jar"),
                        HostNameMappings.fromTinyV2("intermediary", fixture.naming()))
                .jar();
        Map<String, String> withoutOne = new TreeMap<>(HostIndexJarBuilder.generatorComponents());
        withoutOne.remove(withoutOne.keySet().stream()
                .filter(name -> name.startsWith("HostMemberProjection"))
                .findFirst()
                .orElseThrow());
        HostIndexJarBuilder.writeProvenanceEntries(jar, Map.of("generator.class.sha256", digestOf(withoutOne)));

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.verifyProvenance(jar),
                "指纹对不上的索引必须被拒：拿它当基准得出的结论会集体指向模组，而模组是对的");
        assertTrue(refused.getMessage().contains(HostIndexJarBuilder.generatorFingerprint()),
                "拒绝理由里要给出期望值，读的人才能判断是索引过期还是我们的尺子变了：" + refused.getMessage());
    }

    // ---------------------------------------------------------------- 夹具与工具

    /** 四件夹具：真 client jar、映射表、库根、版本 json。 */
    private record Fixture(Path clientJar, Path naming, Path libraryRoot, Path versionJson) {}

    private static Fixture fixture(Path directory) throws IOException {
        Path classes = directory.resolve("classes");
        HostIndexNamespaceAliasTest.writeClass(classes, "net/minecraft/class_100", "method_1()V");
        Path clientJar = classJar(directory.resolve("client.jar"), classes);
        Path naming = directory.resolve("naming.tiny");
        Files.writeString(
                naming,
                String.join("\n", "tiny\t2\t0\tofficial\tintermediary", "c\ta\tnet/minecraft/class_100"),
                StandardCharsets.UTF_8);
        Path libraryRoot = Files.createDirectories(directory.resolve("libs"));
        libraryJar(libraryRoot.resolve(LIBRARY_PATH));
        Path versionJson = directory.resolve("version.json");
        Files.writeString(
                versionJson,
                "{\"id\":\"1.20.1\",\"libraries\":[{\"name\":\"" + LIBRARY + "\"}]}",
                StandardCharsets.UTF_8);
        return new Fixture(clientJar, naming, libraryRoot, versionJson);
    }

    /** 按 CI 的命令行形态跑一次（`--library-version-json` + `--library-root`，即并库那条路）。 */
    private static String generate(Fixture fixture, Path output, String... extraArgs) throws IOException {
        List<String> args = new ArrayList<>(List.of(
                fixture.clientJar().toString(),
                "intermediary",
                fixture.naming().toString(),
                output.toString(),
                "--library-version-json",
                fixture.versionJson().toString(),
                "--library-root",
                fixture.libraryRoot().toString()));
        args.addAll(List.of(extraArgs));
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        int code = HostIndexJarMain.run(
                args.toArray(String[]::new),
                new PrintStream(sink, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        String log = sink.toString(StandardCharsets.UTF_8);
        assertEquals(HostIndexJarMain.EXIT_PLANNED, code, "这一路必须做完（非零只该出现在参数错/输入缺/自证不成立）：\n" + log);
        return log;
    }

    private static List<String> startingWith(String log, String prefix) {
        List<String> matched = new ArrayList<>();
        for (String line : log.split("\\R")) {
            if (line.startsWith(prefix)) {
                matched.add(line);
            }
        }
        return matched;
    }

    private static Path onlyJar(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            List<Path> jars = files.filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .toList();
            assertEquals(1, jars.size(), "按内容寻址的产物目录里应当只有一份索引：" + jars);
            return jars.get(0);
        }
    }

    /** 与 {@code generatorFingerprint()} 同一份定义：每行「类名 规范化 sha256」，再对整个文本取 sha。 */
    private static String digestOf(Map<String, String> components) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> component : new TreeMap<>(components).entrySet()) {
            text.append(component.getKey()).append(' ').append(component.getValue()).append('\n');
        }
        return sha256Hex(text.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException unsupported) {
            throw new IllegalStateException("JVM 必须提供 SHA-256", unsupported);
        }
    }

    private static Path classJar(Path jarFile, Path classesRoot) throws IOException {
        try (OutputStream out = Files.newOutputStream(jarFile);
                ZipOutputStream jar = new ZipOutputStream(out);
                Stream<Path> files = Files.walk(classesRoot)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .sorted()
                    .toList()) {
                jar.putNextEntry(new ZipEntry(
                        classesRoot.relativize(file).toString().replace(java.io.File.separatorChar, '/')));
                jar.write(Files.readAllBytes(file));
                jar.closeEntry();
            }
        }
        return jarFile;
    }

    /** 一件只装一个类的库 jar：够 {@code mergeLibrarySources} 并进去就行。 */
    private static void libraryJar(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(
                org.objectweb.asm.Opcodes.V17,
                org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "com/example/liba/Thing",
                null,
                "java/lang/Object",
                null);
        writer.visitEnd();
        try (OutputStream out = Files.newOutputStream(file);
                ZipOutputStream jar = new ZipOutputStream(out)) {
            jar.putNextEntry(new ZipEntry("com/example/liba/Thing.class"));
            jar.write(writer.toByteArray());
            jar.closeEntry();
        }
    }
}
