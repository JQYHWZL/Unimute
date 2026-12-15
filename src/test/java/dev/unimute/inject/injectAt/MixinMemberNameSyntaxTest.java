package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 写进宿主的成员名必须是<b>名字</b>，不是「名字(描述符)」：后者一进 {@code defineClass} 就是
 * {@code ClassFormatError: Illegal method name}。
 *
 * <p>为什么这条判据单独存在：合入时两个混入类声明<b>同签名</b>处理器是常态，第二个必须改名；历史上那条改名分支
 * 把成员键（{@code onLoadBlockEntity(Lnet/minecraft/class_2586;…)V}）直接当成名字写了出去，宿主
 * {@code class_2818} 于是连装都装不上——真实事故是 fabric-api 的 client 与 server 两个
 * {@code WorldChunkMixin} 各有一个 {@code onLoadBlockEntity}。
 *
 * <p>第二半判据更重要：**任何**改写路径拼错名字都要在「字节交给类加载器之前」被抓住，所以这道检查挂在
 * {@link OutputBytecodeVerifier} 上（所有写出路径的公共出口），并带自己的码。
 */
class MixinMemberNameSyntaxTest {

    private static final String HOST = "bench/NameHost";
    private static final String SERVER_MIXIN = "bench/ServerWorldChunkMixin";
    private static final String CLIENT_MIXIN = "bench/ClientWorldChunkMixin";
    private static final String CALLBACK = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";

    /**
     * class_2818 那一发的形态：四形参、两个宿主类型、中间夹一个 {@code CallbackInfo}。
     */
    private static final String HANDLER = "onLoadBlockEntity(Lnet/minecraft/class_2586;L" + CALLBACK
            + ";Lnet/minecraft/class_2338;Lnet/minecraft/class_2586;)V";

    private static byte[] host() {
        return TransformFixtures.classFile(HOST, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("method_12007", "(Lnet/minecraft/class_2586;)V",
                        Opcodes.ACC_PUBLIC, TransformFixtures.EMPTY_VOID)));
    }

    private static byte[] mixin(String name) {
        return TransformFixtures.classFile(name, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("onLoadBlockEntity",
                        "(Lnet/minecraft/class_2586;L" + CALLBACK
                                + ";Lnet/minecraft/class_2338;Lnet/minecraft/class_2586;)V",
                        Opcodes.ACC_PRIVATE, TransformFixtures.EMPTY_VOID)));
    }

    private static byte[] merge(byte[] host, String mixinName, Map<String, byte[]> relatives) {
        Map<String, byte[]> inputs = new java.util.TreeMap<>(relatives);
        inputs.put(mixinName, mixin(mixinName));
        MixinMerge.Result result = MixinMerge.mergeHandlers(host, HOST, inputs.get(mixinName),
                List.of(HANDLER), inputs, Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(),
                unused -> { });
        return assertInstanceOf(MixinMerge.Applied.class, result).hostBytes();
    }

    @Test
    void twoMixinsWithTheSameHandlerSignatureBothGetLegalNames() {
        Map<String, byte[]> relatives = Map.of(SERVER_MIXIN, mixin(SERVER_MIXIN),
                CLIENT_MIXIN, mixin(CLIENT_MIXIN));

        byte[] once = merge(host(), SERVER_MIXIN, relatives);
        byte[] twice = merge(once, CLIENT_MIXIN, relatives);

        List<String> names = memberNames(twice);
        assertTrue(names.stream().noneMatch(name -> name.contains("(") || name.contains(")")
                        || name.contains(";") || name.contains("/")),
                "成员名里不许出现描述符：那是把名字(描述符)整串当了名字，JVM 判 Illegal method name，实际 " + names);
        assertEquals(2, names.stream().filter(name -> name.endsWith("onLoadBlockEntity")).count(),
                "两个同签名处理器各要一份，第二个必须改名而不是覆盖或拼串，实际 " + names);
    }

    /**
     * 出口断言本身：喂一个「名字(描述符)」形态的成员名进去，必须带码拒绝。
     *
     * <p>这条用例刻意不走合入：它证明的是**任何**路径拼错名字都躲不过那道闸门，而不只是修好那一处。
     */
    @Test
    void aMemberNamedWithItsDescriptorIsRefusedAtTheCommonExit() {
        byte[] broken = classFileWithIllegalMethodName("bench/BrokenHost",
                "onLoadBlockEntity(Lnet/minecraft/class_2586;)V");

        OutputBytecodeVerifier.Failure failure = OutputBytecodeVerifier.of(Map.<String, byte[]>of()).verify(broken).orElseThrow();
        assertEquals(TransformRejectionCode.OUTPUT_MEMBER_NAME_ILLEGAL, failure.rejection().code(),
                "必须是这一枚码，不是笼统的字节码无效，实际 " + failure.describe());
        assertTrue(failure.describe().contains("onLoadBlockEntity(Lnet/minecraft/class_2586;)V"),
                "理由里要出现那个非法名本身，读的人才知道拼错的是什么，实际 " + failure.describe());
    }

    @Test
    void anOrdinaryLegalNamePassesTheSameExit() {
        byte[] fine = TransformFixtures.classFile("bench/FineHost", "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("tick", "()V", Opcodes.ACC_PUBLIC,
                        TransformFixtures.EMPTY_VOID)));
        assertTrue(OutputBytecodeVerifier.of(Map.<String, byte[]>of()).verify(fine).isEmpty(),
                "普通名字必须放行：这道闸门不许变成误杀源");
    }

    private static List<String> memberNames(byte[] bytes) {
        List<String> names = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(
                    int access, String name, String descriptor, String signature, Object value) {
                names.add(name);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                names.add(name);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return names;
    }

    private static byte[] classFileWithIllegalMethodName(String className, String methodName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, className, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, methodName, "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
