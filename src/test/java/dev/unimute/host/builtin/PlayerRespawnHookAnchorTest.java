package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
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
 * {@link PlayerRespawnHook} 的锚点判据：**正例证明「在 setHealth 之后、那一刻」真的派发且携带的是新玩家；
 * 反例证明「锚点指令不在时」一条都不派发；第三例证明「捕获不到局部变量」是带码缺口而不是静默跳过。**
 *
 * <p>为什么要在合成宿主上真跑一遍而不是只读注解字符串：这一档的三个错法都只在运行期显形——
 *
 * <ol>
 *   <li><b>锚点选错</b>：挂在 HEAD 上，事件带着「新玩家还不存在」的时刻派发；</li>
 *   <li><b>实例取错</b>：拿 {@code @Inject} 的形参（旧玩家）去派发，订阅者改的是已经下线的实体，
 *       不报错；</li>
 *   <li><b>零匹配静默</b>：映射一变、锚点消失，事件再也不发，而日志里什么都没有。</li>
 * </ol>
 *
 * <p>合成宿主逐条复刻编译视图里 {@code class_3324#method_14556} 的落点前后形态（局部变量表也照抄：
 * 槽 3 {@code blockpos}、4 {@code f}、5 {@code flag}、6 {@code serverlevel}、7 {@code optional}、
 * 8 {@code serverlevel1}、9 {@code serverplayer}），宿主自己**不调**投递方法——vanilla 里本来就没有那一行，
 * 那一行是 Forge 补丁插入的；派发只可能来自被本钩子注入的处理器。因此「派发计数 1」就是
 * 「我们的锚点在此刻派发了一次」的硬读数。
 */
class PlayerRespawnHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.PlayerRespawnHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_3324";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String PLAYER = "net.minecraft.class_1657";
    private static final String SERVER_PLAYER = "net.minecraft.class_3222";
    private static final String BLOCK_POS = "net.minecraft.class_2338";
    private static final String SERVER_LEVEL = "net.minecraft.class_3218";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');
    private static final String SPAWN_DESCRIPTOR = "(L" + SERVER_PLAYER.replace('.', '/') + ";Z)L"
            + SERVER_PLAYER.replace('.', '/') + ";";

    /** 落点处的局部变量帧：槽位与签名逐格照抄编译视图的 {@code LocalVariableTable}。 */
    private record Local(int slot, String name, String descriptor) {}

    private static final List<Local> FRAME = List.of(
            new Local(3, "blockpos", "L" + BLOCK_POS.replace('.', '/') + ";"),
            new Local(4, "f", "F"),
            new Local(5, "flag", "Z"),
            new Local(6, "serverlevel", "L" + SERVER_LEVEL.replace('.', '/') + ";"),
            new Local(7, "optional", "Ljava/util/Optional;"),
            new Local(8, "serverlevel1", "L" + SERVER_LEVEL.replace('.', '/') + ";"),
            new Local(9, "serverplayer", "L" + SERVER_PLAYER.replace('.', '/') + ";"));

    @Test
    void theHookIsRegisteredAndItsInjectionPointExistsInTheCompileView() throws Exception {
        String wiring = Files.readString(Path.of("src/main/java/dev/unimute/host/InjectionWiring.java"),
                StandardCharsets.UTF_8);
        assertTrue(wiring.contains("\"" + HOOK + "\""),
                "钩子没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");

        Map<String, byte[]> classes = fixture(baseHost(true, true));
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "登记与锚点在编译视图里都成立时，必须正好应用一处：" + outcome.ledger());

        assertTrue(memberExists(HOST, "method_14556" + SPAWN_DESCRIPTOR),
                "编译视图 " + HOST + " 里没有 method_14556" + SPAWN_DESCRIPTOR
                        + "：锚点只会在运行期零匹配，事件永远不会发");
    }

    @Test
    void dispatchesOnceAtTheMomentWithTheNewPlayerNotTheOldOne() throws Exception {
        Map<String, byte[]> classes = fixture(baseHost(true, true));
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());

        FixtureLoader loader = new FixtureLoader(classes, transformed);
        Object oldPlayer = loader.loadClass(SERVER_PLAYER).getConstructor().newInstance();
        Object returned = invoke(loader, oldPlayer, false);

        assertEquals(1, loader.dispatchCount(), "落点在这一刻必须派发且只派发一次");
        assertSame(returned, loader.lastDispatchedPlayer(),
                "事件携带的必须是偏移 730 压栈的新玩家（局部变量表 slot 9），而不是形参里的旧玩家");
        assertNotSame(oldPlayer, loader.lastDispatchedPlayer(), "拿错实例时通常正是拿到了形参");
        assertFalse(loader.lastEndConquered(), "endConquered 必须跟着 respawn 的第 2 个形参走");
        assertEquals(7.5f, loader.healthAtDispatch(), 0.0001f,
                "派发时刻必须在 setHealth 之后：读到的是锚点调用写进去的血量");

        invoke(loader, oldPlayer, true);
        assertTrue(loader.lastEndConquered(), "第二个实参换成 true 时事件字段必须跟着变（否则是常量假绿）");
        assertEquals(2, loader.dispatchCount(), "每次重生各派发一次，不多不少");
    }

    @Test
    void withoutTheAnchorInstructionNothingIsDispatched() throws Exception {
        Map<String, byte[]> classes = fixture(baseHost(false, true));
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "锚点指令不在时不许报 APPLIED: " + outcome.ledger());
        assertEquals(1, outcome.of(InjectionEngine.Status.SKIPPED).size(),
                "零匹配不是缺陷、但必须落一行台账（require 缺省 0），不许静默: " + outcome.ledger());

        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        FixtureLoader loader = new FixtureLoader(classes, transformed);
        Object oldPlayer = loader.loadClass(SERVER_PLAYER).getConstructor().newInstance();
        invoke(loader, oldPlayer, false);

        assertEquals(0, loader.dispatchCount(), "没有锚点就不许瞎派发——派发方只该是注入的处理器");
    }

    @Test
    void missingLocalTableIsACodedGapNotASilentSkip() throws Exception {
        Map<String, byte[]> classes = fixture(baseHost(true, false));
        InjectionEngine.Outcome outcome = apply(classes);

        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "捕获不到局部变量时必须拒绝，不许静默跳过: " + outcome.ledger());
        assertEquals(TransformRejectionCode.INJECT_LOCALS_WITHOUT_LVT.name(), refused.get(0).code(),
                "码要说清「读不到调试信息」，不要混成签名不符: " + refused.get(0));
        assertTrue(refused.get(0).detail().contains("局部变量表"),
                "理由要写清我们缺的是哪一样东西: " + refused.get(0).detail());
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
        classes.put(PLAYER.replace('.', '/'), player());
        classes.put(SERVER_PLAYER.replace('.', '/'), serverPlayer());
        classes.put(BLOCK_POS.replace('.', '/'), plain(BLOCK_POS, null, "(III)V"));
        classes.put(SERVER_LEVEL.replace('.', '/'), plain(SERVER_LEVEL, null, "()V"));
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static Object invoke(FixtureLoader loader, Object oldPlayer, boolean endConquered) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Method method = host.getMethod("method_14556", loader.loadClass(SERVER_PLAYER), boolean.class);
        return method.invoke(host.getConstructor().newInstance(), oldPlayer, endConquered);
    }

    /** 宿主 {@code method_14556}：锚点前后逐条照抄编译视图，局部变量表的槽位也照抄。 */
    private static byte[] baseHost(boolean withAnchor, boolean withLocalTable) {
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
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_14556", SPAWN_DESCRIPTOR, null, null);
        method.visitCode();
        Label start = new Label();
        method.visitLabel(start);

        method.visitTypeInsn(Opcodes.NEW, BLOCK_POS.replace('.', '/'));
        method.visitInsn(Opcodes.DUP);
        method.visitInsn(Opcodes.ICONST_0);
        method.visitInsn(Opcodes.ICONST_0);
        method.visitInsn(Opcodes.ICONST_0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, BLOCK_POS.replace('.', '/'), "<init>", "(III)V", false);
        method.visitVarInsn(Opcodes.ASTORE, 3);

        method.visitLdcInsn(0.5f);
        method.visitVarInsn(Opcodes.FSTORE, 4);
        method.visitInsn(Opcodes.ICONST_1);
        method.visitVarInsn(Opcodes.ISTORE, 5);

        method.visitTypeInsn(Opcodes.NEW, SERVER_LEVEL.replace('.', '/'));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, SERVER_LEVEL.replace('.', '/'), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 6);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Optional", "empty",
                "()Ljava/util/Optional;", false);
        method.visitVarInsn(Opcodes.ASTORE, 7);
        method.visitTypeInsn(Opcodes.NEW, SERVER_LEVEL.replace('.', '/'));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, SERVER_LEVEL.replace('.', '/'), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 8);

        method.visitTypeInsn(Opcodes.NEW, SERVER_PLAYER.replace('.', '/'));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, SERVER_PLAYER.replace('.', '/'), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 9);

        if (withAnchor) {
            method.visitVarInsn(Opcodes.ALOAD, 9);
            method.visitLdcInsn(7.5f);
            method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SERVER_PLAYER.replace('.', '/'), "method_6033", "(F)V",
                    false);
        } else {
            method.visitVarInsn(Opcodes.ALOAD, 9);
            method.visitLdcInsn(7.5f);
            method.visitFieldInsn(Opcodes.PUTFIELD, SERVER_PLAYER.replace('.', '/'), "health", "F");
        }

        method.visitVarInsn(Opcodes.ALOAD, 9);
        method.visitInsn(Opcodes.ARETURN);
        Label end = new Label();
        method.visitLabel(end);

        if (withLocalTable) {
            method.visitLocalVariable("this", "L" + HOST_INTERNAL + ";", null, start, end, 0);
            method.visitLocalVariable("oldPlayer", "L" + SERVER_PLAYER.replace('.', '/') + ";", null, start, end, 1);
            method.visitLocalVariable("endConquered", "Z", null, start, end, 2);
            for (Local local : FRAME) {
                method.visitLocalVariable(local.name(), local.descriptor(), null, start, end, local.slot());
            }
        }
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code Player} 的最小形态：带一个探测血量的虚方法（新玩家会覆写它）。 */
    private static byte[] player() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLAYER.replace('.', '/'), null,
                "java/lang/Object", null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor probe = writer.visitMethod(Opcodes.ACC_PUBLIC, "unimuteProbeHealth", "()F", null, null);
        probe.visitCode();
        probe.visitLdcInsn(-1.0f);
        probe.visitInsn(Opcodes.FRETURN);
        probe.visitMaxs(0, 0);
        probe.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code ServerPlayer} 的最小形态：{@code method_6032/method_6033} 就是 getHealth/setHealth。 */
    private static byte[] serverPlayer() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, SERVER_PLAYER.replace('.', '/'), null,
                PLAYER.replace('.', '/'), null);
        writer.visitField(Opcodes.ACC_PUBLIC, "health", "F", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, PLAYER.replace('.', '/'), "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor get = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_6032", "()F", null, null);
        get.visitCode();
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, SERVER_PLAYER.replace('.', '/'), "health", "F");
        get.visitInsn(Opcodes.FRETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        MethodVisitor set = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_6033", "(F)V", null, null);
        set.visitCode();
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitVarInsn(Opcodes.FLOAD, 1);
        set.visitFieldInsn(Opcodes.PUTFIELD, SERVER_PLAYER.replace('.', '/'), "health", "F");
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
        MethodVisitor probe = writer.visitMethod(Opcodes.ACC_PUBLIC, "unimuteProbeHealth", "()F", null, null);
        probe.visitCode();
        probe.visitVarInsn(Opcodes.ALOAD, 0);
        probe.visitFieldInsn(Opcodes.GETFIELD, SERVER_PLAYER.replace('.', '/'), "health", "F");
        probe.visitInsn(Opcodes.FRETURN);
        probe.visitMaxs(0, 0);
        probe.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 极小类：可带 {@code (III)V} 或 {@code ()V} 构造，供落点帧里的三种引用类型用。 */
    private static byte[] plain(String name, String superName, String ctorDescriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name.replace('.', '/'), null,
                superName == null ? "java/lang/Object" : superName.replace('.', '/'), null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", ctorDescriptor, null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 派发替身：只如实记下「谁、什么时候、带着哪个字段值进来了」。 */
    private static byte[] dispatcher() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, DISPATCHER_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastPlayer", "L" + PLAYER.replace('.', '/') + ";",
                null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastEndConquered", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "health", "F", null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "firePlayerRespawnEvent",
                "(L" + PLAYER.replace('.', '/') + ";Z)V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastPlayer",
                "L" + PLAYER.replace('.', '/') + ";");
        method.visitVarInsn(Opcodes.ILOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastEndConquered", "Z");
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PLAYER.replace('.', '/'), "unimuteProbeHealth", "()F", false);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "health", "F");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    // ---------------------------------------------------------------- 装载与读数

    /** 子优先：{@code net/minecraft/**} 与派发替身都由夹具自备，其余走父加载器。 */
    private static final class FixtureLoader extends ClassLoader {
        private final Map<String, byte[]> definitions = new LinkedHashMap<>();

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(PlayerRespawnHookAnchorTest.class.getClassLoader());
            definitions.putAll(classes);
            if (transformedHost != null) {
                definitions.put(HOST_INTERNAL, transformedHost);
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

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastDispatchedPlayer() throws Exception {
            return loadClass(DISPATCHER).getField("lastPlayer").get(null);
        }

        boolean lastEndConquered() throws Exception {
            return loadClass(DISPATCHER).getField("lastEndConquered").getBoolean(null);
        }

        float healthAtDispatch() throws Exception {
            return loadClass(DISPATCHER).getField("health").getFloat(null);
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        Path compiled = Path.of(java.net.URI.create(
                PlayerRespawnHook.class.getProtectionDomain().getCodeSource().getLocation().toString()))
                .resolve(HOOK_INTERNAL + ".class");
        if (Files.isRegularFile(compiled)) {
            return Files.readAllBytes(compiled);
        }
        try (InputStream in = PlayerRespawnHookAnchorTest.class.getClassLoader()
                .getResourceAsStream(HOOK_INTERNAL + ".class")) {
            assertNotNull(in, "读不到 " + HOOK + " 的字节：这条用例会变成假绿");
            return in.readAllBytes();
        }
    }

    /** {@code name+descriptor} 形态的成员在编译视图 jar 里存不存在（与 ForgeTickHookWiringTest 同一判据）。 */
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
