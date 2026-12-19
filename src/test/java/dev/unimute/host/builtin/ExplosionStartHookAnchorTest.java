package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * {@link ExplosionStartHook} 的锚点判据：**正例证明「Explosion 已构造、尚未 explode()」那一刻派发且携带正确实例；
 * 取消正例证明「取消 = 返回这个 Explosion 且不执行 explode()」；反例证明锚点不在时不派发；缺口例证明捕获不到
 * 局部变量是带码拒绝。**
 *
 * <p>这一条的三个错法都只在运行期显形：
 *
 * <ol>
 *   <li><b>拿形参当实例</b>：{@code @Inject} 的十个形参里没有 Explosion；不捕获局部变量，事件就没有实例可带；</li>
 *   <li><b>照抄补丁 jar 的槽号</b>：补丁 jar 里爆炸对象在 slot 16，<b>原版在 slot 15</b>（补丁多留了一个
 *       BlockInteraction 副本）。按 16 去取会读到另一格，字节码完全合法；</li>
 *   <li><b>取消语义写错</b>：上游取消时 {@code aload 16; areturn}，返回<b>这个</b> Explosion；写成
 *       {@code ci.cancel()} 会返回 null，模组拿到 null 后 NPE。</li>
 * </ol>
 *
 * <p>合成宿主逐条复刻编译视图 {@code class_1937#method_46668} 的落点形态（局部变量表槽 14 是
 * {@code class_1927$class_4179}、槽 15 是 {@code class_1927}），宿主自己**不调**投递方法——vanilla 里
 * 没有那一行。因此「派发计数 1」= 我们的注入在此刻派发了一次；{@code explode()} 的调用计数证明取消真的
 * 拦住了爆炸。
 */
class ExplosionStartHookAnchorTest {

    private static final String HOOK = "dev.unimute.host.builtin.ExplosionStartHook";
    private static final String HOOK_INTERNAL = HOOK.replace('.', '/');

    private static final String HOST = "net.minecraft.class_1937";
    private static final String HOST_INTERNAL = HOST.replace('.', '/');
    private static final String EXPLOSION = "net.minecraft.class_1927";
    private static final String BLOCK_INTERACTION = "net.minecraft.class_1927$class_4179";
    private static final String ENTITY = "net.minecraft.class_1297";
    private static final String DAMAGE_SOURCE = "net.minecraft.class_1282";
    private static final String DAMAGE_CALCULATOR = "net.minecraft.class_5362";
    private static final String INTERACTION = "net.minecraft.class_1937$class_7867";
    private static final String DISPATCHER = "net.minecraftforge.event.ForgeEventFactory";
    private static final String DISPATCHER_INTERNAL = DISPATCHER.replace('.', '/');

    private static final String EXPLODE_METHOD = "method_46668";
    private static final String EXPLODE_DESCRIPTOR = "(L" + internal(ENTITY) + ";L" + internal(DAMAGE_SOURCE) + ";L"
            + internal(DAMAGE_CALCULATOR) + ";DDDFZL" + internal(INTERACTION) + ";Z)L" + internal(EXPLOSION) + ";";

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

        assertTrue(memberExists(HOST, EXPLODE_METHOD + EXPLODE_DESCRIPTOR),
                "编译视图 " + HOST + " 里没有 " + EXPLODE_METHOD + EXPLODE_DESCRIPTOR + "：事件永远不会发");
    }

    @Test
    void dispatchesAtTheMomentWithTheConstructedExplosion() throws Exception {
        FixtureLoader loader = run(host(true, true), false);

        assertEquals(1, loader.dispatchCount(), "落点在这一刻必须派发且只派发一次");
        Object returned = loader.lastReturned();
        assertSame(returned, loader.lastDispatchedExplosion(),
                "事件携带的必须是构造出来的那个 Explosion（原版局部变量 slot 15）");
        assertEquals(1, loader.explodeCalls(), "未取消时 explode() 必须照常执行一次");
    }

    @Test
    void cancellingReturnsThatExplosionAndSkipsTheExplosion() throws Exception {
        FixtureLoader loader = run(host(true, true), true);

        assertEquals(1, loader.dispatchCount(), "取消也要先派发一次再拦");
        Object returned = loader.lastReturned();
        assertNotNull(returned, "取消时上游返回的是这个 Explosion，不是 null（写成 ci.cancel() 就会返回 null）");
        assertSame(returned, loader.lastDispatchedExplosion(), "返回的必须就是事件里带的那个实例");
        assertEquals(0, loader.explodeCalls(), "事件取消后不许再执行 explode()");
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
        assertEquals(0, loader.explodeCalls(),
                "反例夹具里 method_8348 这条指令本身被换掉了：没有注入、也没有 explode() —— "
                        + "若这里变成 1，说明判据匹配到了别的调用（锚点选宽了）");
    }

    @Test
    void missingLocalTableIsACodedGapNotASilentSkip() throws Exception {
        InjectionEngine.Outcome outcome = apply(fixture(host(true, false)));
        List<InjectionEngine.LedgerEntry> refused = outcome.of(InjectionEngine.Status.REFUSED);
        assertEquals(1, refused.size(), "捕获不到局部变量时必须拒绝，不许静默跳过: " + outcome.ledger());
        assertEquals(TransformRejectionCode.INJECT_LOCALS_WITHOUT_LVT.name(), refused.get(0).code(),
                "码要说清「读不到调试信息」: " + refused.get(0));
        assertTrue(refused.get(0).detail().contains("局部变量表"),
                "理由要写清缺的是哪一样东西: " + refused.get(0).detail());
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

    /** 引擎 + 装载 + 调用一次，返回带读数的 loader。 */
    private static FixtureLoader run(byte[] hostBytes, boolean cancel) throws Exception {
        Map<String, byte[]> classes = fixture(hostBytes);
        InjectionEngine.Outcome outcome = apply(classes);
        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "锚点必须正好应用一处：" + outcome.ledger());
        byte[] transformed = outcome.transformedClasses().get(HOST_INTERNAL);
        assertNotNull(transformed, "宿主字节必须被改写: " + outcome.ledger());
        FixtureLoader loader = new FixtureLoader(classes, transformed);
        loader.dispatchCount(); // 先把派发替身装载出来，静态字段才有初始值
        loader.setCancel(cancel);
        invoke(loader, cancel);
        return loader;
    }

    private static Map<String, byte[]> fixture(byte[] hostBytes) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(internal(ENTITY), plain(ENTITY));
        classes.put(internal(DAMAGE_SOURCE), plain(DAMAGE_SOURCE));
        classes.put(internal(DAMAGE_CALCULATOR), plain(DAMAGE_CALCULATOR));
        classes.put(internal(INTERACTION), plain(INTERACTION));
        classes.put(internal(BLOCK_INTERACTION), plain(BLOCK_INTERACTION));
        classes.put(internal(EXPLOSION), explosion());
        classes.put(DISPATCHER_INTERNAL, dispatcher());
        classes.put(HOST_INTERNAL, hostBytes);
        return classes;
    }

    private static Object invoke(FixtureLoader loader, boolean cancel) throws Exception {
        Class<?> host = loader.loadClass(HOST);
        Method method = host.getMethod(EXPLODE_METHOD,
                loader.loadClass(ENTITY), loader.loadClass(DAMAGE_SOURCE), loader.loadClass(DAMAGE_CALCULATOR),
                double.class, double.class, double.class, float.class, boolean.class,
                loader.loadClass(INTERACTION), boolean.class);
        Object returned = method.invoke(host.getConstructor().newInstance(),
                loader.loadClass(ENTITY).getConstructor().newInstance(),
                loader.loadClass(DAMAGE_SOURCE).getConstructor().newInstance(),
                loader.loadClass(DAMAGE_CALCULATOR).getConstructor().newInstance(),
                1.0d, 2.0d, 3.0d, 4.0f, false,
                interaction(loader), cancel);
        loader.remember(returned);
        return returned;
    }

    /** {@code class_1937$class_7867} 是枚举，夹具里给一个真实的枚举以便作为形参传入。 */
    private static Object interaction(FixtureLoader loader) throws Exception {
        Class<?> type = loader.loadClass(INTERACTION);
        Object[] constants = type.getEnumConstants();
        return constants == null ? type.getConstructor().newInstance() : constants[0];
    }

    /** 宿主 {@code method_46668}：落点前后与局部变量表逐格照抄编译视图。 */
    private static byte[] host(boolean withAnchor, boolean withLocalTable) {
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

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, EXPLODE_METHOD, EXPLODE_DESCRIPTOR, null, null);
        method.visitCode();
        Label start = new Label();
        method.visitLabel(start);

        method.visitTypeInsn(Opcodes.NEW, internal(BLOCK_INTERACTION));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(BLOCK_INTERACTION), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 14);

        method.visitTypeInsn(Opcodes.NEW, internal(EXPLOSION));
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(EXPLOSION), "<init>", "()V", false);
        method.visitVarInsn(Opcodes.ASTORE, 15);

        if (withAnchor) {
            method.visitVarInsn(Opcodes.ALOAD, 15);
            method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(EXPLOSION), "method_8348", "()V", false);
        } else {
            method.visitVarInsn(Opcodes.ALOAD, 15);
            method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(EXPLOSION), "method_marker", "()V", false);
        }

        method.visitVarInsn(Opcodes.ALOAD, 15);
        method.visitVarInsn(Opcodes.ILOAD, 13);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internal(EXPLOSION), "method_8350", "(Z)V", false);
        method.visitVarInsn(Opcodes.ALOAD, 15);
        method.visitInsn(Opcodes.ARETURN);
        Label end = new Label();
        method.visitLabel(end);

        if (withLocalTable) {
            method.visitLocalVariable("this", "L" + HOST_INTERNAL + ";", null, start, end, 0);
            method.visitLocalVariable("entity", "L" + internal(ENTITY) + ";", null, start, end, 1);
            method.visitLocalVariable("damageSource", "L" + internal(DAMAGE_SOURCE) + ";", null, start, end, 2);
            method.visitLocalVariable("damageCalculator", "L" + internal(DAMAGE_CALCULATOR) + ";", null, start,
                    end, 3);
            method.visitLocalVariable("x", "D", null, start, end, 4);
            method.visitLocalVariable("y", "D", null, start, end, 6);
            method.visitLocalVariable("z", "D", null, start, end, 8);
            method.visitLocalVariable("radius", "F", null, start, end, 10);
            method.visitLocalVariable("fire", "Z", null, start, end, 11);
            method.visitLocalVariable("interaction", "L" + internal(INTERACTION) + ";", null, start, end, 12);
            method.visitLocalVariable("custom", "Z", null, start, end, 13);
            method.visitLocalVariable("blockInteraction", "L" + internal(BLOCK_INTERACTION) + ";", null, start, end,
                    14);
            method.visitLocalVariable("explosion", "L" + internal(EXPLOSION) + ";", null, start, end, 15);
        }
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 爆炸替身：如实记下 {@code explode()} 被调了几次。 */
    private static byte[] explosion() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal(EXPLOSION), null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "explodeCalls", "I", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor explode = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_8348", "()V", null, null);
        explode.visitCode();
        explode.visitFieldInsn(Opcodes.GETSTATIC, internal(EXPLOSION), "explodeCalls", "I");
        explode.visitInsn(Opcodes.ICONST_1);
        explode.visitInsn(Opcodes.IADD);
        explode.visitFieldInsn(Opcodes.PUTSTATIC, internal(EXPLOSION), "explodeCalls", "I");
        explode.visitInsn(Opcodes.RETURN);
        explode.visitMaxs(0, 0);
        explode.visitEnd();
        MethodVisitor finalize = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_8350", "(Z)V", null, null);
        finalize.visitCode();
        finalize.visitInsn(Opcodes.RETURN);
        finalize.visitMaxs(0, 0);
        finalize.visitEnd();
        MethodVisitor marker = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_marker", "()V", null, null);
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
        if (name.equals(INTERACTION)) {
            // 枚举形态：处理器与夹具都按「某个常量」传它；这里只要一个可实例化的类型即可。
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "FIRST",
                    "L" + internal(INTERACTION) + ";", null, null).visitEnd();
            MethodVisitor init = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            init.visitCode();
            init.visitTypeInsn(Opcodes.NEW, internal(INTERACTION));
            init.visitInsn(Opcodes.DUP);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, internal(INTERACTION), "<init>", "()V", false);
            init.visitFieldInsn(Opcodes.PUTSTATIC, internal(INTERACTION), "FIRST", "L" + internal(INTERACTION) + ";");
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(0, 0);
            init.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 派发替身：记下谁进来了、要不要取消。 */
    private static byte[] dispatcher() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, DISPATCHER_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "cancel", "Z", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lastExplosion", "L" + internal(EXPLOSION) + ";",
                null, null).visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onExplosionStart",
                "(L" + internal(HOST) + ";L" + internal(EXPLOSION) + ";)Z", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IADD);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "count", "I");
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.PUTSTATIC, DISPATCHER_INTERNAL, "lastExplosion",
                "L" + internal(EXPLOSION) + ";");
        method.visitFieldInsn(Opcodes.GETSTATIC, DISPATCHER_INTERNAL, "cancel", "Z");
        method.visitInsn(Opcodes.IRETURN);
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
        private Object returned;

        FixtureLoader(Map<String, byte[]> classes, byte[] transformedHost) {
            super(ExplosionStartHookAnchorTest.class.getClassLoader());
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

        void setCancel(boolean value) throws Exception {
            loadClass(DISPATCHER).getField("cancel").setBoolean(null, value);
        }

        int dispatchCount() throws Exception {
            return loadClass(DISPATCHER).getField("count").getInt(null);
        }

        Object lastDispatchedExplosion() throws Exception {
            return loadClass(DISPATCHER).getField("lastExplosion").get(null);
        }

        int explodeCalls() throws Exception {
            return loadClass(EXPLOSION).getField("explodeCalls").getInt(null);
        }

        void remember(Object value) {
            returned = value;
        }

        Object lastReturned() {
            return returned;
        }
    }

    // ---------------------------------------------------------------- 产品字节与编译视图

    private static byte[] readHookBytes() throws Exception {
        Path compiled = Path.of(java.net.URI.create(
                ExplosionStartHook.class.getProtectionDomain().getCodeSource().getLocation().toString()))
                .resolve(HOOK_INTERNAL + ".class");
        if (Files.isRegularFile(compiled)) {
            return Files.readAllBytes(compiled);
        }
        try (InputStream in = ExplosionStartHookAnchorTest.class.getClassLoader()
                .getResourceAsStream(HOOK_INTERNAL + ".class")) {
            assertNotNull(in, "读不到 " + HOOK + " 的字节：这条用例会变成假绿");
            return in.readAllBytes();
        }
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
                public MethodVisitor visitMethod(int access, String method, String descriptor2, String signature,
                        String[] exceptions) {
                    seen.put(method + descriptor2, true);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return seen.containsKey(name + descriptor);
        }
    }
}
