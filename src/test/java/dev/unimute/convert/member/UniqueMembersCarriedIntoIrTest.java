package dev.unimute.convert.member;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.MixinClassReader;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 成员级 {@code @Unique} 有了载体之后的契约：**写了就进 IR，且不再算缺口；没写不等于「已承载」**。
 *
 * <p>来由：这一族以前只能记 {@code UNIQUE_MEMBER_UNSUPPORTED}（modernfix 上 36 次）。载体
 * （{@code MixinClass.uniqueMembers}）落地后，同一个事实必须<b>只出现一处</b>——IR 里有一份，
 * 未映射清单里就不能再有它，否则「清单非空即 CLS-006」会把正常制品判死（这正是 {@code @Shadow}/{@code @Final}
 * 当年踩过的形态）。
 */
class UniqueMembersCarriedIntoIrTest {

    private static final String MIXIN = "com.example.mixin.UniqueCarrierMixin";
    private static final String ENTRY = "com/example/mixin/UniqueCarrierMixin.class";
    private static final String TARGET = "net/minecraft/client/MinecraftClient";

    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String FINAL = "Lorg/spongepowered/asm/mixin/Final;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    /** {@code fields} 里每项写「名字 注解」，注解为空表示不带注解。 */
    private static byte[] mixin(List<String[]> fields) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN.replace('.', '/'), null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(TARGET));
        targets.visitEnd();
        mixin.visitEnd();
        for (String[] field : fields) {
            FieldVisitor visitor = writer.visitField(Opcodes.ACC_PRIVATE, field[0], "I", null, null);
            if (field.length > 1 && !field[1].isEmpty()) {
                visitor.visitAnnotation(field[1], true).visitEnd();
            }
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MemberAnnotations.Enrichment enrich(List<String[]> fields) {
        return MemberAnnotations.enrich("FABRIC", MIXIN, ENTRY, mixin(fields));
    }

    private static List<String> uniqueDeclarations(MemberAnnotations.Enrichment enrichment) {
        return enrichment.declared().unmappable().stream()
                .map(MixinClassReader.Unmapped::declaration)
                .filter(declaration -> declaration.equals(MixinClassReader.MEMBER_UNIQUE_DECLARATION))
                .toList();
    }

    @Test
    void aUniqueMemberIsCarriedIntoTheIrAndStopsBeingAGap() {
        MemberAnnotations.Enrichment enrichment = enrich(List.<String[]>of(new String[] {"cache", UNIQUE}));

        assertEquals(List.of("cache:I"), enrichment.uniqueMembers(),
                "成员级 @Unique 必须按「名字:描述符」进 uniqueMembers，写法与 shadowMembers 相同");
        assertTrue(uniqueDeclarations(enrichment).isEmpty(),
                "已承载的事实不许再进未映射清单：同一件事记两遍会让正常制品被 CLS-006 判死");
        assertTrue(MemberAnnotations.carriesMemberFacts(Set.of(MemberAnnotations.Kind.UNIQUE)),
                "判据要把 UNIQUE 计入「已承载」，否则上面两条会互相矛盾");
    }

    @Test
    void withoutAUniqueMemberTheListIsEmptyAndThatIsNotAClaim() {
        MemberAnnotations.Enrichment enrichment = enrich(List.<String[]>of(new String[] {"shadowed", SHADOW}));

        assertTrue(enrichment.uniqueMembers().isEmpty(),
                "没有 @Unique 成员时这一栏就是空数组——空不是「已承载」，也不该因此产生任何声明");
        assertTrue(uniqueDeclarations(enrichment).isEmpty(), "没有 @Unique 声明就没有对应缺口");
        assertTrue(MemberAnnotations.carriesMemberFacts(Set.of(MemberAnnotations.Kind.SHADOW)),
                "带 @Shadow 的成员本来就已承载（回归守卫：别把已承载的判成没载）");
    }

    @Test
    void theSameMemberIsListedOnceEvenWithSeveralAnnotations() {
        MemberAnnotations.Enrichment enrichment = enrich(List.<String[]>of(
                new String[] {"cache", UNIQUE},
                new String[] {"cacheAlsoFinal", FINAL}));

        assertEquals(1, enrichment.uniqueMembers().size(),
                "一个成员只出现一次：" + enrichment.uniqueMembers());
        assertEquals(List.of("cache:I"), enrichment.uniqueMembers(), "按成员去重，不是按注解计数");
    }
}
