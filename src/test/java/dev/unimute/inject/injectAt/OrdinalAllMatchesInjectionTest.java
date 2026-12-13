package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 「同一方法里三处完全相同的调用」：{@code @At} 不写 {@code ordinal} 时必须<b>三处全插</b>，
 * 写了 {@code ordinal=1} 时只插<b>一处</b>。
 *
 * <p>为什么要一条实证：`ordinal` 的缺省值是 <b>-1 = 全部命中</b>（上游 `At` 的语义），而这一档此前
 * 产不出来——我们一直替上游挑落点。所以「三处都插」从来没有人真的见过；<b>两档对照</b>才能证明
 * 「全部命中」不是「反正都插三处」的假象：{@code ordinal=1} 必须只插一处。
 */
class OrdinalAllMatchesInjectionTest {

    private static final String HOST = "probe/Host";
    private static final String MIXIN = "probe.MixinHost";
    private static final String SINK = "probe/Sink";
    private static final String HANDLER = "onCall";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    /** 宿主：{@code tick()V} 里三处完全相同的 {@code Sink.mix()} 调用。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        method.visitCode();
        for (int i = 0; i < 3; i++) {
            method.visitMethodInsn(Opcodes.INVOKESTATIC, SINK, "mix", "()V", false);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混合类：静态处理器 {@code onCall(CallbackInfo)}；{@code ordinal < 0} 表示注解里不写这一项。 */
    private static byte[] mixin(int ordinal) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(HOST));
        targets.visitEnd();
        mixin.visitEnd();

        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, HANDLER, "(" + CALLBACK + ")V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        AnnotationVisitor annotation = method.visitAnnotation(INJECT, true);
        AnnotationVisitor selectors = annotation.visitArray("method");
        selectors.visit(null, "tick()V");
        selectors.visitEnd();
        AnnotationVisitor at = annotation.visitAnnotation("at", AT);
        at.visit("value", "INVOKE");
        at.visit("target", "L" + SINK + ";mix()V");
        if (ordinal >= 0) {
            at.visit("ordinal", ordinal);
        }
        at.visitEnd();
        annotation.visitEnd();
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static InjectionEngine.Outcome apply(int ordinal) {
        return InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource("probe.MixinHost", mixin(ordinal))),
                new InjectionEngine.Targets(Map.of(HOST, host()), Map.of()));
    }

    /** 产物里「插进去的 handler 调用」出现几次。 */
    private static int handlerCalls(byte[] bytes) {
        int[] found = {0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String called, String desc, boolean itf) {
                        if (called.equals(HANDLER)) {
                            found[0]++;
                        }
                    }
                };
            }
        }, 0);
        return found[0];
    }

    @Test
    void withoutOrdinalEveryMatchingCallSiteGetsTheInjection() {
        InjectionEngine.Outcome outcome = apply(-1);
        String ledger = outcome.ledger().toString();

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), "必须落地；台账：" + ledger);
        byte[] out = outcome.transformedClasses().get(HOST);
        assertEquals(3, handlerCalls(out), "三处相同调用都要插（缺省 ordinal=-1 = 全部命中）；台账：" + ledger);
        assertTrue(ledger.contains("#0") && ledger.contains("#1") && ledger.contains("#2"),
                "台账要写出选了哪几处，玩家才追得到；台账：" + ledger);
    }

    @Test
    void anExplicitOrdinalInjectsExactlyOneSite() {
        InjectionEngine.Outcome outcome = apply(1);
        String ledger = outcome.ledger().toString();

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), "必须落地；台账：" + ledger);
        byte[] out = outcome.transformedClasses().get(HOST);
        assertEquals(1, handlerCalls(out),
                "显式 ordinal=1 只取第二条——这一档要证明「全部命中」不是「反正都插三处」的假象；台账：" + ledger);
    }
}
