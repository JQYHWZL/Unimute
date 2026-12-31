package dev.unimute.inject.extras;

import java.util.function.Consumer;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 反例用例用的最小处理器体：{@code static int handler(int v) { return v; }}。
 *
 * <p>反例关心的是「哪一枚拒绝码、指向哪条声明」，处理器的语义无关；给一个能过校验器的最短方法体，
 * 让失败点唯一地落在被测判据上。
 */
final class ExtrasValueInjectorsTestSupport {

    private ExtrasValueInjectorsTestSupport() {
    }

    static Consumer<MethodVisitor> identityInt() {
        return body -> {
            body.visitVarInsn(Opcodes.ILOAD, 0);
            body.visitInsn(Opcodes.IRETURN);
        };
    }

    /** {@code static long handler(long v) { return v; }}：同名重载反例的第二个候选。 */
    static Consumer<MethodVisitor> identityLong() {
        return body -> {
            body.visitVarInsn(Opcodes.LLOAD, 0);
            body.visitInsn(Opcodes.LRETURN);
        };
    }
}
