package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.extras.ExtrasKind;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 支持面只有一处：MixinExtras 注入器族的登记处是 {@link ExtrasKind}，转换层不再自己判一次。
 *
 * <p>防的是「同一处注入两处记账」：注入侧 {@code ExtrasStage} 已经会改写这一族并记 {@code APPLIED/REFUSED}，
 * 转换层若还把它记成未承载声明，就会在台账里写「没承载」、运行期又真的改了字节——{@code injection refused}
 * 永不清零，那些制品永远进不了「完全生效」。
 *
 * <p>判据必须与 {@link ExtrasKind} 集合逐一相等（{@code ExtrasKind.values()} 派生，不手抄第二份），
 * 也不能退回到 {@code rewriteImplemented()}：那个标志对 {@code @ModifyReturnValue} 是过期的 {@code false}。
 */
class MixinExtrasLedgerAgreementTest {

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INTRINSIC = "Lorg/spongepowered/asm/mixin/Intrinsic;";
    private static final String MIXIN_CLASS = "com.example.mixin.ExtrasAgreementMixin";
    private static final String TARGET = "net/minecraft/client/MinecraftClient";

    @Test
    void everyRegisteredExtrasDescriptorStopsProducingAnUnmappedDeclaration() {
        List<String> descriptors = new ArrayList<>();
        for (ExtrasKind kind : ExtrasKind.values()) {
            descriptors.add(kind.descriptor());
        }

        MixinClassReader.Declared declared = MixinClassReader.read(MIXIN_CLASS, mixinBytes(descriptors));

        assertEquals(8, descriptors.size(), "注册表当前是 8 个描述符（7 个 MixinExtras 注入器 + @ModifyArgs）");
        assertTrue(
                declared.unmappable().isEmpty(),
                () -> "ExtrasKind 注册表里的描述符整族都不许再记未承载声明（注入侧 ExtrasStage 会记账）："
                        + declared.unmappable());
    }

    @Test
    void aMixinFamilyAnnotationOutsideTheRegistryStillProducesAnUnmappedDeclaration() {
        MixinClassReader.Declared declared = MixinClassReader.read(MIXIN_CLASS, mixinBytes(List.of(INTRINSIC)));

        assertEquals(
                List.of("Intrinsic"),
                declared.unmappable().stream().map(MixinClassReader.Unmapped::declaration).toList(),
                "不在 ExtrasKind 里的 Mixin 家族注解我们确实没承载，必须仍是缺口（否则就是静默少做）");
    }

    private static byte[] mixinBytes(List<String> methodAnnotations) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, MIXIN_CLASS.replace('.', '/'), null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN, false);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(TARGET));
        targets.visitEnd();
        mixin.visitEnd();

        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        for (String descriptor : methodAnnotations) {
            tick.visitAnnotation(descriptor, false).visitEnd();
        }
        tick.visitCode();
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 1);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
