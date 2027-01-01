package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 插件装载期上下文：上游插件活在模组自己的类加载器里，线程上下文类加载器（TCCL）必须是它。
 *
 * <p>三条真机形态：
 * <ul>
 *   <li>xaerolib 的 {@code Services.<clinit>} 在插件/监听器路径上做 {@code ServiceLoader.load(X.class)}，
 *       服务表只在随包嵌套 jar 里；TCCL 是宿主加载器时看不到 → 空 Optional → NPE；</li>
 *   <li>BadOptimizations 的 {@code PlatformMethods} 用 TCCL 装载平台实现类；</li>
 *   <li>构造失败的插件类不能留在早期定义表里被运行期复用（modernfix 的
 *       {@code ModernFixMixinPlugin.instance == null}）。</li>
 * </ul>
 *
 * <p>插件字节由 ASM 现场生成：TCCL 判据写进字节码，跑的是真实加载器而不是测试自己的判断。
 */
public class MixinPluginHostClassContextTest {

    private static final String PLUGIN_INTERNAL = "com/example/ctx/ProbePlugin";
    private static final String PLUGIN_NAME = PLUGIN_INTERNAL.replace('/', '.');
    private static final String SERVICE_INTERNAL = "example/spi/ProbeService";
    private static final String SERVICE_IMPL_INTERNAL = "example/spi/ProbeServiceImpl";
    private static final String HELPER = Type.getInternalName(MixinPluginHostClassContextTest.class);

    /** 由插件字节码回调：把「TCCL 是不是自己那个加载器」记进系统属性（跨加载器可观察）。 */
    public static void noteTccl(String key, Class<?> self) {
        System.setProperty(key, String.valueOf(Thread.currentThread().getContextClassLoader() == self.getClassLoader()));
    }

    /** 由插件字节码回调：以当前 TCCL 做一次 ServiceLoader 查找，回答找不找得到实现。 */
    public static boolean probeService(Class<?> service) {
        return java.util.ServiceLoader.load(service).findFirst().isPresent();
    }

    @Test
    void pluginClassInitConstructorAndCallbacksRunWithPluginLoaderAsContext(@TempDir Path directory) throws IOException {
        clearProperties();
        Map<String, byte[]> nested = new LinkedHashMap<>();
        nested.put("META-INF/services/example.spi.ProbeService",
                (SERVICE_IMPL_INTERNAL.replace('/', '.') + "\n").getBytes(StandardCharsets.UTF_8));
        byte[] nestedJar = zipBytes(nested);
        Map<String, byte[]> outer = new LinkedHashMap<>();
        outer.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"ctxprobe\",\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8));
        outer.put("META-INF/jars/probe-service.jar", nestedJar);
        Path jar = ModJarBuilder.write(directory, "ctx-probe.jar", outer);

        Map<String, byte[]> artifactClasses = new LinkedHashMap<>();
        artifactClasses.put(SERVICE_INTERNAL, serviceInterface());
        artifactClasses.put(SERVICE_IMPL_INTERNAL, serviceImpl());
        artifactClasses.put(PLUGIN_INTERNAL, contextPlugin(false));

        try (MixinPluginHost host = MixinPluginHost.open(jar, artifactClasses, "ctx-probe.jar", PLUGIN_NAME)) {
            assertTrue(host.available(), "插件必须建得起来: " + host.failureDetail());
            assertTrue(host.onLoad("probe.mixins.json"),
                    "onLoad 必须能看见嵌套 jar 里的服务表（TCCL=插件加载器）: " + host.failureDetail());
            assertTrue(host.shouldApplyMixin("com.example.Target", "com.example.mixin.TickMixin"));
            assertTrue("true".equals(System.getProperty("unimute.test.tccl.clinit")),
                    "插件 <clinit> 期间 TCCL 必须是插件自己的加载器");
            assertTrue("true".equals(System.getProperty("unimute.test.tccl.ctor")),
                    "插件构造期间 TCCL 必须是插件自己的加载器");
            assertTrue("true".equals(System.getProperty("unimute.test.tccl.onload")),
                    "插件 onLoad 期间 TCCL 必须是插件自己的加载器");
            assertTrue("true".equals(System.getProperty("unimute.test.tccl.should")),
                    "插件 shouldApplyMixin 期间 TCCL 必须是插件自己的加载器");
        } finally {
            clearProperties();
        }
    }

    @Test
    void failedPluginConstructionDoesNotLeaveReusableEarlyClass(@TempDir Path directory) throws IOException {
        Map<String, byte[]> outer = new LinkedHashMap<>();
        outer.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"ctxfail\",\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8));
        Path jar = ModJarBuilder.write(directory, "ctx-fail.jar", outer);

        Map<String, byte[]> artifactClasses = new LinkedHashMap<>();
        artifactClasses.put(PLUGIN_INTERNAL, contextPlugin(true));

        try (MixinPluginHost host = MixinPluginHost.open(jar, artifactClasses, "ctx-fail.jar", PLUGIN_NAME)) {
            assertFalse(host.available(), "构造器抛出时插件不可用");
            assertNull(MixinPluginHost.earlyDefinedClass(jar, PLUGIN_INTERNAL),
                    "构造失败的插件 Class 不得留在早期定义表里：运行期复用一个从未成功构造的 Class，"
                            + "静态单例永远是 null（modernfix 的 NPE）");
        }
    }

