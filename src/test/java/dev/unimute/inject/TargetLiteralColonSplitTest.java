package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@code @At(target = "Lowner;name:desc")} 的切分点：<b>冒号属于分隔符，不属于描述符</b>。
 *
 * <p>为什么值得一组独立用例：这个位置错一次不是「少匹配一条」，而是把 {@code :Z} / {@code :Lnet/minecraft/class_293;}
 * 这种冒号开头的字串当描述符交给 ASM 的 {@code Type.getType}，抛
 * {@code IllegalArgumentException: Invalid descriptor}，再被装载层记成 {@code INTERNAL_DEFECT}——
 * 玩家看到的是「加载器内部坏了」，而根因只是这里少剥了一个冒号（这一条来自 5 组矩阵里 3 组的阻断项）。
 *
 * <p>唯一变量是字面量形态：字段（对象类型描述符 / 基本类型描述符）与方法（{@code name(desc)ret}）各走一遍，
 * 断言收下的描述符<b>一个冒号都没有</b>，且拼回去的形态与传进来的一致。
 */
class TargetLiteralColonSplitTest {

    /** 记录 {@code translateMemberName} 收到的名字与描述符：判据就在这两个实参上。 */
    private static final class Recording implements TargetNameTranslation {

        private String seenName = "";

        private String seenDescriptor = "";

        @Override
        public Outcome translate(String requestedInternalName) {
            return new Outcome.Translated(requestedInternalName);
        }

        @Override
        public Optional<String> translateMemberName(
                String mixinClassInternal, String translatedClassInternal, String name, String descriptor) {
            seenName = name;
            seenDescriptor = descriptor;
            return Optional.of(name + "_host");
        }
    }

    @Test
    void fieldSelectorSplitDropsTheColon() {
        MemberSelectorText parsed = MemberSelectorText.parse("foo:Lnet/minecraft/class_293;").orElseThrow();
        assertEquals("foo", parsed.name());
        assertEquals("Lnet/minecraft/class_293;", parsed.descriptor());
    }

    @Test
    void primitiveFieldSelectorSplitDropsTheColon() {
        MemberSelectorText parsed = MemberSelectorText.parse("name:Z").orElseThrow();
        assertEquals("name", parsed.name());
        assertEquals("Z", parsed.descriptor());
    }

    @Test
    void bareDescriptorsPassThroughUnchanged() {
        assertEquals("foo:Lnet/minecraft/class_293;",
                MemberSelectorText.selectorOf("foo", "Lnet/minecraft/class_293;"));
        assertEquals("foo:[[Lnet/minecraft/class_293;",
                MemberSelectorText.selectorOf("foo", "[[Lnet/minecraft/class_293;"));
    }

    @Test
    void fieldTargetLiteralWithTypeDescriptorHandsAsmACleanDescriptor() {
        Recording translation = new Recording();
        Optional<String> rewritten = InjectionEngine.translateTargetLiteral(
                "Lnet/minecraft/class_293;field_1234:Lnet/minecraft/class_293;", translation, "mixintest");
        assertEquals("field_1234", translation.seenName);
        assertEquals("Lnet/minecraft/class_293;", translation.seenDescriptor, "描述符里不许带冒号");
        assertFalse(translation.seenDescriptor.startsWith(":"), "冒号开头的描述符会让 ASM 抛 Invalid descriptor");
        assertEquals(Optional.of(
                        "Lnet/minecraft/class_293;field_1234_host:Lnet/minecraft/class_293;"), rewritten,
                "名字换了、描述符与分隔冒号都按原形态拼回去");
    }

    @Test
    void fieldTargetLiteralWithPrimitiveDescriptorHandsAsmACleanDescriptor() {
        Recording translation = new Recording();
        Optional<String> rewritten = InjectionEngine.translateTargetLiteral(
                "Lnet/minecraft/class_293;f_1234_:Z", translation, "mixintest");
        assertEquals("f_1234_", translation.seenName);
        assertEquals("Z", translation.seenDescriptor, "基本类型描述符同样不许带冒号");
        assertEquals(Optional.of("Lnet/minecraft/class_293;f_1234__host:Z"), rewritten);
    }

    @Test
    void methodTargetLiteralKeepsItsDescriptorUnchanged() {
        Recording translation = new Recording();
        Optional<String> rewritten = InjectionEngine.translateTargetLiteral(
                "Lnet/minecraft/class_293;method_1234(Lnet/minecraft/class_2586;)V", translation, "mixintest");
        assertEquals("method_1234", translation.seenName);
        assertEquals("(Lnet/minecraft/class_2586;)V", translation.seenDescriptor);
        assertEquals(Optional.of("Lnet/minecraft/class_293;method_1234_host(Lnet/minecraft/class_2586;)V"), rewritten);
    }

    @Test
    void literalWithoutDescriptorIsNotGuessed() {
        Recording translation = new Recording();
        assertTrue(InjectionEngine.translateTargetLiteral("Lnet/minecraft/class_293;field_1234", translation,
                "mixintest").isEmpty(), "没有描述符的字段目标不许猜一个最接近的键");
    }
}
