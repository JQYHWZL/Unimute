package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 对照用例：上游 {@code IMixinConfigPlugin} 的四个行为，我们逐个对上。
 *
 * <table>
 *   <caption>上游行为 → 我们的行为</caption>
 *   <tr><th>上游</th><th>我们</th></tr>
 *   <tr><td>{@code onLoad(配置名)} 在配置初始化时调一次</td><td>{@link MixinPluginHost#onLoad} 同样调一次（重复调用由装配层保证不发生）</td></tr>
 *   <tr><td>{@code shouldApplyMixin(目标, mixin)} 返回 false ⇒ 这条不应用</td><td>同一个返回值，装配层据此整条不应用</td></tr>
 *   <tr><td>插件类取不到 ⇒ 上游硬失败</td><td>{@link MixinPluginHost#UNRESOLVED}：默认宽容全开 + 一行台账，{@code --strict} 不应用</td></tr>
 *   <tr><td>插件抛出 ⇒ 上游硬失败</td><td>{@link MixinPluginHost#THREW}：同上，模组级失败不升成整次启动失败</td></tr>
 * </table>
 *
 * <p>插件夹具由 ASM 现场生成：这样「插件说什么」是字节码里的真事实，不依赖测试自己的判断逻辑。
 */
class MixinPluginHostTest {

    private static final String PLUGIN = "com/example/plugin/VetoPlugin";
    private static final String PLUGIN_NAME = PLUGIN.replace('/', '.');
    private static final String CONFIG = "probe.mixins.json";

    @Test
    void vetoingPluginAnswersFalseAndIsCounted(@TempDir Path directory) throws IOException {
        Path jar = jarWithPlugin(directory, "veto");
        try (MixinPluginHost host = MixinPluginHost.open(jar, "probe.jar", PLUGIN_NAME)) {
            assertTrue(host.available(), "插件类在制品里，必须建得起来: " + host.failureDetail());
            assertNull(host.failureCode(), "建起来了就没有码");
            assertTrue(host.onLoad(CONFIG), "onLoad 必须调得通");
            assertFalse(host.shouldApplyMixin("com.example.Target", "com.example.mixin.TickMixin"),
                    "插件说 false 时我们不许自作主张改成 true");
            assertTrue(host.evidenceLine(CONFIG).contains("vetoed=1"), "否决要计数: " + host.evidenceLine(CONFIG));
        }
    }

    @Test
    void allowingPluginAnswersTrue(@TempDir Path directory) throws IOException {
        Path jar = jarWithPlugin(directory, "allow");
        try (MixinPluginHost host = MixinPluginHost.open(jar, "probe.jar", PLUGIN_NAME)) {
            assertTrue(host.onLoad(CONFIG), "onLoad 必须调得通");
            assertTrue(host.shouldApplyMixin("com.example.Target", "com.example.mixin.TickMixin"),
                    "插件说 true 时必须应用");
            assertTrue(host.evidenceLine(CONFIG).contains("vetoed=0"), "没有否决: " + host.evidenceLine(CONFIG));
        }
    }

    @Test
    void missingPluginClassIsUnresolvedAndStaysLenient(@TempDir Path directory) throws IOException {
        Path jar = jarWithPlugin(directory, "allow");
        try (MixinPluginHost host = MixinPluginHost.open(jar, "probe.jar", "com.example.plugin.NotThere")) {
            assertFalse(host.available(), "类不在制品里就不许假装建起来了");
            assertEquals(MixinPluginHost.UNRESOLVED, host.failureCode(), "码要说是「取不到」这一档");
            assertTrue(host.failureDetail().contains("com.example.plugin.NotThere"), "证据要点名类: " + host.failureDetail());
            assertTrue(host.shouldApplyMixin("com.example.Target", "com.example.mixin.TickMixin"),
                    "判不了时的默认是「应用」（上游：没有插件就没有门），判不了这件事由码单独说");
        }
    }

    @Test
    void throwingOnLoadIsRecordedAsThrew(@TempDir Path directory) throws IOException {
        Path jar = jarWithPlugin(directory, "throw-on-load");
        try (MixinPluginHost host = MixinPluginHost.open(jar, "probe.jar", PLUGIN_NAME)) {
            assertFalse(host.onLoad(CONFIG), "onLoad 抛出必须如实返回 false");
            assertEquals(MixinPluginHost.THREW, host.failureCode(), "抛出与取不到是两档，码必须分开");
            assertTrue(host.failureDetail().contains("onLoad"), "证据要点名是哪个成员抛的: " + host.failureDetail());
        }
    }

    // ---------------------------------------------------------------- fixture

    private static Path jarWithPlugin(Path directory, String mode) throws IOException {
        Path jar = directory.resolve("probe.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write("{\"schemaVersion\":1,\"id\":\"pluginprobe\",\"version\":\"1.0.0\"}"
                    .getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(PLUGIN + ".class"));
            out.write(pluginClass(mode));
            out.closeEntry();
        }
        return jar;
    }

    /**
     * 生成一个 {@code IMixinConfigPlugin} 实现。三种模式：veto（shouldApplyMixin→false）、
     * allow（→true）、throw-on-load（onLoad 抛 IllegalStateException）。
     */
    private static byte[] pluginClass(String mode) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PLUGIN, null, "java/lang/Object",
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
        if ("throw-on-load".equals(mode)) {
            onLoad.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
            onLoad.visitInsn(Opcodes.DUP);
            onLoad.visitLdcInsn("u314: plugin refuses to load");
            onLoad.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                    "(Ljava/lang/String;)V", false);
            onLoad.visitInsn(Opcodes.ATHROW);
        }
        onLoad.visitInsn(Opcodes.RETURN);
        onLoad.visitMaxs(0, 0);
        onLoad.visitEnd();

        MethodVisitor should = writer.visitMethod(Opcodes.ACC_PUBLIC, "shouldApplyMixin",
                "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
        should.visitCode();
        should.visitInsn("veto".equals(mode) ? Opcodes.ICONST_0 : Opcodes.ICONST_1);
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

        MethodVisitor mixins = writer.visitMethod(Opcodes.ACC_PUBLIC, "getMixins",
                "()Ljava/util/List;", null, null);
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
