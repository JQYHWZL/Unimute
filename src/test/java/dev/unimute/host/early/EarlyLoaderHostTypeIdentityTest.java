package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.HostClassLoader;
import dev.unimute.host.ModClassLoader;
import dev.unimute.testsupport.ModJarBuilder;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
 * 早期加载器定义的类在链接期解析「宿主/游戏类」（{@code net.minecraft.**}、{@code com.mojang.**}）时，
 * 必须拿到运行期 {@code ModClassLoader}（父 = 宿主）拿到的**同一个** {@code Class} 对象。
 *
 * <p>真机形态（CI run 53155173756，moonlight / supplementaries 同形）：插件装载发生在注入阶段，那时
 * {@code HostClassLoader} 还没建起来，{@code unimute-mixin-plugin} 的父层只能是 {@code app}。运行期
 * {@code ModClassLoader} 把整只模组的类交给早期加载器定义（{@code defineEarlyPeer}），这些类解析
 * {@code com.mojang.serialization.Codec} 时沿父层 {@code app} 拿到了 app 那一份；而 {@code mod:moonlight}
 * （父 = {@code host:client.jar}）拿到的是宿主定义的那一份 →
 * {@code LinkageError: loader constraint violation … have different Class objects for the type
 * com/mojang/serialization/Codec used in the signature}（{@code MapRegistry.dispatch} 被
 * {@code ModItemListing} 解析、{@code StrOpt.of} 被 {@code Credits$Supporter} 解析）。
 *
 * <p>夹具不依赖真 moonlight jar：宿主 jar 放一个 {@code net.minecraft.class_9001} 探针类（宿主独占前缀），
 * 制品里放引用它的 {@code Registry}（方法返回类型）与 {@code User}（字段/方法签名里都用到它），
 * 判据是「经早期加载器/运行期模组加载器解析出的这个类型，与宿主加载器给出的必须是同一个对象」。
 * 修复前这里会在早期加载器里撞 {@code ClassNotFoundException}（父层 app 没有这个类）。
 */
public class EarlyLoaderHostTypeIdentityTest {

    private static final String GAME_INTERNAL = "net/minecraft/class_9001";
    private static final String GAME_NAME = GAME_INTERNAL.replace('/', '.');

    private static final String PLUGIN_INTERNAL = "hostid/ProbePlugin";
    private static final String PLUGIN_NAME = PLUGIN_INTERNAL.replace('/', '.');
    private static final String REGISTRY_INTERNAL = "hostid/Registry";
    private static final String REGISTRY_NAME = REGISTRY_INTERNAL.replace('/', '.');
    private static final String USER_INTERNAL = "hostid/User";
    private static final String USER_NAME = USER_INTERNAL.replace('/', '.');

