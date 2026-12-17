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
 * 处理器调用**从模组侧接口继承来的方法**：解析面要查得到它，但一个成员都不搬、owner 也不许改指宿主。
 *
 * <p>真机形态（`j-fabric`，`fabric-registry-sync-v0`）：`SimpleRegistryMixin` 的处理器调
 * {@code fabric_writeAttachmentsToNbt}，那一格声明在 {@code net/fabricmc/fabric/impl/.../AttachmentTargetImpl}
 * （模组侧接口）上，而合入的成员解析表里只有混入类自己的字节 → 24 条 `MERGE_MEMBER_ABSENT`，
 * `ListenableRegistry` 挂上了接口却没有实现 → 运行期 {@code AbstractMethodError}。
 *
 * <p>两条用例，唯一变量是「那一格声明在哪儿、调用点写的是谁」：
 * <ol>
 *   <li>声明只在模组类表里（`relatives` 里没有）：合入要成立（此前是 `MERGE_MEMBER_ABSENT`），
 *       且调用点按本族规则改指宿主；</li>
 *   <li>调用点直接写接口（`invokeinterface`）：**owner 必须还是那个接口**——改成宿主是一句
 *       语法合法、语义必炸的字节，{@code WrittenBytecodeVerification} 抓不到。</li>
 * </ol>
 */
class MixinInheritedMemberTest {

    private static final String HOST = "bench/InhHost";
    private static final String MIXIN = "bench/InhMixin";
    private static final String IFACE = "bench/InhContract";
    private static final String HANDLER = "kick()V";

    private static byte[] host() {
        return classFile(HOST, "java/lang/Object", List.of(), List.of(
                new MethodSpec("<init>", "()V", Opcodes.ACC_PUBLIC, visitor -> {
                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    /** 模组侧接口：`fabric_kick()` 是 default（真机上是抽象 + 混入类自己实现，调用点形态相同）。 */
    private static byte[] contract() {
        return classFileWithAccess(IFACE, "java/lang/Object",
                Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, List.of(),
                List.of(new MethodSpec("fabric_kick", "()V", Opcodes.ACC_PUBLIC, visitor -> visitor.visitInsn(Opcodes.RETURN))));
    }

    /**
     * 混入类：处理器 {@code kick()} 转手调用继承来的那一格。
     *
     * @param viaInterface 唯一变量：调用点写接口（`invokeinterface`）还是写自己（`invokevirtual 本类`）
     */
    private static byte[] mixin(boolean viaInterface, String called) {
        return classFile(MIXIN, "java/lang/Object", List.of(IFACE),
                List.of(new MethodSpec("kick", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
                    if (viaInterface) {
                        visitor.visitMethodInsn(Opcodes.INVOKEINTERFACE, IFACE, called, "()V", true);
                    } else {
                        visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, MIXIN, called, "()V", false);
                    }
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    private static MixinMerge.Result merge(boolean viaInterface, Map<String, byte[]> relatives,
            Map<String, byte[]> modClasses) {
        return merge(viaInterface, relatives, modClasses, "fabric_kick()V");
    }

    private static MixinMerge.Result merge(boolean viaInterface, Map<String, byte[]> relatives,
            Map<String, byte[]> modClasses, String called) {
        byte[] host = host();
        byte[] mixin = mixin(viaInterface, called.substring(0, called.indexOf('(')));
        Map<String, byte[]> mods = new TreeMap<>(modClasses);
        mods.put(MIXIN, mixin);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), relatives, Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                unused -> { });
    }

    @Test
    void aMemberDeclaredOnlyInTheModuleClassTableIsResolvedAndRemappedToTheHost() {
        Map<String, byte[]> modClasses = Map.of(IFACE, contract());
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(false, Map.of(), modClasses),
                "成员声明只在模组类表里时，合入也必须成立（此前这里是 MERGE_MEMBER_ABSENT）");

        assertEquals(List.of("call " + Opcodes.INVOKEVIRTUAL + " " + HOST + " fabric_kick ()V"),
                calls(applied.hostBytes()),
                "本族成员照样按族内规则改指宿主，实际 " + calls(applied.hostBytes()));
    }

    @Test
    void anInvokeInterfaceKeepsTheInterfaceAsOwner() {
        // 接口同时给了 relatives：这正是修之前它会被算进 owners、被改指宿主的那条路。
        Map<String, byte[]> relatives = Map.of(IFACE, contract());
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(true, relatives, Map.of()),
                "调用点直接写接口时合入也要成立");

        assertEquals(List.of("call " + Opcodes.INVOKEINTERFACE + " " + IFACE + " fabric_kick ()V"),
                calls(applied.hostBytes()),
                "invokeinterface 的 owner 必须还是那个接口：改成宿主是一句语义必炸的字节，实际 "
                        + calls(applied.hostBytes()));
    }

    /**
     * 两种「查不到」的理由必须分开写（Captain 点名的那条）：
     * 链上都有字节但没人声明 vs 链上有类本批根本没字节。压成一句的后果是后者被读成「模组没有声明」。
     */
    @Test
    void aMemberNobodyDeclaresSaysEveryLinkHadBytes() {
        MixinMerge.Result result = merge(false, Map.of(), Map.of(IFACE, contract()), "absent_thing()V");

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "链上没有任何一处声明这一格时仍然要拒，不许放行");
        assertEquals(TransformRejectionCode.MERGE_MEMBER_ABSENT, refused.code());
        assertTrue(refused.reason().contains("没有一处声明这一格"),
                "链上都有字节时要这么说，实际 " + refused.reason());
        assertTrue(refused.reason().contains(IFACE),
                "理由要把整条链列出来，实际 " + refused.reason());
    }

    @Test
    void aMemberWhoseChainHasNoBytesSaysHowFarWeProbed() {
        MixinMerge.Result result = merge(false, Map.of(), Map.of(), "absent_thing()V");

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "链上有类本批没字节时同样要拒（判不了就拒），不许当成「模组没声明」");
        assertTrue(refused.reason().contains("本批没有字节"),
                "这一档要说清「我们没取到」，实际 " + refused.reason());
    }

    /** 合入后 {@code kick()} 里的那条调用：{@code call <opcode> <owner> <name> <desc>}。 */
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
        return classFileWithAccess(className, superName, access, interfaces, methods);
    }

    private static byte[] classFileWithAccess(String className, String superName, int access,
            List<String> interfaces, List<MethodSpec> methods) {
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

    private static byte[] classFile(String className, String superName, List<String> interfaces,
            List<MethodSpec> methods) {
        return classFileWithAccess(className, superName, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, interfaces, methods);
    }
}
