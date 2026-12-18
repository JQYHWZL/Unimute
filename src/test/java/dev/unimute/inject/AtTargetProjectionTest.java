package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code @At(target = "L…;name(desc)")} 必须翻进宿主命名空间，否则「注入点一处都没匹配」。
 *
 * <p>真机形态（`fabric-screen-api-v1`）：`beforeScreenTick` 的
 * {@code @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;tick()V")} 落 0/1 被拒，
 * 而配对的 `afterScreenTick`（TAIL）照常落 → 后者读前者才写的 `tickingScreen`（null）→ 模组自己的
 * `ScreenEvents.afterTick` 抛 `NullPointerException: Screen cannot be null`。
 *
 * <p>两条用例，唯一变量是「翻译器给不给」：给 → 落点找到、注入成立；不给（IDENTITY）→ 仍按一处都没匹配拒。
 * 这样这条判据两侧都被执行过，不是单向偏置。
 */
class AtTargetProjectionTest {

    private static final String HOST = "bench/AtHost";
    private static final String MIXIN = "bench/AtMixin";

    @Test
    void aTranslatedAtTargetFindsItsInstruction() {
        InjectionEngine.Outcome outcome = apply(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return requestedInternalName.equals("bench/Old")
                        ? new Outcome.Translated("bench/New")
                        : new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<String> translateMemberName(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                return name.equals("poke") ? Optional.of("jab") : Optional.empty();
            }
        });

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .anyMatch(entry -> entry.targetClass().equals(HOST.replace('/', '.'))),
                "翻译之后的 at.target 应当命中宿主里的那条指令，实际台账 " + describe(outcome));
        assertNotNull(outcome.transformedClasses().get(HOST), "宿主字节要被改写");
    }

    @Test
    void anUntranslatedAtTargetStillMisses() {
        assertEqualsRefused(apply(TargetNameTranslation.IDENTITY));
    }

    private static void assertEqualsRefused(InjectionEngine.Outcome outcome) {
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "不翻译时那条指令匹配不到，注入不成立（真机就是这一档被拒）");
        assertTrue(describe(outcome).contains("AT_TARGET_ABSENT_IN_METHOD"),
                "拒绝要带「注入点在这个方法里不存在」那一档（能力缺口记 SKIPPED，事实不变），实际 " + describe(outcome));
    }

    private static String describe(InjectionEngine.Outcome outcome) {
        StringBuilder text = new StringBuilder();
        outcome.ledger().forEach(entry -> text.append(entry.status()).append(':').append(entry.code()).append(' '));
        return text.toString();
    }

    private static InjectionEngine.Outcome apply(TargetNameTranslation translation) {
        return InjectionEngine.apply(List.of(new InjectionEngine.MixinSource(MIXIN.replace('/', '.'), mixin(), 0)),
                new InjectionEngine.Targets(Map.of(HOST, host()), Map.of(), null)
                        .withTranslation(translation)
                        .withTypeAssignability(TypeAssignability.NONE));
    }

    /** 宿主：{@code tick()} 里调用 {@code bench/New.jab()}（宿主命名空间里真正存在的那条指令）。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()V", null, null);
        tick.visitCode();
        tick.visitMethodInsn(Opcodes.INVOKESTATIC, "bench/New", "jab", "()V", false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入类：{@code @Inject(method = "tick()V", at = @At(value = "INVOKE", target = "Lbench/Old;poke()V"))}。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        AnnotationVisitor mixinAnnotation = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor value = mixinAnnotation.visitArray("value");
        value.visit(null, Type.getObjectType(HOST));
        value.visitEnd();
        mixinAnnotation.visitEnd();

        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "onTick",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writeInject(handler);

        MethodVisitor empty = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        empty.visitCode();
        empty.visitVarInsn(Opcodes.ALOAD, 0);
        empty.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        empty.visitInsn(Opcodes.RETURN);
        empty.visitMaxs(0, 0);
        empty.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeInject(MethodVisitor method) {
        AnnotationVisitor inject = method.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, "tick()V");
        methods.visitEnd();
        AnnotationVisitor at = inject.visitArray("at");
        AnnotationVisitor point = at.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        point.visit("value", "INVOKE");
        point.visit("target", "Lbench/Old;poke()V");
        point.visitEnd();
        at.visitEnd();
        inject.visitEnd();
    }
}
