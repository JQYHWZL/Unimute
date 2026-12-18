package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 承载面的**拼写**判据：AT 里的成员名是 SRG（{@code f_90817_} / {@code m_12345_}），而字节事实是按 mojmap 名建的。
 *
 * <p>两条真实缺陷，都在本仓 uint 之外的口径里被掩盖过：
 *
 * <ol>
 *   <li>AT 常用的**裸字段名**（不写描述符）拿 SRG 名去查 mojmap 索引，永远查不到 —— 207 条 SRG 规则会整批
 *       被判成「两边都没有」。那不是字节的事实，是我们拿错了拼写。</li>
 *   <li>拼写表的字段行**带**描述符，而字段规则**不写**描述符：按「无描述符」去匹配一条也命中不了。</li>
 * </ol>
 *
 * <p>这一栏的错法是「把我们的缺口记成字节的事实」，所以用例必须同时钉两头：
 * 能反查到拼写的要 CARRIED，反查不到的要落 {@code SPELLING_UNRESOLVED}（我方缺口），**不许**落
 * {@code ABSENT_EVERYWHERE}（字节事实）。
 */
class AccessTransformerSurfaceSpellingTest {

    /** 原版侧用 mojmap 名；AT 侧写 SRG 名。两张表都要给，缺一条就是另一类错。 */
    private static final String KEY_MAPPING = "net/minecraft/client/KeyMapping";

    private static final String MOJMAP_SRG = """
            tiny\t2\t0\tmojmap\tsrg
            c\tnet/minecraft/client/KeyMapping\tnet/minecraft/src/C_1_
            \tf\tZ\tisDown\tf_90817_
            \tm\t()Z\tisDown\tm_1_
            \tf\tZ\tuntranslatable\tf_999999_
            c\tnet/minecraft/client/Unknown\tnet/minecraft/src/C_2_
            """;

    private static final String SRG_INTERMEDIARY = """
            tiny\t2\t0\tsrg\tintermediary
            c\tnet/minecraft/src/C_1_\tnet/minecraft/class_304
            \tf\tZ\tf_90817_\tfield_1653
            \tm\t()Z\tm_1_\tmethod_1
            c\tnet/minecraft/src/C_2_\tnet/minecraft/class_9999
            """;

    private static final String MOJMAP_INTERMEDIARY = """
            tiny\t2\t0\tmojmap\tintermediary
            c\tnet/minecraft/client/KeyMapping\tnet/minecraft/class_304
            \tf\tZ\tisDown\tfield_1653
            \tm\t()Z\tisDown\tmethod_1
            c\tnet/minecraft/client/Unknown\tnet/minecraft/class_9999
            """;

    @TempDir
    Path directory;

    private String previousMapsDir;

    private Path tables;

    private Path client;

    private Path patched;

    private Path out;

    @BeforeEach
    void setUp() throws IOException {
        tables = Files.createDirectories(directory.resolve("maps"));
        Files.writeString(tables.resolve("mojmap-intermediary-test.tiny"), MOJMAP_INTERMEDIARY, StandardCharsets.UTF_8);
        Files.writeString(tables.resolve("mojmap-srg-test.tiny"), MOJMAP_SRG, StandardCharsets.UTF_8);
        Files.writeString(tables.resolve("srg-intermediary-test.tiny"), SRG_INTERMEDIARY, StandardCharsets.UTF_8);

        client = jar("client.jar", Map.of(
                KEY_MAPPING, List.of(new Member("isDown", "Z", Opcodes.ACC_PRIVATE, false),
                        new Member("isDown", "()Z", Opcodes.ACC_PUBLIC, true))));
        patched = jar("patched.jar", Map.of(
                KEY_MAPPING, List.of(new Member("isDown", "Z", Opcodes.ACC_PRIVATE, false),
                        new Member("isDown", "()Z", Opcodes.ACC_PUBLIC, true))));
        out = Files.createDirectories(directory.resolve("out"));

        previousMapsDir = System.getProperty("unimute.mapsDir");
        System.setProperty("unimute.mapsDir", tables.toString());
    }

    @AfterEach
    void restore() {
        if (previousMapsDir == null) {
            System.clearProperty("unimute.mapsDir");
        } else {
            System.setProperty("unimute.mapsDir", previousMapsDir);
        }
    }

