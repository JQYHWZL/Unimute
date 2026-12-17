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
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「混入成员把混入类自己当类型用」只放行**静态用法**（类字面量），实例用法维持拒绝。
 *
 * <p>真机形态（`fabric-registry-sync-v0` / `SimpleRegistryMixin.<clinit>`，`javap` 原文）：
 * <pre>
 *   0: ldc  class net/fabricmc/fabric/mixin/registry/sync/SimpleRegistryMixin
 *   2: invokevirtual java/lang/Class.desiredAssertionStatus:()Z
 *  ...
 *  28: ldc  class .../SimpleRegistryMixin
 *  30: invokestatic  org/slf4j/LoggerFactory.getLogger:(Ljava/lang/Class;)Lorg/slf4j/Logger;
 * </pre>
 * 两处都只是把类对象取出来交给静态方法，不碰 {@code this}，也不要求宿主实例是那个类型。语料面上这类引用一共 10 处
 * （6 处类字面量 + 4 处 `checkcast`），**没有一处落在 {@code this} 上**；而 `MinecraftServerMixin` /
 * `SimpleRegistryMixin` 这类被拒的处理器，正好全是类字面量——于是 `ListenableRegistry` 那一族的合入全被拒。
 *
 * <p>三条用例，每条只动一格：类字面量放行且运行期取得到那个类 / 类型指令（`checkcast ThisMixin`）维持拒绝 /
 * 包私有混入类的类字面量也维持拒绝（宿主类根本访问不到它）。
 */
class MixinSelfTypeReferenceTest {

    private static final String HOST = "bench/SelfHost";
    private static final String MIXIN = "bench/SelfMixin";
    private static final String CLASS_LITERAL = "label()Ljava/lang/String;";
    private static final String INSTANCE_USE = "name()Ljava/lang/String;";

    private static byte[] host() {
        return classFile(HOST, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, List.of(), List.of(
                new MethodSpec("<init>", "()V", Opcodes.ACC_PUBLIC, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    /** 混入类：{@code label()} 取自己的类字面量；{@code name()} 把 {@code this} 硬转成自己。 */
    private static byte[] mixin(int access) {
        return classFile(MIXIN, access, List.of(), List.of(
                new MethodSpec(CLASS_LITERAL.substring(0, CLASS_LITERAL.indexOf('(')),
                        "()Ljava/lang/String;", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
                            visitor.visitLdcInsn(org.objectweb.asm.Type.getObjectType(MIXIN));
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getName",
                                    "()Ljava/lang/String;", false);
                            visitor.visitInsn(Opcodes.ARETURN);
                        }),
                new MethodSpec(INSTANCE_USE.substring(0, INSTANCE_USE.indexOf('(')),
                        "()Ljava/lang/String;", Opcodes.ACC_PUBLIC, visitor -> {
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitTypeInsn(Opcodes.CHECKCAST, MIXIN);
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "toString",
                                    "()Ljava/lang/String;", false);
                            visitor.visitInsn(Opcodes.ARETURN);
                        })));
    }

    private static MixinMerge.Result merge(String handler, int mixinAccess) {
        byte[] host = host();
        byte[] mixin = mixin(mixinAccess);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(handler), Map.of(), Set.of(),
                Map.of(HOST, host), Map.of(MIXIN, mixin), Map.of(HOST, host), new TreeMap<>(),
                UnaryOperator.identity(), unused -> { });
    }

    @Test
    void aClassLiteralOfAPublicMixinIsMergedAndResolvableAtRuntime() throws Exception {
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(CLASS_LITERAL,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER), "类字面量是静态用法，应当放行");

        // 族内类型的类字面量由既有的 Remap 规则改指宿主（`ldc ThisMixin` → `ldc HostClass`）：
        // 合入后取到的是宿主那一份类对象，**不涉及跨加载器解析**。这一档被卡住的从来不是运行期，而是拒绝本身。
        assertTrue(classConstants(applied.hostBytes()).contains(HOST),
                "类字面量要按族内规则改指宿主，实际 " + classConstants(applied.hostBytes()));
        assertEquals(HOST.replace('/', '.'), run(applied.hostBytes()),
                "运行期取到的是宿主类：这条引用不跨加载器");
    }

    @Test
    void aTypeInstructionOnTheMixinClassIsStillRefused() {
        MixinMerge.Result result = merge(INSTANCE_USE, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER);

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "把 this 转成混入类不是静态用法：合入后 this 是宿主实例，运行期必抛 CCE");
        assertEquals(TransformRejectionCode.MERGE_SELF_TYPE_REFERENCE, refused.code());
        assertTrue(refused.reason().contains("不是类字面量"),
                "拒绝理由要说清是哪一种形态，实际 " + refused.reason());
    }

    @Test
    void aClassLiteralOfANonPublicMixinIsStillRefused() {
        MixinMerge.Result result = merge(CLASS_LITERAL, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | 0);

        assertInstanceOf(MixinMerge.Applied.class, result, "同一个混入类改成 public 就该放行——夹具本身要能过");
        MixinMerge.Result hidden = merge(CLASS_LITERAL, Opcodes.ACC_SUPER);
        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, hidden,
                "包私有混入类的类字面量不许放行：宿主类从另一个加载器访问不到它");
        assertEquals(TransformRejectionCode.MERGE_SELF_TYPE_REFERENCE, refused.code());
    }

    /** 宿主加载器定义合入后的宿主；解不到时按 `HostClassLoader#requirePresent` 的次序去问模组装载器。 */
    private static String run(byte[] hostBytes) throws Exception {
        byte[] mixin = mixin(Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER);
        ClassLoader modLoader = new ClassLoader(MixinSelfTypeReferenceTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(MIXIN.replace('/', '.'))) {
                    return defineClass(name, mixin, 0, mixin.length);
                }
                return super.findClass(name);
            }
        };
        ClassLoader hostLoader = new ClassLoader(MixinSelfTypeReferenceTest.class.getClassLoader()) {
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
        return (String) hostLoader.loadClass(HOST.replace('/', '.')).getMethod("label").invoke(null);
    }

    private static Set<String> classConstants(byte[] bytes) {
        Set<String> found = new java.util.TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof org.objectweb.asm.Type type && type.getSort() == org.objectweb.asm.Type.OBJECT) {
                            found.add(type.getInternalName());
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    private record MethodSpec(String name, String descriptor, int access, Body body) {}

    private interface Body {
        void write(MethodVisitor visitor);
    }

    private static byte[] classFile(String className, int access, List<String> interfaces, List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, "java/lang/Object",
                interfaces.isEmpty() ? null : interfaces.toArray(new String[0]));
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
