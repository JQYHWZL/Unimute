package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.InjectionTargetRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 通配选择器在插槽解析上必须返回**全部命中**，而不是一枚 {@code MIXIN_TARGET_WILDCARD_UNSUPPORTED} 缺口。
 *
 * <p>上游语义是「该前缀下的所有方法，逐个应用」。压成缺口意味着玩家少了几处注入，而记录表上只写
 * 「我们没承载」——既少做又把责任揽到自己头上，是最贵的一种假缺口。
 */
class WildcardTargetResolutionTest {

    private static final String TARGET = "net.minecraft.Target";

    @Test
    void prefixWildcardReturnsEveryMatch(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));

        InjectionTargetRegistry.Resolution.Multiple multiple = assertInstanceOf(
                InjectionTargetRegistry.Resolution.Multiple.class,
                registry.resolve(TARGET, "render*"),
                "三条命中必须全部交出去");

        assertEquals(2, multiple.count(), "`render*` 只命中名为 render 的两个重载");
        assertEquals(List.of("render()V", "render(I)V"),
                multiple.matches().stream().map(member -> member.name() + member.descriptor()).toList(),
                "父类上的 renderBase 不在命中里：上游只在目标类自己声明的方法里找落点");
    }

    @Test
    void singleMatchIsAnOrdinaryResolvedTarget(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));

        InjectionTargetRegistry.Resolution.Resolved resolved = assertInstanceOf(
                InjectionTargetRegistry.Resolution.Resolved.class,
                registry.resolve(TARGET, "tick*"));
        assertEquals("tick()V", resolved.member());
    }

    @Test
    void zeroMatchStaysAMemberAbsenceNotAWildcardGap(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));

        InjectionTargetRegistry.Resolution.Unresolved unresolved = assertInstanceOf(
                InjectionTargetRegistry.Resolution.Unresolved.class,
                registry.resolve(TARGET, "jump*"));
        assertEquals("MIXIN_TARGET_MEMBER_UNRESOLVED", unresolved.refusal().code(),
                "零命中是「宿主里没有这个前缀」，不是「我们不支持通配」：" + unresolved.refusal().detail());
        assertTrue(unresolved.refusal().detail().toLowerCase(java.util.Locale.ROOT).contains("jump"),
                "证据里要带选择器原文：" + unresolved.refusal().detail());
    }

    private static HostClassIndex index(Path directory) throws IOException {
        Path root = directory.resolve("classes");
        Files.createDirectories(root.resolve("net/minecraft"));
        ClassWriter base = new ClassWriter(0);
        base.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/Base", null, "java/lang/Object", null);
        method(base, "renderBase");
        base.visitEnd();
        Files.write(root.resolve("net/minecraft/Base.class"), base.toByteArray());

        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/Target", null, "net/minecraft/Base", null);
        method(writer, "tick");
        method(writer, "render", "()V");
        method(writer, "render", "(I)V");
        method(writer, "renderAll", "()V");
        writer.visitEnd();
        Files.write(root.resolve("net/minecraft/Target.class"), writer.toByteArray());
        return HostClassIndex.ofClassesDirectory(root);
    }

    private static void method(ClassWriter writer, String name) {
        method(writer, name, "()V");
    }

    private static void method(ClassWriter writer, String name, String descriptor) {
        MethodVisitor visitor = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        visitor.visitCode();
        visitor.visitInsn(Opcodes.RETURN);
        visitor.visitMaxs(0, 1);
        visitor.visitEnd();
    }
}
