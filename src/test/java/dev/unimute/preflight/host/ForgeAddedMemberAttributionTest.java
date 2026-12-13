package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.preflight.InjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * G-28：**Forge 补丁追加的成员**不许记成「模组写错成员」。
 *
 * <p>判据是「这个成员名在我们的表里能不能表达」：原版每个成员名都有映射行，所以
 * 「整条继承链都不声明它、而映射表里这个类也没有这一行」时，这条名字只可能来自
 * Forge / NeoForge 补丁客户端或别的加载器追加的成员面——我们的宿主是原版 + 垫片，
 * 判不了它不存在，归因必须落在<b>我方债</b>（`MIXIN_TARGET_MEMBER_NOT_PROVEN`）。
 *
 * <p>两个方向各一条，唯一变量是「映射表里有没有这个成员名的行」：
 *
 * <ol>
 *   <li>表里没有这一行 → 记我方债（`MIXIN_TARGET_MEMBER_NOT_PROVEN`）；</li>
 *   <li>表里有这一行、宿主里没有这个签名 → 仍记 `MIXIN_TARGET_MEMBER_UNRESOLVED`
 *       （表说原版有这个成员，宿主字节码里没有，那是强证据）。</li>
 * </ol>
 */
class ForgeAddedMemberAttributionTest {

    private static final String MOJMAP_CLASS = "net/minecraft/world/Holder";
    private static final String INTERMEDIARY_CLASS = "net/minecraft/class_1";

    @Test
    void aMemberNameTheTableNeverMentionsIsOurDebtNotTheModsFault(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir);

        InjectionTargetRegistry.Resolution resolution = registry.resolve(MOJMAP_CLASS, "freeze()V");

        LoadRefusal refusal = assertInstanceOf(InjectionTargetRegistry.Resolution.Unresolved.class, resolution)
                .refusal();
        assertEquals(
                "MIXIN_TARGET_MEMBER_NOT_PROVEN",
                refusal.code(),
                "表里根本没有这个名字：只可能来自 Forge 补丁面/别的加载器，归因必须是我方债，不是模组写错成员");
    }

    @Test
    void aMappedNameThatTheHostLacksIsStillTheModsGap(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir);

        InjectionTargetRegistry.Resolution resolution = registry.resolve(MOJMAP_CLASS, "tick(I)V");

        LoadRefusal refusal = assertInstanceOf(InjectionTargetRegistry.Resolution.Unresolved.class, resolution)
                .refusal();
        assertEquals(
                "MIXIN_TARGET_MEMBER_UNRESOLVED",
                refusal.code(),
                "名字在表里有行（原版确实有这个成员名），宿主里却没有这条签名：这一档照旧是强证据，不许借 G-28 换桶");
    }

    private static JarInjectionTargetRegistry registry(Path dir) throws IOException {
        HostClassIndex index = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(hostJar(dir))));
        return new JarInjectionTargetRegistry(index, projection(dir));
    }

    private static HostMemberProjection projection(Path dir) throws IOException {
        Path tiny = dir.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\t" + MOJMAP_CLASS + "\t" + INTERMEDIARY_CLASS,
                        "\tm\t()V\ttick\tmethod_1"),
                StandardCharsets.UTF_8);
        return HostMemberProjection.join(
                HostNameMappings.fromTinyV2("mojmap", tiny), HostNameMappings.fromTinyV2("intermediary", tiny));
    }

    /** 索引里的那个类只声明 {@code method_1()V}：{@code tick(I)V} 与 {@code freeze()V} 都不在。 */
    private static Path hostJar(Path dir) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, INTERMEDIARY_CLASS, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_1", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        Path jar = dir.resolve("host.jar");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(INTERMEDIARY_CLASS + ".class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }
}
