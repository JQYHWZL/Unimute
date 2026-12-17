package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 成员侧覆盖：产物里**每个类的方法/字段条数不得少于源 jar**，少一条就失败并点名到类。
 *
 * <p>为什么类级闸门不够：176 报过一个「空壳类」——类在、名字对、成员表全空。这种类在索引里完全正常，
 * 只有下游按名字找成员时才落空，而落空的结论会被写成「模组声明不存在」。类级闸门（
 * {@link HostIndexJarBuilder#COVERAGE_GAP_CODE}）对这种形态一声不响，因为那个类确实「在」。
 *
 * <p>三条判据：正例（成员数相等即通过）、反例（把一个类剥成空壳必须失败、且正文点名类与两个数）、
 * 以及 provenance 里 {@code members.product} 与源侧 {@code total.members} 分成两格写（一个数不能被对账）。
 */
class HostIndexMemberCoverageTest {

    private static final String OBF_ALPHA = "a";
    private static final String OBF_BETA = "b";
    private static final String ALPHA = "net/minecraft/class_1";
    private static final String BETA = "net/minecraft/class_2";

    @Test
    void everyClassKeepsItsMemberCount(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");

        HostIndexJarBuilder.project(source, product, naming);

        assertEquals(
                sourceMemberCount(source),
                productMemberCount(product),
                "源 jar 的成员总数与产物必须相等：任何差值都说明有类的成员在投影里丢了");
        HostIndexJarBuilder.verifyCoverage(source, product, naming);
    }

    @Test
    void provenanceWritesTheProductMemberCountSeparatelyFromTheSourceOne(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");

        HostIndexJarBuilder.project(source, product, naming);

        Map<String, String> provenance =
                HostIndexJarBuilder.provenanceIfPresent(product).orElseThrow(() -> new AssertionError("产物没有 provenance"));
        assertEquals(
                Integer.toString(productMemberCount(product)),
                provenance.get("members.product"),
                "产物侧的成员条数必须是从落盘字节数出来的那一格");
        assertEquals(
                Integer.toString(sourceMemberCount(source)),
                provenance.get("total.members"),
                "源侧的成员条数在 total.members 里；两个数分开放才叫对账");
    }

    @Test
    void aClassStrippedToItsNameFailsAndNamesIt(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = naming(directory);
        Path product = directory.resolve("out.jar");
        HostIndexJarBuilder.project(source, product, naming);

        // 正例先立住：同一份产物、同一个入口，成员齐的时候不抛。缺这一半，「它永远抛」也能解释掉反例。
        HostIndexJarBuilder.verifyCoverage(source, product, naming);

        // 把 class_1 剥成只剩名字的空壳（类还在、名字对、成员表空）——176 报过的那个形态。
        Path shelled = replaceEntryWithShell(product, directory.resolve("shelled.jar"), ALPHA + ".class", BETA);
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.verifyCoverage(source, shelled, naming),
                "成员被剥光的类必须被抓住：它在索引里长得和正常类一模一样");
        String message = thrown.getMessage();
        assertTrue(
                message.startsWith(HostIndexJarBuilder.MEMBER_GAP_CODE),
                "失败正文必须以成员侧的码开头，报表才能与「类缺失」分开聚合：" + message);
        assertTrue(message.contains(ALPHA), "要点名哪个类少了成员：" + message);
        assertTrue(message.contains("源 3 / 产物 0"), "两个数都要印出来（源几条 / 产物几条）：" + message);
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

    /** 源 jar 里声明的成员总数：直接按字节数，不经过生成器的模型（那样就成了自己验自己）。 */
    private static int sourceMemberCount(Path jar) throws IOException {
        return productMemberCount(jar);
    }

    private static int productMemberCount(Path product) throws IOException {
        int total = 0;
        try (ZipFile zip = new ZipFile(product.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream input = zip.getInputStream(entry)) {
                    bytes = input.readAllBytes();
                }
                int[] counts = new int[2];
                new org.objectweb.asm.ClassReader(bytes).accept(
                        new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
                            @Override
                            public org.objectweb.asm.FieldVisitor visitField(
                                    int access, String name, String descriptor, String signature, Object value) {
                                counts[1]++;
                                return null;
                            }

                            @Override
                            public MethodVisitor visitMethod(
                                    int access, String name, String descriptor, String signature, String[] exceptions) {
                                counts[0]++;
                                return null;
                            }
                        },
                        org.objectweb.asm.ClassReader.SKIP_CODE
                                | org.objectweb.asm.ClassReader.SKIP_DEBUG
                                | org.objectweb.asm.ClassReader.SKIP_FRAMES);
                total += counts[0] + counts[1];
            }
        }
        return total;
    }

    /** 复制一份产物，把指定条目换成一个只剩类名与父类的空壳。 */
    private static Path replaceEntryWithShell(Path product, Path target, String replace, String superName)
            throws IOException {
        String className = replace.substring(0, replace.length() - ".class".length());
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V21,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                className,
                null,
                superName,
                new String[] {superName});
        writer.visitEnd();
        byte[] shell = writer.toByteArray();
        try (ZipFile zip = new ZipFile(product.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory()) {
                    continue;
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                if (entry.getName().equals(replace)) {
                    out.write(shell);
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
