package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 处理器要写宿主的 {@code static final} 字段 ⇒ 带码拒绝，不许硬写。
 *
 * <p>JVMS §6.5 只允许在**该字段声明类自己的 {@code <clinit>}** 里写 {@code static final}；我们的处理器是普通方法，
 * 搬进去之后一执行就是 {@code IllegalAccessError: Update to static final field … attempted from a different method}。
 * 真实事故（2026-12-16，`fabric-api` 单件）：
 * {@code TheEndBiomeSourceMixin.modifyCodec} 在 {@code <clinit>} 的 {@code TAIL} 上写 vanilla 的
 * {@code static final} {@code field_24730}（{@code TheEndBiomeSource.CODEC}），合入后 <clinit> 一跑就 ICCE。
 *
 * <p>判据卡在**码**上，不卡在「合入失败」上：拒绝必须说清这一档是「我们把那条写搬到了普通方法里」，
 * 而不是笼统的合入错误；也**不许**用去掉 {@code ACC_FINAL} 的方式绕过——那会改原版字段的反射语义。
 */
class MixinFinalFieldWriteTest {

    private static final String HOST = "bench/FinalHost";
    private static final String MIXIN = "bench/FinalMixin";
    private static final String HANDLER = "modifyCodec()V";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String MUTABLE = "Lorg/spongepowered/asm/mixin/Mutable;";

    @Test
    void aShadowWriteWithMutableIsHonouredByDroppingTheHostFieldFinal() {
        List<String> ledger = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(true, true, ledger),
                "上游语义：@Shadow @Mutable 就是「允许写」，做法是摘掉宿主那条字段的 ACC_FINAL");
        assertTrue(hostFieldIsFinal(applied.hostBytes()), "夹具里那条字段必须还在（是摘 final，不是删字段）");
        assertEquals(0, finalBitOf(applied.hostBytes()), "宿主字段的 ACC_FINAL 必须被摘掉，实际 flags=0x"
                + Integer.toHexString(finalBitOf(applied.hostBytes()) + 8));
        assertTrue(ledger.stream().anyMatch(line -> line.startsWith("HOST_FIELD_FINAL_DROPPED")
                        && line.contains(HOST) && line.contains("CODEC") && line.contains(MIXIN)
                        && line.contains("@Mutable")),
                "摘 final 是我们做的选择，必须带码落台账（类/字段/哪个混入请求/依据），实际 " + ledger);
    }

    @Test
    void aShadowWriteWithoutMutableIsRefused() {
        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, merge(true, false));

        assertEquals(TransformRejectionCode.MERGE_FINAL_FIELD_WRITE, refused.code(),
                "必须是这一枚码：写宿主的 static final 是「我们把写搬到了普通方法里」，实际 " + refused.reason());
        assertTrue(refused.reason().contains("static final"), "理由要说清是 static final 这个约束，实际 " + refused.reason());
        assertTrue(refused.reason().contains(HOST), "理由要点名宿主类，实际 " + refused.reason());
    }

    /**
     * 扰动：同一夹具，混入类自己声明一个**非 final** 的字段并写它 ⇒ 合入正常。
     *
     * <p>这条证明上面的拒绝不是因为「处理器写了字段」，而是因为「写的是宿主的 static final」。
     */
    @Test
    void aHandlerWritingItsOwnNonFinalFieldIsMerged() {
        assertInstanceOf(MixinMerge.Applied.class, merge(false, false), "写自己的非 final 字段不许被拒");
    }

    /**
     * @param hostFieldFinal 宿主那个字段是不是 static final（true = 真实事故形态）
     * @param mutable       混入类有没有给 {@code @Shadow} 加 {@code @Mutable}（唯一决定结局的那一位）
     */
    private static MixinMerge.Result merge(boolean hostFieldFinal, boolean mutable) {
        return merge(hostFieldFinal, mutable, new ArrayList<>());
    }

    private static MixinMerge.Result merge(boolean hostFieldFinal, boolean mutable, List<String> ledger) {
        return MixinMerge.mergeHandlers(host(hostFieldFinal), HOST, mixin(hostFieldFinal, mutable), List.of(HANDLER),
                Map.<String, byte[]>of(), Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(),
                ledger::add);
    }

    private static byte[] host(boolean fieldFinal) {
        int access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | (fieldFinal ? Opcodes.ACC_FINAL : 0);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(access, "CODEC", "Ljava/lang/Object;", null, null).visitEnd();
        writeMethod(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "target", "()V",
                visitor -> visitor.visitInsn(Opcodes.RETURN));
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 混入：{@code @Shadow} 宿主的 CODEC 并写它（真实事故就是 {@code @Shadow @Mutable} 这个形态）。
     *
     * @param hostFieldFinal 宿主字段是 final 时这条混入按 {@code @Shadow} 引用它；否则自己声明一个普通静态字段
     * @param mutable        有没有 {@code @Mutable}
     */
    private static byte[] mixin(boolean hostFieldFinal, boolean mutable) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        if (!hostFieldFinal) {
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "CODEC", "Ljava/lang/Object;", null, null)
                    .visitEnd();
        } else {
            org.objectweb.asm.FieldVisitor shadow =
                    writer.visitField(Opcodes.ACC_STATIC, "CODEC", "Ljava/lang/Object;", null, null);
            shadow.visitAnnotation(SHADOW, true).visitEnd();
            if (mutable) {
                shadow.visitAnnotation(MUTABLE, true).visitEnd();
            }
            shadow.visitEnd();
        }
        writeMethod(writer, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "modifyCodec", "()V", visitor -> {
            visitor.visitInsn(Opcodes.ACONST_NULL);
            visitor.visitFieldInsn(Opcodes.PUTSTATIC, MIXIN, "CODEC", "Ljava/lang/Object;");
            visitor.visitInsn(Opcodes.RETURN);
        });
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int hostFieldFlags(byte[] bytes) {
        int[] flags = {-1};
        new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(
                    int access, String name, String descriptor, String signature, Object value) {
                if ("CODEC".equals(name)) {
                    flags[0] = access;
                }
                return null;
            }
        }, org.objectweb.asm.ClassReader.SKIP_CODE);
        return flags[0];
    }

    private static boolean hostFieldIsFinal(byte[] bytes) {
        return hostFieldFlags(bytes) >= 0;
    }

    private static int finalBitOf(byte[] bytes) {
        return hostFieldFlags(bytes) & Opcodes.ACC_FINAL;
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
