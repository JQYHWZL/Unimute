package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 混入类自己 {@code implements} 的接口要跟着落到宿主类头上，实现它的方法要一起搬过去。
 *
 * <p>为什么这条判据单独存在：上游 Mixin 把混入类的接口当成<b>目标类</b>的接口，模组就按那个接口判类型。
 * 真实制品上这是发布阻断——fabric-api 的 {@code FireBlockMixin implements FireBlockHooks}，而
 * {@code FlammableBlockRegistryImpl.getInstance} 第一句是「不是 {@code FireBlockHooks} 就抛
 * {@code Not a hookable fire block}」。接口没并进宿主时，注入落点与回调时机全对，照样在
 * {@code FireBlock.<init>} 里炸；而那条栈看起来像「回调对象错了」，最容易把人引去改注入时机。
 *
 * <p>判据卡在宿主类<b>真的被加载之后</b>的类型关系上（{@code instanceof} 成立、经接口调用拿得到值），
 * 不卡在「类头里出现了那个接口名」——后者证明不了实现方法也在。
 */
class MixinInterfaceMergeTest {

    private static final String HOST = "bench/HookHost";
    private static final String MIXIN = "bench/HookMixin";
    private static final String HOOKS = "bench/HookHooks";
    private static final String HANDLER = "afterConstruct()V";

    /** 一个方法：名称、描述符、访问标志、指令体（{@code null} = 抽象方法）。 */
    private record MethodSpec(String name, String descriptor, int access,
            java.util.function.Consumer<MethodVisitor> body) {}

    /** 模组自己的接口：一个方法，模组拿它判类型。 */
    private static byte[] hooks() {
        return classFile(HOOKS, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                List.of(),
                List.of(new MethodSpec("probe", "()Ljava/lang/String;",
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, null)));
    }

    private static byte[] host() {
        return classFile(HOST, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, List.of(),
                List.of(new MethodSpec("<init>", "()V", Opcodes.ACC_PUBLIC, visitor -> {
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                            visitor.visitInsn(Opcodes.RETURN);
                        }),
                        new MethodSpec("afterConstruct", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                                visitor -> visitor.visitInsn(Opcodes.RETURN))));
    }

    /**
     * 混入类实现那个接口，并提供实现方法。
     *
     * @param implementsHooks 唯一变量：接口在不在类头里（扰动证伪只动这一格）
     */
    private static byte[] mixin(boolean implementsHooks) {
        return classFile(MIXIN, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                implementsHooks ? List.of(HOOKS) : List.of(),
                List.of(new MethodSpec("afterConstruct", "()V", Opcodes.ACC_PRIVATE,
                                visitor -> visitor.visitInsn(Opcodes.RETURN)),
                        new MethodSpec("probe", "()Ljava/lang/String;", Opcodes.ACC_PUBLIC, visitor -> {
                            visitor.visitLdcInsn("hooked");
                            visitor.visitInsn(Opcodes.ARETURN);
                        })));
    }

    private static MixinMerge.Applied merge(byte[] mixin) {
        MixinMerge.Result result = MixinMerge.mergeHandlers(host(), HOST, mixin, List.of(HANDLER),
                Map.<String, byte[]>of(), Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(),
                unused -> { });
        return assertInstanceOf(MixinMerge.Applied.class, result);
    }

    @Test
    void theInterfaceOfTheMixinReachesTheHostTogetherWithItsImplementation() throws Exception {
        MixinMerge.Applied applied = merge(mixin(true));

        assertTrue(interfacesOf(applied.hostBytes()).contains(HOOKS),
                "混入类 implements 的接口必须并进宿主类头，实际 " + interfacesOf(applied.hostBytes()));

        Object instance = newInstance(applied.hostBytes());
        assertTrue(hooksOf(instance).isInstance(instance),
                "模组拿 instanceof 判类型：宿主不实现那个接口，它就会在构造器里抛「不是 hookable」");
        assertEquals("hooked", probe(instance), "接口方法要真的调到我们搬过来的那份实现");
    }

    /**
     * 扰动证伪：同一份夹具，唯一变量是混入类类头里那个 {@code implements}。
     *
     * <p>去掉它之后宿主不再实现那个接口——所以上一条断言成立靠的是「接口真的被并进去了」，
     * 不是靠夹具里恰好有个同名方法。
     */
    @Test
    void withoutTheInterfaceOnTheMixinTheHostDoesNotImplementIt() throws Exception {
        MixinMerge.Applied applied = merge(mixin(false));

        assertFalse(interfacesOf(applied.hostBytes()).contains(HOOKS),
                "混入类没声明这个接口时不许凭空给宿主加上，实际 " + interfacesOf(applied.hostBytes()));
        Object instance = newInstance(applied.hostBytes());
        assertFalse(hooksOf(instance).isInstance(instance),
                "没有那个接口时 instanceof 必须为假");
    }

    private static List<String> interfacesOf(byte[] bytes) {
        List<String> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                if (interfaces != null) {
                    found.addAll(List.of(interfaces));
                }
            }

            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found;
    }

    private static Object newInstance(byte[] hostBytes) throws Exception {
        ClassLoader loader = new ClassLoader(MixinInterfaceMergeTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(HOST.replace('/', '.'))) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                if (name.equals(HOOKS.replace('/', '.'))) {
                    byte[] iface = hooks();
                    return defineClass(name, iface, 0, iface.length);
                }
                return super.findClass(name);
            }
        };
        return loader.loadClass(HOST.replace('/', '.')).getDeclaredConstructor().newInstance();
    }

    /** 接口类必须从**加载宿主那个加载器**取：用测试类自己的 loader 只会 ClassNotFound。 */
    private static Class<?> hooksOf(Object instance) throws ClassNotFoundException {
        return instance.getClass().getClassLoader().loadClass(HOOKS.replace('/', '.'));
    }

    /** 经接口调用实现方法：类型关系与实现体一次验完。 */
    private static String probe(Object instance) throws Exception {
        return (String) hooksOf(instance).getMethod("probe").invoke(instance);
    }

    private static byte[] classFile(String className, String superName, int access, List<String> interfaces,
            List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, superName, interfaces.isEmpty() ? null
                : interfaces.toArray(new String[0]));
        for (MethodSpec method : methods) {
            MethodVisitor visitor = writer.visitMethod(method.access(), method.name(), method.descriptor(), null, null);
            if (method.body() != null) {
                visitor.visitCode();
                method.body().accept(visitor);
                visitor.visitMaxs(0, 0);
            }
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
