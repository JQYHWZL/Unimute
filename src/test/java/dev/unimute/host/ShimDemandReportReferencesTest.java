package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.ShimDemand;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 需求面收全 + 缺失点名（问题 5 / 问题 1）：
 *
 * <ul>
 *   <li>只写在一个字段注解、字段描述符里的垫片类引用也必须进 {@link ShimDemand}——旧版只看 {@code SlotClaim}
 *       （注入目标），注解和字段类型里的引用在需求面上是隐形的；</li>
 *   <li>点名了但运行期取不到字节的垫片类必须被 {@code missingLine} 逐个点名（不是只报个数量）。</li>
 * </ul>
 */
class ShimDemandReportReferencesTest {

    private static byte[] syntheticModClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/ModThing", null, "java/lang/Object", null);
        // 字段描述符引用一个垫片包里的类：不进 SlotClaim，但运行时链接会去找它。
        FieldVisitor field = cw.visitField(
                Opcodes.ACC_PUBLIC,
                "handler",
                "Lnet/minecraftforge/eventbus/api/SubscribeEvent;",
                null,
                null);
        field.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true).visitEnd();
        field.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] syntheticAnnotatedClass() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/ModAnnotated", null, "java/lang/Object", null);
        AnnotationVisitor ann = cw.visitAnnotation("Lnet/fabricmc/api/Environment;", true);
        ann.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void collectFromJarsSeesDescriptorAndAnnotationReferences(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("mod.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("example/ModThing.class"));
            out.write(syntheticModClass());
            out.closeEntry();
            out.putNextEntry(new JarEntry("example/ModAnnotated.class"));
            out.write(syntheticAnnotatedClass());
            out.closeEntry();
        }

        ShimDemand demand = ShimDemandReport.collect(List.of(), List.of(jar));
        assertTrue(
                demand.snapshot().containsKey("net.minecraftforge.eventbus.api.SubscribeEvent"),
                "字段描述符/字段注解里的垫片类引用必须进需求面: " + demand.snapshot().keySet());
        assertTrue(
                demand.snapshot().containsKey("net.fabricmc.api.Environment"),
                "类注解里的垫片类引用必须进需求面: " + demand.snapshot().keySet());
    }

    @Test
    void missingLineNamesEveryDemandedShimWhoseBytesAreAbsent() {
        ShimDemand demand = new ShimDemand();
        demand.requestedClass("net.minecraftforge.eventbus.api.SubscribeEvent");
        demand.requestedClass("net.minecraftforge.doesnotexist.NoSuchShim");

        String line = ShimDemandReport.missingLine(demand);
        assertTrue(line.contains("net.minecraftforge.doesnotexist.NoSuchShim"), line);
        assertTrue(line.contains("reason=shim-bytes-absent"), line);
        // 行里的 classes 数必须等于运行期真正取不到字节的点名类数：不是常量、不是估计。
        long absent = demand.snapshot().keySet().stream()
                .filter(name -> HostClassLoader.shimBytes(name.replace('.', '/')).isEmpty())
                .count();
        assertTrue(line.contains("classes=" + absent + " "), line + " (absent=" + absent + ")");
        assertFalse(absent == 0, "本用例至少应有一条取不到字节的点名");
    }
}
