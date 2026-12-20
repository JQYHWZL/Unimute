package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 成员侧覆盖：**产物 ⊇ 源**，逐类逐条（按 {@code name+descriptor}）比，少一条才红。
 *
 * <p>为什么判据是「包含」而不是「相等」：产物里除了源类还并进了 overlay 与垫片，overlay 会往源类上
 * 增补成员（补丁面、桥接、合成体）。拿两个总数求相等，任何合法增补都会红——而且红的时候读起来像
 * 「索引缺成员」，比假绿更难查。2026-12-17 CI 实测就是这一形态：`533903` vs `542881`，多的 8978 条是垫面。
 *
 * <p>四条判据，正反各两条：
 * <ol>
 *   <li>正例：成员齐 → 通过，provenance 里 missing=0；</li>
 *   <li>正例：**产物多一条**（overlay 增补那一类形态）→ 仍然通过，不许把增补当失败；</li>
 *   <li>反例：把类剥成只剩名字的空壳 → 必须红，且点名到「类#成员键」；</li>
 *   <li>反例的边界：只丢一条成员（不是整类）→ 也必须红，且正文点名丢的那一条。</li>
 * </ol>
 */
class HostIndexMemberCoverageTest {

    private static final String OBF_ALPHA = "a";
    private static final String OBF_BETA = "b";
    private static final String ALPHA = "net/minecraft/class_1";
    private static final String BETA = "net/minecraft/class_2";

    @Test
    void everySourceMemberIsPresentInTheProduct(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");

        HostIndexJarBuilder.project(source, product, naming);

        HostIndexJarBuilder.verifyCoverage(source, product, naming);
        Map<String, String> provenance = provenanceOf(product);
        assertEquals("0", provenance.get("members.source.missing"), "一条都不该缺，0 也要印出来");
        assertEquals(
                Integer.toString(sourceMemberCount(source)),
                provenance.get("members.product.from.source"),
                "产物里来自源类的成员条数应与源相等（这份样本没有 overlay）");
        assertEquals("0", provenance.get("members.product.extra.from.source"), "这份样本没有增补");
    }

    @Test
    void provenanceWritesTheSourceMemberCountSeparatelyFromTheProductOne(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");

        HostIndexJarBuilder.project(source, product, naming);

        Map<String, String> provenance = provenanceOf(product);
        assertEquals(
                Integer.toString(sourceMemberCount(source)),
                provenance.get("total.members"),
                "源侧的成员条数在 total.members 里；两个数分开放才叫对账");
    }

