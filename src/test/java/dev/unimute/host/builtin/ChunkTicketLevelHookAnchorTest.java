package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
 * {@link ChunkTicketLevelHook} 的判据：**正例证明四个实参各就各位（级别顺序、holder 身份、level 正是
 * {@code ChunkMap} 的那一格）；两条缺口例证明「锚点不在」与「{@code @Shadow} 绑定不到」都是带码拒绝，
 * 不静默。**
 *
 * <p>这条的错法：
 *
 * <ol>
 *   <li><b>old/new 级别顺序反了</b>：订阅者按 {@code getOldLevel()/getNewLevel()} 分支时会把加载/卸载判反；</li>
 *   <li><b>level 传错</b>：传玩家维度或 null——{@code @Shadow} 绑不到时必须拒绝，不许给 null；</li>
 *   <li><b>锚在 put 上</b>：会比上游早三条指令（脏标记还没置），所以本条锚 {@code putfield field_17222}。</li>
 * </ol>
 */
class ChunkTicketLevelHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.ChunkTicketLevelHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_3898";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String LEVEL = "net.minecraft.class_3218";
    private static final String HOLDER = "net.minecraft.class_3193";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');

    private static final String TARGET_METHOD = "method_17217";
    private static final String TARGET_DESCRIPTOR =
            "(JIL" + internal(HOLDER) + ";I)L" + internal(HOLDER) + ";";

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
    void dispatchesWithTheHolderAndBothLevelsInOrder() throws Exception {
        Map<String, byte[]> classes = fixture(host(true, true));
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "锚点必须正好应用一处：" + outcome.ledger());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());

        FixtureLoader loader = new FixtureLoader(classes, transformed);
        invoke(loader, 3, 9);

        assertEquals(1, loader.dispatchCount(), "落点必须派发且只派发一次");
        assertSame(loader.chunkMapLevel(), loader.lastLevel(),
                "第一个实参必须是 ChunkMap 的 field_17214（@Shadow 绑到的那一格），不是 null");
        assertEquals(42L, loader.lastChunkPos(), "ChunkPos 原样带出");
        assertEquals(3, loader.lastOldLevel(), "oldLevel 原样带出");
        assertEquals(9, loader.lastNewLevel(), "newLevel 原样带出（顺序反了这里会红）");
        assertSame(loader.holder(), loader.lastHolder(), "holder 必须是这一次落表的那个实例");
    }

    @Test
    void aShadowThatCannotBindIsACodedRefusal() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(true, false)));
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "目标类没有这个字段时必须拒绝，不许给 null: " + outcome.ledger());
        assertTrue(refused.get(0).code().contains("SHADOW"),
                "@Shadow 绑不到要有自己的码（MERGE_SHADOW_MEMBER_ABSENT 一族）: " + refused.get(0));
    }

    @Test
    void withoutTheTargetMethodNothingIsDispatched() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(false, true)));
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "目标方法名对不上时不许报 APPLIED: " + outcome.ledger());
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "目标成员不存在必须落一行拒绝台账: " + outcome.ledger());
        assertEquals("TARGET_MEMBER_UNRESOLVED", refused.get(0).code(),
                "码要说清「这个类里没有这个方法」: " + refused.get(0));

        FixtureLoader loader = new FixtureLoader(fixture(host(false, true)),
                outcome.transformedClasses().get(HOST_INTERNAL));
        invoke(loader, 3, 9);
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

    private static Map<String, byte[]> fixture(byte[] hostBytes) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(internal(LEVEL), plain(LEVEL));
        classes.put(internal(HOLDER), plain(HOLDER));
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static void invoke(FixtureLoader loader, int oldLevel, int newLevel) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Method method = host.getMethod(loader.methodName(), long.class, int.class, loader.loadClass(HOLDER),
                int.class);
        Object instance = host.getConstructor().newInstance();
        loader.rememberHost(instance);
        method.invoke(instance, 42L, newLevel, loader.holder(), oldLevel);
    }

    /** 宿主：{@code field_17222} 置真之后返回 holder——锚点就在这一条 putfield 之后。 */
    private static byte[] host(boolean withAnchor, boolean withShadowField) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "field_17222", "Z", null, null).visitEnd();
        if (withShadowField) {
            writer.visitField(Opcodes.ACC_PUBLIC, "field_17214", "L" + internal(LEVEL) + ";", null, null)
                    .visitEnd();
        }
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        if (withShadowField) {
            ctor.visitVarInsn(Opcodes.ALOAD, 0);
            ctor.visitTypeInsn(Opcodes.NEW, internal(LEVEL));
            ctor.visitInsn(Opcodes.DUP);
            ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(LEVEL), "<init>", "()V", false);
            ctor.visitFieldInsn(Opcodes.PUTFIELD, HOST_INTERNAL, "field_17214", "L" + internal(LEVEL) + ";");
        }
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC,
                withAnchor ? TARGET_METHOD : "method_marker", TARGET_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitInsn(Opcodes.ICONST_1);
        method.visitFieldInsn(Opcodes.PUTFIELD, HOST_INTERNAL, "field_17222", "Z");
        method.visitVarInsn(Opcodes.ALOAD, 4);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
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
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "level", "L" + internal(LEVEL) + ";", null, null)
                .visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "chunkPos", "J", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "oldLevel", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "newLevel", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "holder", "L" + internal(HOLDER) + ";", null, null)
                .visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "fireChunkTicketLevelUpdated",
                "(L" + internal(LEVEL) + ";JIIL" + internal(HOLDER) + ";)V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "level", "L" + internal(LEVEL) + ";");
        method.visitVarInsn(Opcodes.LLOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "chunkPos", "J");
        method.visitVarInsn(Opcodes.ILOAD, 3);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "oldLevel", "I");
        method.visitVarInsn(Opcodes.ILOAD, 4);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "newLevel", "I");
        method.visitVarInsn(Opcodes.ALOAD, 5);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "holder", "L" + internal(HOLDER) + ";");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String internal(String dotted) {
        return dotted.replace('.', '/');
    }

    private static final class FixtureLoader extends ClassLoader {
        private final Map<String, byte[]> definitions = new LinkedHashMap<>();
        private final String methodName;
        private final Object holder;
        private Object hostInstance;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(ChunkTicketLevelHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
            }
            try {
                this.holder = loadClass(HOLDER).getConstructor().newInstance();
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

        Object holder() {
            return holder;
        }

        void rememberHost(Object instance) {
            this.hostInstance = instance;
        }

        Object chunkMapLevel() throws Exception {
            return loadClass(HOST).getField("field_17214").get(hostInstance);
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastLevel() throws Exception {
            return loadClass(DISPATCHER).getField("level").get(null);
        }

        long lastChunkPos() throws Exception {
            return loadClass(DISPATCHER).getField("chunkPos").getLong(null);
        }

        int lastOldLevel() throws Exception {
            return loadClass(DISPATCHER).getField("oldLevel").getInt(null);
        }

        int lastNewLevel() throws Exception {
            return loadClass(DISPATCHER).getField("newLevel").getInt(null);
        }

        Object lastHolder() throws Exception {
            return loadClass(DISPATCHER).getField("holder").get(null);
        }
    }

    private static byte[] readHookBytes() throws Exception {
        try (InputStream in = ChunkTicketLevelHookAnchorTest.class.getClassLoader()
                .getResourceAsStream(HOOK_INTERNAL + ".class")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path compiled = Path.of(java.net.URI.create(
                ChunkTicketLevelHookAnchorTest.class.getProtectionDomain().getCodeSource().getLocation().toString()))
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
