package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * D-04：投影内存缓存是单例、全进程共享的，键里必须带「来源制品标识 + 目标命名空间」，否则同名的两件
 * 来自不同制品的类会互相顶替——后加载者拿到前一件的投影字节，症状是 NoSuchMethodError，或注入落在被顶替的一侧。
 *
 * <p>这条用例两个模组各有一个同内部名 {@code com.example.Dup}、字节不同的类：投影后两份字节不得互相顶替。
 * 旧实现按键 {@code com.example.Dup} 缓存，第二件会拿到第一件的字节（红）；修好后各拿各的。
 */
class ProjectionCacheTwoArtifactTest {

    private static final String MOJMAP_KEY = "net/minecraft/resources/ResourceKey";
    private static final String INTERMEDIARY_KEY = "net/minecraft/class_5321";

    @TempDir
    Path directory;

    @BeforeEach
    void fresh() throws IOException {
        ModByteProjection.resetForTest();
        installTable();
    }

    @AfterEach
    void clean() {
        ModByteProjection.resetForTest();
    }

    @Test
    void twoArtifactsWithTheSameClassNameDoNotOverwriteEachOther() {
        byte[] first = ModByteProjection.project(dupClass("A-marker"), "com.example.Dup", "modA");
        byte[] second = ModByteProjection.project(dupClass("B-marker"), "com.example.Dup", "modB");

        String firstText = new String(first, StandardCharsets.ISO_8859_1);
        String secondText = new String(second, StandardCharsets.ISO_8859_1);

        assertTrue(firstText.contains("A-marker"), "第一件自己的投影字节不该被改没：" + firstText);
        assertTrue(
                secondText.contains("B-marker"),
                "后加载的同名类必须用它自己的投影字节，不许被第一件顶替（D-04）：" + secondText);
        assertFalse(
                Arrays.equals(first, second),
                "同名但来自不同制品的两份类，投影后不得是同一份字节");
    }

    private void installTable() throws IOException {
        Path tiny = directory.resolve("map.tiny");
        Files.writeString(tiny, "tiny\t2\t0\tofficial\tmojmap\tintermediary\n"
                + "c\tacp\t" + MOJMAP_KEY + "\t" + INTERMEDIARY_KEY + "\n");
        HostNameMappings table =
                HostNameMappings.fromTinyV2AllPairs(tiny).pair("mojmap", "intermediary").orElseThrow();
        ModByteProjection.installTableForTest(table);
    }

    /** 内部名固定 {@code com/example/Dup}，带一个可区分的标记常量；一处 mojmap 字段让它真的被投影。 */
    private static byte[] dupClass(String marker) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V17,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "com/example/Dup",
                null,
                "java/lang/Object",
                null);
        writer.visitField(Opcodes.ACC_PUBLIC, "key", "L" + MOJMAP_KEY + ";", null, null).visitEnd();
        MethodVisitor tag = writer.visitMethod(Opcodes.ACC_PUBLIC, "tag", "()Ljava/lang/String;", null, null);
        tag.visitCode();
        tag.visitLdcInsn(marker);
        tag.visitInsn(Opcodes.ARETURN);
        tag.visitMaxs(0, 0);
        tag.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
