package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 判定档 {@code WIDENED} 必须在**真实声明的写法**上产得出来。
 *
 * <p>这一组补的是「判据从上线起就永远查到空」那类案子：{@link AccessWidenerView} 按名字匹配，
 * 而转换器产出的目标写作 {@code owner#name+descriptor}（{@code class_265#field_1401Lnet/minecraft/class_251;}、
 * {@code class_437#method_25429(Lnet/minecraft/class_364;)Lnet/minecraft/class_364;}）。
 * 记录整串、查询裸名时两边永远不相等，于是 {@code WIDENED} 一档从未产出过——而它看起来完全正常：
 * 有视图、有判定、有用例，只是那些用例喂的是「不带描述符」的写法。
 *
 * <p>所以这里两个方向都要有：带描述符的声明必须判成 {@code WIDENED}，没声明它的成员必须仍是
 * {@code NOT_ACCESSIBLE}。只有一向就会把一条判据验成常量。
 */
class AccessWidenerVerdictTierTest {

    private static final String OWNER = "net.minecraft.Thing";

    @Test
    void memberDeclaredWithDescriptorBecomesWidened(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));
        List<UmIr.AccessWidener> wideners = List.of(new UmIr.AccessWidener(
                "thing.accesswidener",
                List.of(
                        declaration(UmIr.AccessTargetKind.METHOD, OWNER + "#hidden()V"),
                        declaration(UmIr.AccessTargetKind.FIELD, OWNER + "#secretZ"))));

        HostMemberAccess.AccessDecision method = registry.accessOf(OWNER, "hidden()V", wideners).orElseThrow();
        HostMemberAccess.AccessDecision field = registry.accessOf(OWNER, "secret:Z", wideners).orElseThrow();

        assertEquals(HostMemberAccess.AccessVerdict.WIDENED, method.verdict(), method.explanation());
        assertEquals(HostMemberAccess.AccessVerdict.WIDENED, field.verdict(), field.explanation());
    }

    @Test
    void memberNotDeclaredStaysNotAccessible(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));
        List<UmIr.AccessWidener> wideners = List.of(new UmIr.AccessWidener(
                "thing.accesswidener", List.of(declaration(UmIr.AccessTargetKind.METHOD, OWNER + "#hidden()V"))));

        assertEquals(
                HostMemberAccess.AccessVerdict.WIDENED,
                registry.accessOf(OWNER, "hidden()V", wideners).orElseThrow().verdict());
        assertEquals(
                HostMemberAccess.AccessVerdict.NOT_ACCESSIBLE,
                registry.accessOf(OWNER, "secret:Z", wideners).orElseThrow().verdict(),
                "放宽的是 hidden()V，没声明的字段必须仍是 NOT_ACCESSIBLE——放宽判据不许连带别的成员");

    }

    @Test
    void publicMemberNeedsNoWidening(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));
        List<UmIr.AccessWidener> wideners = List.of(new UmIr.AccessWidener(
                "thing.accesswidener", List.of(declaration(UmIr.AccessTargetKind.METHOD, OWNER + "#open()V"))));

        assertEquals(
                HostMemberAccess.AccessVerdict.ACCESSIBLE,
                registry.accessOf(OWNER, "open()V", wideners).orElseThrow().verdict(),
                "本来就 public 的成员是 ACCESSIBLE，不是 WIDENED：两档混起来，摘要里的 WIDENED 就失去意义");

    }

    @Test
    void nameOnlyDeclarationMatchesTheBareName(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));
        List<UmIr.AccessWidener> wideners = List.of(new UmIr.AccessWidener(
                "thing.accesswidener", List.of(declaration(UmIr.AccessTargetKind.METHOD, OWNER + "#hidden"))));

        assertEquals(
                HostMemberAccess.AccessVerdict.WIDENED,
                registry.accessOf(OWNER, "hidden()V", wideners).orElseThrow().verdict(),
                "不带描述符的写法（手写 IR / 用例）也必须照旧命中：放宽的是名字");
    }

    @Test
    void emptyDeclarationsBehaveLikeNoWidenerAtAll(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index(directory));

        assertEquals(
                HostMemberAccess.AccessVerdict.NOT_ACCESSIBLE,
                registry.accessOf(OWNER, "hidden()V", List.of()).orElseThrow().verdict(),
                "没有 AW 的模组走空列表：不许因为「传了个空集合」就把判定换成放行");
    }

    private static UmIr.AccessWidenerDeclaration declaration(UmIr.AccessTargetKind kind, String target) {
        return new UmIr.AccessWidenerDeclaration(UmIr.AccessModifier.ACCESSIBLE, kind, target);
    }

    private static HostClassIndex index(Path directory) throws IOException {
        Path root = directory.resolve("classes");
        Files.createDirectories(root.resolve("net/minecraft"));
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "net/minecraft/Thing", null, "java/lang/Object", null);
        method(writer, "open", "()V", Opcodes.ACC_PUBLIC);
        method(writer, "hidden", "()V", Opcodes.ACC_PRIVATE);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, "secret", "Z", null, null);
        field.visitEnd();
        writer.visitEnd();
        Files.write(root.resolve("net/minecraft/Thing.class"), writer.toByteArray());
        return HostClassIndex.ofClassesDirectory(root);
    }

    private static void method(ClassWriter writer, String name, String descriptor, int access) {
        MethodVisitor visitor = writer.visitMethod(access, name, descriptor, null, null);
        visitor.visitCode();
        visitor.visitInsn(Opcodes.RETURN);
        visitor.visitMaxs(0, 1);
        visitor.visitEnd();
    }
}
