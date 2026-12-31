package dev.unimute.inject.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 出口栈形状里 {@code athrow} 的那一档：JVMS §6.5 里 athrow 的栈是 {@code objectref, ... →}——
 * 栈顶必须是异常引用，<b>下面的值随控制转移一并丢弃</b>，JVM 不要求栈上恰好只有它。
 *
 * <p>javac 对 {@code synchronized} 块里 {@code throw} 的产出就是铁证：监视器引用合法地留在栈上，
 * {@code athrow} 出口处栈上有 2 个值。把这一档按「恰好 1」判，会把 Botania 入口点方法这样的真字节码
 * 拒掉（CI 上的 {@code CAPABILITY_GAP/SHIM_MEMBER_UNIMPLEMENTED 栈不平}）。两条反例同时钉住：
 * {@code return} 一族仍然不许放宽（删一条 {@code POP} 的反例由 {@code ByteVerifierTest} 顶着），
 * athrow 消费的那一个值也不许凭空消失。
 */
class AthrowExitStackShapeTest {

    /** 被校验的类。 */
    private static final String PROBE = "com/example/ThrowProbe";

    /** javac 会产出的异常类型：真站在 Throwable 之下。 */
    private static final String EXC = "java/lang/RuntimeException";

    @Test
    void synchronizedThrowShapePassesAllFourChecks() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(PROBE, throwWithLeftoverOnStack());

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertFalse(verdict.failed(), "athrow 之下留着的值是 JVM 合法形态，不许被拒：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.PASS, verdict.step(VerifyCheck.FRAMES).result(),
                "出口栈形状这一项要放行「异常引用 + 任意额外值」：" + verdict.step(VerifyCheck.FRAMES).detail());
        assertEquals(4, verdict.steps().size(), "四类检查每次都要跑满");
        for (VerifyStep step : verdict.steps()) {
            assertEquals(VerifyStep.Result.PASS, step.result(),
                    "这一项不该报出来：" + step.describe() + " " + step.detail());
        }
    }

    @Test
    void athrowWithoutAnyOperandIsStillRefused() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(PROBE, bareAthrow());

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertTrue(verdict.failed(), "athrow 消费的那一个异常引用不许凭空消失：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.FAIL, verdict.step(VerifyCheck.FRAMES).result(),
                "空栈上 athrow 仍然是栈不平：" + verdict.step(VerifyCheck.FRAMES).detail());
    }

    // ------------------------------------------------------------------ 夹具

    /**
     * javac 在 {@code synchronized} 块里 {@code throw} 的出口形态：监视器引用留在栈上（这里用一条
     * {@code ICONST_1} 代表那个额外值），异常引用压在其上——athrow 出口处栈上 2 个值，JVM 全都接受。
     */
    private static byte[] throwWithLeftoverOnStack() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitInsn(Opcodes.ICONST_1);
        touch.visitTypeInsn(Opcodes.NEW, EXC);
        touch.visitInsn(Opcodes.DUP);
        touch.visitMethodInsn(Opcodes.INVOKESPECIAL, EXC, "<init>", "()V", false);
        touch.visitInsn(Opcodes.ATHROW);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 栈上一个值都没有就 {@code athrow}：异常引用凭空消失，这一档必须照旧拒绝。 */
    private static byte[] bareAthrow() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitInsn(Opcodes.ATHROW);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
