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
 * {@code defineClass} 之前那道边界要拦「引用指令族与目标成员归属不一致」——**对类自身的引用**这一档。
 *
 * <p>为什么不等 JVM：接口成员用 {@code Methodref} 引用，JVM 在第一次执行那条指令时抛
 * {@code IncompatibleClassChangeError: Method … must be InterfaceMethodref constant}，那时栈上只剩游戏主线程，
 * 看不出是谁写的这条引用。真实事故：`OxidizableMixin` 往接口 `class_5955` 合处理器，合入时把
 * `ownerIsInterface` 写死成 false，`method_34740` 一跑就 ICCE。
 *
 * <p>边界明写：只判 {@code owner == 本类}。别的 owner 是类还是接口，本层没有类表可查——判不出来就不判，
 * 编一个答案会把正常类全拒掉。
 */
class WrittenCallFamilyAtDefineTest {

    private static final String IFACE = "bench/FamilyInterface";

    @Test
    void aStaticSelfCallWithoutInterfaceMethodrefIsRefused() {
        byte[] broken = selfCallingInterface(false);

        WrittenBytecodeVerification.WrittenBytecodeInvalid refused = assertThrows(
                WrittenBytecodeVerification.WrittenBytecodeInvalid.class,
                () -> WrittenBytecodeVerification.requireValid("bench.FamilyInterface", broken),
                "接口成员用类引用必须在这里被拒，不许交给 JVM 抛 ICCE");
        assertEquals(Refusals.WRITTEN_BYTECODE_INVALID, refused.code(), "带的是写坏字节那一枚码");
        assertTrue(refused.detail().contains("InterfaceMethodref"),
                "证据要说清该用哪一族，实际 " + refused.detail());
        assertTrue(refused.detail().contains("createOxidationLevelIncreasesMap"),
                "证据要点名那条被写错族的调用，实际 " + refused.detail());
    }

    @Test
    void theSameSelfCallWithInterfaceMethodrefPasses() {
        // 「没抛」本身就是判据，但必须**显式断言**它：只调一次的话，这条用例在没接线、被跳过、
        // 或判据把两边都放行时同样绿——而它是上面那条拒绝用例的唯一对照。
        assertDoesNotThrow(
                () -> WrittenBytecodeVerification.requireValid("bench.FamilyInterface", selfCallingInterface(true)),
                "接口成员用 InterfaceMethodref 引用是合法形态（唯一变量），不许拒绝");
    }

    /**
     * 接口 + 一个 {@code private static} 方法 + 一条静态自调用。
     *
     * @param interfaceRef 唯一变量：自调用写成 {@code InterfaceMethodref} 还是 {@code Methodref}
     */
    private static byte[] selfCallingInterface(boolean interfaceRef) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, IFACE, null,
                "java/lang/Object", null);
        writeMethod(writer, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "createOxidationLevelIncreasesMap",
                "()V", visitor -> visitor.visitInsn(Opcodes.RETURN));
        writeMethod(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "method_34740", "()V", visitor -> {
            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, IFACE, "createOxidationLevelIncreasesMap", "()V",
                    interfaceRef);
            visitor.visitInsn(Opcodes.RETURN);
        });
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeMethod(ClassWriter writer, int access, String name, String descriptor,
            java.util.function.Consumer<MethodVisitor> body) {
        MethodVisitor visitor = writer.visitMethod(access, name, descriptor, null, null);
        visitor.visitCode();
        body.accept(visitor);
        visitor.visitMaxs(0, 0);
        visitor.visitEnd();
    }
}
