package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 子程序（{@code jsr}/{@code ret}）的版本边界：JVMS 4.9.1 里它们自版本 **51** 起才被禁止。
 *
 * <p>此前带帧的数据流校验从 v50 就开始生效，见到 {@code jsr} 直接判「不支持」——而 v50 就是 Java 6，
 * 同一份字节 HotSpot 照常定义执行。这条用例钉住两件事：v50 的子程序字节放行，v51 的照样拒。
 */
class SubroutineVersionGateTest {

    @Test
    void v50ClassWithJsrIsAccepted() {
        byte[] bytes = subroutineClass(Opcodes.V1_6);

        assertDoesNotThrow(() -> WrittenBytecodeVerification.requireValid("gen/Subroutine", bytes),
                "v50 的 jsr/ret 是合法字节（JVMS 4.9.1 自版本 51 起才禁），不许被数据流校验拒掉");
    }

    @Test
    void v51ClassWithJsrIsStillRejected() {
        byte[] bytes = subroutineClass(Opcodes.V1_7);

        assertThrows(WrittenBytecodeVerification.WrittenBytecodeInvalid.class,
                () -> WrittenBytecodeVerification.requireValid("gen/Subroutine", bytes),
                "v51 起 jsr 非法，这一档必须仍然拒");
    }

    /** 一个 {@code static void run()}：{@code jsr sub; return; sub: astore 0; ret 0}。 */
    private static byte[] subroutineClass(int version) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(version, Opcodes.ACC_PUBLIC, "gen/Subroutine", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        Label sub = new Label();
        method.visitJumpInsn(Opcodes.JSR, sub);
        method.visitInsn(Opcodes.RETURN);
        method.visitLabel(sub);
        method.visitVarInsn(Opcodes.ASTORE, 0);
        method.visitVarInsn(Opcodes.RET, 0);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
