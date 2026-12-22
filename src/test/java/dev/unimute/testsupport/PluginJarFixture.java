package dev.unimute.testsupport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 现场生成一个真实的 {@code IMixinConfigPlugin} 实现并写进 jar。
 *
 * <p><b>为什么要真字节</b>：插件「答什么」必须是字节码里的真事实，不能用替身实现接口来验——
 * 那等于拿我们的判据去验我们的判据（与 {@code PluginGateAlignmentTest} 同一条理由）。
 *
 * <p>行为固定：{@code onLoad} 返回、{@code shouldApplyMixin} 恒真、{@code getRefMapperConfig} 返回 {@code null}，
 * {@code getMixins} 返回给定的追加类（0 或 1 条——测试只需要「用到 / 没用到」两档）。
 */
public final class PluginJarFixture {

    public static final String PLUGIN_CLASS = "com.example.plugin.ProbePlugin";

    private PluginJarFixture() {}

    /** 写一个只含这个插件类（顶层）的 jar，返回路径。 */
    public static Path writePluginJar(Path jar, List<String> extraMixins) throws IOException {
        return writeJar(jar, Map.of(internal(PLUGIN_CLASS) + ".class", pluginClass(extraMixins)));
    }

    /** 把若干「条目名 → 字节」写成一个 jar。 */
    public static Path writeJar(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    public static byte[] pluginClass(List<String> extraMixins) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(
                Opcodes.V17,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                internal(PLUGIN_CLASS),
                null,
                "java/lang/Object",
                new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});

        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        writeVoid(writer, "onLoad", "(Ljava/lang/String;)V");
        writeNullString(writer, "getRefMapperConfig");
        writeReturnTrue(writer, "shouldApplyMixin", "(Ljava/lang/String;Ljava/lang/String;)Z");
        writeVoid(writer, "acceptTargets", "(Ljava/util/Set;Ljava/util/Set;)V");
        writeGetMixins(writer, extraMixins);
        writeVoid(
                writer,
                "preApply",
                "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;"
                        + "Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V");
        writeVoid(
                writer,
                "postApply",
                "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;"
                        + "Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V");

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeVoid(ClassWriter writer, String name, String descriptor) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void writeNullString(ClassWriter writer, String name) {
        MethodVisitor method =
                writer.visitMethod(Opcodes.ACC_PUBLIC, name, "()Ljava/lang/String;", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.ACONST_NULL);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void writeReturnTrue(ClassWriter writer, String name, String descriptor) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        method.visitCode();
        method.visitInsn(Opcodes.ICONST_1);
        method.visitInsn(Opcodes.IRETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void writeGetMixins(ClassWriter writer, List<String> extraMixins) {
        MethodVisitor method =
                writer.visitMethod(Opcodes.ACC_PUBLIC, "getMixins", "()Ljava/util/List;", null, null);
        method.visitCode();
        if (extraMixins == null || extraMixins.isEmpty()) {
            method.visitMethodInsn(
                    Opcodes.INVOKESTATIC, "java/util/List", "of", "()Ljava/util/List;", false);
        } else {
            // 显式用 ArrayList 构造：不依赖 List.of 单参重载的链接，也避开 V1_8/V9 类版本与库方法的任何怀疑。
            method.visitTypeInsn(Opcodes.NEW, "java/util/ArrayList");
            method.visitInsn(Opcodes.DUP);
            method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
            for (String extra : extraMixins) {
                method.visitInsn(Opcodes.DUP);
                method.visitLdcInsn(extra);
                method.visitMethodInsn(
                        Opcodes.INVOKEVIRTUAL, "java/util/ArrayList", "add", "(Ljava/lang/Object;)Z", false);
                method.visitInsn(Opcodes.POP);
            }
        }
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static String internal(String dotted) {
        return dotted.replace('.', '/');
    }
}
