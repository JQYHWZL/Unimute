package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 采纳前的覆盖检查：接口的抽象方法**没人提供**时不许挂上去。
 *
 * <p>真机教训（`j-fabric`）：`ListenableRegistry` 被挂到 `class_2370` 上，而提供实现的
 * `SimpleRegistryMixin` 那条合入被拒——运行期是
 * {@code AbstractMethodError: Receiver class net.minecraft.class_2348 does not define or inherit
 * 'abstract Event fabric_getAddObjectEvent()' of interface …ListenableRegistry}，栈上只有模组的名字，
 * 玩家和下一个人都会以为是模组的问题。挂之前先确认「有人提供」，没人提供就不挂、带码印一行。
 *
 * <p>三条用例逐条只动一格：没人提供 → 不挂 + 带码 / 有人提供 → 照挂 / 接口字节判不出来 → 不挂（不确定默认拒绝）。
 */
class InterfaceMixinAdoptionCoverageTest {

    private static final String HOST = "bench/CovHost";
    private static final String MIXIN = "bench/CovMixin";
    private static final String CONTRACT = "bench/CovContract";

    @Test
    void anInterfaceWhoseAbstractMethodNobodyProvidesIsNotAdopted() {
        InterfaceMixinAdoption.Result result = adopt(contract(), mixin(false), Map.of(CONTRACT, contract()));

        assertTrue(result.hosts().isEmpty(), "抽象方法没人实现时不许挂（挂上去就是运行期 AbstractMethodError）");
        assertEquals(1, result.lines().size(), "不挂也要留一行，实际 " + result.lines());
        assertTrue(result.lines().get(0).contains(InterfaceMixinAdoption.MEMBER_ABSENT),
                "这一档带的是「声明的成员没有落点」那个码，实际 " + result.lines().get(0));
        assertTrue(result.lines().get(0).contains("must()V") && result.lines().get(0).contains(CONTRACT),
                "理由要点名没被提供的方法与接口，实际 " + result.lines().get(0));
    }

    @Test
    void anInterfaceWhoseAbstractMethodTheMixinProvidesIsAdopted() {
        InterfaceMixinAdoption.Result result = adopt(contract(), mixin(true), Map.of(CONTRACT, contract()));

        assertTrue(result.hosts().containsKey(HOST), "混入类自己提供了实现时照挂，实际 " + result.lines());
        assertTrue(result.lines().stream().anyMatch(line -> line.startsWith("interface-mixin host=" + HOST)
                        && line.contains("added=" + CONTRACT)),
                "挂了一条就要有一条台账行，实际 " + result.lines());
    }

    @Test
    void anInterfaceWhoseBytesAreUnknownIsNotAdopted() {
        InterfaceMixinAdoption.Result result = adopt(contract(), mixin(true), Map.of());

        assertTrue(result.hosts().isEmpty(), "接口字节判不出来时按不确定处理——不挂，不赌");
        assertTrue(result.lines().get(0).contains("判不了"),
                "理由要写明是「判不了」，不是「没人提供」，实际 " + result.lines().get(0));
    }

    private static InterfaceMixinAdoption.Result adopt(byte[] contract, byte[] mixin,
            Map<String, byte[]> modClasses) {
        Map<String, byte[]> hosts = Map.of(HOST, classFile(HOST, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                List.of(), List.of(), null));
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin);
        return InterfaceMixinAdoption.adopt(mixins, hosts, new TreeMap<>(modClasses), Map.of());
    }

    /** 接口：一个必须由实现方提供的抽象方法 {@code must()V}。 */
    private static byte[] contract() {
        return classFile(CONTRACT, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, List.of(),
                List.of(new MethodSpec("must", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, null)), null);
    }

    /** 混入类：{@code @Mixin(HOST)} 并 implements 接口；{@code provides} 决定它自己有没有实现 {@code must()}。 */
    private static byte[] mixin(boolean provides) {
        List<MethodSpec> methods = provides
                ? List.of(new MethodSpec("must", "()V", Opcodes.ACC_PUBLIC, visitor -> visitor.visitInsn(Opcodes.RETURN)))
                : List.of();
        return classFile(MIXIN, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, List.of(CONTRACT), methods,
                Type.getObjectType(HOST));
    }

    private record MethodSpec(String name, String descriptor, int access, Body body) {}

    private interface Body {
        void write(MethodVisitor visitor);
    }

    private static byte[] classFile(String className, int access, List<String> interfaces,
            List<MethodSpec> methods, Type mixinTarget) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, "java/lang/Object",
                interfaces.isEmpty() ? null : interfaces.toArray(new String[0]));
        if (mixinTarget != null) {
            AnnotationVisitor annotation = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
            AnnotationVisitor value = annotation.visitArray("value");
            value.visit(null, mixinTarget);
            value.visitEnd();
            annotation.visitEnd();
        }
        for (MethodSpec method : methods) {
            MethodVisitor visitor =
                    writer.visitMethod(method.access(), method.name(), method.descriptor(), null, null);
            if (method.body() != null) {
                visitor.visitCode();
                method.body().write(visitor);
                visitor.visitMaxs(0, 0);
            }
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
