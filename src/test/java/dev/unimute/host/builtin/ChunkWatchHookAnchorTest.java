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
 * {@link ChunkWatchHook} 的锚点判据：**正例证明「区块包与实体追踪都发完之后」派发、携带的是那个 LevelChunk
 * 与它所属的 ServerLevel；反例证明锚点不在时一条都不派发。**
 *
 * <p>这条的错法：
 *
 * <ol>
 *   <li><b>锚点选在条件分支里的 INVOKE</b>：{@code updatePlayerStatus} 里每一条
 *       {@code ServerGamePacketListenerImpl.method_14364} 都在「有没有实体要发」的循环体里，
 *       拿它当锚点会让事件随分支条件时有时无；上游用的是方法末尾唯一的那条 {@code return}。</li>
 *   <li><b>只带 ChunkPos</b>：事件要的是 {@code LevelChunk}（订阅者要从区块里读方块实体），
 *       ChunkPos 拿不到内容。</li>
 *   <li><b>Level 取错</b>：第三参必须是这个区块所属的 {@code ServerLevel}，不是玩家当下的维度。</li>
 * </ol>
 *
 * <p>合成宿主逐条复刻编译视图 {@code class_3898#method_18715} 的末尾形态：先发区块包（这里用
 * {@code MutableObject.setValue} 代表）、在区块上落一个「包已发」的标记，然后 {@code return}。
 * 派发替身读到的标记必须已经是 {@code true}——这就是「事件在发送之后」的硬读数。
 */
class ChunkWatchHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.ChunkWatchHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_3898";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String PLAYER = "net.minecraft.class_3222";
    private static final String CHUNK = "net.minecraft.class_2818";
    private static final String LEVEL = "net.minecraft.class_1937";
    private static final String SERVER_LEVEL = "net.minecraft.class_3218";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');
    private static final String MUTABLE = "org/apache/commons/lang3/mutable/MutableObject";

    private static final String TARGET_METHOD = "method_18715";
    private static final String TARGET_DESCRIPTOR =
            "(L" + internal(PLAYER) + ";L" + MUTABLE + ";L" + internal(CHUNK) + ";)V";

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
    void dispatchesAtTheEndWithTheChunkAndItsServerLevel() throws Exception {
        FixtureLoader loader = run(host(true));

        assertEquals(1, loader.dispatchCount(), "落点必须派发且只派发一次");
        Object chunk = loader.lastChunk();
        assertSame(loader.chunkArgument(), chunk, "事件携带的必须是这个方法正在处理的 LevelChunk");
        assertSame(loader.chunkLevel(), loader.lastLevel(), "第三参必须是这个区块所属的 ServerLevel");
        assertTrue(loader.chunkMarkedSent(),
                "派发时刻必须在区块包发完之后：替身读到的「已发」标记是 " + loader.chunkMarkedSent());
    }

    @Test
    void withoutTheTargetMethodNothingIsDispatched() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(false)));
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "目标方法名对不上时不许报 APPLIED: " + outcome.ledger());
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "目标成员不存在必须落一行拒绝台账，不许静默: " + outcome.ledger());
        assertEquals("TARGET_MEMBER_UNRESOLVED", refused.get(0).code(),
                "码要说清「这个类里没有这个方法」，而不是零匹配: " + refused.get(0));

        FixtureLoader loader = new FixtureLoader(fixture(host(false)), outcome.transformedClasses().get(HOST_INTERNAL));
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
        classes.put(internal(LEVEL), plain(LEVEL, null));
        classes.put(internal(SERVER_LEVEL), plain(SERVER_LEVEL, LEVEL));
        classes.put(internal(PLAYER), plain(PLAYER, null));
        classes.put(internal(CHUNK), chunk());
        classes.put(MUTABLE, mutable());
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static void invoke(FixtureLoader loader) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Class<?> mutableType = loader.loadClass(MUTABLE.replace('/', '.'));
        Method method = host.getMethod(loader.targetMethod(), loader.loadClass(PLAYER), mutableType,
                loader.loadClass(CHUNK));
        method.invoke(host.getConstructor().newInstance(),
                loader.loadClass(PLAYER).getConstructor().newInstance(),
                mutableType.getConstructor().newInstance(),
                loader.chunkArgument());
    }

    /** 宿主：先「发区块包」（setValue）、在区块上落「已发」标记，然后 return。 */
    private static byte[] host(boolean realName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null,
                "java/lang/Object", null);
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
        method.visitVarInsn(Opcodes.ALOAD, 2);
        method.visitLdcInsn("chunk-packet");
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, MUTABLE, "setValue", "(Ljava/lang/Object;)V", false);
        method.visitVarInsn(Opcodes.ALOAD, 3);
        method.visitInsn(Opcodes.ICONST_1);
        method.visitFieldInsn(Opcodes.PUTFIELD, internal(CHUNK), "sent", "Z");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** LevelChunk 替身：带一个所属维度与「包已发」标记，{@code method_12200()} 就是 getLevel()。 */
    private static byte[] chunk() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(CHUNK), null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "sent", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PRIVATE, "level", "L" + internal(LEVEL) + ";", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, internal(SERVER_LEVEL));
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(SERVER_LEVEL), "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, internal(CHUNK), "level", "L" + internal(LEVEL) + ";");
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor getLevel = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_12200", "()L" + internal(LEVEL) + ";",
                null, null);
        getLevel.visitCode();
        getLevel.visitVarInsn(Opcodes.ALOAD, 0);
        getLevel.visitFieldInsn(Opcodes.GETFIELD, internal(CHUNK), "level", "L" + internal(LEVEL) + ";");
        getLevel.visitInsn(Opcodes.ARETURN);
        getLevel.visitMaxs(0, 0);
        getLevel.visitEnd();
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

    private static byte[] plain(String name, String superName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(name), null,
                superName == null ? "java/lang/Object" : internal(superName), null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, superName == null ? "java/lang/Object" : internal(superName),
                "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 派发替身：记下谁进来了，并如实抄下「进来时区块上的已发标记」。 */
    private static byte[] dispatcher() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, DISPATCHER_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastChunk", "L" + internal(CHUNK) + ";", null,
                null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastLevel", "L" + internal(SERVER_LEVEL) + ";",
                null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "chunkSent", "Z", null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "fireChunkWatch",
                "(L" + internal(PLAYER) + ";L" + internal(CHUNK) + ";L" + internal(SERVER_LEVEL) + ";)V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastChunk", "L" + internal(CHUNK) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 2);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastLevel", "L" + internal(SERVER_LEVEL) + ";");
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.GETFIELD, internal(CHUNK), "sent", "Z");
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "chunkSent", "Z");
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
        private final Object chunk;
        private final String targetMethod;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(ChunkWatchHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
            }
            this.targetMethod = definitions.containsKey(HOST_INTERNAL)
                    && classes.get(HOST_INTERNAL) != null
                    && hasTargetMethod(classes.get(HOST_INTERNAL)) ? TARGET_METHOD : "method_marker";
            try {
                this.chunk = loadClass(CHUNK).getConstructor().newInstance();
            } catch (ReflectiveOperationException failed) {
                throw new IllegalStateException("夹具装载失败", failed);
            }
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

        Object chunkArgument() {
            return chunk;
        }

        String targetMethod() {
            return targetMethod;
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastChunk() throws Exception {
            return loadClass(DISPATCHER).getField("lastChunk").get(null);
        }

        Object lastLevel() throws Exception {
            return loadClass(DISPATCHER).getField("lastLevel").get(null);
        }

        boolean chunkMarkedSent() throws Exception {
            return loadClass(DISPATCHER).getField("chunkSent").getBoolean(null);
        }

        Object chunkLevel() throws Exception {
            return chunk.getClass().getMethod("method_12200").invoke(chunk);
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        // 先走 classpath 资源，再走编译产物目录：**不加载钩子类本身**——它的签名里有
        // org.apache.commons.lang3.mutable.MutableObject，而测试运行期不该为了读一份字节把它拉进来。
        try (InputStream in = ChunkWatchHookAnchorTest.class.getClassLoader().getResourceAsStream(HOOK_INTERNAL + ".class")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path compiled = Path.of(java.net.URI.create(
                ChunkWatchHookAnchorTest.class.getProtectionDomain().getCodeSource().getLocation().toString()))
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
