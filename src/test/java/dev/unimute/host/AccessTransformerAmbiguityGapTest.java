package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 一条**只写了名字**的 AT 规则命中两个同名重载时，必须记进缺口台账——不替人挑一个。
 *
 * <p>为什么这条非有不可：{@code access-transformers narrowing-imprecise} 那行日志只解决「读日志的人知道」，
 * 台账与启动摘要「本次放弃了什么」那一节里什么都没有。于是同一个事实在两个读者面前是两副样子：
 * 看日志的人知道我们粗匹配了，读报表的人以为这一档干净。
 *
 * <p>判据只认两件事：规则有没有描述符、它在这份字节里命中几个成员。描述符在 → 精确命中 → 不是缺口
 * （记了就成噪声，台账一旦开始噪声就没人读）；没描述符且命中 ≥2 → 缺口，行里必须列出被命中的成员，
 * 读的人才有可能去给那一行补描述符。
 */
class AccessTransformerAmbiguityGapTest {

    private static final String TARGET = "net/minecraft/class_990041";

    @BeforeEach
    @AfterEach
    void clear() {
        HostBridge.reset();
    }

    @Test
    void aRuleWithoutDescriptorThatHitsTwoOverloadsBecomesAGap() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("m", "", true, "public", "",
                        "public net.minecraft.class_1041 m"))));

        at.apply(TARGET, classWithOverloads());

        List<HostBridge.FacadeGap> gaps = HostBridge.gaps();
        assertEquals(1, gaps.size(), "没写描述符又命中两个同名成员，必须记一条缺口：" + gaps);
        assertEquals(CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(), gaps.get(0).code(),
                "归「我们没判完」那一档，不是「目标不存在」：" + gaps);
        assertTrue(gaps.get(0).detail().contains("m()V") && gaps.get(0).detail().contains("m(I)V"),
                "缺口行必须列出命中的成员，读的人才知道该给哪个成员补描述符：" + gaps.get(0).detail());
    }

    @Test
    void aRuleWithDescriptorHitsOneOverloadAndRecordsNoGap() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("m", "(I)V", true, "public", "",
                        "public net.minecraft.class_1041 m_(I)V"))));

        at.apply(TARGET, classWithOverloads());

        assertEquals(List.of(), HostBridge.gaps(), "精确命中不是缺口，记了就把台账淹掉");
    }

    @Test
    void aFieldRuleHittingItsOnlyFieldRecordsNoGap() {
        AccessTransformers at = AccessTransformers.ofIntermediaryRules(Map.of(TARGET,
                List.of(new AccessTransformers.Rule("field_1", "", false, "public", "",
                        "public net.minecraft.class_1041 field_1"))));

        at.apply(TARGET, classWithField());

        assertEquals(List.of(), HostBridge.gaps(), "字段名唯一（SRG 名全工程唯一），命中一个就不是歧义");
    }

    // ---------------------------------------------------------------- fixtures

    private static byte[] classWithOverloads() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET, null, "java/lang/Object", null);
        method(writer, "m", "()V");
        method(writer, "m", "(I)V");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] classWithField() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "field_1", "I", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void method(ClassWriter writer, String name, String descriptor) {
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
    }
}
