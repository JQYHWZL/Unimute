package dev.unimute.inject.patch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code alreadyCarries} 是「跳过 = 已落」这条放行的唯一凭据：它说「已在」，补丁就不再落字节。
 * 只比「名字 + 描述符」时，{@code static} 与访问位上的差别在判据里根本不存在，于是
 * 「一边 static、一边实例方法」或「public 对 private」也会被判成已落——模组在运行期撞
 * {@link IncompatibleClassChangeError} / {@link IllegalAccessError}，而日志上印着
 * {@code patch-already-present}。这三条用例把两个反向形态钉死，再留一条正向对照。
 */
class ClassPatchAppenderAlreadyCarriesTest {

    private static final String TARGET = "net/minecraft/Probe";
    private static final String DONOR = "dev/unimute/patch/donor/ProbeDonor";
    private static final List<ClassPatchAppender.Member> MEMBERS =
            List.of(new ClassPatchAppender.Member("m", "(I)V", ClassPatchAppender.Mode.REPLACE));

    @Test
    void anIdenticalMethodIsAlreadyCarried() {
        assertTrue(
                ClassPatchAppender.alreadyCarries(
                        withMethod(TARGET, Opcodes.ACC_PUBLIC),
                        withMethod(DONOR, Opcodes.ACC_PUBLIC),
                        DONOR, TARGET, MEMBERS),
                "名字、描述符、访问位与指令都一样，才允许判「已落」");
    }

    @Test
    void aStaticMismatchIsNotAlreadyCarried() {
        assertFalse(
                ClassPatchAppender.alreadyCarries(
                        withMethod(TARGET, Opcodes.ACC_PUBLIC),
                        withMethod(DONOR, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC),
                        DONOR, TARGET, MEMBERS),
                "一边 static、一边实例方法不是同一个成员：判成已落会让补丁被跳过，"
                        + "模组运行期撞 IncompatibleClassChangeError");
    }

    @Test
    void anAccessMismatchIsNotAlreadyCarried() {
        assertFalse(
                ClassPatchAppender.alreadyCarries(
                        withMethod(TARGET, Opcodes.ACC_PRIVATE),
                        withMethod(DONOR, Opcodes.ACC_PUBLIC),
                        DONOR, TARGET, MEMBERS),
                "可见性不同不是同一个形态：private 对 public 放行等于让模组撞 IllegalAccessError");
    }

    /** 造一个只有 {@code (I)V} 一个方法、体内只有 {@code RETURN} 的类。 */
    private static byte[] withMethod(String internalName, int access) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(access, "m", "(I)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 2);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
