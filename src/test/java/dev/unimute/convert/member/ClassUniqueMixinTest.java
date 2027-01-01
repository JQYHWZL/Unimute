package dev.unimute.convert.member;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.MixinClassReader;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 类级 {@code @Unique}（写在 mixin 类上）的事实承载：<b>整类里没被别的 Mixin 注解领走的方法</b>都按
 * 「只新增、不覆写」走，进 {@code MixinClass.uniqueMembers}，不再是 {@code UNIQUE_CLASS_LEVEL_UNSUPPORTED} 缺口。
 *
 * <p>上游依据：{@code org/spongepowered/asm/mixin/Unique.java} 的 javadoc 写明「To mark all methods in a mixin
 * as unique, apply the annotation to the mixin itself」；{@code MixinPreProcessorStandard#attachUniqueMethod:521}
 * 的判据是 {@code method.isUnique() || this.mixin.isUnique()}，而 {@code attachMethods:325} 先分派
 * 注入器/访问器/@Shadow/@Overwrite，最后才落到 unique 那一档——所以「被别的 Mixin 注解领走的方法不算」，
 * 构造器与类初始化器也不算。
 *
 * <p>真实锚：architectury-9.2.14-fabric 的 {@code MixinEffectInstance} / {@code MixinMinecraft} 把
 * {@code @Unique} 写在类上（r10 CI 上两件各有 1 条 {@code UNIQUE_CLASS_LEVEL_UNSUPPORTED}）。
 */
class ClassUniqueMixinTest {

    private static final String MIXIN = "com.example.mixin.ClassUniqueMixin";
    private static final String ENTRY = "com/example/mixin/ClassUniqueMixin.class";
    private static final String TARGET = "net/minecraft/client/MinecraftClient";

    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    private static byte[] mixin(boolean classUnique) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN.replace('.', '/'), null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(TARGET));
        targets.visitEnd();
        mixin.visitEnd();
        if (classUnique) {
            writer.visitAnnotation(UNIQUE, true).visitEnd();
        }
        writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null).visitEnd();
        writer.visitMethod(Opcodes.ACC_PRIVATE, "helper", "()V", null, null).visitEnd();
        MethodVisitor shadowed = writer.visitMethod(Opcodes.ACC_PRIVATE, "shadowed", "()V", null, null);
        shadowed.visitAnnotation(SHADOW, true).visitEnd();
        shadowed.visitEnd();
        MethodVisitor overwrite = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        overwrite.visitAnnotation(OVERWRITE, true).visitEnd();
        overwrite.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MemberAnnotations.Enrichment enrich(boolean classUnique) {
        return MemberAnnotations.enrich("FABRIC", MIXIN, ENTRY, mixin(classUnique));
    }

    private static List<String> classLevelDeclarations(MemberAnnotations.Enrichment enrichment) {
        return enrichment.declared().unmappable().stream()
                .map(MixinClassReader.Unmapped::declaration)
                .filter("Unique"::equals)
                .toList();
    }

    @Test
    void classLevelUniqueCarriesEveryPlainMethodAndStopsBeingAGap() {
        MemberAnnotations.Enrichment enrichment = enrich(true);

        assertEquals(List.of("helper()V"), enrichment.declared().classUniqueMethods(),
                "只有没被别的 Mixin 注解领走的方法算：@Shadow 的、@Overwrite 的与 <init> 都不在里");
        assertEquals(List.of("helper()V"), enrichment.uniqueMembers(),
                "类级 @Unique 覆盖到的方法与成员级 @Unique 同栏承载（IR 的 MixinClass.uniqueMembers）");
        assertTrue(classLevelDeclarations(enrichment).isEmpty(),
                "有载体了就不许再记「Unique」这条未承载声明：" + enrichment.declared().unmappable());
    }

    @Test
    void withoutClassLevelUniqueNothingChanges() {
        MemberAnnotations.Enrichment enrichment = enrich(false);

        assertTrue(enrichment.declared().classUniqueMethods().isEmpty(),
                "没写类级 @Unique 时这一栏就是空的——空不是「已经承载」，也不该凭空产出条目");
        assertTrue(enrichment.uniqueMembers().isEmpty(),
                "三个方法分别是 @Shadow/@Overwrite/构造器，都不该被算成 @Unique 成员：" + enrichment.uniqueMembers());
    }
}
