package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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
 * 接口 Mixin：{@code @Mixin} 类自己声明的父接口要挂到宿主上——这条与「有没有处理器」无关。
 *
 * <p>真机形态（`i-fabric`，`fabric-api` 单件，首帧
 * {@code IllegalArgumentException: Unsupported registry: minecraft:block} 于
 * {@code ListenableRegistry.get}）：上游把 {@code ListenableRegistry} 通过 {@code @Mixin} 的 {@code implements}
 * 挂到注册表实现上；我们的引擎按**处理器**建计划，只声明接口、没有任何注入注解的 {@code @Mixin} 一条计划都不产生，
 * 于是 {@code MixinMerge} 从不被调用，宿主的 {@code interfaces} 永远不涨，模组侧 {@code instanceof} 恒为 false。
 *
 * <p>五条用例，逐条只动一格：接口宿主（{@code extends}）/ 类宿主（{@code implements}）/ 已经有的不重复挂 /
 * 包私有父接口带码拒绝而不是复制 / 没有 {@code @Mixin} 的类什么都不动。
 */
class InterfaceMixinAdoptionTest {

    private static final String HOST = "bench/AdoptHost";
    private static final String MIXIN = "bench/AdoptMixin";
    private static final String EXTRA = "bench/AdoptExtra";
    private static final String HIDDEN = "bench/AdoptHidden";

