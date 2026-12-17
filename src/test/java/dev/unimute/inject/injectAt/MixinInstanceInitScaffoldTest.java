package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * javac 给「构造器不该被调用」的混入类生成的 {@code throw new AssertionError()} 尾部：**是脚手架，不是初始化**。
 *
 * <p>真机形态（`r-fabric` 里第 9 条）：`AbstractFurnaceBlockEntityMixin` 的构造器是
 * {@code fabric_suppressSpecialLogic = false} 后面紧跟
 * {@code new AssertionError; dup; invokespecial; athrow}。把整个构造器当成「有多出口的段」拒掉，
 * 等于因为一句脚手架丢掉一整条合入——而真正的初始化只是前面那句赋值。
 *
 * <p>三条用例：①脚手架尾部被裁掉、赋值段照搬、实例构造**不抛** AssertionError；
 * ②别的 {@code athrow}（不是那四条连续指令）仍按多出口拒；③只有脚手架的段（没有赋值）什么都不接。
 */
class MixinInstanceInitScaffoldTest {

    private static final String HOST = "bench/ScafHost";
    private static final String MIXIN = "bench/ScafMixin";
    private static final String GETTER = "value()Z";

    @Test
    void theAssertionScaffoldTailIsDroppedAndTheAssignmentIsCarried() throws Exception {
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(scaffoldedTail()), "脚手架尾巴不该让整条合入失败");

        List<String> steps = ctorSteps(applied.hostBytes());
        assertTrue(steps.stream().anyMatch(step -> step.startsWith("field " + Opcodes.PUTFIELD)),
                "赋值段要接进来，实际 " + steps);
        assertFalse(steps.stream().anyMatch(step -> step.contains("AssertionError") || step.contains("athrow")),
                "脚手架那一截不许跟着搬，实际 " + steps);
        Object instance = define(applied.hostBytes()).getConstructor().newInstance();
        assertEquals(Boolean.TRUE.toString(), String.valueOf(instance.getClass().getMethod("value")
                .invoke(instance)), "实例构造完字段应当已被赋值（true），实际跑不出说明段没接上");
    }

    @Test
    void aDifferentAthrowIsStillRefused() {
        MixinMerge.Result result = merge(otherAthrow());

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "不是那四条连续指令的 athrow 仍按「多出口」拒");
        assertTrue(refused.reason().contains("athrow"), "理由要点名 athrow，实际 " + refused.reason());
    }

    @Test
    void aScaffoldOnlyConstructorContributesNothing() throws Exception {
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(scaffoldOnly()),
                "只有脚手架的构造器不该让合入失败");

        List<String> steps = ctorSteps(applied.hostBytes());
        assertFalse(steps.stream().anyMatch(step -> step.startsWith("field " + Opcodes.PUTFIELD)),
                "没有赋值可接，宿主构造器里不该多出 putfield，实际 " + steps);
        assertFalse(steps.stream().anyMatch(step -> step.contains("AssertionError")),
                "脚手架也不许搬，实际 " + steps);
        define(applied.hostBytes()).getConstructor().newInstance();
    }

    private static MixinMerge.Result merge(byte[] mixin) {
        byte[] host = host();
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(MIXIN, mixin);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(GETTER), Map.of(), Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                unused -> { });
    }

    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入类：构造器 = 给自己的布尔字段赋值，跟一段 javac 的 {@code throw new AssertionError()}。 */
    private static byte[] scaffoldedTail() {
        return mixin(ctor -> {
            ctor.visitVarInsn(Opcodes.ALOAD, 0);
            ctor.visitInsn(Opcodes.ICONST_1);
            ctor.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, "flag", "Z");
            assertionThrow(ctor);
        });
    }

    /** 反例：抛的是别的异常类的实例（不是那四条连续指令）。 */
    private static byte[] otherAthrow() {
        return mixin(ctor -> {
            ctor.visitVarInsn(Opcodes.ALOAD, 0);
            ctor.visitInsn(Opcodes.ICONST_1);
            ctor.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, "flag", "Z");
            ctor.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
            ctor.visitInsn(Opcodes.DUP);
            ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
            ctor.visitInsn(Opcodes.ATHROW);
        });
    }

    /** 只有脚手架：没有赋值段可接。 */
    private static byte[] scaffoldOnly() {
        return mixin(MixinInstanceInitScaffoldTest::assertionThrow);
    }

    private static byte[] mixin(java.util.function.Consumer<MethodVisitor> body) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "flag", "Z", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        body.accept(ctor);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor getter = writer.visitMethod(Opcodes.ACC_PUBLIC, "value", "()Z", null, null);
        getter.visitCode();
        getter.visitVarInsn(Opcodes.ALOAD, 0);
        getter.visitFieldInsn(Opcodes.GETFIELD, MIXIN, "flag", "Z");
        getter.visitInsn(Opcodes.IRETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void assertionThrow(MethodVisitor ctor) {
        ctor.visitTypeInsn(Opcodes.NEW, "java/lang/AssertionError");
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.ATHROW);
    }

    private static Class<?> define(byte[] hostBytes) throws ClassNotFoundException {
        return new ClassLoader(MixinInstanceInitScaffoldTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.replace('.', '/').equals(HOST)) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                return super.findClass(name);
            }
        }.loadClass(HOST.replace('/', '.'));
    }

    private static List<String> ctorSteps(byte[] bytes) {
        List<String> steps = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!name.equals("<init>") || !descriptor.equals("()V")) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        steps.add("field " + opcode + " " + owner + " " + fieldName + " " + fieldDescriptor);
                    }

                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        steps.add("type " + opcode + " " + type);
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        steps.add("insn " + opcode);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return steps;
    }
}
