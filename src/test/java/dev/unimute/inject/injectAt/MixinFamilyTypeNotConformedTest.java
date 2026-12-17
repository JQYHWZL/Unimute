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
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 族内类型（混入类自己与它的父类型）**不是**外来类型：它们的成员跟着合入、引用被改指宿主，不该被复制一份。
 *
 * <p>真机形态（`h-fabric`，`fabric-dimensions-v1`）：{@code TaggedChoiceMixin} 的处理器读写它自己的包私有字段
 * {@code failSoft}。把混入类当「外来包私有类型」复制，就得到
 * {@code com.mojang.datafixers.types.templates.TaggedChoice$unimute$TaggedChoiceMixin$1e9275fa}——一个装配时生成的、
 * 校验器的类表里没有的类，于是整条合入被拒（{@code INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT}），宿主类因此没长上
 * {@code TaggedChoiceExtension}，模组侧 {@code checkcast} 抛
 * {@code ClassCastException: TaggedChoice cannot be cast to TaggedChoiceExtension}。
 *
 * <p>两条用例，唯一变量是「那句字段读写指向谁」：
 * <ol>
 *   <li>族内字段读写不产生副本，且合入后读写的是**宿主**那一格（跑起来能读到刚写进去的值）；</li>
 *   <li>同一份夹具里另有一处指向**真正的外来**包私有类型 —— 那一处照样要有副本，证明这条判据不是把复制关掉。</li>
 * </ol>
 */
class MixinFamilyTypeNotConformedTest {

    private static final String HOST = "bench/FamilyHost";
    private static final String MIXIN = "bench/FamilyMixin";
    private static final String FOREIGN = "bench/FamilyForeign$Pos";
    private static final String SET = "set(Z)V";
    private static final String GET = "get()Z";

