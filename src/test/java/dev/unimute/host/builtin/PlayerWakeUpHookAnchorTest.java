package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.inject.TypeAssignability;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@link PlayerWakeUpHook} 的锚点判据：**正例证明事件在方法体执行之前派发、两个布尔原样带出；
 * 反例证明目标方法不在时不派发（带码拒绝，不静默）。**
 *
 * <p>这条的错法只有一个方向，但很隐蔽：把锚点从 HEAD 挪到 RETURN，事件照样发一次、参数也对，
 * 只是订阅者读到的是**已经改完的状态**（床已清、动画包已发、`super.stopSleeping` 已跑）。
 * 所以正例要读「方法体是否已经跑过」这个标记——替身派发时它必须是 {@code false}。
 */
class PlayerWakeUpHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.PlayerWakeUpHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_1657";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');

    private static final String TARGET_METHOD = "method_7358";
    private static final String TARGET_DESCRIPTOR = "(ZZ)V";

    @Test
    void theHookIsRegisteredAndItsInjectionPointExistsInTheCompileView() throws Exception {
        String wiring = Files.readString(Path.of("src/main/java/dev/unimute/host/InjectionWiring.java"),
                StandardCharsets.UTF_8);
        assertTrue(wiring.contains("\"" + HOOK + "\""),
                "钩子没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");

        InjectionEngine.Outcome outcome = apply(fixture(host(true)));
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "登记与锚点在编译视图里都成立时，必须正好应用一处：" + outcome.ledger());

        assertTrue(memberExists(HOST, TARGET_METHOD + TARGET_DESCRIPTOR),
                "编译视图 " + HOST + " 里没有 " + TARGET_METHOD + TARGET_DESCRIPTOR + "：事件永远不会发");
    }

    @Test
    void dispatchesAtHeadBeforeTheBodyRuns() throws Exception {
        FixtureLoader loader = run(host(true), true, false);

        assertEquals(1, loader.dispatchCount(), "落点必须派发且只派发一次");
        assertFalse(loader.bodyRanAtDispatch(),
                "派发时刻必须在方法体执行之前（HEAD）：替身读到的「方法体已跑」标记是 "
                        + loader.bodyRanAtDispatch() + "——挪到 RETURN 就会变成 true");
        assertTrue(loader.lastWakeImmediately(), "第一个布尔必须原样带出");
        assertFalse(loader.lastUpdateLevel(), "第二个布尔必须原样带出（与第一个刻意取不同值）");
        assertTrue(loader.bodyRan(), "原版方法体本身必须照常执行");
    }

    @Test
    void theSecondArgumentIsCarriedIndependently() throws Exception {
        FixtureLoader loader = run(host(true), false, true);

        assertFalse(loader.lastWakeImmediately(), "第一个布尔跟着实参走");
        assertTrue(loader.lastUpdateLevel(), "第二个布尔跟着实参走（否则是常量假绿）");
    }

    @Test
    void withoutTheTargetMethodNothingIsDispatched() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(false)));
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "目标方法名对不上时不许报 APPLIED: " + outcome.ledger());
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "目标成员不存在必须落一行拒绝台账，不许静默: " + outcome.ledger());
        assertEquals("TARGET_MEMBER_UNRESOLVED", refused.get(0).code(),
                "码要说清「这个类里没有这个方法」: " + refused.get(0));

        FixtureLoader loader = new FixtureLoader(fixture(host(false)),
                outcome.transformedClasses().get(HOST_INTERNAL));
        invoke(loader, true, false);
        assertEquals(0, loader.dispatchCount(), "没有锚点就不许瞎派发");
    }

    // ---------------------------------------------------------------- 引擎夹具

    private static InjectionEngine.Outcome apply(Map<String, byte[]> classes) throws Exception {
        byte[] hookBytes = readHookBytes();
        return InjectionEngine.applyPerSource(
                List.of(new InjectionEngine.MixinSource(HOOK, hookBytes, 0)),
                new InjectionEngine.Targets(
                        Map.of(HOST_INTERNAL, classes.get(HOST_INTERNAL)),
                        Map.of(HOOK_INTERNAL, hookBytes))
                        .withTranslation(TargetNameTranslation.IDENTITY)
                        .withTypeAssignability(TypeAssignability.NONE),
                false);
    }

    private static FixtureLoader run(byte[] hostBytes, boolean wakeImmediately, boolean updateLevel)
            throws Exception {
        Map<String, byte[]> classes = fixture(hostBytes);
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "锚点必须正好应用一处：" + outcome.ledger());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());
        FixtureLoader loader = new FixtureLoader(classes, transformed);
        invoke(loader, wakeImmediately, updateLevel);
        return loader;
    }

    private static Map<String, byte[]> fixture(byte[] hostBytes) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static void invoke(FixtureLoader loader, boolean wakeImmediately, boolean updateLevel)
            throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Method method = host.getMethod(loader.methodName(), boolean.class, boolean.class);
        Object instance = host.getConstructor().newInstance();
        loader.rememberHost(instance);
        method.invoke(instance, wakeImmediately, updateLevel);
    }

    /** 宿主：先落「方法体已跑」标记，再返回。HEAD 派发时这个标记必须还是 false。 */
    private static byte[] host(boolean realName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "bodyRan", "Z", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, realName ? TARGET_METHOD : "method_marker",
                TARGET_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitInsn(Opcodes.ICONST_1);
        method.visitFieldInsn(Opcodes.PUTFIELD, HOST_INTERNAL, "bodyRan", "Z");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 派发替身：记下两个布尔，并读「派发那一刻方法体跑没跑」。 */
    private static byte[] dispatcher() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, DISPATCHER_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "wakeImmediately", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "updateLevel", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "bodyRan", "Z", null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onPlayerWakeup",
                "(L" + HOST_INTERNAL + ";ZZ)V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ILOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "wakeImmediately", "Z");
        method.visitVarInsn(Opcodes.ILOAD, 2);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "updateLevel", "Z");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, HOST_INTERNAL, "bodyRan", "Z");
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "bodyRan", "Z");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static final class FixtureLoader extends ClassLoader {
        private final Map<String, byte[]> definitions = new LinkedHashMap<>();
        private final String methodName;
        private Object hostInstance;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(PlayerWakeUpHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
            }
            this.methodName = hasTargetMethod(definitions.get(HOST_INTERNAL)) ? TARGET_METHOD : "method_marker";
        }

        /** 反例夹具里方法叫 {@code method_marker}：反射调用要跟着走，否则反例验的是「反射失败」。 */
        private static boolean hasTargetMethod(byte[] hostBytes) {
            boolean[] found = {false};
            new ClassReader(hostBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                        String[] exceptions) {
                    if (name.equals(TARGET_METHOD)) {
                        found[0] = true;
                    }
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return found[0];
        }

        String methodName() {
            return methodName;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    byte[] bytes = definitions.get(name.replace('.', '/'));
                    loaded = bytes == null
                            ? super.loadClass(name, false)
                            : defineClass(name, bytes, 0, bytes.length);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        boolean lastWakeImmediately() throws Exception {
            return loadClass(DISPATCHER).getField("wakeImmediately").getBoolean(null);
        }

        boolean lastUpdateLevel() throws Exception {
            return loadClass(DISPATCHER).getField("updateLevel").getBoolean(null);
        }

        boolean bodyRanAtDispatch() throws Exception {
            return loadClass(DISPATCHER).getField("bodyRan").getBoolean(null);
        }

        boolean bodyRan() throws Exception {
            return loadClass(HOST).getField("bodyRan").getBoolean(hostInstance);
        }

        void rememberHost(Object instance) {
            this.hostInstance = instance;
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        try (InputStream in = PlayerWakeUpHookAnchorTest.class.getClassLoader()
                .getResourceAsStream(HOOK_INTERNAL + ".class")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path compiled = Path.of(java.net.URI.create(
                PlayerWakeUpHookAnchorTest.class.getProtectionDomain().getCodeSource().getLocation().toString()))
                .resolve(HOOK_INTERNAL + ".class");
        assertTrue(Files.isRegularFile(compiled), "读不到 " + HOOK + " 的字节：这条用例会变成假绿");
        return Files.readAllBytes(compiled);
    }

    private static boolean memberExists(String internalName, String nameAndDescriptor) throws Exception {
        int paren = nameAndDescriptor.indexOf('(');
        String name = nameAndDescriptor.substring(0, paren);
        String descriptor = nameAndDescriptor.substring(paren);
        Path jar = Path.of("libs/minecraft-1.20.1-intermediary.jar");
        assertTrue(Files.isRegularFile(jar), "编译视图 jar 不在：" + jar);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(internalName.replace('.', '/') + ".class");
            assertNotNull(entry, "编译视图里没有类 " + internalName);
            byte[] bytes;
            try (InputStream in = zip.getInputStream(entry)) {
                bytes = in.readAllBytes();
            }
            Map<String, Boolean> seen = new LinkedHashMap<>();
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature,
                        String[] exceptions) {
                    seen.put(method + desc, true);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return seen.containsKey(name + descriptor);
        }
    }
}
