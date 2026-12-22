package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Access Widener 的描述符与真实字节对不上时，退回按名字落地**且必须留一行**。
 *
 * <p>为什么这一档要单独钉住：漂移兜底写在共用的 {@code WideningPlan} 里，AW 与 AT 一样会吃到它。
 * 但 AW 那一侧的监听者此前只有 {@code started/matched/skipped}——没有这一行，
 * 一条描述符对不上的声明会**多放宽一个同名成员而没人知道**（改为兜底之前它是一条也不生效）。
 * 「放宽面变大」本身可以接受，不可接受的是它不出现在任何一行证据里。
 *
 * <p>两种结局都要钉：名字在 → 落地并出 {@code access-widener descriptor-drift}；名字也不在 → 不动字节。
 */
class AccessWidenerDescriptorDriftTest {

    private static final String OWNER = "probe/WidenerProbe";

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void aStaleDescriptorFallsBackToNameAndSaysSo() {
        AccessWidenerEngine.install(List.of(widener(declaration(OWNER + "#m(II)V"))));

        byte[] before = probeClass();
        String printed = captureOut(() -> AccessWidenerEngine.apply(OWNER, before));
        byte[] after = AccessWidenerEngine.apply(OWNER, before);

        assertNotSame(before, after, "按名字回退之后必须真的改了字节，而不是只记一行");
        assertEquals(Opcodes.ACC_PUBLIC, accessOf(after).get("method:m") & Opcodes.ACC_PUBLIC,
                "描述符抄错也要按名字放宽——否则这条声明静默失效：" + accessOf(after));
        assertTrue(printed.contains("access-widener descriptor-drift"),
                "退回按名字这件事必须有一行证据，否则放宽面变大了没人知道：" + printed);
        assertTrue(printed.contains("probe.accesswidener#0") && printed.contains("m(II)V"),
                "行里要指得出是哪一条声明（来源 + 原文）：" + printed);
    }

    @Test
    void aNameThatDoesNotExistLeavesTheBytesAlone() {
        AccessWidenerEngine.install(List.of(widener(declaration(OWNER + "#absent()V"))));

        byte[] before = probeClass();
        String printed = captureOut(() -> AccessWidenerEngine.apply(OWNER, before));

        assertFalse(printed.contains("descriptor-drift"),
                "名字也不在时不是漂移，不该报这一行：" + printed);
    }

    // ---- 夹具 ----

    private static String captureOut(Runnable action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static UmIr.AccessWidener widener(UmIr.AccessWidenerDeclaration declaration) {
        return new UmIr.AccessWidener("META-INF/probe.accesswidener", List.of(declaration));
    }

    private static UmIr.AccessWidenerDeclaration declaration(String target) {
        return new UmIr.AccessWidenerDeclaration(
                UmIr.AccessModifier.ACCESSIBLE, UmIr.AccessTargetKind.METHOD, target, false);
    }

    /** 最小类：一个私有方法 {@code m()}（声明里写的却是 {@code m(II)V}）。 */
    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PRIVATE, "m", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Map<String, Integer> accessOf(byte[] bytes) {
        Map<String, Integer> access = new java.util.TreeMap<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int flags, String name, String descriptor, String signature, String[] exceptions) {
                access.put("method:" + name, flags);
                return null;
            }
        }, 0);
        return access;
    }
}
