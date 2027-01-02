package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.InjectionWiring;
import dev.unimute.host.LoadClassSet;
import dev.unimute.host.ModClassLoader;
import dev.unimute.host.early.MixinPluginHost;
import dev.unimute.inject.InjectionEngine;
import dev.unimute.ir.UmIr;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 静态 {@code @Accessor} 的改写产物必须跟着「早期加载器」的每一条定义路径走。
 *
 * <p>真机形态（第三轮 CI run 53168433446，create-1.20.1-6.0.8 与 Steam_Rails-1.7.3 同炸）：
 * {@code BuiltInRegistriesAccessor#create$getWRITABLE_REGISTRY} 在记录表里是 {@code APPLIED}、宿主桥也生成了，
 * 但运行期一调就 {@code AssertionError}，栈上的加载器名是 {@code unimute-mixin-plugin}——
 * 整只模组归早期插件加载器（{@code earlyOwned}）后，模组类引用模组类的解析走的是
 * <b>定义者的加载器</b>（{@code ArtifactPluginLoader}），它只认 jar 原字节：Mixin 接口那份静态方法体
 * 在运行期仍是 javac 的 {@code throw new AssertionError} 桩，注入产物被整条路径绕过。
 *
 * <p>夹具复现同一形状：合成 jar（插件 + 宿主类 + 带两条静态 {@code @Accessor} 的同一接口 + 在
 * {@code <clinit>} 里调 setter 的调用方类），走完整链「计划（插件门）→ 引擎 → InjectionWiring →
 * 早期加载器定义」，判据是调用方 {@code <clinit>} 不抛、接口 getter 读回宿主字段值——
 * 而不是抛 AssertionError。两条 {@code @Accessor} 同接口，对应真机里同一个接口上 getter/setter 成对的形态。
 */
class StaticAccessorEarlyLoaderDeliveryTest {

    private static final String HOST = "bench.EarlyHost";
    private static final String HOST_INTERNAL = "bench/EarlyHost";
    private static final String MIXIN = "bench.EarlyAccessor";
    private static final String MIXIN_INTERNAL = "bench/EarlyAccessor";
    private static final String CALLER = "bench.Caller";
    private static final String CALLER_INTERNAL = "bench/Caller";
    private static final String PLUGIN = "bench.EarlyPlugin";
    private static final String PLUGIN_INTERNAL = "bench/EarlyPlugin";

    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";

    /** 静态 {@code @Accessor} 桩体：与 javac 给静态接口方法生成的 AssertionError 一字不差的形态。 */
    private static void assertionStub(MethodVisitor visitor) {
        visitor.visitTypeInsn(Opcodes.NEW, "java/lang/AssertionError");
        visitor.visitInsn(Opcodes.DUP);
        visitor.visitLdcInsn("Should have been replaced by Mixin!");
        visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/AssertionError", "<init>",
                "(Ljava/lang/Object;)V", false);
        visitor.visitInsn(Opcodes.ATHROW);
    }

    /** {@code public class bench.EarlyHost { public static int counter; }}：两条 Accessor 的目标字段。 */
    private static byte[] hostBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "counter", "I", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code @Mixin(bench.EarlyHost) interface bench.EarlyAccessor}：两条静态 @Accessor，桩体同真机。 */
    private static byte[] accessorBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
                MIXIN_INTERNAL, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor value = mixin.visitArray("value");
        value.visit(null, Type.getObjectType(HOST_INTERNAL));
        value.visitEnd();
        mixin.visitEnd();
        String[][] methods = {{"getCounter", "()I"}, {"setCounter", "(I)V"}};
        for (String[] spec : methods) {
            MethodVisitor visitor = writer.visitMethod(
                    Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, spec[0], spec[1], null, null);
            visitor.visitAnnotation(ACCESSOR, true).visitEnd();
            visitor.visitCode();
            assertionStub(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code class bench.Caller { static { bench.EarlyAccessor.setCounter(41); } }}：模组侧真实调用点。 */
    private static byte[] callerBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, CALLER_INTERNAL, null,
                "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitIntInsn(Opcodes.BIPUSH, 41);
        clinit.visitMethodInsn(Opcodes.INVOKESTATIC, MIXIN_INTERNAL, "setCounter", "(I)V", true);
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 只满足 IMixinConfigPlugin 接口最小形状的插件类：它是早期加载器存在的前提（与真机一致）。 */
    private static byte[] pluginBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLUGIN_INTERNAL, null,
                "java/lang/Object", null);
        for (MethodSpec spec : pluginMethods()) {
            MethodVisitor visitor = writer.visitMethod(spec.access(), spec.name(), spec.descriptor(), null, null);
            visitor.visitCode();
            spec.body().accept(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private record MethodSpec(int access, String name, String descriptor,
            java.util.function.Consumer<MethodVisitor> body) {}

    private static List<MethodSpec> pluginMethods() {
        List<MethodSpec> methods = new java.util.ArrayList<>();
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "<init>", "()V", visitor -> {
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            visitor.visitInsn(Opcodes.RETURN);
        }));
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "onLoad", "(Ljava/lang/String;)V",
                visitor -> visitor.visitInsn(Opcodes.RETURN)));
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "shouldApplyMixin",
                "(Ljava/lang/String;Ljava/lang/String;)Z", visitor -> {
                    visitor.visitInsn(Opcodes.ICONST_1);
                    visitor.visitInsn(Opcodes.IRETURN);
                }));
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "getRefMapperConfig", "()Ljava/lang/String;",
                visitor -> {
                    visitor.visitInsn(Opcodes.ACONST_NULL);
                    visitor.visitInsn(Opcodes.ARETURN);
                }));
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "acceptTargets", "(Ljava/util/Set;Ljava/util/Set;)V",
                visitor -> visitor.visitInsn(Opcodes.RETURN)));
        methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, "getMixins", "()Ljava/util/List;", visitor -> {
            visitor.visitInsn(Opcodes.ACONST_NULL);
            visitor.visitInsn(Opcodes.ARETURN);
        }));
        for (String hook : new String[] {"preApply", "postApply"}) {
            methods.add(new MethodSpec(Opcodes.ACC_PUBLIC, hook,
                    "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;"
                            + "Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V",
                    visitor -> visitor.visitInsn(Opcodes.RETURN)));
        }
        return methods;
    }

    @Test
    void rewrittenAccessorSurvivesTheEarlyLoaderDefinitionPath(@TempDir Path directory) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", "{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\"}"
                .getBytes(StandardCharsets.UTF_8));
        entries.put(HOST_INTERNAL + ".class", hostBytes());
        entries.put(MIXIN_INTERNAL + ".class", accessorBytes());
        entries.put(CALLER_INTERNAL + ".class", callerBytes());
        entries.put(PLUGIN_INTERNAL + ".class", pluginBytes());
        Path jar = directory.resolve("probe.jar");
        try (java.util.zip.ZipOutputStream out =
                new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new java.util.zip.ZipEntry(entry.getKey()));
                out.write(entry.getValue());
            }
        }

        UmIr.Origin origin = new UmIr.Origin("FORGE", "probe.mixins.json", "/mixins/0");
        UmIr.MixinClass mixin = new UmIr.MixinClass(MIXIN, MIXIN_INTERNAL + ".class", UmIr.Side.BOTH,
                List.of(new UmIr.InjectionTarget(HOST, "counter", UmIr.InjectionStrategy.ACCESSOR, origin)),
                origin, false, List.of(), List.of(), List.of(), (Integer) null);
        UmIr.MixinConfig config = new UmIr.MixinConfig("probe.mixins.json", "probe.mixins.json", "bench",
                false, 0, List.of(), List.of(mixin), origin,
                UmIr.MixinConfig.DEFAULT_PRIORITY, UmIr.MixinConfig.DEFAULT_PRIORITY, PLUGIN);
        UmIr.Mod mod = new UmIr.Mod(UmIr.VERSION, "forge", UmIr.Side.BOTH,
                new UmIr.Artifact("probe.jar", "0".repeat(63) + "1", 1024L),
                new UmIr.Identity("probemod", "1.0.0", "probemod"),
                List.of(), List.of(config), List.of(), List.of());

        // 计划（插件门，建起早期加载器）→ 引擎 → InjectionWiring：改写产物进 transformedClasses。
        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(mod), Map.of("probe.jar", jar), Map.of(HOST_INTERNAL, hostBytes()));
        List<InjectionEngine.LedgerEntry> accessorEntries = applied.ledger().stream()
                .filter(entry -> MIXIN.equals(entry.mixinClass()))
                .toList();
        assertEquals(2, accessorEntries.size(), "两条静态 @Accessor 各一条记录: " + applied.ledgerLines());
        assertTrue(accessorEntries.stream().allMatch(
                entry -> entry.status() == InjectionEngine.Status.APPLIED),
                "两条都要 APPLIED，实际: " + applied.ledgerLines());
        assertTrue(applied.transformedClasses().containsKey(MIXIN_INTERNAL),
                "Mixin 接口自己的改写字节要进注入产物: " + applied.transformedClasses().keySet());

        assertTrue(MixinPluginHost.hasEarlyLoader(jar.toAbsolutePath().normalize()),
                "插件门已经为这件制品建起早期加载器");

        // 产物按归属切给这只模组加载器（与 HostLauncher/prepareUnit 同一条判据：类集合里有的才算它的）。
        LoadClassSet classes = LoadClassSet.ofJar(jar);
        Map<String, byte[]> ownProducts = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> product : applied.transformedClasses().entrySet()) {
            if (classes.find(product.getKey()).isPresent()) {
                ownProducts.put(product.getKey(), product.getValue());
            }
        }
        assertTrue(ownProducts.containsKey(MIXIN_INTERNAL), "改写产物必须归到这件制品名下");

        try (ModClassLoader modLoader = ModClassLoader.open("probemod", "forge", jar,
                StaticAccessorEarlyLoaderDeliveryTest.class.getClassLoader(), classes, ownProducts)) {
            // 模组代码（调用方类）由早期加载器定义（earlyOwned），它的 <clinit> 调接口静态 setter：
            // 接口类的解析走定义者的加载器（ArtifactPluginLoader）——修复前它按 jar 原字节定义，
            // 桩体当场 AssertionError。
            Class<?> caller = assertDoesNotThrow(() -> Class.forName(CALLER, true, modLoader),
                    "调用方 <clinit> 不得落在 AssertionError 桩上");
            assertEquals("unimute-mixin-plugin", caller.getClassLoader().getName(),
                    "整只模组归早期加载器定义（复现真机加载器归属）");

            Class<?> accessor = Class.forName(MIXIN, false, modLoader);
            assertSame(caller.getClassLoader(), accessor.getClassLoader(),
                    "Mixin 接口只能有一个 Class：两个就是两份静态状态");
            Method getter = accessor.getDeclaredMethod("getCounter");
            getter.setAccessible(true);
            assertEquals(41, getter.invoke(null), "静态 @Accessor getter 必须读回宿主字段的值");
            Field counter = Class.forName(HOST, false, modLoader).getDeclaredField("counter");
            assertEquals(41, counter.getInt(null), "setter 写进来的值要真的落在宿主字段上");
        }
    }
}
