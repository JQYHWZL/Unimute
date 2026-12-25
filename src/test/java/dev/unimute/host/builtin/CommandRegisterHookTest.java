package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.HostClassLoader;
import dev.unimute.host.InjectionWiring;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 命令注册钩子的两条判据：<b>在真实原版字节上真的装上了</b>、<b>目标类不在时带码缺席</b>。
 *
 * <p>为什么这两条都要走 {@code InjectionWiring}：内置钩子最容易死在「看起来装了」——计划生成了、
 * 站点没落上，而日志里既没有 applied 也没有 reason。这里用产品走的那条装配路径，一次真字节、一次缺类，
 * 两种结局都必须在这一节里写出来。
 */
class CommandRegisterHookTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String HOOK = "dev.unimute.host.builtin.CommandRegisterHook";
    private static final String COMMANDS = "net.minecraft.class_2170";

    @Test
    void theHookLandsOnTheRealCommnadsConstructor() throws IOException {
        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(), Map.of(), HostClassLoader.readClasses(Path.of(VANILLA_JAR)));

        List<String> sites = applied.builtinSites();
        String line = sites.stream()
                .filter(candidate -> candidate.contains("mixin=" + HOOK))
                .findFirst()
                .orElseThrow(() -> new AssertionError("内置站点里没有这个钩子：" + sites));
        assertTrue(line.contains("target=" + COMMANDS + "#<init>"),
                "要打在 Commands 的构造器上：" + line);
        assertTrue(line.contains("state=applied"),
                "真实原版字节里这个构造器在，站点必须真的落上：" + line);
    }

    @Test
    void anAbsentCommandsClassIsNamedWithACodeInsteadOfDisappearing(@TempDir Path directory) throws IOException {
        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(), Map.of(), HostClassLoader.readClasses(bareHostJar(directory)));

        List<String> sites = applied.builtinSites();
        String line = sites.stream()
                .filter(candidate -> candidate.contains("mixin=" + HOOK))
                .findFirst()
                .orElseThrow(() -> new AssertionError("目标类不在时钩子从站点清单里消失了：" + sites));
        assertTrue(line.contains("state=absent"), "目标类不在就是缺席：" + line);
        assertTrue(line.contains("reason=") && !line.contains("reason= "),
                "缺席必须带原因码，不许静默不挂：" + line);
    }

    /** 只含一个与钩子无关的类的宿主 jar：所有内置站点因此全部缺席。 */
    private static Path bareHostJar(Path directory) throws IOException {
        Path jar = directory.resolve("bare-host.jar");
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "net/example/HostWidget",
                null, "java/lang/Object", null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(0, 0);
        constructor.visitEnd();
        writer.visitEnd();
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("net/example/HostWidget.class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }
}