    private static void clearProperties() {
        System.clearProperty("unimute.test.tccl.clinit");
        System.clearProperty("unimute.test.tccl.ctor");
        System.clearProperty("unimute.test.tccl.onload");
        System.clearProperty("unimute.test.tccl.should");
    }

    private static byte[] zipBytes(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    private static byte[] serviceInterface() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE, SERVICE_INTERNAL,
                null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] serviceImpl() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, SERVICE_IMPL_INTERNAL, null,
                "java/lang/Object", new String[] {SERVICE_INTERNAL});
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

    /** {@code failConstructor=true} 时构造器直接抛 IllegalStateException（模拟平台钩子未就绪）。 */
    private static byte[] contextPlugin(boolean failConstructor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLUGIN_INTERNAL, null, "java/lang/Object",
                new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});

        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitLdcInsn("unimute.test.tccl.clinit");
        clinit.visitLdcInsn(Type.getObjectType(PLUGIN_INTERNAL));
        clinit.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "noteTccl", "(Ljava/lang/String;Ljava/lang/Class;)V", false);
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitLdcInsn("unimute.test.tccl.ctor");
        init.visitLdcInsn(Type.getObjectType(PLUGIN_INTERNAL));
        init.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "noteTccl", "(Ljava/lang/String;Ljava/lang/Class;)V", false);
        if (failConstructor) {
            init.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
            init.visitInsn(Opcodes.DUP);
            init.visitLdcInsn("platform hooks not ready");
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                    "(Ljava/lang/String;)V", false);
            init.visitInsn(Opcodes.ATHROW);
        }
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor onLoad = writer.visitMethod(Opcodes.ACC_PUBLIC, "onLoad", "(Ljava/lang/String;)V", null, null);
        onLoad.visitCode();
        onLoad.visitLdcInsn("unimute.test.tccl.onload");
        onLoad.visitLdcInsn(Type.getObjectType(PLUGIN_INTERNAL));
        onLoad.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "noteTccl", "(Ljava/lang/String;Ljava/lang/Class;)V", false);
        onLoad.visitLdcInsn(Type.getObjectType(SERVICE_INTERNAL));
        onLoad.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "probeService", "(Ljava/lang/Class;)Z", false);
        org.objectweb.asm.Label ok = new org.objectweb.asm.Label();
        onLoad.visitJumpInsn(Opcodes.IFNE, ok);
        onLoad.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
        onLoad.visitInsn(Opcodes.DUP);
        onLoad.visitLdcInsn("ServiceLoader saw no provider for " + SERVICE_INTERNAL);
        onLoad.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                "(Ljava/lang/String;)V", false);
        onLoad.visitInsn(Opcodes.ATHROW);
        onLoad.visitLabel(ok);
        onLoad.visitInsn(Opcodes.RETURN);
        onLoad.visitMaxs(0, 0);
        onLoad.visitEnd();

        MethodVisitor should = writer.visitMethod(Opcodes.ACC_PUBLIC, "shouldApplyMixin",
                "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
        should.visitCode();
        should.visitLdcInsn("unimute.test.tccl.should");
        should.visitLdcInsn(Type.getObjectType(PLUGIN_INTERNAL));
        should.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "noteTccl", "(Ljava/lang/String;Ljava/lang/Class;)V", false);
        should.visitInsn(Opcodes.ICONST_1);
        should.visitInsn(Opcodes.IRETURN);
        should.visitMaxs(0, 0);
        should.visitEnd();

        MethodVisitor refmap = writer.visitMethod(Opcodes.ACC_PUBLIC, "getRefMapperConfig",
                "()Ljava/lang/String;", null, null);
        refmap.visitCode();
        refmap.visitInsn(Opcodes.ACONST_NULL);
        refmap.visitInsn(Opcodes.ARETURN);
        refmap.visitMaxs(0, 0);
        refmap.visitEnd();

        MethodVisitor accept = writer.visitMethod(Opcodes.ACC_PUBLIC, "acceptTargets",
                "(Ljava/util/Set;Ljava/util/Set;)V", null, null);
        accept.visitCode();
        accept.visitInsn(Opcodes.RETURN);
        accept.visitMaxs(0, 0);
        accept.visitEnd();

        MethodVisitor mixins = writer.visitMethod(Opcodes.ACC_PUBLIC, "getMixins", "()Ljava/util/List;", null, null);
        mixins.visitCode();
        mixins.visitInsn(Opcodes.ACONST_NULL);
        mixins.visitInsn(Opcodes.ARETURN);
        mixins.visitMaxs(0, 0);
        mixins.visitEnd();

        for (String hook : new String[] {"preApply", "postApply"}) {
            MethodVisitor apply = writer.visitMethod(Opcodes.ACC_PUBLIC, hook,
                    "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;"
                            + "Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V",
                    null, null);
            apply.visitCode();
            apply.visitInsn(Opcodes.RETURN);
            apply.visitMaxs(0, 0);
            apply.visitEnd();
        }

        writer.visitEnd();
        return writer.toByteArray();
    }
}
