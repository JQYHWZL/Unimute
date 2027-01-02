package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.HostClassLoader;
import dev.unimute.host.ModClassLoader;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * modernfix 形态的端到端回归：插件构造要过「平台钩子触碰垫片类」这一关，且构造出来的那份
 * {@code ModernFixMixinPlugin} 必须被运行期模组加载器**复用**（静态 {@code instance} 非空）。
 *
 * <h2>真机形态（CI run 53168433446，modernfix-forge 5.28.9）</h2>
 *
 * <ol>
 *   <li>modernfix 的 {@code FastAccessTransformerList extends
 *       net.minecraftforge.accesstransformer.parser.AccessTransformerList}：JVM 链接子类前先链接父类，
 *       验证父类时把它方法体里引用的 {@code AtLexer/AtParser}（antlr 生成面）一起解析——而
 *       antlr4-runtime 在运行期 classpath 上没有（本仓只把它标成 {@code compileOnly}）→
 *       {@code NoClassDefFoundError: org/antlr/v4/runtime/TokenSource}。</li>
 *   <li>这个错不在 modernfix {@code injectPlatformSpecificHacks()} 的
 *       {@code catch(ReflectiveOperationException)} 覆盖里（Error 不是 ReflectiveOperationException），
 *       插件构造失败 → {@link MixinPluginHost} 的 {@code forgetEarly()} 把早期定义的
 *       {@code ModernFixMixinPlugin} 丢弃。</li>
 *   <li>运行期 {@code ModClassLoader} 重新定义出一份**从未构造过**的插件类（构造只发生了一次且失败），
 *       静态 {@code instance == null} → 入口点 {@code ModernFix.&lt;clinit&gt;}（ModernFix.java:39）NPE →
 *       {@code MOD_CLASS_INIT_FAILED}，整件 REFUSED。</li>
 * </ol>
 *
 * <p>修复：{@code AccessTransformerList} 的方法体不再出现 antlr 类型（解析面挪进嵌套类
 * {@code AccessTransformerList$AntlrFace}，只在 {@code loadFromPath} 真被调用时才链接）。
 * 用例 1 用类文件常量池扫描钉住这一条——测试 classpath 上有 antlr，跑运行时行为证明不了「链接期不需要」。
 * 用例 2 钉住「构造成功 → 早期定义 → 运行期复用同一个 Class、instance 非空」整条链。
 * 用例 3 钉住 forgetEarly 的契约：构造失败的那份 Class 不许留在早期定义表里被运行期复用。
 */
class ModernfixShapePluginReuseTest {

    private static final String SHIM_LIST = "net/minecraftforge/accesstransformer/parser/AccessTransformerList";
    private static final String HOOKS_INTERNAL = "probe/fix/Hooks";
    private static final String PLUGIN_INTERNAL = "probe/fix/ModernFixLikePlugin";
    private static final String PLUGIN_NAME = PLUGIN_INTERNAL.replace('/', '.');
    private static final String THROWING_INTERNAL = "probe/fix/ThrowingPlugin";
    private static final String THROWING_NAME = THROWING_INTERNAL.replace('/', '.');
    private static final String MIXIN_INTERNAL = "probe/fix/mixin/SomeMixin";

    /** 用例 1：垫片类自己的常量池里不许出现 antlr / antlr 生成面（链接期不碰 antlr）。 */
    @Test
    void accessTransformerListLinksNeitherAntlrNorGeneratedParser(@TempDir Path directory) throws Exception {
        byte[] bytes = classBytesOf(SHIM_LIST);
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertFalse(text.contains("org/antlr"),
                "AccessTransformerList 的常量池出现了 antlr 类型：链接本类（含其子类 FastAccessTransformerList）"
                        + "会立刻要求 antlr 在运行期 classpath 上，modernfix 插件构造在真机就会死（CI 53168433446）");
        assertFalse(text.contains("accesstransformer/generated"),
                "AccessTransformerList 的常量池出现了 antlr 生成面（AtLexer/AtParser）：它们 extends antlr 类型，"
                        + "链接本类同样会要求 antlr 在运行期 classpath 上");
        // 行为面：无参构造、登记与查询照常（这些成员是 modernfix 反射面真的会走的）。
        Class<?> list = Class.forName(SHIM_LIST.replace('/', '.'));
        Object instance = list.getDeclaredConstructor().newInstance();
        Object transformer = list.getClassLoader().loadClass(
                "net.minecraftforge.accesstransformer.AccessTransformer");
        assertNotNull(transformer, "同包的 AccessTransformer 必须可解析（fastutil/asm 都在运行期 classpath 上）");
        assertEquals("net.minecraftforge.accesstransformer.parser.AccessTransformerList", list.getName());
        assertNotNull(instance);
    }

