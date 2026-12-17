package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 写**实例** final 字段与写 static final 是同一条规则的两个实例（JVMS §6.5）：只允许在该字段声明类的
 * 初始化方法里跑（static final → {@code <clinit>}，实例 final → {@code <init>}）。
 *
 * <p>真机形态（`s-fabric` 首帧）：`ResourcePackManagerMixin@construct`（{@code @Inject} 到
 * `class_3283#<init>` 的处理器）要写 `@Shadow @Final @Mutable field_14227`，而 `class_3283.field_14227`
 * 是 {@code private final Set}——此前只摘 {@code static} 那一侧的 final，于是合入后的处理器去写实例 final，
 * 一执行就是 {@code IllegalAccessError: Update to non-static final field … from a different method}。
 *
 * <p>两条用例，唯一变量是「混入类有没有标 {@code @Mutable}」。
 */
class MixinFinalInstanceFieldWriteTest {

    private static final String HOST = "bench/FinHost";
    private static final String MIXIN = "bench/FinMixin";
    private static final String FIELD = "field";
    private static final String HANDLER = "assign()V";

    @Test
    void aMutableShadowedInstanceFinalFieldLosesFinalAndTheMergeLands() {
        List<String> notes = new java.util.ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(true, notes), "标了 @Mutable 的实例 final 字段：摘掉 final 之后应当合入");

        assertTrue((fieldAccess(applied.hostBytes()) & Opcodes.ACC_FINAL) == 0,
                "@Shadow @Mutable 的实例 final 要在宿主字段上摘掉 ACC_FINAL");
        assertTrue(notes.stream().anyMatch(note -> note.contains("kind=非 static final")),
                "摘 final 这件事要进台账，实际 " + notes);
    }

    @Test
    void aNonMutableShadowedInstanceFinalFieldIsRefusedWithItsOwnCode() {
        MixinMerge.Result result = merge(false, new java.util.ArrayList<>());

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "没标 @Mutable 时不许替模组摘掉原版字段的 final");
        assertEquals(TransformRejectionCode.MERGE_FINAL_FIELD_WRITE, refused.code());
        assertTrue(refused.reason().contains("非 static final"),
                "理由要写清是实例 final，实际 " + refused.reason());
        assertTrue(refused.reason().contains("非 static final 只认 <init>"),
                "理由要给出 JVMS 的那条分叉（实例 final 只认 <init>），实际 " + refused.reason());
        assertTrue(refused.reason().contains(HANDLER.substring(0, HANDLER.indexOf('('))),
                "理由要点名写入者（哪个处理器在写），实际 " + refused.reason());
    }

    private static MixinMerge.Result merge(boolean mutable, List<String> notes) {
        byte[] host = host();
        byte[] mixin = mixin(mutable);
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(MIXIN, mixin);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), Map.of(), Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                notes::add);
    }

    /** 宿主：实例 final 字段 + 一个给它赋值的构造器。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, FIELD, "Ljava/util/Set;", null, null)
                .visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, "java/util/LinkedHashSet");
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/LinkedHashSet", "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, HOST, FIELD, "Ljava/util/Set;");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入类：{@code @Shadow @Final}（可选 {@code @Mutable}）字段 + 写它的处理器。 */
    private static byte[] mixin(boolean mutable) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, FIELD, "Ljava/util/Set;", null, null);
        field.visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", false).visitEnd();
        field.visitAnnotation("Lorg/spongepowered/asm/mixin/Final;", false).visitEnd();
        if (mutable) {
            field.visitAnnotation("Lorg/spongepowered/asm/mixin/Mutable;", false).visitEnd();
        }
        field.visitEnd();
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC, "assign", "()V", null, null);
        handler.visitCode();
        handler.visitVarInsn(Opcodes.ALOAD, 0);
        handler.visitTypeInsn(Opcodes.NEW, "java/util/LinkedHashSet");
        handler.visitInsn(Opcodes.DUP);
        handler.visitVarInsn(Opcodes.ALOAD, 0);
        handler.visitFieldInsn(Opcodes.GETFIELD, MIXIN, FIELD, "Ljava/util/Set;");
        handler.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/LinkedHashSet", "<init>",
                "(Ljava/util/Collection;)V", false);
        handler.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, FIELD, "Ljava/util/Set;");
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int fieldAccess(byte[] bytes) {
        int[] access = {-1};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int flags, String name, String descriptor, String signature,
                    Object value) {
                if (name.equals(FIELD)) {
                    access[0] = flags;
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return access[0];
    }
}
