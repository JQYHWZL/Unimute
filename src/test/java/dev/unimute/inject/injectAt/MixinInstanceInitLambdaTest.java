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
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 实例初始化段里的 {@code invokedynamic}：它的引导句柄指向混入类的**合成方法**，那个方法必须跟着搬。
 *
 * <p>真机形态（`r-fabric` 首帧）：
 * {@code NoSuchMethodError: class_2370.lambda$new$1(RegistryEntryAddedCallback[])}——构造器里的
 * {@code EventFactory.createArrayBacked(…, () -> lambda$new$1)} 那条 {@code invokedynamic} 指向混入类的私有合成方法，
 * 段接过去了、方法没搬。修法是把构造器引用到的成员一起放进闭包。
 *
 * <p>两条断言：宿主里**有**那个（可能改过名的）合成方法；合入后的 {@code invokedynamic} 句柄指向**宿主**；
 * 再加一条运行期：实例构造完调 getter 拿到 lambda 的真实结果。
 */
class MixinInstanceInitLambdaTest {

    private static final String HOST = "bench/LamHost";
    private static final String MIXIN = "bench/LamMixin";
    private static final String LAMBDA = "lambda$new$0";
    private static final String GETTER = "value()Ljava/lang/Object;";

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

    /** 混入类：构造器里用 {@code invokedynamic} 造一个 Supplier，句柄指向自己的 {@code lambda$new$0}。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "factory", "Ljava/util/function/Supplier;", null, null).visitEnd();

        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitInvokeDynamicInsn("get", "()Ljava/util/function/Supplier;", metafactory(),
                Type.getType("()Ljava/lang/Object;"),
                new Handle(Opcodes.H_INVOKESTATIC, MIXIN, LAMBDA, "()Ljava/lang/Object;", false),
                Type.getType("()Ljava/lang/Object;"));
        ctor.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, "factory", "Ljava/util/function/Supplier;");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor lambda = writer.visitMethod(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, LAMBDA,
                "()Ljava/lang/Object;", null, null);
        lambda.visitCode();
        lambda.visitLdcInsn("ok");
        lambda.visitInsn(Opcodes.ARETURN);
        lambda.visitMaxs(0, 0);
        lambda.visitEnd();

        MethodVisitor getter = writer.visitMethod(Opcodes.ACC_PUBLIC, "value", "()Ljava/lang/Object;", null, null);
        getter.visitCode();
        getter.visitVarInsn(Opcodes.ALOAD, 0);
        getter.visitFieldInsn(Opcodes.GETFIELD, MIXIN, "factory", "Ljava/util/function/Supplier;");
        getter.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Supplier", "get",
                "()Ljava/lang/Object;", true);
        getter.visitInsn(Opcodes.ARETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Handle metafactory() {
        return new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
    }

    private static MixinMerge.Applied merge() {
        byte[] host = host();
        byte[] mixin = mixin();
        return assertInstanceOf(MixinMerge.Applied.class,
                MixinMerge.mergeHandlers(host, HOST, mixin, List.of(GETTER), Map.of(), Set.of(),
                        Map.of(HOST, host), Map.of(MIXIN, mixin), Map.of(HOST, host), new TreeMap<>(),
                        UnaryOperator.identity(), unused -> { }),
                "构造器里的 lambda 引用应当把它一起带进闭包");
    }

    @Test
    void theSyntheticLambdaIsCarriedAndTheHandlePointsAtTheHost() {
        byte[] merged = merge().hostBytes();

        assertTrue(methodNames(merged).stream().anyMatch(name -> name.contains(LAMBDA)),
                "宿主里要有那个合成方法（可能带改名前缀），实际 " + methodNames(merged));
        assertEquals(List.of(HOST), handleOwners(merged),
                "合入后的 invokedynamic 句柄要指向宿主，实际 " + handleOwners(merged));
    }

    @Test
    void theInstanceActuallyWorksAfterMerging() throws Exception {
        byte[] merged = merge().hostBytes();
        Class<?> type = new ClassLoader(MixinInstanceInitLambdaTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.replace('.', '/').equals(HOST)) {
                    return defineClass(name, merged, 0, merged.length);
                }
                return super.findClass(name);
            }
        }.loadClass(HOST.replace('/', '.'));

        Object instance = type.getConstructor().newInstance();
        assertEquals("ok", type.getMethod("value").invoke(instance),
                "构造器里那个 lambda 真的能调到（真机首帧就是这里 NoSuchMethodError）");
    }

    private static List<String> methodNames(byte[] bytes) {
        List<String> names = new java.util.ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                names.add(name + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return names;
    }

    private static List<String> handleOwners(byte[] bytes) {
        List<String> owners = new java.util.ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitInvokeDynamicInsn(
                            String invoked, String invokedDescriptor, Handle bsm, Object... bsmArgs) {
                        for (Object argument : bsmArgs) {
                            if (argument instanceof Handle handle) {
                                owners.add(handle.getOwner());
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return owners;
    }
}