    /**
     * 用例 2：modernfix 形态——插件构造触碰「继承垫片 AccessTransformerList 的钩子」并把
     * TracingPrintStream 赋给 PrintStream 变量；构造成功后，运行期模组加载器必须复用同一个 Class，
     * 静态 instance 非空。
     */
    @Test
    void modernfixShapePluginConstructsAndRuntimeReusesSameClass(@TempDir Path directory) throws Exception {
        Path jar = jarWith(directory, "modernfix-shape.jar", PLUGIN_INTERNAL + ".class", pluginClass(), configJson());
        Map<String, byte[]> artifactClasses = artifactClassesOf(jar);

        // 生产同形：计划期（PluginMixinGate）打开插件、问一遍、再 close。
        MixinPluginHost gate = MixinPluginHost.open(jar, artifactClasses, jar.getFileName().toString(), PLUGIN_NAME);
        assertTrue(gate.available(), "插件必须建得起来（钩子 extends 垫片 AccessTransformerList 也要能链接）: "
                + gate.failureCode() + " " + gate.failureDetail());
        assertTrue(gate.onLoad("probe.mixins.json"), "onLoad 必须调得通");
        assertTrue(gate.shouldApplyMixin("probe.fix.Target", "probe.fix.mixin.SomeMixin"),
                "构造成功的插件必须能回答 shouldApplyMixin");
        gate.close();

        Class<?> early = MixinPluginHost.earlyDefinedClass(jar, PLUGIN_INTERNAL);
        assertNotNull(early, "构造成功的插件类必须登记进早期定义表");
        assertInstanceSet(early, "计划期构造完成后");

        // 装配期再开一次（InjectionWiring 同形）：不许定义出第二份同名 Class。
        MixinPluginHost assembly = MixinPluginHost.open(jar, artifactClasses, jar.getFileName().toString(), PLUGIN_NAME);
        assertTrue(assembly.available(), "第二次 open 必须复用早期那一份、再次构造成功: "
                + assembly.failureCode() + " " + assembly.failureDetail());
        assembly.close();

        // 运行期：宿主加载器 + 模组加载器（父 = 宿主），直接按生产同形解析插件类。
        Path hostJar = emptyJar(directory, "host.jar");
        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", jar, host)) {
            Class<?> viaMod = Class.forName(PLUGIN_NAME, false, mod);
            assertSame(early, viaMod, "运行期必须复用早期定义的那一份 Class，而不是重新定义一份从未构造过的"
                    + "（那份的静态 instance 恒为 null，ModernFix.<clinit> 就是这么 NPE 的）；实际 loader="
                    + viaMod.getClassLoader());
            assertInstanceSet(viaMod, "运行期复用那份");
        }
    }

    /** 用例 3：构造失败（真机形态是 antlr 缺席的 NCDFE）的那份 Class 必须被 forgetEarly 丢弃。 */
    @Test
    void pluginConstructorFailureLeavesNoPoisonedEarlyClass(@TempDir Path directory) throws Exception {
        Path jar = jarWith(directory, "throwing-plugin.jar", THROWING_INTERNAL + ".class",
                throwingPluginClass(), configJson(THROWING_INTERNAL.replace('/', '.')));
        MixinPluginHost host = MixinPluginHost.open(jar, artifactClassesOf(jar),
                jar.getFileName().toString(), THROWING_NAME);
        assertFalse(host.available(), "构造抛出（这里用「引用一个不存在的类」模拟真机 antlr 缺席的 NCDFE）"
                + "必须如实不可用: " + host.failureDetail());
        assertNull(MixinPluginHost.earlyDefinedClass(jar, THROWING_INTERNAL),
                "构造失败的插件类不许留在早期定义表里：运行期若复用它，拿到的是一份从未构造过、"
                        + "静态状态停在半截的 Class（modernfix 的 instance==null 就是这条）");
    }

    // ------------------------------------------------------------------ 断言与夹具

    private static void assertInstanceSet(Class<?> plugin, String when) throws Exception {
        Field instance = plugin.getDeclaredField("instance");
        instance.setAccessible(true);
        assertNotNull(instance.get(null),
                when + "，插件的静态 instance 必须已由构造器赋值（运行期 ModernFix.<clinit> 直接读它）");
    }

    private static byte[] classBytesOf(String internal) throws IOException {
        String name = internal.replace('.', '/') + ".class";
        try (InputStream in = ModernfixShapePluginReuseTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, "读不到类文件 " + name);
            return in.readAllBytes();
        }
    }

    private static Map<String, byte[]> artifactClassesOf(Path jar) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    classes.put(name.substring(0, name.length() - ".class".length()), in.readAllBytes());
                }
            }
        }
        return classes;
    }

    private static Path emptyJar(Path directory, String name) throws IOException {
        Path jar = directory.resolve(name);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            out.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return jar;
    }

    private static Path jarWith(Path directory, String name, String entryName, byte[] entry, byte[] config)
            throws IOException {
        Path jar = directory.resolve(name);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            out.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("probe.mixins.json"));
            out.write(config);
            out.closeEntry();
            out.putNextEntry(new ZipEntry(entryName));
            out.write(entry);
            out.closeEntry();
            out.putNextEntry(new ZipEntry(HOOKS_INTERNAL + ".class"));
            out.write(hooksClass());
            out.closeEntry();
            out.putNextEntry(new ZipEntry(MIXIN_INTERNAL + ".class"));
            out.write(mixinClass());
            out.closeEntry();
        }
        return jar;
    }

    /** 生产里 plugins 读的是制品自己的 mixins.json：plugin 字段 + 一条 mixin，驱动 onLoad/shouldApplyMixin。 */
    private static byte[] configJson() {
        return configJson(PLUGIN_NAME);
    }

    private static byte[] configJson(String pluginName) {
        String json = "{\"required\": true, \"minVersion\": \"0.8\", \"package\": \"probe.fix.mixin\","
                + " \"plugin\": \"" + pluginName + "\", \"mixins\": [\"SomeMixin\"]}";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 插件类（modernfix 形态）：
     * <pre>
     * public class ModernFixLikePlugin implements IMixinConfigPlugin {
     *     public static ModernFixLikePlugin instance;
     *     public ModernFixLikePlugin() {
     *         Object hooks = Hooks.INSTANCE;                       // 构造期触碰平台钩子
     *         PrintStream ps = new TracingPrintStream(
     *                 LoggerFactory.getLogger("probe"), System.out); // 压到 PrintStream 栈位（A4 的 VerifyError 形态）
     *         if (instance == null) { instance = this; }
     *     }
     *     ...IMixinConfigPlugin 其余方法返回 true / 空
     * }
     * </pre>
     */
    private static byte[] pluginClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLUGIN_INTERNAL, null,
                "java/lang/Object", new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "instance",
                "L" + PLUGIN_INTERNAL + ";", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        // Object hooks = Hooks.INSTANCE; —— 构造期加载并初始化钩子（其父类是垫片 AccessTransformerList）。
        init.visitFieldInsn(Opcodes.GETSTATIC, HOOKS_INTERNAL, "INSTANCE", "L" + HOOKS_INTERNAL + ";");
        init.visitVarInsn(Opcodes.ASTORE, 1);
        // PrintStream ps = new TracingPrintStream(LoggerFactory.getLogger("probe"), System.out);
        init.visitTypeInsn(Opcodes.NEW, "net/minecraftforge/fml/loading/TracingPrintStream");
        init.visitInsn(Opcodes.DUP);
        init.visitLdcInsn("probe");
        init.visitMethodInsn(Opcodes.INVOKESTATIC, "org/slf4j/LoggerFactory", "getLogger",
                "(Ljava/lang/String;)Lorg/slf4j/Logger;", false);
        init.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "net/minecraftforge/fml/loading/TracingPrintStream",
                "<init>", "(Lorg/slf4j/Logger;Ljava/io/PrintStream;)V", false);
        init.visitVarInsn(Opcodes.ASTORE, 2);
        // if (instance == null) { instance = this; } return;
        org.objectweb.asm.Label alreadySet = new org.objectweb.asm.Label();
        org.objectweb.asm.Label done = new org.objectweb.asm.Label();
        init.visitFieldInsn(Opcodes.GETSTATIC, PLUGIN_INTERNAL, "instance", "L" + PLUGIN_INTERNAL + ";");
        init.visitJumpInsn(Opcodes.IFNONNULL, alreadySet);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.PUTSTATIC, PLUGIN_INTERNAL, "instance", "L" + PLUGIN_INTERNAL + ";");
        init.visitJumpInsn(Opcodes.GOTO, done);
        init.visitLabel(alreadySet);
        init.visitLabel(done);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        addInterfaceBodies(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 构造期抛 NCDFE 的插件：引用一个测试运行期不存在的类（真机 antlr 缺席的 NoClassDefFoundError 同形）。 */
    private static byte[] throwingPluginClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, THROWING_INTERNAL, null,
                "java/lang/Object", new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        // new probe.antlrfake.AtLexer() —— 测试 classpath 上没有这个类型：构造即 NoClassDefFoundError。
        init.visitTypeInsn(Opcodes.NEW, "probe/antlrfake/AtLexer");
        init.visitInsn(Opcodes.DUP);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "probe/antlrfake/AtLexer", "<init>", "()V", false);
        init.visitVarInsn(Opcodes.ASTORE, 1);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        addInterfaceBodies(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code public class Hooks extends net.minecraftforge.accesstransformer.parser.AccessTransformerList }——
     *  modernfix 的 {@code FastAccessTransformerList extends AccessTransformerList} 同形。 */
    private static byte[] hooksClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOOKS_INTERNAL, null,
                SHIM_LIST, null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "INSTANCE",
                "L" + HOOKS_INTERNAL + ";", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, SHIM_LIST, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitTypeInsn(Opcodes.NEW, HOOKS_INTERNAL);
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, HOOKS_INTERNAL, "<init>", "()V", false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, HOOKS_INTERNAL, "INSTANCE", "L" + HOOKS_INTERNAL + ";");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] mixinClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN_INTERNAL, null,
                "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void addInterfaceBodies(ClassWriter writer) {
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
    }
}