    @Test
    void earlyLoaderDefinedClassesResolveGameTypesToTheHostClass(@TempDir Path directory) throws Exception {
        Map<String, byte[]> hostEntries = new LinkedHashMap<>();
        hostEntries.put(GAME_INTERNAL + ".class", gameClass());
        Path hostJar = ModJarBuilder.write(directory, "host-probe.jar", hostEntries);

        Map<String, byte[]> artifactClasses = new LinkedHashMap<>();
        artifactClasses.put(PLUGIN_INTERNAL, pluginClass());
        artifactClasses.put(REGISTRY_INTERNAL, registryClass());
        artifactClasses.put(USER_INTERNAL, userClass());
        Map<String, byte[]> jarEntries = new LinkedHashMap<>();
        jarEntries.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"hostid\",\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8));
        artifactClasses.forEach((internal, bytes) -> jarEntries.put(internal + ".class", bytes));
        Path jar = ModJarBuilder.write(directory, "hostid-probe.jar", jarEntries);

        // 插件在注入阶段装载：那时宿主还没建起来（生产顺序就是 open → InjectionWiring → HostClassLoader）。
        try (MixinPluginHost pluginHost = MixinPluginHost.open(jar, artifactClasses, "hostid-probe.jar", PLUGIN_NAME)) {
            assertTrue(pluginHost.available(), "插件必须建得起来: " + pluginHost.failureDetail());
            Class<?> pluginClass = MixinPluginHost.earlyDefinedClass(jar, PLUGIN_INTERNAL);
            assertNotNull(pluginClass, "插件类必须由早期加载器定义并登记");
            ClassLoader earlyLoader = pluginClass.getClassLoader();
            assertEquals("unimute-mixin-plugin", earlyLoader.getName(), "插件类必须住在早期加载器里");

            // 运行期：宿主加载器建起来并生效（openRemapped/open 的构造末尾登记为当前宿主）。
            try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of())) {
                assertSame(host, HostClassLoader.current(), "构造完成的宿主必须登记为当前宿主");
                Class<?> gameViaHost = Class.forName(GAME_NAME, false, host);
                assertSame(host, gameViaHost.getClassLoader(), "净版类由宿主定义（独占前缀）");

                // 早期加载器解析同一个宿主类型：必须是宿主那一份，不能是 app 那一份、也不能是第三份。
                Class<?> gameViaEarly = Class.forName(GAME_NAME, false, earlyLoader);
                assertSame(gameViaHost, gameViaEarly,
                        "早期加载器定义的类解析宿主类型必须拿到宿主那一份 Class（否则签名类型两个 Class 对象 → LinkageError）");
                assertSame(host, gameViaEarly.getClassLoader(), "这个类型只能由宿主类加载器定义");

                // 签名里带宿主类型的制品类：经早期加载器定义后，方法返回类型同样是宿主那一份。
                Class<?> registry = Class.forName(REGISTRY_NAME, true, earlyLoader);
                assertSame(earlyLoader, registry.getClassLoader());
                Method wrap = registry.getDeclaredMethod("wrap", Object.class);
                assertSame(gameViaHost, wrap.getReturnType(),
                        "早期加载器定义的方法签名里的宿主类型必须是宿主那一份");
                assertEquals("host", gameViaHost.getField("MARKER").get(null));

                // 运行期模组加载器（父 = 宿主）：整只模组的类交给早期加载器定义，签名解析同样落在宿主那一份。
                try (ModClassLoader mod = ModClassLoader.open("hostid", jar, host)) {
                    Class<?> user = Class.forName(USER_NAME, true, mod);
                    assertSame(earlyLoader, user.getClassLoader(), "整只模组归早期加载器定义");
                    Field held = user.getDeclaredField("held");
                    assertSame(gameViaHost, held.getType(),
                            "运行期定义的模组类，字段类型必须是宿主那一份（Codec 两个 Class 对象就炸在这里）");
                    assertSame(gameViaHost, user.getDeclaredMethod("call").getReturnType(),
                            "运行期定义的模组类，方法签名类型必须是宿主那一份");
                    assertSame(gameViaHost, Class.forName(GAME_NAME, false, mod),
                            "运行期模组加载器解析宿主类型仍得到宿主那一份");
                }
            }
            assertNull(HostClassLoader.current(), "宿主关闭后不得再被当作当前宿主引用");
        }
    }

    /** {@code public class net.minecraft.class_9001 { public static final String MARKER = "host"; }} */
    private static byte[] gameClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, GAME_INTERNAL, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "MARKER", "Ljava/lang/String;",
                null, "host").visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code public final class hostid.Registry { public static net.minecraft.class_9001 wrap(Object o) { return null; } }} */
    private static byte[] registryClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, REGISTRY_INTERNAL, null,
                "java/lang/Object", null);
        MethodVisitor wrap = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "wrap",
                "(Ljava/lang/Object;)L" + GAME_INTERNAL + ";", null, null);
        wrap.visitCode();
        wrap.visitInsn(Opcodes.ACONST_NULL);
        wrap.visitInsn(Opcodes.ARETURN);
        wrap.visitMaxs(1, 1);
        wrap.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code public class hostid.User {
     *     public net.minecraft.class_9001 held;
     *     public net.minecraft.class_9001 call() { return Registry.wrap(this); }
     * }}
     */
    private static byte[] userClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, USER_INTERNAL, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "held", "L" + GAME_INTERNAL + ";", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor call = writer.visitMethod(Opcodes.ACC_PUBLIC, "call", "()L" + GAME_INTERNAL + ";", null, null);
        call.visitCode();
        call.visitVarInsn(Opcodes.ALOAD, 0);
        call.visitMethodInsn(Opcodes.INVOKESTATIC, REGISTRY_INTERNAL, "wrap",
                "(Ljava/lang/Object;)L" + GAME_INTERNAL + ";", false);
        call.visitInsn(Opcodes.ARETURN);
        call.visitMaxs(0, 0);
        call.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 只满足 IMixinConfigPlugin 接口最小形状的插件类：本用例只关心「它由谁定义、它解析到的宿主类型是哪一份」。 */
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
}
