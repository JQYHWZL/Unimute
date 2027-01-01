package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 静态 {@code @Invoker} 接口混入类（{@code @Mixin(Host.class) interface Accessor}）的自身方法体改写。
 *
 * <p>真机形态（Steam_Rails-1.7.3 的 {@code AccessorBlockSetType#invokeRegister}）：
 * {@code @Invoker} 写在接口的 {@code static} 方法上。Java 语法要求静态接口方法必须有方法体，javac 给
 * {@code @Invoker} 桩生成的就是 {@code throw new AssertionError("Should have been replaced by Mixin!")}。
 * 调用点是 {@code invokestatic 接口.invokeRegister}——静态接口方法不会被目标类覆盖，字节码直接落在接口
 * 自己那份桩体上；只往宿主类写桥方法不改写接口方法体，运行期就在 {@code <clinit>} 里抛 AssertionError。
 *
 * <p>与 {@link AccessorInvokerEngineTest} 同一口径：「真的改写了」不靠读字节猜——把宿主类与改写后的
 * Mixin 接口放进同一个独立 {@link ClassLoader} 定义出来，用反射调接口上的静态方法，看它是否真的转发到
 * 宿主成员并带回返回值。带参/void/对象返回（对象工厂）三种形态各一条，外加「同一接口两条静态转发器」
 * 与「实例转发器不改写 Mixin 方法体」。
 */
class StaticInvokerInterfaceRewriteTest {

    private static final String HOST = "bench.InvokerHost";
    private static final String HOST_INTERNAL = "bench/InvokerHost";
    private static final String MIXIN = "bench.InvokerAccessor";
    private static final String MIXIN_INTERNAL = "bench/InvokerAccessor";
    private static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";

    // ---- 夹具 ----

    private record FieldSpec(String name, String descriptor, int access) {}

    private record MethodSpec(String name, String descriptor, int access, Consumer<MethodVisitor> body) {}

    /** 静态 {@code @Invoker} 桩体：与 javac 给静态接口方法生成的 AssertionError 一字不差的形态。 */
    private static final Consumer<MethodVisitor> ASSERTION_STUB = visitor -> {
        visitor.visitTypeInsn(Opcodes.NEW, "java/lang/AssertionError");
        visitor.visitInsn(Opcodes.DUP);
        visitor.visitLdcInsn("Should have been replaced by Mixin!");
        visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/AssertionError", "<init>",
                "(Ljava/lang/Object;)V", false);
        visitor.visitInsn(Opcodes.ATHROW);
    };

    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";

    private static MethodSpec staticAccessor(String name, String descriptor) {
        return new MethodSpec(name, descriptor, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
            AnnotationVisitor annotation = visitor.visitAnnotation(ACCESSOR, true);
            annotation.visitEnd();
            ASSERTION_STUB.accept(visitor);
        });
    }

    private static MethodSpec staticInvoker(String name, String descriptor, String target, boolean throwing) {
        return new MethodSpec(name, descriptor, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
            AnnotationVisitor annotation = visitor.visitAnnotation(INVOKER, true);
            if (target != null) {
                annotation.visit("value", target);
            }
            annotation.visitEnd();
            if (throwing) {
                ASSERTION_STUB.accept(visitor);
            } else {
                visitor.visitInsn(Opcodes.RETURN);
            }
        });
    }

    private static MethodSpec method(String name, String descriptor, int access, Consumer<MethodVisitor> body) {
        return new MethodSpec(name, descriptor, access, body);
    }

    private static byte[] interfaceBytes(List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                MIXIN_INTERNAL, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor value = mixin.visitArray("value");
        value.visit(null, Type.getObjectType(HOST_INTERNAL));
        value.visitEnd();
        mixin.visitEnd();
        for (MethodSpec spec : methods) {
            MethodVisitor visitor = writer.visitMethod(spec.access(), spec.name(), spec.descriptor(), null, null);
            visitor.visitCode();
            spec.body().accept(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] hostBytes(List<FieldSpec> fields, List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
        for (FieldSpec field : fields) {
            writer.visitField(field.access(), field.name(), field.descriptor(), null, null).visitEnd();
        }
        for (MethodSpec spec : methods) {
            MethodVisitor visitor = writer.visitMethod(spec.access(), spec.name(), spec.descriptor(), null, null);
            visitor.visitCode();
            spec.body().accept(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 带 {@code String label} 与静态计数的宿主：private static add / public static bump / private 实例 doubleIt。 */
    private static byte[] host() {
        List<FieldSpec> fields = List.of(
                new FieldSpec("label", "Ljava/lang/String;", Opcodes.ACC_PUBLIC),
                new FieldSpec("counter", "I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC));
        List<MethodSpec> methods = new ArrayList<>();
        methods.add(method("<init>", "(Ljava/lang/String;)V", Opcodes.ACC_PUBLIC, visitor -> {
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitVarInsn(Opcodes.ALOAD, 1);
            visitor.visitFieldInsn(Opcodes.PUTFIELD, HOST_INTERNAL, "label", "Ljava/lang/String;");
            visitor.visitInsn(Opcodes.RETURN);
        }));
        methods.add(method("add", "(II)I", Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, visitor -> {
            visitor.visitVarInsn(Opcodes.ILOAD, 0);
            visitor.visitVarInsn(Opcodes.ILOAD, 1);
            visitor.visitInsn(Opcodes.IADD);
            visitor.visitInsn(Opcodes.IRETURN);
        }));
        methods.add(method("bump", "(I)V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
            visitor.visitFieldInsn(Opcodes.GETSTATIC, HOST_INTERNAL, "counter", "I");
            visitor.visitVarInsn(Opcodes.ILOAD, 0);
            visitor.visitInsn(Opcodes.IADD);
            visitor.visitFieldInsn(Opcodes.PUTSTATIC, HOST_INTERNAL, "counter", "I");
            visitor.visitInsn(Opcodes.RETURN);
        }));
        methods.add(method("doubleIt", "(I)I", Opcodes.ACC_PRIVATE, visitor -> {
            visitor.visitVarInsn(Opcodes.ILOAD, 1);
            visitor.visitInsn(Opcodes.ICONST_2);
            visitor.visitInsn(Opcodes.IMUL);
            visitor.visitInsn(Opcodes.IRETURN);
        }));
        return hostBytes(fields, methods);
    }

    private static InjectionEngine.Outcome apply(byte[] mixinBytes, byte[] hostBytes) {
        return InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixinBytes)),
                new InjectionEngine.Targets(Map.of(HOST_INTERNAL, hostBytes), Map.of()));
    }

    /** 把改写后的宿主类与 Mixin 接口放进同一个加载器定义出来（接口与宿主同属模组运行时包，能互相看见）。 */
    private static ClassLoader loader(InjectionEngine.Outcome outcome) {
        Map<String, byte[]> classes = outcome.transformedClasses();
        return new ClassLoader(StaticInvokerInterfaceRewriteTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name.replace('.', '/'));
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
    }

    private static Object invokeStatic(Class<?> type, String name, Class<?>[] parameterTypes, Object... arguments)
            throws Exception {
        Method method = type.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return method.invoke(null, arguments);
    }

    // ---- 用例 ----

    @Test
    void staticInvokerInInterfaceForwardsArgumentsAndReturnValue() throws Exception {
        byte[] mixin = interfaceBytes(List.of(staticInvoker("callAdd", "(II)I", "add", true)));
        InjectionEngine.Outcome outcome = apply(mixin, host());

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        InjectionEngine.LedgerEntry entry = outcome.of(InjectionEngine.Status.APPLIED).get(0);
        assertEquals("INVOKER", entry.kind());
        assertTrue(entry.site().contains("add"), "台账要写出转发到哪个成员，实际 " + entry.site());
        assertTrue(entry.detail().contains("改写 Mixin 类自身的静态方法体"), entry.detail());

        ClassLoader loader = loader(outcome);
        Class<?> mixinType = Class.forName(MIXIN, true, loader);
        assertEquals(42, invokeStatic(mixinType, "callAdd", new Class<?>[] {int.class, int.class}, 20, 22),
                "接口上的静态 @Invoker 必须转发到宿主生成的静态桥，而不是留着 AssertionError 桩");
    }

    @Test
    void staticVoidInvokerInInterfaceForwardsArguments() throws Exception {
        byte[] mixin = interfaceBytes(List.of(staticInvoker("callBump", "(I)V", "bump", true)));
        InjectionEngine.Outcome outcome = apply(mixin, host());

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        ClassLoader loader = loader(outcome);
        Class<?> mixinType = Class.forName(MIXIN, true, loader);
        Class<?> hostType = Class.forName(HOST, true, loader);

        invokeStatic(mixinType, "callBump", new Class<?>[] {int.class}, 7);

        Field counter = hostType.getDeclaredField("counter");
        counter.setAccessible(true);
        assertEquals(7, counter.getInt(null), "void 返回的静态 @Invoker 必须把实参送到宿主目标方法上");
    }

    @Test
    void staticFactoryInvokerInInterfaceReturnsTheConstructedObject() throws Exception {
        byte[] mixin = interfaceBytes(List.of(staticInvoker("createInvokerHost",
                "(Ljava/lang/String;)L" + HOST_INTERNAL + ";", null, true)));
        InjectionEngine.Outcome outcome = apply(mixin, host());

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        InjectionEngine.LedgerEntry entry = outcome.of(InjectionEngine.Status.APPLIED).get(0);
        assertTrue(entry.site().contains("NEW "), "对象工厂的台账落点要带 NEW，实际 " + entry.site());

        ClassLoader loader = loader(outcome);
        Class<?> mixinType = Class.forName(MIXIN, true, loader);
        Object created = invokeStatic(mixinType, "createInvokerHost", new Class<?>[] {String.class}, "slash");

        assertNotNull(created);
        assertEquals(HOST, created.getClass().getName());
        Field label = created.getClass().getDeclaredField("label");
        label.setAccessible(true);
        assertEquals("slash", label.get(created), "对象工厂必须把实参传给目标构造器");
    }

    @Test
    void twoStaticInvokersOnOneInterfaceAreBothRewritten() throws Exception {
        byte[] mixin = interfaceBytes(List.of(
                staticInvoker("callAdd", "(II)I", "add", true),
                staticInvoker("callBump", "(I)V", "bump", true)));
        InjectionEngine.Outcome outcome = apply(mixin, host());

        assertEquals(2, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        ClassLoader loader = loader(outcome);
        Class<?> mixinType = Class.forName(MIXIN, true, loader);
        Class<?> hostType = Class.forName(HOST, true, loader);

        // 第二条改写不能把第一条刚换掉的体又盖回 AssertionError 桩：两条都要真的能调。
        assertEquals(42, invokeStatic(mixinType, "callAdd", new Class<?>[] {int.class, int.class}, 20, 22));
        invokeStatic(mixinType, "callBump", new Class<?>[] {int.class}, 5);
        Field counter = hostType.getDeclaredField("counter");
        counter.setAccessible(true);
        assertEquals(5, counter.getInt(null));
    }

    @Test
    void staticAccessorInInterfaceReadsAndWritesTheField() throws Exception {
        byte[] mixin = interfaceBytes(List.of(
                staticAccessor("getCounter", "()I"),
                staticAccessor("setCounter", "(I)V")));
        InjectionEngine.Outcome outcome = apply(mixin, host());

        assertEquals(2, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        ClassLoader loader = loader(outcome);
        Class<?> mixinType = Class.forName(MIXIN, true, loader);
        Class<?> hostType = Class.forName(HOST, true, loader);

        invokeStatic(mixinType, "setCounter", new Class<?>[] {int.class}, 31);
        Field counter = hostType.getDeclaredField("counter");
        counter.setAccessible(true);
        assertEquals(31, counter.getInt(null), "静态 @Accessor setter 必须真的写进宿主字段");
        assertEquals(31, invokeStatic(mixinType, "getCounter", new Class<?>[] {}),
                "静态 @Accessor getter 必须真的读宿主字段");
    }

    @Test
    void instanceInvokerLeavesTheInterfaceMethodBodyAlone() {
        MethodSpec instanceInvoker = new MethodSpec("callDouble", "(I)I", Opcodes.ACC_PUBLIC, visitor -> {
            AnnotationVisitor annotation = visitor.visitAnnotation(INVOKER, true);
            annotation.visit("value", "doubleIt");
            annotation.visitEnd();
            // 实例方法的默认体不是静态调用点：目标类里的生成方法会覆盖它，这里的体不动。
            visitor.visitInsn(Opcodes.ICONST_0);
            visitor.visitInsn(Opcodes.IRETURN);
        });
        InjectionEngine.Outcome outcome = apply(interfaceBytes(List.of(instanceInvoker)), host());

        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), outcome.ledger().toString());
        assertTrue(outcome.transformedClasses().containsKey(HOST_INTERNAL), "宿主类要收到转发桥");
        assertFalse(outcome.transformedClasses().containsKey(MIXIN_INTERNAL),
                "非静态 @Invoker 不改写 Mixin 接口自身的方法体：只有静态调用点直接落在接口那份桩上");
    }
}
