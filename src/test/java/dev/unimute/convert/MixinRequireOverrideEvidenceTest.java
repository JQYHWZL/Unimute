package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGap;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.objectweb.asm.Type;

/**
 * {@code @Inject(require = N)} 与配置级 {@code injectors.defaultRequire} 是两个独立槽位，不再互相覆盖：
 * 注解级落到每条 {@link dev.unimute.ir.UmIr.InjectionTarget#requiredCount()}，配置级落到
 * {@link dev.unimute.ir.UmIr.MixinConfig#requiredCount()}。
 *
 * <p>来由：注入引擎只能读配置级计数时，转换期把两者不一致记成 {@code mixinRequire.override} 能力缺口；
 * 注入引擎现在按逐注解 {@code require} 执行，这条缺口已退役。本用例钉住退役后的真行为：
 * 两条来源各自承载、不折算，也不再产出那条缺口。
 *
 * <p>两条来源用例的唯一变量是「有没有 {@code injectors} 块」；注入点的 {@code require = 2} 与配置值不等，
 * 改造前这里会产出同一条 {@code mixinRequire.override} 缺口，改造后两条都只留下 IR 里的两个计数。
 */
class MixinRequireOverrideEvidenceTest {

    private static final String MIXIN_CONFIG_ENTRY = "requiremod.mixins.json";

    @Test
    void writtenDefaultRequireLandsOnTheConfigAndThePerInjectionRequireOnTheTarget(@TempDir Path directory)
            throws IOException {
        Evidence evidence = convert(directory, "declared.json", """
                {
                  "package": "com.example.mixin",
                  "mixins": ["RequireMixin"],
                  "injectors": {"defaultRequire": 0}
                }
                """);

        assertEquals(0, evidence.configRequired(), "制品显式写的 0 落到 MixinConfig.requiredCount");
        assertEquals(2, evidence.targetRequired(), "@Inject(require = 2) 落到 InjectionTarget.requiredCount");
        assertNoOverrideGap(evidence);
    }

    @Test
    void absentInjectorsBlockLeavesTheConfigDefaultAtZeroAndStillCarriesTheAnnotationRequire(@TempDir Path directory)
            throws IOException {
        Evidence evidence = convert(directory, "absent.json", """
                {
                  "package": "com.example.mixin",
                  "mixins": ["RequireMixin"]
                }
                """);

        assertEquals(0, evidence.configRequired(), "没写这个键时配置级按上游缺省 0 承载");
        assertEquals(2, evidence.targetRequired(), "配置缺省 0 不许把注解自己写的 require = 2 折成 0");
        assertNoOverrideGap(evidence);
    }

    @Test
    void twoSourcesKeepTheSameConfigCountWithoutAGap(@TempDir Path directory) throws IOException {
        Evidence declared = convert(directory, "same-declared.json", """
                {
                  "package": "com.example.mixin",
                  "mixins": ["RequireMixin"],
                  "injectors": {"defaultRequire": 0}
                }
                """);
        Evidence absent = convert(directory, "same-absent.json", """
                {
                  "package": "com.example.mixin",
                  "mixins": ["RequireMixin"]
                }
                """);

        assertEquals(
                declared.configRequired(),
                absent.configRequired(),
                "两条来源算出来的配置级计数必须相同——措辞分开是为了归因，不是为了改数值");
        assertEquals(
                declared.targetRequired(),
                absent.targetRequired(),
                "注解里的 require = 2 在两条来源上都必须原样带进 IR");
        assertNoOverrideGap(declared);
        assertNoOverrideGap(absent);
    }

    private record Evidence(int configRequired, int targetRequired, List<CapabilityGap> gaps) {}

    private static void assertNoOverrideGap(Evidence evidence) {
        assertTrue(
                evidence.gaps().stream().noneMatch(gap -> gap.declaration().startsWith("mixinRequire.override")),
                "逐注解 require 已由注入引擎读取，转换期不再产出 mixinRequire.override 缺口：" + evidence.gaps());
    }

    private static Evidence convert(Path directory, String fileName, String mixinConfig) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", """
                {
                  "schemaVersion": 1,
                  "id": "requiremod",
                  "version": "1.0.0",
                  "entrypoints": {"main": ["com.example.RequireMod"]},
                  "mixins": ["%s"],
                  "depends": {"minecraft": "1.20.1"}
                }
                """.formatted(MIXIN_CONFIG_ENTRY).getBytes(StandardCharsets.UTF_8));
        entries.put(MIXIN_CONFIG_ENTRY, mixinConfig.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/RequireMod.class", plainClass());
        entries.put("com/example/mixin/RequireMixin.class", mixinClass());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        Path jar = directory.resolve(fileName.replace(".json", ".jar"));
        Files.write(jar, bytes.toByteArray());

        FabricConverter.Outcome.Converted converted =
                assertInstanceOf(FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar));
        assertEquals(1, converted.ir().mixins().size(), "样本里只有一份 mixin 配置");
        List<dev.unimute.ir.UmIr.InjectionTarget> targets =
                converted.ir().mixins().get(0).mixins().get(0).injectionTargets();
        assertEquals(1, targets.size(), "样本里只有一条注入声明");
        assertEquals(
                Integer.valueOf(2),
                targets.get(0).requiredCount(),
                "@Inject(require = 2) 必须随注入点带进 IR（不再只停在配置级）");
        return new Evidence(
                converted.ir().mixins().get(0).requiredCount(),
                targets.get(0).requiredCount(),
                converted.gaps());
    }

    private static byte[] plainClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/RequireMod", null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 真实注解形态：{@code @Mixin(targets=…)} 加一条 {@code @Inject(method = "tick()V", require = 2)}。 */
    private static byte[] mixinClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/mixin/RequireMixin", null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType("net/minecraft/client/Minecraft"));
        targets.visitEnd();
        mixin.visitEnd();

        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC, "handler", "()V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 1);
        AnnotationVisitor injection =
                handler.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        injection.visit("method", "tick()V");
        injection.visit("require", 2);
        injection.visitEnd();
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
