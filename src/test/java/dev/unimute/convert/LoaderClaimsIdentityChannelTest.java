package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 选型后的逐件身份判定行必须走<b>调用方给的输出通道</b>，不许直接写 {@code System.out}。
 *
 * <p>防的是 D1：{@code withIdentity} 三处 {@code System.out.println}（身份自证行、缺口行、{@code LINE_ROUTED}
 * 改判行）绕开了调用方的 {@code out}。后果有两层：① 产品里 {@code System.out} 是可被模组
 * {@code System.setOut} 替换的静态字段，判据可被被测对象劫持；② 夹具里 {@code out} 是收集列表，这几行根本
 * 不进断言——「这一件到底判过没有」在测试与生产两条路上各有一套可见性。
 *
 * <p>本用例把收集列表当通道，断言身份行与改判行都落在里面。修前这两行只在 {@code System.out}，收集列表为空，
 * 断言必红；修后走 {@code out::add}，断言通过。
 */
class LoaderClaimsIdentityChannelTest {

    private static final String NEOFORGE_MOD_ANNOTATION = "Lnet/neoforged/fml/common/Mod;";

    private static final String MODS_TOML_1201 = """
            modLoader="javafml"
            loaderVersion="[47,)"
            license="MIT"

            [[mods]]
            modId="probe"
            version="1.0.0"
            displayName="Probe"
            """;

    @Test
    void identityAndRoutedLinesReachTheCallerChannel(@TempDir Path dir) throws Exception {
        Path jar = forgeJar(dir, "neo-mods-toml.jar", NEOFORGE_MOD_ANNOTATION);
        List<String> out = new ArrayList<>();

        LoaderClaims.Selection selection = LoaderClaims.select(SourceJar.open(jar), out::add);

        assertInstanceOf(LoaderClaims.Chosen.class, selection, selection.toString());
        assertTrue(
                out.stream().anyMatch(line -> line.startsWith("identity family=forge-line")),
                "逐件身份自证行必须进调用方通道，否则测试与夹具看不见「判过没有」：" + out);
        assertTrue(
                out.stream().anyMatch(line -> line.startsWith("LINE_ROUTED")),
                "被路由到 NeoForge 的件必须有改判行，且同样走调用方通道：" + out);
    }

    @Test
    void nonRoutedForgeStillEmitsIdentityButNoRoutedLine(@TempDir Path dir) throws Exception {
        Path jar = forgeJar(dir, "plain-mods-toml.jar", "");
        List<String> out = new ArrayList<>();

        LoaderClaims.select(SourceJar.open(jar), out::add);

        assertTrue(
                out.stream().anyMatch(line -> line.startsWith("identity family=forge-line")),
                "普通 Forge 件也要有身份行（它是「判过」的证据）：" + out);
        assertFalse(
                out.stream().anyMatch(line -> line.startsWith("LINE_ROUTED")),
                "没有被路由的件不许出现改判行：" + out);
    }

    private static Path forgeJar(Path dir, String fileName, String annotation) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", MODS_TOML_1201.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/ProbeMod.class", modClass(annotation));
        Path jar = dir.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    /** 一个 public 类：可选类级 {@code @Mod} 注解，一个 public 无参构造器。 */
    private static byte[] modClass(String annotation) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "com/example/ProbeMod", null,
                "java/lang/Object", null);
        if (!annotation.isEmpty()) {
            AnnotationVisitor visitor = writer.visitAnnotation(annotation, true);
            visitor.visit("value", "probe");
            visitor.visitEnd();
        }
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
