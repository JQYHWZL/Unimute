package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 接口混入类（{@code @Mixin(Host.class) interface Accessor}）本身要被宿主类实现——accessor / invoker 接口的形态。
 *
 * <p>真机形态（Botania-1.20.1-456-FABRIC，{@code MOD_CLASS_INIT_FAILED}）：
 * {@code vazkii.botania.mixin.BlockPropertiesAccessor} 是一个只声明 {@code @Accessor} 的 {@code @Mixin} 接口，
 * 目标 {@code BlockBehaviour.Properties}。三条 accessor 桥方法已经由 {@code GeneratedMemberTransform} 写进
 * {@code net.minecraft.class_4970$class_2251}，但类头上没有这个接口，{@code SolidVineBlock.unsetVanillaProps}
 * 的 {@code checkcast} 当场 {@code ClassCastException: class net.minecraft.class_4970$class_2251 cannot be cast to
 * vazkii.botania.mixin.BlockPropertiesAccessor}。
 *
 * <p>三条用例，逐条只动一格：桥方法在（本轮已写进宿主）→ 挂；桥方法不在（注入被拒）→ 不挂 + 带码；
 * 混入接口不是 public → 不挂 + 带码（副本会是第二个 Class）。
 */
class InterfaceMixinSelfAdoptionTest {

    private static final String HOST = "bench/SelfHost";
    private static final String ACCESSOR = "bench/SelfAccessor";
    private static final String GETTER = "benchGetter";
    private static final String SETTER = "benchSetter";

    @Test
    void anAccessorInterfaceMixinIsAdoptedOnceItsBridgeMethodsAreInTheHost() {
        Map<String, byte[]> mixins = Map.of(ACCESSOR, accessorInterface(Opcodes.ACC_PUBLIC));
        Map<String, byte[]> hosts = Map.of(HOST, host(List.of()));
        // 本轮注入已经把两条 accessor 桥写进了宿主字节：current 是「当前那份」，adopt 必须认它。
        Map<String, byte[]> current = Map.of(HOST, host(List.of(GETTER, SETTER)));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(), current);

        assertEquals(List.of(ACCESSOR), interfacesOf(result.hosts().get(HOST)),
                "accessor 接口混入类要被目标类实现（上游语义），实际 " + interfacesOf(result.hosts().get(HOST)));
        assertTrue((accessOf(result.hosts().get(HOST)) & Opcodes.ACC_INTERFACE) == 0,
                "宿主仍然是类——挂的是 implements，不是把它变成接口");
        assertTrue(result.lines().stream().anyMatch(line -> line.startsWith("interface-mixin host=" + HOST)
                        && line.contains("added=" + ACCESSOR) && line.contains("mixin=" + ACCESSOR)
                        && line.contains("接口混入类本身要被目标类实现")),
                "挂了一条接口就要有一条台账行（不静默），实际 " + result.lines());
    }

    @Test
    void anAccessorInterfaceWhoseBridgeMethodsWereNotWrittenIsNotAdopted() {
        Map<String, byte[]> mixins = Map.of(ACCESSOR, accessorInterface(Opcodes.ACC_PUBLIC));
        Map<String, byte[]> hosts = Map.of(HOST, host(List.of()));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(), Map.of());

        assertTrue(result.hosts().isEmpty(),
                "桥方法没写进宿主时不许把接口挂上去（挂上去就是运行期 AbstractMethodError，且归因不到加载器）");
        assertEquals(1, result.lines().size(), "不挂也要留一行，实际 " + result.lines());
        String line = result.lines().get(0);
        assertTrue(line.contains(InterfaceMixinAdoption.MEMBER_ABSENT), "这一档带「声明的成员没有落点」那个码，实际 " + line);
        assertTrue(line.contains(GETTER) && line.contains(SETTER) && line.contains(ACCESSOR),
                "理由要点名没被提供的方法与接口，实际 " + line);
    }

    @Test
    void aPackagePrivateAccessorInterfaceMixinIsRefusedInsteadOfCopied() {
        Map<String, byte[]> mixins = Map.of(ACCESSOR, accessorInterface(0));
        Map<String, byte[]> hosts = Map.of(HOST, host(List.of()));
        Map<String, byte[]> current = Map.of(HOST, host(List.of(GETTER, SETTER)));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(), current);

        assertTrue(result.hosts().isEmpty(), "包私有混入接口不挂：副本会是第二个 Class，模组侧 checkcast 当场分叉");
        assertEquals(1, result.lines().size(), "拒绝也要留一行，实际 " + result.lines());
        String line = result.lines().get(0);
        assertTrue(line.contains(InterfaceMixinAdoption.REJECTION) && line.contains(ACCESSOR) && line.contains("ACC_PUBLIC"),
                "拒绝行要带码并点名接口，实际 " + line);
    }

    // ---- 夹具 ----

    /** accessor 接口混入类：{@code @Mixin(HOST) interface}，两条抽象方法（就是 {@code @Accessor} 的 getter/setter 形状）。 */
    private static byte[] accessorInterface(int access) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, access | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, ACCESSOR, null,
                "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor value = mixin.visitArray("value");
        value.visit(null, Type.getObjectType(HOST));
        value.visitEnd();
        mixin.visitEnd();
        MethodVisitor getter = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, GETTER, "(Z)Z", null, null);
        getter.visitEnd();
        MethodVisitor setter = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, SETTER, "(Z)V", null, null);
        setter.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 宿主类：可选带上若干「已写进宿主的桥方法」（public synthetic，与 GeneratedMemberTransform 写出的一致）。 */
    private static byte[] host(List<String> bridges) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        for (String bridge : bridges) {
            if (bridge.equals(GETTER)) {
                MethodVisitor visitor = writer.visitMethod(
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, GETTER, "(Z)Z", null, null);
                visitor.visitCode();
                visitor.visitVarInsn(Opcodes.ILOAD, 1);
                visitor.visitInsn(Opcodes.IRETURN);
                visitor.visitMaxs(0, 0);
                visitor.visitEnd();
            } else {
                MethodVisitor visitor = writer.visitMethod(
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, SETTER, "(Z)V", null, null);
                visitor.visitCode();
                visitor.visitInsn(Opcodes.RETURN);
                visitor.visitMaxs(0, 0);
                visitor.visitEnd();
            }
        }
        writer.visitEnd();
        return writer.toByteArray();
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
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    private static int accessOf(byte[] bytes) {
        int[] access = {0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int flags, String name, String signature, String superName,
                    String[] interfaces) {
                access[0] = flags;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return access[0];
    }
}
