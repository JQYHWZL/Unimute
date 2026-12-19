package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * mojmap 命名的客户端投影：**它就是一份能被消费方核对出处的产物**，而不是一个恰好叫这个名字的文件。
 *
 * <p>两条方向各一条用例，因为这一格只有一条用例时通常是从没触发过的那一侧：
 *
 * <ul>
 *   <li>产物自证：`namespace=mojmap`、`mapping.namespace/mapping.table/mapping.table.sha256` 三键在场且值正确、
 *       `source.jar.sha256` 指向真客户端字节、文件名里的 sha8 等于内容 sha——名字与内容同一次生成内锁死；</li>
 *   <li>没有 provenance 的 jar 写不进身份：不许给一个来历不明的 jar 凭空塞「我出自哪张表」。</li>
 * </ul>
 *
 * <p>为什么这三键重要到要专门钉住：消费方（AT 承载面）拿到成员名对不上的产物时，只有两种解释——
 * 「表里本来就缺这一行」与「我们生成时写漏了」。{@code source.jar.sha256} 说字节是哪一份、
 * {@code mapping.table.sha256} 说名字是哪一张表给的，两样都齐才分辨得开。只印在 stdout 不算数。
 */
class MojmapClientJarProvenanceTest {

    private static final String STACK = "net/minecraft/world/item/ItemStack";

    private static final String OBF_STACK = "a";

    private static final String PROGUARD = """
            net.minecraft.world.item.ItemStack -> a:
                1:1:void <init>() -> <init>
                2:2:int getCount() -> b
                int count -> c
            """;

    @Test
    void theProjectionCarriesItsMappingIdentityInsideTheJarItself(@TempDir Path directory) throws IOException {
        Path obf = obfClientJar(directory);
        Path proguard = directory.resolve("client-mappings.txt");
        Files.writeString(proguard, PROGUARD, StandardCharsets.UTF_8);
        Path out = Files.createDirectories(directory.resolve("out"));

        int exit = HostIndexJarMain.run(
                new String[] {obf.toString(), "mojmap", proguard.toString(), out.toString()},
                System.out,
                System.err);

        assertEquals(0, exit, "mojmap 投影必须正常产出（非零只该出现在参数错/输入缺/自证不成立）");
        Path jar = onlyJar(out);
        Map<String, String> provenance = HostIndexJarBuilder.provenanceIfPresent(jar)
                .orElseThrow(() -> new IllegalStateException("产物里没有 provenance：" + jar.getFileName()));

        assertEquals("mojmap", provenance.get("namespace"), "产物自称的命名空间必须是 mojmap");
        assertEquals(
                "mojmap",
                provenance.get(HostIndexJarBuilder.MAPPING_NAMESPACE),
                "换名用的是哪一套命名空间必须进产物：否则拿着产物的消费方没法判断成员名该按哪套拼写查");
        assertEquals(
                proguard.getFileName().toString(),
                provenance.get(HostIndexJarBuilder.MAPPING_TABLE),
                "表名要进产物（只写文件名，不写路径：路径换机器就变，内容不变）");
        assertEquals(
                HostIndexJarBuilder.sha256(proguard),
                provenance.get(HostIndexJarBuilder.MAPPING_TABLE_SHA256),
                "表的 sha256 必须与真表逐字节一致，否则消费方拿它与表自述对撞时是个哑炮");
        assertEquals(
                HostIndexJarBuilder.sha256(obf),
                provenance.get("source.jar.sha256"),
                "来源字节的 sha256 必须指向真客户端 jar，而不是任何中间产物");
        assertTrue(
                provenance.get("source.classes").equals("1"),
                "源类数必须落成数出来的值，实际=" + provenance.get("source.classes"));
        assertNotNull(provenance.get("generator.class.sha256"), "生成器指纹必须在场：否则分不清是哪一版生成器写的");

        assertTrue(
                entries(jar).contains(STACK + ".class"),
                "产物条目必须是 mojmap 类名（混淆名 " + OBF_STACK + " 不许留在产物里）：" + entries(jar));

        String sha = HostIndexJarBuilder.sha256(jar);
        String name = jar.getFileName().toString();
        assertTrue(
                name.equals("client-mojmap-" + sha.substring(0, 8) + ".jar"),
                "内容寻址的文件名必须与内容 sha8 一致（名字与内容不许各说一套）：name=" + name + " sha=" + sha);
    }

    @Test
    void aJarWithoutProvenanceCannotBeGivenAFabricatedIdentity(@TempDir Path directory) throws IOException {
        Path bare = directory.resolve("bare.jar");
        try (OutputStream stream = Files.newOutputStream(bare); ZipOutputStream zip = new ZipOutputStream(stream)) {
            zip.putNextEntry(new ZipEntry("a.class"));
            zip.write(classBytes(OBF_STACK));
            zip.closeEntry();
        }

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.writeProvenanceEntries(bare, Map.of("mapping.table.sha256", "0".repeat(64))));
        assertTrue(
                refused.getMessage().contains("provenance"),
                "拒绝的理由必须点明「这个 jar 没有 provenance」，而不是悄悄写进去一条没人能核的身份：" + refused.getMessage());
    }

    private static Path onlyJar(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            List<Path> jars = files.filter(path -> path.toString().endsWith(".jar")).toList();
            assertEquals(1, jars.size(), "一次投影只该有一份产物：" + jars);
            return jars.get(0);
        }
    }

    private static List<String> entries(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.stream().map(ZipEntry::getName).filter(name -> name.endsWith(".class")).toList();
        }
    }

    /** 混淆客户端：类名 `a`，成员名也是 `b`/`c`——与真客户端 jar 的形态一致（不是「已经半映射好」的样本）。 */
    private static Path obfClientJar(Path directory) throws IOException {
        Path jar = directory.resolve("client.jar");
        try (OutputStream stream = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(stream)) {
            zip.putNextEntry(new ZipEntry(OBF_STACK + ".class"));
            zip.write(classBytes(OBF_STACK));
            zip.closeEntry();
        }
        return jar;
    }

    private static byte[] classBytes(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor count = writer.visitMethod(Opcodes.ACC_PUBLIC, "b", "()I", null, null);
        count.visitCode();
        count.visitInsn(Opcodes.ICONST_0);
        count.visitInsn(Opcodes.IRETURN);
        count.visitMaxs(0, 0);
        count.visitEnd();
        FieldVisitor field = writer.visitField(Opcodes.ACC_PUBLIC, "c", "I", null, null);
        field.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
