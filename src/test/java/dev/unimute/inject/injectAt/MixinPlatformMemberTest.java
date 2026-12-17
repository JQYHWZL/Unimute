package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 继承自**平台类型**（JDK）的成员：问 JVM 要那一格，不按「我们没它的字节」拒。
 *
 * <p>真机形态（`n-fabric`，共 7 条同形）：{@code SimpleRegistryMixin#remap} 调 {@code iterator()Ljava/util/Iterator;}，
 * 那一格要沿 {@code RemappableRegistry → … → java.lang.Iterable} 才到，而 JDK 的字节在 java.base 模块里、
 * 永远不在我们的类表里。此前它被记成「链上每个类都有字节，但没有一处声明这一格」——**那是假缺口**：
 * 声明就在 {@code Iterable} 上，只是我们没问 JVM。
 *
 * <p>两条用例，唯一变量是「那一格在 JDK 里到底有没有」：
 * <ol>
 *   <li>{@code iterator()}（{@code Iterable} 声明）→ 合入成立，调用点按族内规则改指宿主；</li>
 *   <li>{@code no_such_platform_member()}（JDK 也没有）→ 仍然拒绝，理由仍是「没有一处声明这一格」。</li>
 * </ol>
 */
class MixinPlatformMemberTest {

    private static final String HOST = "bench/PlatHost";
    private static final String MIXIN = "bench/PlatMixin";
    private static final String CONTRACT = "bench/PlatContract";
    private static final String HANDLER = "iterate()Ljava/lang/Object;";

    private static byte[] host() {
        return classFile(HOST, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, List.of(),
                List.of(new MethodSpec("<init>", "()V", Opcodes.ACC_PUBLIC, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    /** 模组侧接口：自己什么也不声明，但 extends {@code java.lang.Iterable}——真机那条链的形状。 */
    private static byte[] contract() {
        return classFile(CONTRACT, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                List.of("java/lang/Iterable"), List.of());
    }

    /** 混入类：处理器把 {@code this} 上的那一格转手交出去。 */
    private static byte[] mixin(String called) {
        return classFile(MIXIN, "java/lang/Object", Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, List.of(CONTRACT),
                List.of(new MethodSpec("iterate", "()Ljava/lang/Object;", Opcodes.ACC_PUBLIC, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, MIXIN, called, "()Ljava/util/Iterator;", false);
                    visitor.visitInsn(Opcodes.ARETURN);
                })));
    }

    private static MixinMerge.Result merge(String called) {
        byte[] host = host();
        byte[] mixin = mixin(called);
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(CONTRACT, contract());
        mods.put(MIXIN, mixin);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), Map.of(), Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                unused -> { });
    }

    @Test
    void aMemberDeclaredByAPlatformTypeIsAcceptedAndRemappedToTheHost() {
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge("iterator"),
                "iterator() 声明在 java.lang.Iterable 上：这是 JDK 提供的成员，不是「没人声明」");

        assertEquals(List.of("call " + Opcodes.INVOKEVIRTUAL + " " + HOST + " iterator ()Ljava/util/Iterator;"),
                calls(applied.hostBytes()),
                "本族调用点照旧改指宿主；运行期由 java.base 里那条继承来的实现作答，实际 " + calls(applied.hostBytes()));
    }

    @Test
    void aMemberThePlatformDoesNotDeclareIsStillRefused() {
        MixinMerge.Result result = merge("no_such_platform_member");

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "JDK 里也没有这一格时必须拒——「问 JVM」是判据，不是放行开关");
        assertEquals(TransformRejectionCode.MERGE_MEMBER_ABSENT, refused.code());
        assertTrue(refused.reason().contains("没有一处声明这一格"),
                "理由要说清「链上都有字节、但没人声明」，实际 " + refused.reason());
    }

    private static List<String> calls(byte[] bytes) {
        List<String> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!(name + descriptor).equals(HANDLER)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        found.add("call " + opcode + " " + owner + " " + invoked + " " + invokedDescriptor);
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

    private static byte[] classFile(String className, String superName, int access, List<String> interfaces,
            List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, superName,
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
