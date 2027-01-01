package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.ModClassLoader;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 一只模组的全部类必须由**同一个**加载器定义（上游一个模组一只加载器）。
 *
 * <p>真机形态（xaerominimap-forge 26.6.0，含嵌套 xaerolib）：插件装载期先由 {@code unimute-mixin-plugin}
 * 定义了 xaerolib 的接口 {@code IConfigChannelCommonRegistryHandler}，而接口方法签名里的参数类型
 * {@code ServerConfigChangeListener} 尚未被早期加载器碰过；运行期 {@code mod:xaerominimap} 链接
 * {@code HudModConfigCommonRegistryHandler} 时首次解析该参数，由 {@code mod:xaerolib} 定义了一份，
 * 随后早期加载器又定义第二份 → itable 初始化直接
 * {@code LinkageError: ... have different Class objects for the type ServerConfigChangeListener}。
 *
 * <p>此前 {@code ModClassLoader.findClass} 只按「同包」（{@code hasEarlyPackagePeer}）路由，并且只在
 * 早期已经定义过时复用（{@code earlyDefinedClass}）。夹具复现同一形状：插件在 {@code early} 包，接口在
 * {@code api} 包，签名参数在 {@code lib} 包，实现类在 {@code impl} 包——跨包、且参数类型在早期加载器里
 * 第一次被请求时来自运行期。判据是最后两个 {@code Class} 必须是同一个对象、且都由
 * {@code unimute-mixin-plugin} 定义。
 */
public class EarlyLoaderWholeModIdentityTest {

    private static final String PLUGIN_INTERNAL = "early/ProbePlugin";
    private static final String PLUGIN_NAME = "early.ProbePlugin";
    private static final String HANDLER_INTERNAL = "api/Handler";
    private static final String HANDLER_NAME = "api.Handler";
    private static final String PARAM_INTERNAL = "lib/Param";
    private static final String PARAM_NAME = "lib.Param";
    private static final String IMPL_INTERNAL = "impl/HandlerImpl";
    private static final String IMPL_NAME = "impl.HandlerImpl";

    @Test
    void runtimeRequestedCrossPackageTypeStaysInThePluginLoader(@TempDir Path directory) throws Exception {
        Map<String, byte[]> artifactClasses = new LinkedHashMap<>();
        artifactClasses.put(PLUGIN_INTERNAL, pluginClass());
        artifactClasses.put(HANDLER_INTERNAL, handlerInterface());
        artifactClasses.put(PARAM_INTERNAL, paramClass());
        artifactClasses.put(IMPL_INTERNAL, handlerImpl());

        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"earlyidentity\",\"version\":\"1.0.0\"}"
                        .getBytes(StandardCharsets.UTF_8));
        artifactClasses.forEach((internal, bytes) -> entries.put(internal + ".class", bytes));
        Path jar = ModJarBuilder.write(directory, "early-identity.jar", entries);

        try (MixinPluginHost host = MixinPluginHost.open(jar, artifactClasses, "early-identity.jar", PLUGIN_NAME);
                ModClassLoader mod = ModClassLoader.open("earlyidentity", jar,
                        EarlyLoaderWholeModIdentityTest.class.getClassLoader())) {
            assertTrue(host.available(), "插件必须建得起来: " + host.failureDetail());
            Class<?> pluginClass = MixinPluginHost.earlyDefinedClass(jar, PLUGIN_INTERNAL);
            assertNotNull(pluginClass, "插件类必须由早期加载器定义并登记");
            ClassLoader earlyLoader = pluginClass.getClassLoader();
            assertEquals("unimute-mixin-plugin", earlyLoader.getName(), "插件类必须住在早期加载器里");

            // 早期加载器先定义接口（插件引用它时就是这个次序），但参数类型还没被早期加载器解析过。
            Class<?> handlerFromEarly = Class.forName(HANDLER_NAME, false, earlyLoader);
            assertSame(earlyLoader, handlerFromEarly.getClassLoader());

            // 运行期模组加载器链接实现类：它必须把实现类、参数类型都交给同一只早期加载器定义。
            Class<?> impl = assertDoesNotThrow(() -> Class.forName(IMPL_NAME, true, mod),
                    "整只模组的类都由早期加载器定义时，链接实现类不得再撞上两个同名类型");
            assertEquals(HANDLER_NAME, impl.getInterfaces()[0].getName());
            assertSame(earlyLoader, impl.getClassLoader(), "实现类必须由早期加载器定义（整只模组同一加载器）");
            assertDoesNotThrow(() -> impl.getDeclaredMethods(), "实现类的方法签名必须在同一加载器里可解析");
            assertDoesNotThrow(() -> handlerFromEarly.getDeclaredMethods(), "接口方法签名必须在同一加载器里可解析");

            Class<?> paramViaRuntime = Class.forName(PARAM_NAME, false, mod);
            Class<?> paramViaEarly = Class.forName(PARAM_NAME, false, earlyLoader);
            assertSame(paramViaEarly, paramViaRuntime,
                    "接口签名里的参数类型只能有一个 Class 对象：两个就是 itable 初始化 LinkageError");
            assertSame(earlyLoader, paramViaRuntime.getClassLoader(),
                    "运行期请求的跨包参数类型也必须归早期加载器定义");
        }
    }

    /** 生成只满足 IMixinConfigPlugin 接口最小形状的插件类：本用例只关心「它由谁定义」。 */
    private static byte[] pluginClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLUGIN_INTERNAL, null, "java/lang/Object",
                new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor onLoad = writer.visitMethod(Opcodes.ACC_PUBLIC, "onLoad", "(Ljava/lang/String;)V", null, null);
        onLoad.visitCode();
        onLoad.visitInsn(Opcodes.RETURN);
        onLoad.visitMaxs(0, 0);
        onLoad.visitEnd();

        MethodVisitor should = writer.visitMethod(Opcodes.ACC_PUBLIC, "shouldApplyMixin",
                "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
        should.visitCode();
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

    /** {@code public interface api.Handler { void register(lib.Param p); }} */
    private static byte[] handlerInterface() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE,
                HANDLER_INTERNAL, null, "java/lang/Object", null);
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "register",
                "(L" + PARAM_INTERNAL + ";)V", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code public class lib.Param {}} */
    private static byte[] paramClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PARAM_INTERNAL, null, "java/lang/Object",
                null);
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

    /** {@code public class impl.HandlerImpl implements api.Handler { public void register(lib.Param p) {} }} */
    private static byte[] handlerImpl() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, IMPL_INTERNAL, null, "java/lang/Object",
                new String[] {HANDLER_INTERNAL});
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor register = writer.visitMethod(Opcodes.ACC_PUBLIC, "register",
                "(L" + PARAM_INTERNAL + ";)V", null, null);
        register.visitCode();
        register.visitInsn(Opcodes.RETURN);
        register.visitMaxs(0, 0);
        register.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
