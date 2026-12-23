package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.InjectionTargetRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「同名」的范围必须真的由选择器的成员命名空间收窄。
 *
 * <p>缺陷形态（审② G2）：{@code Namespace.METHOD/FIELD} 在生产里**零调用**——唯一的入口
 * {@code resolve()} 固定传 {@code ANY}，而投影那一支（{@code projectedResolution}）根本不收 namespace。
 * 于是 {@code @Inject(method = "innerTexture")} 与一个同名字段撞上时被判成歧义：
 * 模组被告知「你的目标不明确」，而它明明写的是 {@code method =}。
 *
 * <p>四条用例只动一个变量（命名空间），命中形态与拒绝码都是产品里的真东西：
 * <ul>
 *   <li>{@code METHOD} / {@code FIELD} 各自唯一命中；</li>
 *   <li>{@code ANY}（调用方确实不知道）仍旧判歧义——收窄不是把歧义判据放宽；</li>
 *   <li>同名自证（{@code hitsIn}）按同一个限定数命中数，字段那一档不再是 0 条。</li>
 * </ul>
 *
 * <p>能红的读法：把 {@code resolveIn} 的收窄改回恒 {@code ANY}（或把 {@code resolveBareName} 的入参换回
 * 原始 {@code namespace}），前两条立刻变成 {@code MIXIN_TARGET_MEMBER_AMBIGUOUS}。
 */
class NamespaceNarrowsSameNameTest {

    private static final String ENTITY = "net.minecraft.Entity";
    private static final String TEXTURE_TYPE = "Lnet/minecraft/class_2960;";

    @Test
    void aMethodSelectorIsUniqueEvenWhenAFieldSharesTheName(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory).build();

        JarInjectionTargetRegistry.Resolution.Resolved resolved = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Resolved.class,
                registry.resolveIn(ENTITY, "innerTexture", InjectionTargetRegistry.Namespace.METHOD),
                "@Inject(method = …) 只可能落在方法上：同名字段不该让它变成歧义");

        assertEquals("innerTexture()V", resolved.member(), "命中的是方法那一条，不是字段");
    }

    @Test
    void aFieldSelectorIsUniqueEvenWhenAMethodSharesTheName(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory).build();

        JarInjectionTargetRegistry.Resolution.Resolved resolved = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Resolved.class,
                registry.resolveIn(ENTITY, "innerTexture", InjectionTargetRegistry.Namespace.FIELD),
                "字段选择器只可能落在字段上");

        assertEquals("innerTexture:" + TEXTURE_TYPE, resolved.member(), "命中的是字段那一条");
    }

    @Test
    void withoutANamespaceTheSameNameIsStillAmbiguous(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory).build();

        JarInjectionTargetRegistry.Resolution.Unresolved unresolved = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Unresolved.class,
                registry.resolveIn(ENTITY, "innerTexture", InjectionTargetRegistry.Namespace.ANY),
                "调用方说不清要方法还是字段时，替它挑一个等于替它决定语义");

        assertEquals(
                CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_AMBIGUOUS.code(),
                unresolved.refusal().code(),
                "不限定时跨命名空间同名仍然是「判不了」那条码");
    }

    @Test
    void theSameNameLedgerCountsOnlyTheNarrowedKind(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory).build();

        JarInjectionTargetRegistry.MemberHits.Fetched methodHits = assertInstanceOf(
                JarInjectionTargetRegistry.MemberHits.Fetched.class,
                registry.hitsIn(ENTITY, "innerTexture", InjectionTargetRegistry.Namespace.METHOD));
        JarInjectionTargetRegistry.MemberHits.Fetched fieldHits = assertInstanceOf(
                JarInjectionTargetRegistry.MemberHits.Fetched.class,
                registry.hitsIn(ENTITY, "innerTexture", InjectionTargetRegistry.Namespace.FIELD));

        assertEquals(1, methodHits.matches(), "方法限定下自证只该数方法那条");
        assertEquals(
                1,
                fieldHits.matches(),
                "字段限定下自证也必须数得到字段那条——此前这一档固定按 name( 匹配，字段恒 0 条");
        JarInjectionTargetRegistry.MemberHits.Fetched all = assertInstanceOf(
                JarInjectionTargetRegistry.MemberHits.Fetched.class,
                registry.hitsIn(ENTITY, "innerTexture"));
        assertTrue(
                all.matches() >= 2,
                "不限定时两条都要在，否则「为什么判歧义」在读日志的人那里无从复核");
    }

    /** 一个目标类：同名的方法与字段并存（ArmorTrim 那类真实形态）。 */
    private static Fixture registry(Path directory) {
        return new Fixture(directory.resolve("classes"));
    }

    private static final class Fixture {

        private final Path classes;

        Fixture(Path classes) {
            this.classes = classes;
        }

        Fixture defining(String name, String superName, String[] methods, String[] fields) throws IOException {
            ClassWriter writer = new ClassWriter(0);
            writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, superName, null);
            for (String method : methods) {
                int separator = method.indexOf(':');
                MethodVisitor visitor = writer.visitMethod(
                        Opcodes.ACC_PUBLIC, method.substring(0, separator), method.substring(separator + 1), null, null);
                visitor.visitCode();
                visitor.visitInsn(Opcodes.RETURN);
                visitor.visitMaxs(0, 1);
                visitor.visitEnd();
            }
            for (String field : fields) {
                int separator = field.indexOf(':');
                FieldVisitor visitor = writer.visitField(
                        Opcodes.ACC_PUBLIC, field.substring(0, separator), field.substring(separator + 1), null, null);
                visitor.visitEnd();
            }
            writer.visitEnd();
            Path file = classes.resolve(name + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, writer.toByteArray());
            return this;
        }

        JarInjectionTargetRegistry build() throws IOException {
            new Fixture(classes)
                    .defining(
                            ENTITY,
                            "java/lang/Object",
                            new String[] {"innerTexture:()V"},
                            new String[] {"innerTexture:" + TEXTURE_TYPE});
            return new JarInjectionTargetRegistry(HostClassIndex.ofClassesDirectory(classes));
        }
    }
}