    @Test
    void anInterfaceMixinAddsItsParentInterfaceToTheHostInterface() {
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin(true, List.of(EXTRA)));
        Map<String, byte[]> hosts = Map.of(HOST, host(true, List.of()));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(EXTRA, emptyInterface()), Map.of());

        // 接口混入类挂的是「它自己 + 它 extends 的父接口」：上游 Mixin 让目标类实现这个混入接口本身，
        // 父接口由混入接口 extends 带出来。两者都在类头上（TreeSet 排序：AdoptExtra < AdoptMixin）。
        assertEquals(List.of(EXTRA, MIXIN), interfacesOf(result.hosts().get(HOST)),
                "宿主接口的 extends 列表里要出现混入接口自己与它声明的父接口，实际 "
                        + interfacesOf(result.hosts().get(HOST)));
        assertTrue(interfacesOf(result.hosts().get(HOST)).indexOf(EXTRA) >= 0
                        && (accessOf(result.hosts().get(HOST)) & Opcodes.ACC_INTERFACE) != 0,
                "宿主必须仍然是接口——挂的是 extends，不是把它变成类");
        assertTrue(result.lines().stream().anyMatch(line -> line.startsWith("interface-mixin host=" + HOST)
                        && line.contains("added=" + EXTRA) && line.contains("mixin=" + MIXIN)),
                "挂了一条接口就要有一条台账行（不静默），实际 " + result.lines());
        assertTrue(result.lines().stream().anyMatch(line -> line.startsWith("interface-mixin host=" + HOST)
                        && line.contains("added=" + MIXIN) && line.contains("mixin=" + MIXIN)),
                "接口混入接口自己那条也要有台账行，实际 " + result.lines());
    }

    @Test
    void aClassMixinWhoseHostIsAClassAddsTheInterfaceTheSameWay() {
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin(true, List.of(EXTRA)));
        Map<String, byte[]> hosts = Map.of(HOST, host(false, List.of()));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(EXTRA, emptyInterface()), Map.of());

        assertEquals(List.of(EXTRA, MIXIN), interfacesOf(result.hosts().get(HOST)),
                "类宿主走的是同一条路（implements），实际 " + interfacesOf(result.hosts().get(HOST)));
    }

    @Test
    void anInterfaceTheHostAlreadyHasIsNotAddedTwice() {
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin(true, List.of(EXTRA)));
        Map<String, byte[]> hosts = Map.of(HOST, host(true, List.of(EXTRA, MIXIN)));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(EXTRA, emptyInterface()), Map.of());

        assertTrue(result.hosts().isEmpty(), "已经有的接口不许重复挂（重复会改类头字节、也会让台账说谎）");
        assertTrue(result.lines().isEmpty(), "没有改动就不该有行");
    }

    @Test
    void aPrivateParentInterfaceIsRefusedInsteadOfCopied() {
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin(true, List.of(HIDDEN)));
        Map<String, byte[]> hosts = new LinkedHashMap<>();
        hosts.put(HOST, host(true, List.of()));
        hosts.put(HIDDEN, rawInterface(HIDDEN, 0, List.of()));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(EXTRA, emptyInterface()), Map.of());

        assertEquals(List.of(MIXIN), interfacesOf(result.hosts().get(HOST)),
                "包私有父接口不挂也不复制（副本会是第二个 Class，模组侧 instanceof 当场分叉），"
                        + "但混入接口自己是 public 的，照挂；实际 " + interfacesOf(result.hosts().get(HOST)));
        assertTrue(!interfacesOf(result.hosts().get(HOST)).contains(HIDDEN), "包私有父接口不许出现在类头上");
        assertEquals(1, result.lines().stream().filter(line -> line.contains(InterfaceMixinAdoption.REJECTION)).count(),
                "拒绝也要留一行，实际 " + result.lines());
        String refused = result.lines().stream()
                .filter(line -> line.contains(InterfaceMixinAdoption.REJECTION)).findFirst().orElseThrow();
        assertTrue(refused.contains(HIDDEN) && refused.contains(MIXIN),
                "拒绝行要点名接口与混入类，实际 " + refused);
    }

    @Test
    void aClassWithoutTheMixinAnnotationTouchesNothing() {
        Map<String, byte[]> mixins = Map.of(MIXIN, mixin(false, List.of(EXTRA)));
        Map<String, byte[]> hosts = Map.of(HOST, host(true, List.of()));

        InterfaceMixinAdoption.Result result = InterfaceMixinAdoption.adopt(mixins, hosts, Map.of(EXTRA, emptyInterface()), Map.of());

        assertTrue(result.hosts().isEmpty() && result.lines().isEmpty(),
                "没有 @Mixin 的类不是注入源，一个字节都不许动");
    }

    // ---- 夹具 ----

    /** 宿主：{@code interface} 或普通类，接口列表由参数给。 */
    private static byte[] host(boolean asInterface, List<String> interfaces) {
        return asInterface ? rawInterface(HOST, Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, interfaces)
                : classFile(HOST, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object", interfaces,
                        List.of(), null);
    }

    /**
     * 空的 public 接口：采纳侧现在要读接口的抽象方法判「有没有人提供」，所以夹具必须把字节交出来。
     *
     * <p>空接口没有被要求实现的方法，因此这一格不影响本文件五条用例的判据（它们判的是挂不挂、挂几条、
     * 拒绝与否），只是把「接口字节」补上。
     */
    private static byte[] emptyInterface() {
        return rawInterface(EXTRA, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, List.of());
    }

    private static byte[] rawInterface(String name, int access, List<String> interfaces) {
        return classFile(name, access, "java/lang/Object", interfaces, List.of(), null);
    }

    /** 混入类：{@code @Mixin} 指向宿主，自己 {@code extends/implements} 参数里的接口。 */
    private static byte[] mixin(boolean annotated, List<String> interfaces) {
        return classFile(MIXIN, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER,
                "java/lang/Object", interfaces, List.of(), annotated ? Type.getObjectType(HOST) : null);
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

    private record FieldSpec(String name, String descriptor, int access) {}

    private record MethodSpec(String name, String descriptor, int access, Body body) {}

    private interface Body {
        void write(MethodVisitor visitor);
    }

    private static byte[] classFile(String className, int access, String superName, List<String> interfaces,
            List<MethodSpec> methods, Type mixinTarget) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, superName,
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
            visitor.visitCode();
            method.body().write(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
