package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code defineClass} 之前那道边界也要拦「名字(描述符)」：写出的成员名不是合法 JVM 名时带码拒绝。
 *
 * <p>为什么这条判据不能只挂在注入改写之后：不经注入改写直接写出的宿主类同样会撞
 * {@code ClassFormatError: Illegal method name}，而那时崩溃栈里只剩加载器，看不出是谁写的这个名字。
 * 两个出口调的是同一份判据（{@code inject/MemberNameSyntax}），这里验的是边界这一侧真的会拒绝。
 */
class WrittenMemberNameAtDefineTest {

    @Test
    void aMemberNamedWithItsDescriptorIsRefusedBeforeDefineClass() {
        byte[] broken = classFile("bench/DefineBroken",
                "onLoadBlockEntity(Lnet/minecraft/class_2586;Lnet/minecraft/class_2338;)V");

        WrittenBytecodeVerification.WrittenBytecodeInvalid refused = assertThrows(
                WrittenBytecodeVerification.WrittenBytecodeInvalid.class,
                () -> WrittenBytecodeVerification.requireValid("bench.DefineBroken", broken),
                "非法成员名必须在 defineClass 之前被拒，不许交给 JVM");
        assertEquals(Refusals.WRITTEN_BYTECODE_INVALID, refused.code(),
                "带的是「我们写坏了字节」这一枚码，实际 " + refused.code());
        assertTrue(refused.detail().contains("onLoadBlockEntity(Lnet/minecraft/class_2586;Lnet/minecraft/class_2338;)V"),
                "证据里要出现那个非法名本身，读的人才知道拼错的是什么，实际 " + refused.detail());
    }

    @Test
    void anOrdinaryClassPassesTheSameBoundary() {
        byte[] fine = classFile("bench/DefineFine", "tick");
        // 「同一条边界」的两向都要钉：这一条判放行，上面那条判拒绝；只有一个方向的判据是偏置的。
        assertDoesNotThrow(
                () -> WrittenBytecodeVerification.requireValid("bench.DefineFine", fine),
                "合法成员名的类被同一条边界判成了非法");
    }

    private static byte[] classFile(String className, String methodName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, className, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, methodName, "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
