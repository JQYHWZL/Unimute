package dev.unimute.convert.member;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * D-27：{@code @Mixin(priority = N)} 经过成员注解承载层之后必须**仍是 N**。
 *
 * <p>缺陷形态：{@code MemberAnnotations#withProvenance} 用 7 参便捷构造重建 {@code Declared}，
 * 那个构造把优先级折成 {@code OptionalInt.empty()}；三个转换器都只消费 {@code enrichment.declared()}，
 * 于是多件模组打同一目标时的定序静默回落配置缺省。
 */
class PrioritySurvivesEnrichmentTest {

    private static final String MIXIN_CLASS = "com.example.mixin.PriorityMixin";
    private static final String MIXIN_ENTRY = "com/example/mixin/PriorityMixin.class";

    @Test
    void mixinPrioritySurvivesEnrichment() {
        MemberAnnotations.Enrichment enrichment = MemberAnnotations.enrich(
                "FABRIC", MIXIN_CLASS, MIXIN_ENTRY, prioritizedMixin(1500));

        assertEquals(OptionalInt.of(1500), enrichment.declared().priority(),
                "D-27：@Mixin(priority=1500) 经 enrichment 之后必须还是 1500（7 参便捷构造会折成 empty）");
    }

    @Test
    void absentPriorityStaysEmpty() {
        MemberAnnotations.Enrichment enrichment = MemberAnnotations.enrich(
                "FABRIC", MIXIN_CLASS, MIXIN_ENTRY, prioritizedMixin(null));

        assertEquals(OptionalInt.empty(), enrichment.declared().priority(),
                "没写 priority 就是没有——不许补一个 1000 之类的默认值进来");
    }

    /** 造一个只带 {@code @Mixin(targets=…)}（以及可选 {@code priority}）的 mixin 类。 */
    private static byte[] prioritizedMixin(Integer priority) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN_CLASS.replace('.', '/'), null,
                "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("targets");
        targets.visit(null, "net.minecraft.client.MinecraftClient");
        targets.visitEnd();
        if (priority != null) {
            mixin.visit("priority", priority);
        }
        mixin.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
