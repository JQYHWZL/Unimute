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
 * {@link ChunkUnWatchHook} 的锚点判据：**正例证明只在「真的停止追踪」那条路上派发、带的是那次调用的
 * ChunkPos 与玩家所在 ServerLevel；反例证明「维度不符提前 return」那条路上一条都不派发；第二条反例证明
 * 锚点指令不在时不派发。**
 *
 * <p>为什么反例里要有「提前 return」：{@code updateChunkTracking} 有<b>两条</b> {@code return}，
 * 如果实现图省事写成 {@code @At("RETURN")}，事件就会在「玩家不在本维度」那条上带着一个没被处理的
 * ChunkPos 派发——订阅者会以为区块被卸载了。这条反例就是钉这个的：同一份字节，只把
 * {@code mismatch} 置真，派发计数必须是 0。
 */
class ChunkUnWatchHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.ChunkUnWatchHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_3898";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String PLAYER = "net.minecraft.class_3222";
    private static final String CHUNK_POS = "net.minecraft.class_1923";
    private static final String SERVER_LEVEL = "net.minecraft.class_3218";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');
    private static final String MUTABLE = "org/apache/commons/lang3/mutable/MutableObject";

    private static final String TARGET_METHOD = "method_17241";
    private static final String TARGET_DESCRIPTOR = "(L" + internal(PLAYER) + ";L" + internal(CHUNK_POS) + ";L"
            + MUTABLE + ";ZZ)V";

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
    void dispatchesOnlyOnTheRealUntrackPath() throws Exception {
        FixtureLoader loader = run(host(true, true), false);

        assertEquals(1, loader.dispatchCount(), "真的停止追踪时派发一次");
        assertSame(loader.chunkPos(), loader.lastChunkPos(), "事件携带的必须是这次调用的 ChunkPos");
        assertSame(loader.serverLevel(), loader.lastLevel(), "第三参必须是玩家所在的 ServerLevel");
        assertEquals(1, loader.untrackCalls(), "未取消的原版路径必须照旧执行 untrackChunk");
        assertTrue(loader.playerUntrackedAtDispatch(),
                "派发时刻必须在 untrackChunk 之后：替身读到的「已停止追踪」标记是 "
                        + loader.playerUntrackedAtDispatch());
    }

    @Test
    void theEarlyReturnPathDispatchesNothing() throws Exception {
        FixtureLoader loader = run(host(true, true), true);

        assertEquals(0, loader.untrackCalls(), "维度不符时原版直接 return，不会调 untrackChunk");
        assertEquals(0, loader.dispatchCount(),
                "维度不符那条 return 上不许派发——@At(\"RETURN\") 在这里会误伤");
    }

    @Test
    void withoutTheAnchorInstructionNothingIsDispatched() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(false, true)));
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "锚点指令不在时不许报 APPLIED: " + outcome.ledger());
        assertEquals(1, outcome.of(InjectionEngine.Status.SKIPPED).size(),
                "零匹配必须落一行台账（require 缺省 0），不许静默: " + outcome.ledger());

        FixtureLoader loader = new FixtureLoader(fixture(host(false, true)),
                outcome.transformedClasses().get(HOST_INTERNAL));
        invoke(loader, false);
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

    private static FixtureLoader run(byte[] hostBytes, boolean mismatch) throws Exception {
        Map<String, byte[]> classes = fixture(hostBytes);
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "锚点必须正好应用一处：" + outcome.ledger());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());
        FixtureLoader loader = new FixtureLoader(classes, transformed);
        invoke(loader, mismatch);
        return loader;
    }

    private static Map<String, byte[]> fixture(byte[] hostBytes) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(internal(SERVER_LEVEL), plain(SERVER_LEVEL));
        classes.put(internal(CHUNK_POS), plain(CHUNK_POS));
        classes.put(internal(PLAYER), player());
        classes.put(MUTABLE, mutable());
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static void invoke(FixtureLoader loader, boolean mismatch) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Class<?> mutableType = loader.loadClass(MUTABLE.replace('/', '.'));
        Method method = host.getMethod(TARGET_METHOD, loader.loadClass(PLAYER), loader.loadClass(CHUNK_POS),
                mutableType, boolean.class, boolean.class);
        Object instance = host.getConstructor().newInstance();
        host.getField("mismatch").setBoolean(instance, mismatch);
        method.invoke(instance, loader.player(), loader.chunkPos(),
                mutableType.getConstructor().newInstance(), true, false);
    }

    /** 宿主：两条 return——维度不符提前走人；否则 untrackChunk 后返回（锚点在这条路上）。 */
    private static byte[] host(boolean withAnchor, boolean withMetadata) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "mismatch", "Z", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, TARGET_METHOD, TARGET_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, HOST_INTERNAL, "mismatch", "Z");
        org.objectweb.asm.Label early = new org.objectweb.asm.Label();
        method.visitJumpInsn(Opcodes.IFEQ, early);
        method.visitInsn(Opcodes.RETURN);
        method.visitLabel(early);

        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitVarInsn(Opcodes.ALOAD, 2);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(PLAYER),
                withAnchor ? "method_14246" : "method_marker", "(L" + internal(CHUNK_POS) + ";)V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 玩家替身：untrackChunk 计数、serverLevel 固定一个实例。 */
    private static byte[] player() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(PLAYER), null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "untrackCalls", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC, "untracked", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PRIVATE, "level", "L" + internal(SERVER_LEVEL) + ";", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, internal(SERVER_LEVEL));
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(SERVER_LEVEL), "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, internal(PLAYER), "level", "L" + internal(SERVER_LEVEL) + ";");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor untrack = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_14246",
                "(L" + internal(CHUNK_POS) + ";)V", null, null);
        untrack.visitCode();
        untrack.visitFieldInsn(Opcodes.GETSTATIC, internal(PLAYER), "untrackCalls", "I");
        untrack.visitInsn(Opcodes.ICONST_1);
        untrack.visitInsn(Opcodes.IADD);
        untrack.visitFieldInsn(Opcodes.PUTSTATIC, internal(PLAYER), "untrackCalls", "I");
        untrack.visitVarInsn(Opcodes.ALOAD, 0);
        untrack.visitInsn(Opcodes.ICONST_1);
        untrack.visitFieldInsn(Opcodes.PUTFIELD, internal(PLAYER), "untracked", "Z");
        untrack.visitInsn(Opcodes.RETURN);
        untrack.visitMaxs(0, 0);
        untrack.visitEnd();

        MethodVisitor marker = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_marker",
                "(L" + internal(CHUNK_POS) + ";)V", null, null);
        marker.visitCode();
        marker.visitInsn(Opcodes.RETURN);
        marker.visitMaxs(0, 0);
        marker.visitEnd();

        MethodVisitor level = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_51469",
                "()L" + internal(SERVER_LEVEL) + ";", null, null);
        level.visitCode();
        level.visitVarInsn(Opcodes.ALOAD, 0);
        level.visitFieldInsn(Opcodes.GETFIELD, internal(PLAYER), "level", "L" + internal(SERVER_LEVEL) + ";");
        level.visitInsn(Opcodes.ARETURN);
        level.visitMaxs(0, 0);
        level.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }


    /** {@code MutableObject} 替身：CI 的测试编译路径上没有 commons-lang3，锚点匹配只认描述符。
     *
     * <p><b>风险（写给后来者）</b>：这里在 {@code org.apache.commons.lang3.mutable} 包下定义了一个<b>同名类</b>。
     * 一旦有人把 commons-lang3 真的加进 {@code testImplementation}，同一次运行里就会有两个
     * {@code MutableObject}：这份用例之所以仍然正确，唯一依据是<b>夹具装载器子优先</b>
     * （{@code FixtureLoader.loadClass} 先查 {@code definitions} 再委托父加载器）。谁把那条子优先拿掉，
     * 或者把 {@code targets} 里 {@code MUTABLE} 这条定义删掉，这条用例就会在加载器边界上给出误判——
     * 那时它不是「测试更真了」，而是它验的已经不是产品匹配的那份字节。
     *
     * <p>main 里 commons-lang3 是 {@code compileOnly}，测试 classpath 上没有它；这条用例只需要
     * 「有个 setValue 方法可调」。所以这里合成同名类，夹具装载器子优先定义它——产品目标描述符与它逐字相同
     * （{@code Lorg/apache/commons/lang3/mutable/MutableObject;}），锚点匹配走描述符，不需要真库在场。
     */
    private static byte[] mutable() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MUTABLE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "value", "Ljava/lang/Object;", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor set = writer.visitMethod(Opcodes.ACC_PUBLIC, "setValue", "(Ljava/lang/Object;)V", null, null);
        set.visitCode();
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitVarInsn(Opcodes.ALOAD, 1);
        set.visitFieldInsn(Opcodes.PUTFIELD, MUTABLE, "value", "Ljava/lang/Object;");
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
        MethodVisitor get = writer.visitMethod(Opcodes.ACC_PUBLIC, "getValue", "()Ljava/lang/Object;", null, null);
        get.visitCode();
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, MUTABLE, "value", "Ljava/lang/Object;");
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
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
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastPos", "L" + internal(CHUNK_POS) + ";", null,
                null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastLevel", "L" + internal(SERVER_LEVEL) + ";",
                null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "playerUntracked", "Z", null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "fireChunkUnWatch",
                "(L" + internal(PLAYER) + ";L" + internal(CHUNK_POS) + ";L" + internal(SERVER_LEVEL) + ";)V", null,
                null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastPos", "L" + internal(CHUNK_POS) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 2);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastLevel",
                "L" + internal(SERVER_LEVEL) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, internal(PLAYER), "untracked", "Z");
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "playerUntracked", "Z");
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
        private final Object player;
        private final Object chunkPos;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(ChunkUnWatchHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
            }
            try {
                this.player = loadClass(PLAYER).getConstructor().newInstance();
                this.chunkPos = loadClass(CHUNK_POS).getConstructor().newInstance();
            } catch (ReflectiveOperationException failed) {
                throw new IllegalStateException("夹具装载失败", failed);
            }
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

        Object player() {
            return player;
        }

        Object chunkPos() {
            return chunkPos;
        }

        Object serverLevel() throws Exception {
            return player.getClass().getMethod("method_51469").invoke(player);
        }

        int untrackCalls() throws Exception {
            return loadClass(PLAYER).getField("untrackCalls").getInt(null);
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastChunkPos() throws Exception {
            return loadClass(DISPATCHER).getField("lastPos").get(null);
        }

        Object lastLevel() throws Exception {
            return loadClass(DISPATCHER).getField("lastLevel").get(null);
        }

        boolean playerUntrackedAtDispatch() throws Exception {
            return loadClass(DISPATCHER).getField("playerUntracked").getBoolean(null);
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        // 先走 classpath 资源，再走编译产物目录：**不加载钩子类本身**——它的签名里有
        // org.apache.commons.lang3.mutable.MutableObject，而测试运行期不该为了读一份字节把它拉进来。
        try (InputStream in = ChunkUnWatchHookAnchorTest.class.getClassLoader().getResourceAsStream(HOOK_INTERNAL + ".class")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path compiled = Path.of(java.net.URI.create(
                ChunkUnWatchHookAnchorTest.class.getProtectionDomain().getCodeSource().getLocation().toString()))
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
