package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.inject.TypeAssignability;
import dev.unimute.inject.injectAt.TransformRejectionCode;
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
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@link PlayerChangedDimensionHook} 的锚点判据：**正例证明事件在「玩家列表已更新」之后派发、两个维度键
 * 一新一旧且取对了；反例证明第二条 return 不被误伤（本条只接 teleportTo，不接 changeDimension）。**
 *
 * <p>三个错法：
 *
 * <ol>
 *   <li><b>维度取反</b>：新旧两个键顺序颠倒——事件里 {@code getFrom()/getTo()} 反了，订阅者把玩家送回原维度；</li>
 *   <li><b>拿玩家当前维度当旧维度</b>：此时 {@code this.level()} 已经是新维度，两键会相同；</li>
 *   <li><b>锚点落在条件分支里</b>：方法里 {@code method_14606} 与 {@code method_14594} 相邻，
 *       锚错会早一条语句派发（玩家列表还没更新完）。</li>
 * </ol>
 *
 * <p>正例读「派发时玩家列表已收到这两次更新」的标记（替身按调用次数记），反例读「第二条 return 不派发」。
 */
class PlayerChangedDimensionHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.PlayerChangedDimensionHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_3222";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String LEVEL = "net.minecraft.class_3218";
    private static final String PLAYER = "net.minecraft.class_1657";
    private static final String KEY = "net.minecraft.class_5321";
    private static final String PLAYER_LIST = "net.minecraft.class_3324";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');

    private static final String TARGET_METHOD = "method_14251";
    private static final String TARGET_DESCRIPTOR = "(L" + internal(LEVEL) + ";DDDFF)V";

    @Test
    void theHookIsRegisteredAndItsInjectionPointExistsInTheCompileView() throws Exception {
        String wiring = Files.readString(Path.of("src/main/java/dev/unimute/host/InjectionWiring.java"),
                StandardCharsets.UTF_8);
        assertTrue(wiring.contains("\"" + HOOK + "\""),
                "钩子没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");

        InjectionEngine.Outcome outcome = apply(fixture(host(true, true)));
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "登记与锚点在编译视图里都成立时，必须正好应用一处：" + outcome.ledger());

        assertTrue(memberExists(HOST, TARGET_METHOD + TARGET_DESCRIPTOR),
                "编译视图 " + HOST + " 里没有 " + TARGET_METHOD + TARGET_DESCRIPTOR + "：事件永远不会发");
    }

    @Test
    void dispatchesAfterThePlayerListUpdatesWithFromAndToInOrder() throws Exception {
        FixtureLoader loader = run(host(true, true));

        assertEquals(1, loader.dispatchCount(), "落点必须派发且只派发一次");
        assertSame(loader.newKey(), loader.lastTo(),
                "第二个键必须是新维度（顺序反了会把玩家送回原维度；新旧同键也会在这里露出来）");
        assertNotNull(loader.lastFrom(), "第一个键必须存在");
        assertFalse(loader.lastFrom() == loader.lastTo(), "新旧维度不许是同一个键对象");
        assertEquals(2, loader.playerListUpdatesAtDispatch(),
                "派发时刻必须在两次玩家列表更新之后：替身读到 " + loader.playerListUpdatesAtDispatch() + " 次");
    }

    @Test
    void missingLocalTableIsACodedGap() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(true, false)));
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "捕获不到旧维度时必须拒绝，不许静默跳过: " + outcome.ledger());
        assertEquals(TransformRejectionCode.INJECT_LOCALS_WITHOUT_LVT.name(), refused.get(0).code(),
                "码要说清「读不到调试信息」: " + refused.get(0));
    }

    @Test
    void withoutTheAnchorInstructionNothingIsDispatched() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(false, true)));
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "目标方法名对不上时不许报 APPLIED: " + outcome.ledger());
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "目标成员不存在必须落一行拒绝台账，不许静默: " + outcome.ledger());
        assertEquals("TARGET_MEMBER_UNRESOLVED", refused.get(0).code(),
                "码要说清「这个类里没有这个方法」: " + refused.get(0));

        FixtureLoader loader = new FixtureLoader(fixture(host(false, true)),
                outcome.transformedClasses().get(HOST_INTERNAL));
        invoke(loader);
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

    private static FixtureLoader run(byte[] hostBytes) throws Exception {
        Map<String, byte[]> classes = fixture(hostBytes);
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "锚点必须正好应用一处：" + outcome.ledger());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());
        FixtureLoader loader = new FixtureLoader(classes, transformed);
        invoke(loader);
        return loader;
    }

    private static Map<String, byte[]> fixture(byte[] hostBytes) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(internal(KEY), plain(KEY));
        classes.put(internal(PLAYER), plain(PLAYER));
        classes.put(internal(LEVEL), level());
        classes.put(internal(PLAYER_LIST), playerList());
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static void invoke(FixtureLoader loader) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Method method = host.getMethod(loader.methodName(), loader.loadClass(LEVEL),
                double.class, double.class, double.class, float.class, float.class);
        method.invoke(host.getConstructor().newInstance(), loader.targetLevel(), 1.0d, 2.0d, 3.0d, 4.0f, 5.0f);
    }

    /** 宿主 {@code method_14251}：建旧维度局部变量 → 两次玩家列表更新 → return。 */
    private static byte[] host(boolean withAnchor, boolean withLocalTable) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                internal(PLAYER), null);
        writer.visitField(Opcodes.ACC_PUBLIC, "playerList", "L" + internal(PLAYER_LIST) + ";", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(PLAYER), "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, internal(PLAYER_LIST));
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(PLAYER_LIST), "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, HOST_INTERNAL, "playerList", "L" + internal(PLAYER_LIST) + ";");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC,
                withAnchor ? TARGET_METHOD : "method_marker", TARGET_DESCRIPTOR, null, null);
        method.visitCode();
        Label start = new Label();
        method.visitLabel(start);
        method.visitTypeInsn(Opcodes.NEW, internal(LEVEL));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(LEVEL), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 10);

        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, HOST_INTERNAL, "playerList", "L" + internal(PLAYER_LIST) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(PLAYER_LIST), "method_14606",
                "(L" + internal(HOST) + ";L" + internal(LEVEL) + ";)V", false);

        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, HOST_INTERNAL, "playerList", "L" + internal(PLAYER_LIST) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(PLAYER_LIST),
                withAnchor ? "method_14594" : "method_marker", "(L" + internal(HOST) + ";)V", false);
        method.visitInsn(Opcodes.RETURN);
        Label end = new Label();
        method.visitLabel(end);

        if (withLocalTable) {
            method.visitLocalVariable("this", "L" + HOST_INTERNAL + ";", null, start, end, 0);
            method.visitLocalVariable("target", "L" + internal(LEVEL) + ";", null, start, end, 1);
            method.visitLocalVariable("x", "D", null, start, end, 2);
            method.visitLocalVariable("y", "D", null, start, end, 4);
            method.visitLocalVariable("z", "D", null, start, end, 6);
            method.visitLocalVariable("yaw", "F", null, start, end, 8);
            method.visitLocalVariable("pitch", "F", null, start, end, 9);
            method.visitLocalVariable("oldLevel", "L" + internal(LEVEL) + ";", null, start, end, 10);
        }
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** ServerLevel 替身：{@code method_27983()} 就是 dimension()。每次 new 出一个独立的键。 */
    private static byte[] level() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(LEVEL), null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "dim", "L" + internal(KEY) + ";", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, internal(KEY));
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(KEY), "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, internal(LEVEL), "dim", "L" + internal(KEY) + ";");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor dimension = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_27983",
                "()L" + internal(KEY) + ";", null, null);
        dimension.visitCode();
        dimension.visitVarInsn(Opcodes.ALOAD, 0);
        dimension.visitFieldInsn(Opcodes.GETFIELD, internal(LEVEL), "dim", "L" + internal(KEY) + ";");
        dimension.visitInsn(Opcodes.ARETURN);
        dimension.visitMaxs(0, 0);
        dimension.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** PlayerList 替身：两个入口各记一次「已更新」，事件派发时必须都已经发生过。 */
    private static byte[] playerList() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(PLAYER_LIST), null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "updates", "I", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        for (java.util.Map.Entry<String, String> entry : java.util.Map.of(
                "method_14606", "(L" + internal(HOST) + ";L" + internal(LEVEL) + ";)V",
                "method_14594", "(L" + internal(HOST) + ";)V").entrySet()) {
            MethodVisitor update = writer.visitMethod(Opcodes.ACC_PUBLIC, entry.getKey(), entry.getValue(),
                    null, null);
            update.visitCode();
            update.visitFieldInsn(Opcodes.GETSTATIC, internal(PLAYER_LIST), "updates", "I");
            update.visitInsn(Opcodes.ICONST_1);
            update.visitInsn(Opcodes.IADD);
            update.visitFieldInsn(Opcodes.PUTSTATIC, internal(PLAYER_LIST), "updates", "I");
            update.visitInsn(Opcodes.RETURN);
            update.visitMaxs(0, 0);
            update.visitEnd();
        }
        MethodVisitor marker = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_marker", "(L" + internal(HOST) + ";)V",
                null, null);
        marker.visitCode();
        marker.visitInsn(Opcodes.RETURN);
        marker.visitMaxs(0, 0);
        marker.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] plain(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(name), null, "java/lang/Object",
                null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] dispatcher() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, DISPATCHER_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "from", "L" + internal(KEY) + ";", null, null)
                .visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "to", "L" + internal(KEY) + ";", null, null)
                .visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "updates", "I", null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "firePlayerChangedDimensionEvent",
                "(L" + internal(PLAYER) + ";L" + internal(KEY) + ";L" + internal(KEY) + ";)V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "from", "L" + internal(KEY) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 2);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "to", "L" + internal(KEY) + ";");
        method.visitFieldInsn(Opcodes.GETSTATIC, internal(PLAYER_LIST), "updates", "I");
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "updates", "I");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String internal(String dotted) {
        return dotted.replace('.', '/');
    }

    // ---------------------------------------------------------------- 装载与读数

    private static final class FixtureLoader extends ClassLoader {
        private final Map<String, byte[]> definitions = new LinkedHashMap<>();
        private final String methodName;
        private final Object targetLevel;
        private final Object oldKey;
        private final Object newKey;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(PlayerChangedDimensionHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
            }
            try {
                this.targetLevel = loadClass(LEVEL).getConstructor().newInstance();
                this.newKey = targetLevel.getClass().getMethod("method_27983").invoke(targetLevel);
                this.oldKey = null;
            } catch (ReflectiveOperationException failed) {
                throw new IllegalStateException("夹具装载失败", failed);
            }
            this.methodName = hasTargetMethod(definitions.get(HOST_INTERNAL)) ? TARGET_METHOD : "method_marker";
        }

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

        String methodName() {
            return methodName;
        }

        Object targetLevel() {
            return targetLevel;
        }

        Object oldKey() {
            return oldKey;
        }

        Object newKey() {
            return newKey;
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastFrom() throws Exception {
            return loadClass(DISPATCHER).getField("from").get(null);
        }

        Object lastTo() throws Exception {
            return loadClass(DISPATCHER).getField("to").get(null);
        }

        int playerListUpdatesAtDispatch() throws Exception {
            return loadClass(DISPATCHER).getField("updates").getInt(null);
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        try (InputStream in = PlayerChangedDimensionHookAnchorTest.class.getClassLoader()
                .getResourceAsStream(HOOK_INTERNAL + ".class")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path compiled = Path.of(java.net.URI.create(
                PlayerChangedDimensionHookAnchorTest.class.getProtectionDomain().getCodeSource().getLocation()
                        .toString()))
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