    /** 宿主：只有默认构造，处理器与被读写的字段都由合入搬进来。 */
    private static byte[] host() {
        return classFile(HOST, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object", List.of(),
                List.of(new MethodSpec("<init>", "()V", Opcodes.ACC_PUBLIC, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    /**
     * 混入类：包私有实例字段 {@code failSoft}，一个写它的方法与一个读它的方法（都是合入的处理器）。
     *
     * @param touchForeign 唯一变量：读方法里要不要顺带碰一下真正的外来包私有类型
     */
    private static byte[] mixin(boolean touchForeign) {
        List<MethodSpec> methods = new ArrayList<>();
        methods.add(new MethodSpec("set", "(Z)V", Opcodes.ACC_PUBLIC, visitor -> {
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitVarInsn(Opcodes.ILOAD, 1);
            visitor.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, "failSoft", "Z");
            visitor.visitInsn(Opcodes.RETURN);
        }));
        methods.add(new MethodSpec("get", "()Z", Opcodes.ACC_PUBLIC, visitor -> {
            if (touchForeign) {
                visitor.visitTypeInsn(Opcodes.NEW, FOREIGN);
                visitor.visitInsn(Opcodes.DUP);
                visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, FOREIGN, "<init>", "()V", false);
                visitor.visitInsn(Opcodes.POP);
            }
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitFieldInsn(Opcodes.GETFIELD, MIXIN, "failSoft", "Z");
            visitor.visitInsn(Opcodes.IRETURN);
        }));
        return classFile(MIXIN, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object",
                List.of(new FieldSpec("failSoft", "Z", 0)), methods);
    }

    /** 真正的外来类型：包私有、无静态状态、没人拿它当接口——该复制的那一档。 */
    private static byte[] foreign() {
        return classFile(FOREIGN, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, "java/lang/Object", List.of(),
                List.of(new MethodSpec("<init>", "()V", 0, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    private static MixinMerge.Applied merge(boolean touchForeign, Map<String, byte[]> sink) {
        byte[] host = host();
        byte[] mixin = mixin(touchForeign);
        Map<String, byte[]> modClasses = new java.util.LinkedHashMap<>();
        modClasses.put(MIXIN, mixin);
        modClasses.put(FOREIGN, foreign());
        MixinMerge.Result result = MixinMerge.mergeHandlers(host, HOST, mixin, List.of(SET, GET), Map.of(),
                Set.of(), Map.of(HOST, host), modClasses, Map.of(HOST, host), sink, UnaryOperator.identity(),
                unused -> { });
        return assertInstanceOf(MixinMerge.Applied.class, result, () -> "合入应当成立，实际 " + result);
    }

    @Test
    void aHandlerTouchingItsOwnPackagePrivateFieldDoesNotForkTheMixinIntoACopy() throws Exception {
        Map<String, byte[]> sink = new TreeMap<>();
        MixinMerge.Applied applied = merge(false, sink);

        assertTrue(sink.isEmpty(), "族内类型不许被复制（复制等于把混入类另造一份、实例字段分成两格），实际 " + sink.keySet());
        assertFalse(collectedTypes(applied.hostBytes()).stream().anyMatch(type -> type.contains(InnerClassConforming.MARKER)),
                "合入后的宿主字节里不该出现任何 $unimute$ 副本名，实际 " + collectedTypes(applied.hostBytes()));
        assertEquals(List.of("field " + Opcodes.PUTFIELD + " " + HOST + " failSoft Z"),
                fieldInsns(applied.hostBytes(), SET),
                "写的是宿主那一格（字段由合入搬过来），不是某个副本里的同名字段");
        assertEquals("true", run(applied.hostBytes()));
    }

    @Test
    void aRealForeignPrivateTypeInTheSameFixtureIsStillConformed() {
        Map<String, byte[]> sink = new TreeMap<>();
        MixinMerge.Applied applied = merge(true, sink);

        assertEquals(1, sink.size(), "同一份夹具里真正的外来包私有类型仍要复制，实际 " + sink.keySet());
        assertTrue(sink.keySet().iterator().next().startsWith(HOST + InnerClassConforming.MARKER),
                "副本落在宿主包下，实际 " + sink.keySet());
        assertFalse(collectedTypes(applied.hostBytes()).contains(FOREIGN),
                "合入后不再直接引用原件，实际 " + collectedTypes(applied.hostBytes()));
    }

    /** 宿主加载器里定义合入后的宿主（模组那份混入类在另一个加载器，跑不到），调 set(true) 再 get()。 */
    private static String run(byte[] hostBytes) throws Exception {
        byte[] mixin = mixin(false);
        ClassLoader modLoader = new ClassLoader(MixinFamilyTypeNotConformedTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(MIXIN.replace('/', '.'))) {
                    return defineClass(name, mixin, 0, mixin.length);
                }
                return super.findClass(name);
            }
        };
        ClassLoader hostLoader = new ClassLoader(MixinFamilyTypeNotConformedTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.replace('.', '/').equals(HOST)) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                return super.findClass(name);
            }

            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                try {
                    return super.loadClass(name, resolve);
                } catch (ClassNotFoundException absent) {
                    return modLoader.loadClass(name);
                }
            }
        };
        Class<?> type = hostLoader.loadClass(HOST.replace('/', '.'));
        Object instance = type.getConstructor().newInstance();
        type.getMethod("set", boolean.class).invoke(instance, true);
        return String.valueOf(type.getMethod("get").invoke(instance));
    }

    private static List<String> fieldInsns(byte[] bytes, String member) {
        List<String> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!(name + descriptor).equals(member)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        found.add("field " + opcode + " " + owner + " " + fieldName + " " + fieldDescriptor);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    private static Set<String> collectedTypes(byte[] bytes) {
        Set<String> types = new java.util.TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        types.add(type);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        types.add(owner);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return types;
    }

    private record FieldSpec(String name, String descriptor, int access) {}

    private record MethodSpec(String name, String descriptor, int access, Body body) {}

    private interface Body {
        void write(MethodVisitor visitor);
    }

    private static byte[] classFile(String className, int access, String superName, List<FieldSpec> fields,
            List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, superName, null);
        for (FieldSpec field : fields) {
            FieldVisitor visitor = writer.visitField(field.access(), field.name(), field.descriptor(), null, null);
            visitor.visitEnd();
        }
        for (MethodSpec method : methods) {
            MethodVisitor visitor =
                    writer.visitMethod(method.access(), method.name(), method.descriptor(), null, null);
            visitor.visitCode();
            method.body().write(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
