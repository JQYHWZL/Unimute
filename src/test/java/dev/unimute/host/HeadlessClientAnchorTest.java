package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.HeadlessClientAnchors;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 无头客户端锚点的四条装配事实，全部按「入口点真的会写的那行代码」验，不看我们的日志断言成败：
 *
 * <ol>
 *   <li><b>资源重载监听面是真的</b>（run45-r8 geckolib-forge 回归的修法）：geckolib 的
 *       {@code GeckoLibCache.registerReloadListener} 判「{@code getResourceManager()} 是不是
 *       {@code ReloadableResourceManager}」——锚点装的是真构造器构造出来的 {@code class_3304}，
 *       守卫为真成立，{@code registerReloadListener} 落进真实的监听表。</li>
 *   <li><b>真构造器被链接错误打断时回落最小实例</b>（run45-r8 create + flywheel 的事故）：合并进
 *       {@code class_315.load()} 的 mixin 回调体里留着未翻译的 mojmap 名（{@code checkcast
 *       net/minecraft/client/Options}），而 {@code Options.<init>} 尾部就调 {@code load()}——
 *       真构造器永远走不到头。最小实例只填如实填得出的两格，{@code keyMappings} 留 null 并点名。</li>
 *   <li><b>非链接失败不兜底</b>：真构造器抛游戏逻辑异常时说明运行状态本身坏了，不装空壳把失败藏远。</li>
 *   <li><b>可还原</b>：reset 写回静态单例的原值，不让合成实例泄漏到同 JVM 的下一次运行或测试。</li>
 * </ol>
 *
 * <p>夹具是 ASM 造的 1.20.1 同名同类布局的最小游戏类（{@code class_310}/{@code class_315}/
 * {@code class_3304}/{@code class_3264}）：布局与真版一致，行为由用例按要验的形态给（真构造器路径
 * 真填格；失败路径抛与实机同形的异常）。读静态单例必须用**宿主加载器定义的那个 Class**——
 * 用例自己的加载器答不上游戏类。
 */
class HeadlessClientAnchorTest {

    private static final String MC = "net/minecraft/class_310";
    private static final String OPTIONS = "net/minecraft/class_315";
    private static final String MANAGER = "net/minecraft/class_3304";
    private static final String PACK_TYPE = "net/minecraft/class_3264";
    private static final String KEYBINDING = "net/minecraft/class_367";

    private PrintStream originalOut;
    private ByteArrayOutputStream captured;

    @BeforeEach
    void captureOutputAndResetAnchor() {
        HeadlessClientAnchor.reset();
        originalOut = System.out;
        captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
    }

    @AfterEach
    void restore() {
        HeadlessClientAnchor.reset();
        System.setOut(originalOut);
    }

