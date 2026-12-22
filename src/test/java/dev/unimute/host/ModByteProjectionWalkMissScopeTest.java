package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostNameMappings;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 模组自有成员不该产生 {@code mod-mappings.walk-miss}：那不是「我们的视野不够」，是它本来就不在投影表里。
 *
 * <p>真机形态：注入点夹具加载一件模组类，类里引用自己的 {@code HookTarget#run}，投影在装载路径上跑一遍，
 * 每一条模组自有成员都打一行 walk-miss。测试的 stdout 断言（`cancel()` 后应只看到 `BEFORE`）因此红，
 * 玩家摘要也会被同一件事复读淹掉。这一条钉住「只有我们负责的命名空间才留痕」。
 */
class ModByteProjectionWalkMissScopeTest {

    @AfterEach
    void reset() {
        ModByteProjection.resetForTest();
    }

    @Test
    void modOwnedMemberReferenceDoesNotPrintWalkMiss(@TempDir Path directory) throws Exception {
        Path tiny = directory.resolve("map.tiny");
        Files.writeString(tiny, "tiny\t2\t0\tofficial\tmojmap\tintermediary\n"
                + "c\tacp\tnet/minecraft/World\tnet/minecraft/class_1937\n");
        HostNameMappings table = HostNameMappings.fromTinyV2AllPairs(tiny)
                .pair("mojmap", "intermediary").orElseThrow();
        ModByteProjection.installTableForTest(table);

        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream capture = new PrintStream(sink, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            ModByteProjection.project(probeBytes(), "com/example/hook/HookTarget", "probe", null);
        } finally {
            System.setOut(original);
        }

        String out = sink.toString(StandardCharsets.UTF_8);
        assertFalse(out.contains("walk-miss owner=com/example/hook/"),
                "模组自有 owner 不该产生 walk-miss：它不在任何投影表里，本来就不该投影。" + out);
        assertTrue(out.lines().noneMatch(line -> line.startsWith("mod-mappings.walk-miss")),
                "这段投影不该有任何 walk-miss 行（装表自证行不在此列）：" + out);
    }

    /** 一个类：静态方法 {@code run()} 里调用模组自有的 {@code Helper.help()} 与 {@code World} 的字段。 */
    private static byte[] probeBytes() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "com/example/hook/HookTarget", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        method.visitMethodInsn(Opcodes.INVOKESTATIC, "com/example/hook/Helper", "help", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