    @Test
    void aClassStrippedToItsNameFailsAndNamesTheMember(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");
        HostIndexJarBuilder.project(source, product, naming);

        // 正例先立住：同一份产物、同一个入口，成员齐的时候不抛。
        HostIndexJarBuilder.verifyCoverage(source, product, naming);

        Path shelled = rewriteEntry(product, directory.resolve("shelled.jar"), ALPHA + ".class", shell(ALPHA, BETA));
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.verifyCoverage(source, shelled, naming),
                "成员被剥光的类必须被抓住：它在索引里长得和正常类一模一样");
        String message = thrown.getMessage();
        assertTrue(
                message.startsWith(HostIndexJarBuilder.MEMBER_GAP_CODE),
                "失败正文必须以成员侧的码开头，报表才能与「类缺失」分开聚合：" + message);
        assertTrue(message.contains(ALPHA + "#"), "要点名哪个类的哪条成员：" + message);
    }

    @Test
    void losingASingleMemberIsStillAFailure(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");
        HostIndexJarBuilder.project(source, product, naming);

        // 只丢一条（类里还有别的成员）——比整类空壳更隐蔽的形态。
        Path dropped = rewriteEntry(
                product,
                directory.resolve("dropped.jar"),
                ALPHA + ".class",
                classBytes(ALPHA, List.of("a()V"), List.of("c:I")));
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.verifyCoverage(source, dropped, naming),
                "丢一条成员也必须红：下游按「名字+描述符」查，丢的那条会被读成「模组声明不存在」");
        assertTrue(
                thrown.getMessage().contains(ALPHA + "#b(I)V"),
                "要点名丢的那一条（类#名字+描述符）：" + thrown.getMessage());
    }

    @Test
    void anExtraMemberIsAnAdditionNotAFailure(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");
        HostIndexJarBuilder.project(source, product, naming);

        // 产物多一条（overlay 往源类上增补成员就是这一形态）：**必须通过**，否则判据还是相等判据换了个说法。
        Path added = rewriteEntry(
                product,
                directory.resolve("added.jar"),
                ALPHA + ".class",
                classBytes(ALPHA, List.of("a()V", "b(I)V", "overlayAdded()V"), List.of("c:I")));
        // 夹具自证在前：产物必须**真的**比源多一条，否则「通过」证明不了任何事——
        // 一份没有增补的产物在相等判据下同样绿，而这条用例的全部意义就是排除相等判据。
        assertEquals(sourceMemberCount(source) + 1, sourceMemberCount(added),
                "夹具应当是「多一条成员」那一形态（overlay 增补），实际成员数对不上");
        assertDoesNotThrow(() -> HostIndexJarBuilder.verifyCoverage(source, added, naming),
                "overlay 往源类上增补成员是合法形态：判据是「产物 ⊇ 源」，不是相等");
    }

    /** 真实形态的样本：一个类带两个方法与一个字段，另一个类带一个方法。 */
    private static Path sourceJar(Path directory) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBF_ALPHA, classBytes(OBF_ALPHA, List.of("a()V", "b(I)V"), List.of("c:I")));
        classes.put(OBF_BETA, classBytes(OBF_BETA, List.of("a()V"), List.of()));
        return jarOf(directory.resolve("client.jar"), classes);
    }

    private static HostNameMappings naming(Path directory) throws IOException {
        Path tiny = directory.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tofficial\tintermediary",
                        "c\t" + OBF_ALPHA + "\t" + ALPHA,
                        "c\t" + OBF_BETA + "\t" + BETA,
                        ""),
                StandardCharsets.UTF_8);
        return HostNameMappings.fromTinyV2("intermediary", tiny);
    }

    private static Map<String, String> provenanceOf(Path product) throws IOException {
        return HostIndexJarBuilder.provenanceIfPresent(product).orElseThrow(() -> new AssertionError("产物没有 provenance"));
    }

    /** 源 jar 里声明的成员总数：直接按字节数，不经过生成器的模型（那样就成了自己验自己）。 */    private static int sourceMemberCount(Path jar) throws IOException {
        int total = 0;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream input = zip.getInputStream(entry)) {
                    bytes = input.readAllBytes();
                }
                List<String> seen = new ArrayList<>();
                new ClassReader(bytes).accept(
                        new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
                            @Override
                            public MethodVisitor visitMethod(
                                    int access, String name, String descriptor, String signature, String[] exceptions) {
                                seen.add(name + descriptor);
                                return null;
                            }

                            @Override
                            public FieldVisitor visitField(
                                    int access, String name, String descriptor, String signature, Object value) {
                                seen.add(name + ":" + descriptor);
                                return null;
                            }
                        },
                        ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                total += seen.size();
            }
        }
        return total;
    }

    private static byte[] shell(String className, String superName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V21,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                className,
                null,
                superName,
                new String[] {superName});
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 复制一份产物，把指定条目换成给定的类字节。 */
    private static Path rewriteEntry(Path product, Path target, String replace, byte[] replacement) throws IOException {
        try (ZipFile zip = new ZipFile(product.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory()) {
                    continue;
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                if (entry.getName().equals(replace)) {
                    out.write(replacement);
                } else {
                    try (InputStream input = zip.getInputStream(entry)) {
                        out.write(input.readAllBytes());
                    }
                }
                out.closeEntry();
            }
        }
        return target;
    }

    private static Path jarOf(Path jar, Map<String, byte[]> classes) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] classBytes(String internalName, List<String> methods, List<String> fields) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        for (String field : fields) {
            int colon = field.indexOf(':');
            FieldVisitor visitor = writer.visitField(
                    Opcodes.ACC_PUBLIC, field.substring(0, colon), field.substring(colon + 1), null, null);
            visitor.visitEnd();
        }
        for (String method : methods) {
            int paren = method.indexOf('(');
            MethodVisitor visitor =
                    writer.visitMethod(Opcodes.ACC_PUBLIC, method.substring(0, paren), method.substring(paren), null, null);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