    @Test
    void resourceManagerSurfaceRegistersReloadListenersForReal(@TempDir Path directory) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(MC + ".class", minecraftClass());
        entries.put(OPTIONS + ".class", optionsClass(true, null));
        entries.put(KEYBINDING + ".class", emptyClass(KEYBINDING));
        entries.put(MANAGER + ".class", reloadableResourceManagerClass());
        entries.put(PACK_TYPE + ".class", packTypeClass());
        Path hostJar = ModJarBuilder.write(directory, "host.jar", entries);
        Path gameDir = directory.resolve("run");
        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), getClass().getClassLoader())) {
            HeadlessClientAnchor.install(host, gameDir);

            // 锚点装的是真构造器构造出的 class_315（构造器自己填了 minecraft/optionsFile/keyMappings 三格）。
            Object instance = staticInstance(host);
            Object options = field(instance, HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD);
            assertNotNull(options, "options 必须已发布：入口点读 getInstance().options 不许拿到 null");
            assertEquals(instance, field(options, HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD),
                    "Options.minecraft 必须指向发布出去的那个实例");
            assertEquals(new File(gameDir.toFile(), "options.txt"),
                    field(options, HeadlessClientAnchors.OPTIONS_FILE_FIELD),
                    "Options.optionsFile 必须是真实的 options.txt 路径（真构造器读的就是它）");
            assertNotNull(field(options, HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD),
                    "真构造器路径 keyMappings 必须非 null（真构造器自己建它）");

            // 资源重载监听面：真实例 + registerReloadListener 真的把监听器放进监听表（geckolib 写的那行）。
            Object manager = field(instance, HeadlessClientAnchors.MINECRAFT_RESOURCE_MANAGER_FIELD);
            assertNotNull(manager, "resourceManager 必须已发布：geckolib 的守卫判的就是它");
            assertEquals(MANAGER.replace('/', '.'), manager.getClass().getName(),
                    "resourceManager 必须是 class_3304（ReloadableResourceManager）的实例——守卫 instanceof 的是这个类型");
            Object listener = new Object();
            Method register = manager.getClass().getMethod("method_14444", Object.class);
            register.invoke(manager, listener);
            Object registered = field(manager, "field_17935");
            assertTrue(registered instanceof java.util.List<?> list && list.contains(listener),
                    "registerReloadListener 必须真注册：监听器要落进真实的监听表，不是被吞掉的 no-op");
            String log = output();
            assertTrue(log.contains("state=installed") && log.contains("resource-manager state=installed"),
                    "装配行与监听面行都要在：没有这两行，「装上了」与「根本没装」在日志里长得一样");
        }
    }

    @Test
    void minimalFallbackPublishesHonestInstanceWhenRealConstructorHitsUntranslatedName(@TempDir Path directory)
            throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(MC + ".class", minecraftClass());
        // 实机形态（run45-r8 create + flywheel）：合并进 class_315.load() 的回调体里的
        // checkcast net/minecraft/client/Options 在真构造器执行到 load() 时炸——这里按同一形态抛。
        entries.put(OPTIONS + ".class", optionsClass(false, "net/minecraft/client/Options"));
        entries.put(KEYBINDING + ".class", emptyClass(KEYBINDING));
        entries.put(MANAGER + ".class", reloadableResourceManagerClass());
        entries.put(PACK_TYPE + ".class", packTypeClass());
        Path hostJar = ModJarBuilder.write(directory, "host.jar", entries);
        Path gameDir = directory.resolve("run");
        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), getClass().getClassLoader())) {
            HeadlessClientAnchor.install(host, gameDir);

            Object instance = staticInstance(host);
            Object options = field(instance, HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD);
            assertNotNull(options, "最小实例的 options 必须已发布");
            assertEquals(instance, field(options, HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD),
                    "最小实例的 minecraft 引用必须是真实格：指向发布出去的那个实例");
            assertEquals(new File(gameDir.toFile(), "options.txt"),
                    field(options, HeadlessClientAnchors.OPTIONS_FILE_FIELD),
                    "最小实例的 optionsFile 必须是真实路径");
            assertNull(field(options, HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD),
                    "keyMappings 真构造器才建：最小实例填不出，必须留 null 而不是拿空数组顶替");
            String log = output();
            assertTrue(log.contains("net/minecraft/client/Options") && log.contains("mojmap"),
                    "缺口行必须点名缺失类与其写法形态（mojmap 形态=合并/投影层的债，归我方）：" + log);
            assertTrue(log.contains(HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD),
                    "缺口行必须点名 keyMappings 留 null：" + log);
        }
    }

    @Test
    void gameLogicFailureInRealConstructorDoesNotFallBack(@TempDir Path directory) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(MC + ".class", minecraftClass());
        entries.put(OPTIONS + ".class", optionsClass(false, null));
        entries.put(MANAGER + ".class", reloadableResourceManagerClass());
        entries.put(PACK_TYPE + ".class", packTypeClass());
        Path hostJar = ModJarBuilder.write(directory, "host.jar", entries);
        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), getClass().getClassLoader())) {
            HeadlessClientAnchor.install(host, directory.resolve("run"));

            assertNull(staticInstanceOrNull(host),
                    "真构造器抛游戏逻辑异常（非链接失败）时不兜底：装空壳会把失败藏进更远的地方");
            assertTrue(output().contains("安装无头客户端实例失败"),
                    "失败必须落一行可审计日志，不许静默不装");
        }
    }

    @Test
    void resetRestoresTheStaticSingleton(@TempDir Path directory) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(MC + ".class", minecraftClass());
        entries.put(OPTIONS + ".class", optionsClass(true, null));
        // class_310 的 resourceManager 字段类型是 class_3304：类反射取字段时 JVM 要解析它的类型，
        // 夹具不放这两个类会在 getDeclaredField 上 NoClassDefFoundError（与锚点行为无关的夹具缺陷）。
        entries.put(KEYBINDING + ".class", emptyClass(KEYBINDING));
        entries.put(MANAGER + ".class", reloadableResourceManagerClass());
        entries.put(PACK_TYPE + ".class", packTypeClass());
        Path hostJar = ModJarBuilder.write(directory, "host.jar", entries);
        Field instanceField;
        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), getClass().getClassLoader())) {
            HeadlessClientAnchor.install(host, directory.resolve("run"));
            assertNotNull(staticInstance(host), "装好的实例在 reset 之前必须可见");
            instanceField = host.loadClass(MC.replace('/', '.')).getDeclaredField(
                    HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD);
            instanceField.setAccessible(true);
        }
        HeadlessClientAnchor.reset();
        assertNull(instanceField.get(null), "reset 必须还原静态单例，不让合成实例泄漏到同 JVM 的下一次运行");
    }

    // ---- 夹具与断言辅助 ----

    /** 静态单例必须从**宿主加载器定义的那个 Class** 读：用例自己的加载器答不上游戏类。 */
    private Object staticInstance(HostClassLoader host) throws Exception {
        Object instance = staticInstanceOrNull(host);
        assertNotNull(instance, "静态实例必须已发布：入口点的 Minecraft.getInstance() 不许拿到 null");
        return instance;
    }

    private Object staticInstanceOrNull(HostClassLoader host) throws Exception {
        Field field = host.loadClass(MC.replace('/', '.')).getDeclaredField(
                HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD);
        field.setAccessible(true);
        return field.get(null);
    }

    private Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private String output() {
        return captured.toString(StandardCharsets.UTF_8);
    }

    /**
     * 造 {@code class_310}：静态单例 {@code field_1700}、{@code field_1690}/{@code field_1697}/
     * {@code field_1693}/{@code field_1745}——锚点要的每一格都在，布局与 1.20.1 同名同类型。
     */
    private byte[] minecraftClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MC, null, "java/lang/Object", null);
        declaredField(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD, "L" + MC + ";");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD, "L" + OPTIONS + ";");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD, "Ljava/io/File;");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.MINECRAFT_IS_64_BIT_FIELD, "Z");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.MINECRAFT_RESOURCE_MANAGER_FIELD,
                "L" + MANAGER + ";");
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 造 {@code class_315}。{@code realConstruction=true} 时构造器真把实参填进
     * {@code field_1863}/{@code field_1897} 并真建 {@code field_1839} 数组（真构造器路径）；
     * 否则构造器按 {@code thrownInternalName} 抛异常——非 null 抛 {@code NoClassDefFoundError}
     * （run45-r8 create 的形态），null 抛 {@code IllegalStateException}（游戏逻辑失败的形态）。
     */
    private byte[] optionsClass(boolean realConstruction, String thrownInternalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, OPTIONS, null, "java/lang/Object", null);
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD, "L" + MC + ";");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.OPTIONS_FILE_FIELD, "Ljava/io/File;");
        declaredField(writer, Opcodes.ACC_PUBLIC, HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD,
                "[L" + KEYBINDING + ";");
        MethodVisitor constructor = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "<init>", "(L" + MC + ";Ljava/io/File;)V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        if (realConstruction) {
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitVarInsn(Opcodes.ALOAD, 1);
            constructor.visitFieldInsn(Opcodes.PUTFIELD, OPTIONS,
                    HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD, "L" + MC + ";");
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitVarInsn(Opcodes.ALOAD, 2);
            constructor.visitFieldInsn(Opcodes.PUTFIELD, OPTIONS,
                    HeadlessClientAnchors.OPTIONS_FILE_FIELD, "Ljava/io/File;");
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitInsn(Opcodes.ICONST_0);
            constructor.visitTypeInsn(Opcodes.ANEWARRAY, KEYBINDING);
            constructor.visitFieldInsn(Opcodes.PUTFIELD, OPTIONS,
                    HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD, "[L" + KEYBINDING + ";");
            constructor.visitInsn(Opcodes.RETURN);
        } else {
            if (thrownInternalName != null) {
                constructor.visitTypeInsn(Opcodes.NEW, "java/lang/NoClassDefFoundError");
                constructor.visitInsn(Opcodes.DUP);
                constructor.visitLdcInsn(thrownInternalName);
                constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/NoClassDefFoundError",
                        "<init>", "(Ljava/lang/String;)V", false);
            } else {
                constructor.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
                constructor.visitInsn(Opcodes.DUP);
                constructor.visitLdcInsn("游戏逻辑失败（非链接错误）");
                constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException",
                        "<init>", "(Ljava/lang/String;)V", false);
            }
            constructor.visitInsn(Opcodes.ATHROW);
        }
        constructor.visitMaxs(4, 3);
        constructor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 造 {@code class_3304}（ReloadableResourceManager）：真构造器建真实的 {@code java.util.ArrayList}
     * 监听表，{@code method_14444}（{@code registerReloadListener}）真把监听器加进去——用例验的是
     * 「注册是真实的」这条事实。
     */
    private byte[] reloadableResourceManagerClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MANAGER, null, "java/lang/Object", null);
        declaredField(writer, Opcodes.ACC_PRIVATE, "field_17935", "Ljava/util/List;");
        MethodVisitor constructor = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "<init>", "(L" + PACK_TYPE + ";)V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitTypeInsn(Opcodes.NEW, "java/util/ArrayList");
        constructor.visitInsn(Opcodes.DUP);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        constructor.visitFieldInsn(Opcodes.PUTFIELD, MANAGER, "field_17935", "Ljava/util/List;");
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(3, 2);
        constructor.visitEnd();
        MethodVisitor register = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "method_14444", "(Ljava/lang/Object;)V", null, null);
        register.visitCode();
        register.visitVarInsn(Opcodes.ALOAD, 0);
        register.visitFieldInsn(Opcodes.GETFIELD, MANAGER, "field_17935", "Ljava/util/List;");
        register.visitVarInsn(Opcodes.ALOAD, 1);
        register.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true);
        register.visitInsn(Opcodes.POP);
        register.visitInsn(Opcodes.RETURN);
        register.visitMaxs(2, 2);
        register.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 造 {@code class_3264}（PackType）：{@code field_14188} 是 <clinit> 里真建出来的静态常量。 */
    private byte[] packTypeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PACK_TYPE, null, "java/lang/Object", null);
        declaredField(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                HeadlessClientAnchors.PACK_TYPE_CLIENT_RESOURCES_FIELD, "L" + PACK_TYPE + ";");
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitTypeInsn(Opcodes.NEW, PACK_TYPE);
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, PACK_TYPE, "<init>", "()V", false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, PACK_TYPE,
                HeadlessClientAnchors.PACK_TYPE_CLIENT_RESOURCES_FIELD, "L" + PACK_TYPE + ";");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(2, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private byte[] emptyClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private void declaredField(ClassWriter writer, int access, String name, String descriptor) {
        FieldVisitor visitor = writer.visitField(access, name, descriptor, null, null);
        visitor.visitEnd();
    }
}
