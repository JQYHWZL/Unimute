package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.MemberNameSyntax;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 产物里的<b>类名位</b>也要过闸门：点分写法一进 {@code defineClass} 就是
 * {@code ClassFormatError: Illegal class name "bench.Handler" in class file bench/Host}。
 *
 * <p>为什么这条不能只靠成员名判据：成员名判据只看声明位，而把处理器体搬进宿主时，它身体里的
 * {@code invokedynamic} 句柄是<b>原样抄</b>的，句柄的 owner 不在声明位上。真实读数：
 * {@code LandingTristateTest#uncomputablePayloadIsALoaderDefectNotAConflict} 的产物里因此带着
 * {@code bench.SecondMixin}，整份字节 defineClass 直接拒绝。
 *
 * <p>两条用例缺一不可：一条证明该拒的拒了（带出那个非法名本身），一条证明该放的行（数组描述符
 * 也是 {@code CONSTANT_Class}，拿「不许出现 {@code [ ;}」去判会把合法的 {@code checkcast [Ljava/lang/String;}
 * 判成非法）。
 */
class OutputClassNameSyntaxTest {

    @Test
    void aDottedOwnerSmuggledInWithAHandlerBodyIsRefusedWithTheNameInTheReason() {
        byte[] output = hostWithDottedHandleOwner();

        Optional<OutputBytecodeVerifier.Failure> failure =
                OutputBytecodeVerifier.of(Map.of()).verify(output);

        assertTrue(failure.isPresent(), "点分类名的产物必须被拒，不许交给 defineClass");
        assertEquals(TransformRejectionCode.INJECT_OUTPUT_BYTECODE_INVALID, failure.get().rejection().code(),
                "这一档是「改写后的字节码交给 JVM 之前不合格」，实际 " + failure.get().describe());
        assertTrue(failure.get().describe().contains("bench.Handler"),
                "理由里要出现那个非法类名本身，读的人才知道是谁的名字，实际 " + failure.get().describe());
        assertTrue(MemberNameSyntax.illegalClassName(output).isPresent(),
                "类名判据要能单独给出这一结论（成员名判据对同一份字节是放行的）");
        assertTrue(MemberNameSyntax.illegalMember(output).isEmpty(),
                "这条用例要证明的是类名位：同一份字节的成员名全合法");
    }

    @Test
    void anArrayTypedClassConstantIsNotAClassNameViolation() {
        byte[] output = hostWithArrayCast();

        assertTrue(MemberNameSyntax.illegalClassName(output).isEmpty(),
                "数组描述符（checkcast [Ljava/lang/String;）是合法的 CONSTANT_Class，不许判成非法名");
        assertTrue(OutputBytecodeVerifier.of(Map.of()).verify(output).isEmpty(),
                "正常产物必须放行：闸门只认「段里出现 . ; [」这一种形态");
    }

    /** 宿主的一个方法体里带一个 owner 是点分名的 {@code invokedynamic} 句柄。 */
    private static byte[] hostWithDottedHandleOwner() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "bench/Host", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        Handle bootstrap = new Handle(
                Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
                false);
        Handle body = new Handle(Opcodes.H_INVOKESTATIC, "bench.Handler", "onGate", "()V", false);
        method.visitInvokeDynamicInsn("run", "()Ljava/lang/Runnable;", bootstrap,
                Type.getType("()V"), body, Type.getType("()V"));
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 完全合法的产物：只是把一个引用 {@code checkcast} 成 {@code String[]}。 */
    private static byte[] hostWithArrayCast() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "bench/Host", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "(Ljava/lang/Object;)V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitTypeInsn(Opcodes.CHECKCAST, "[Ljava/lang/String;");
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
