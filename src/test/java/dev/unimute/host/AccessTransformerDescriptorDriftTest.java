package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 描述符与真实字节对不上时，规则**不许静默消失**——退回按名字匹配，并把这件事记成缺口。
 *
 * <p>为什么非有这一档：描述符是我们从上游 AT 抄下来的，抄的是哪一版决定了它对不对。真实语料里
 * {@code upstream-only-47.4.28.cfg} 有 25 条描述符与 1.20.1 的字节不同（成员名在、签名变了）。
 * 精确匹配上线之后，这 25 条本来会一条都不落地——那是「功能静默消失」，比按名字命中多个更贵：
 * 前者要到模组 {@code IllegalAccessError} 那天才看得见，而报错指向模组。
 *
 * <p>判据三条，缺一条就会把两种失败混成一件：
 *
 * <ol>
 *   <li>描述符对不上、同名成员在 → 按名字落地（改前：这条规则白来），并记一条缺口；</li>
 *   <li>描述符对得上 → 精确命中，**不**报漂移（否则正常形态天天报警）；</li>
 *   <li>名字也不在（目标确实不存在）→ 走 {@code unmatched}，不按漂移处理。</li>
 * </ol>
 */
class AccessTransformerDescriptorDriftTest {

    private static final String TARGET = "net/minecraft/class_990041";

    @BeforeEach
    @AfterEach
    void clear() {
        HostBridge.reset();
    }

    @Test
    void aStaleDescriptorFallsBackToNameMatchingAndRecordsAGap() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("m", "(J)V", true, "public", "",
                        "public net.minecraft.class_1041 m_(J)V"))));

        byte[] transformed = at.apply(TARGET, classWithOneMethod());

        assertEquals(Opcodes.ACC_PUBLIC, visibilityOf(transformed, "m", "()V"),
                "描述符抄错了也要按名字落地——否则这条放宽静默消失，模组运行期才撞 IllegalAccessError");
        List<HostBridge.FacadeGap> gaps = HostBridge.gaps();
        assertEquals(1, gaps.size(), "退回应记一条缺口，不许静默：" + gaps);
        assertEquals(CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(), gaps.get(0).code(),
                "归「我们没判完」那一档：" + gaps);
        assertTrue(gaps.get(0).detail().contains("m()V"),
                "缺口行要写清按名字命中了谁，读的人才知道该把描述符改成什么：" + gaps.get(0).detail());
    }

    @Test
    void aMatchingDescriptorIsNotReportedAsDrift() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("m", "()V", true, "public", "",
                        "public net.minecraft.class_1041 m_()V"))));

        byte[] transformed = at.apply(TARGET, classWithOneMethod());

        assertEquals(Opcodes.ACC_PUBLIC, visibilityOf(transformed, "m", "()V"), "精确命中照样落地");
        assertEquals(List.of(), HostBridge.gaps(), "精确命中不是漂移，报了就成噪声");
    }

    @Test
    void anAbsentMemberIsNotTreatedAsDrift() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("absent", "()V", true, "public", "",
                        "public net.minecraft.class_1041 absent_()V"))));

        byte[] transformed = at.apply(TARGET, classWithOneMethod());

        assertEquals(Opcodes.ACC_PRIVATE, visibilityOf(transformed, "m", "()V"),
                "名字也不存在时一个字节都不许动（不是「退回按名字」能救的形态）");
        assertEquals(List.of(), HostBridge.gaps(), "这一形态走 unmatched，不在这条用例的判据里");
    }

    // ---------------------------------------------------------------- fixtures

    private static int visibilityOf(byte[] bytes, String name, String descriptor) {
        int[] found = {-1};
        new ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int flags, String found0, String desc, String signature,
                    String[] exceptions) {
                if (found0.equals(name) && desc.equals(descriptor)) {
                    found[0] = flags;
                }
                return null;
            }
        }, 0);
        if (found[0] < 0) {
            return -1;
        }
        return found[0] & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE);
    }

    private static byte[] classWithOneMethod() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET, null, "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PRIVATE, "m", "()V", null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
