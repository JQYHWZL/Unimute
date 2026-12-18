package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code method = "<init>"} 的展开：**只认目标类自己声明的构造器**（构造器不继承，JVMS §2.9/§8.2）。
 *
 * <p>真机形态（`t-fabric`，12 条）：`TheEndBiomeSourceMixin` 写的是裸 `<init>`，而目标类 `class_2169`
 * 只有 `<init>(class_6880 ×5)`；我们展开时用的是「可见成员」（含父类链），于是产出了父类的 `<init>()V`，
 * 随后又按「类自己没有声明 `<init>()V`」拒掉——**自己造出来的描述符再自己拒**。
 *
 * <p>两条用例，唯一变量是「目标类自己有没有构造器」：
 * <ol>
 *   <li>目标类只有 {@code (I)V}、父类有 {@code ()V} → 展开后只落 {@code (I)V}（父类那个不许出现）；</li>
 *   <li>目标类一个构造器都没有 → 仍带码拒绝（不许把「展开不到」变成「静默放过」）。</li>
 * </ol>
 */
class InitSelectorExpansionTest {

    private static final String SUPER = "bench/InitSuper";
    private static final String HOST = "bench/InitHost";
    private static final String EMPTY_HOST = "bench/EmptyInitHost";
    private static final String MIXIN = "bench/InitMixin";

    @Test
    void aBareInitSelectorExpandsToTheClassesOwnConstructorsOnly() {
        InjectionEngine.Outcome outcome = apply(HOST);

        List<String> subjects = outcome.ledger().stream()
                .filter(entry -> entry.status() == InjectionEngine.Status.APPLIED)
                .map(InjectionEngine.LedgerEntry::targetMember)
                .toList();
        assertTrue(subjects.stream().anyMatch(member -> member.equals("<init>(I)V")),
                "目标类自己的构造器要落，实际台账 " + describe(outcome));
        assertFalse(subjects.stream().anyMatch(member -> member.equals("<init>()V")),
                "父类的 <init>()V 不许被展开进来（构造器不继承），实际台账 " + describe(outcome));
    }

    @Test
    void aClassWithoutAnyConstructorIsStillRefusedWithItsCode() {
        InjectionEngine.Outcome outcome = apply(EMPTY_HOST);

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "目标类一个构造器都没有时不许放行，实际台账 " + describe(outcome));
        assertTrue(describe(outcome).contains("TARGET_MEMBER_UNRESOLVED")
                        || describe(outcome).contains("TARGET_METHOD_ABSENT"),
                "这一档要带码拒绝，实际 " + describe(outcome));
    }

    private static String describe(InjectionEngine.Outcome outcome) {
        StringBuilder text = new StringBuilder();
        outcome.ledger().forEach(entry -> text.append(entry.status()).append(':').append(entry.code())
                .append(':').append(entry.targetMember()).append(' '));
        return text.toString();
    }

    private static InjectionEngine.Outcome apply(String hostInternal) {
        Map<String, byte[]> hosts = Map.of(SUPER, superClass(), hostInternal, host(hostInternal));
        return InjectionEngine.apply(List.of(new InjectionEngine.MixinSource(MIXIN.replace('/', '.'), mixin(), 0)),
                new InjectionEngine.Targets(hosts, Map.of(), null)
                        .withTranslation(TargetNameTranslation.IDENTITY)
                        .withTypeAssignability(TypeAssignability.NONE));
    }

    /** 父类：只有一个 {@code ()V} 构造器——正是「不许继承过来」的那一个。 */
    private static byte[] superClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, SUPER, null, "java/lang/Object", null);
        writeConstructor(writer, "()V", false);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 目标类：{@code (I)V} 构造器；{@code EMPTY_HOST} 时一个构造器都不写。 */
    private static byte[] host(String internal) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, SUPER, null);
        if (!internal.equals(EMPTY_HOST)) {
            writeConstructor(writer, "(I)V", true);
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeConstructor(ClassWriter writer, String descriptor, boolean withArgument) {
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", descriptor, null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, SUPER, "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
    }

    /** 混入类：{@code @Mixin(目标)} + {@code @Inject(method = "<init>", at = @At("RETURN"))}。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        AnnotationVisitor mixinAnnotation = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor value = mixinAnnotation.visitArray("value");
        value.visit(null, Type.getObjectType(HOST));
        value.visit(null, Type.getObjectType(EMPTY_HOST));
        value.visitEnd();
        mixinAnnotation.visitEnd();

        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "onInit",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        AnnotationVisitor inject = handler.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, "<init>");
        methods.visitEnd();
        AnnotationVisitor at = inject.visitArray("at");
        AnnotationVisitor point = at.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        point.visit("value", "RETURN");
        point.visitEnd();
        at.visitEnd();
        inject.visitEnd();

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
}