    @Test
    void aBareSrgFieldNameIsTranslatedBeforeTheByteCheck() throws IOException {
        Path cfg = write("bare-field.cfg", "default net.minecraft.client.KeyMapping f_90817_\n");

        AccessTransformerSurfaceMain.Row row = only(surface(cfg));

        assertEquals("CARRIED", row.verdict(),
                "裸字段名必须经拼写表反查到 isDown，再查字节；直接拿 f_90817_ 查 mojmap 索引永远查不到：" + row);
        assertEquals("VANILLA_PRESENT", row.nature(), row.toString());
        assertEquals("net/minecraft/class_304#field_1653", row.intermediary(), row.toString());
        assertTrue(row.reason().contains("isDown"),
                "理由里要写出反查到的 mojmap 拼写，读的人才知道它查的是哪一个成员：" + row.reason());
    }

    @Test
    void aSrgMethodWithDescriptorIsTranslatedToo() throws IOException {
        Path cfg = write("method.cfg", "public net.minecraft.client.KeyMapping m_1_()Z\n");

        AccessTransformerSurfaceMain.Row row = only(surface(cfg));

        assertEquals("CARRIED", row.verdict(), row.toString());
        assertEquals("net/minecraft/class_304#method_1()Z", row.intermediary(), row.toString());
    }

    @Test
    void anSrgNameTheSpellingTableCannotTranslateIsOurGapNotAByteFact() throws IOException {
        Path cfg = write("untranslatable.cfg", "default net.minecraft.client.KeyMapping f_999999_\n");

        AccessTransformerSurfaceMain.Row row = only(surface(cfg));

        assertEquals("NOT_CARRIED", row.verdict(), row.toString());
        assertEquals("SPELLING_UNRESOLVED", row.nature(),
                "翻不过去要说「翻不过去」，不许写 ABSENT_EVERYWHERE —— 那是在声称一个我们没查过的字节事实：" + row);
        assertEquals(CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(), row.code(), row.toString());
    }

    // ── 夹具 ────────────────────────────────────────────────────────────────────────────

    private record Member(String name, String descriptor, int access, boolean method) {}

    private List<AccessTransformerSurfaceMain.Row> surface(Path cfg) throws IOException {
        Map<String, List<String>> options = new TreeMap<>();
        options.put("version", List.of("1.21.1"));
        options.put("client", List.of(client.toString()));
        options.put("patched", List.of(patched.toString()));
        options.put("table", List.of(tables.resolve("mojmap-intermediary-test.tiny").toString()));
        options.put("at", List.of(cfg.toString()));
        options.put("out", List.of(out.toString()));
        return AccessTransformerSurfaceMain.surface(options).rows().stream()
                .filter(row -> row.kind().startsWith("AT_"))
                .toList();
    }

    private static AccessTransformerSurfaceMain.Row only(List<AccessTransformerSurfaceMain.Row> rows) {
        assertEquals(1, rows.size(), "这份 cfg 只有一条规则：" + rows);
        return rows.get(0);
    }

    private Path write(String name, String text) throws IOException {
        return Files.writeString(directory.resolve(name), text, StandardCharsets.UTF_8);
    }

    private Path jar(String name, Map<String, List<Member>> classes) throws IOException {
        Path jar = directory.resolve(name);
        try (OutputStream stream = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(stream)) {
            for (Map.Entry<String, List<Member>> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(classBytes(entry.getKey(), entry.getValue()));
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] classBytes(String name, List<Member> members) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (Member member : members) {
            if (member.method()) {
                MethodVisitor method = writer.visitMethod(member.access(), member.name(), member.descriptor(), null, null);
                method.visitCode();
                if (member.descriptor().endsWith(")V")) {
                    method.visitInsn(Opcodes.RETURN);
                } else {
                    method.visitInsn(Opcodes.ICONST_0);
                    method.visitInsn(Opcodes.IRETURN);
                }
                method.visitMaxs(0, 0);
                method.visitEnd();
                continue;
            }
            FieldVisitor field = writer.visitField(member.access(), member.name(), member.descriptor(), null, null);
            field.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
