package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import dev.unimute.inject.injectAt.AtTarget;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 落点解析只许「换一个落点」或「原样交回」，<b>不许抛异常</b>。
 *
 * <p><b>为什么这条用例存在</b>：fabric-api 在装配阶段因为一个制品写法的落点崩过（未捕获
 * {@code IllegalArgumentException: atTarget.name 不是合法的方法名}），而这不是制品缺陷——是翻译器把
 * refmap 的整条目标字面量当成「成员名」交回来，落点构造函数按合法方法名一校验就抛了。
 * {@code AtTarget} 自己的 javadoc 写着「解析不抛异常、不合法返回空 Optional，由调用方落成
 * {@code AT_TARGET_MALFORMED}」——那条不变式曾经在调用链两跳之后被绕过，这条用例把它钉在调用点上。
 *
 * <p>两条用例，唯一变量是翻译器给不给：给整条（模拟旧行为）→ 落点原样保留、不抛；给三段 → 落点按三段改写。
 */
class AtTargetMalformedNameDoesNotThrowTest {

    private static final String ANNOTATED =
            "Lnet/minecraft/item/Item;getAttributeModifiers"
                    + "(Lnet/minecraft/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;";

    @Test
    void aTranslatorThatReturnsTheWholeLiteralAsANameIsSplitInsteadOfCrashing() {
        // 旧行为：refmap 的值（整条字面量）被当成成员名返回。
        InjectionPoint at = at();
        ParseContext context = context(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<String> translateMemberName(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                return Optional.of("method_7926(Lnet/minecraft/class_1304;)"
                        + "Lcom/google/common/collect/Multimap;");
            }
        });

        InjectionPoint host = assertDoesNotThrow(() -> context.hostAtTarget(at, "net/minecraft/class_1792"),
                "制品写法的落点必须走拒绝码，不许把装配期炸掉（真实事故就是这么崩的）");
        // 整串被拆开之后是一个**合法**落点：名字取 `(` 之前那段，描述符沿用注解原文那份
        // （原文自带描述符时它才是这一处的事实，拿粘着的那段去覆盖会把落点换到另一个重载上）。
        assertEquals(Optional.of("Lnet/minecraft/item/Item;method_7926"
                        + "(Lnet/minecraft/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;"),
                host.target(),
                "粘着描述符的名字必须被拆开，而不是抛异常、也不是原样留下一个非法名字");
    }

    @Test
    void aThreePartTranslationRewritesTheWholeTarget() {
        InjectionPoint at = at();
        ParseContext context = context(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<AtTarget> translateAtTarget(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                return AtTarget.parse("Lnet/minecraft/class_1799;method_7926"
                        + "(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;");
            }
        });

        InjectionPoint host = context.hostAtTarget(at, "net/minecraft/class_1792");

        assertEquals(Optional.of("Lnet/minecraft/class_1799;method_7926"
                        + "(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;"),
                host.target(),
                "三段一起换：owner 也要换成翻译器声明的那个类，不只是换个名字");
    }

    private static InjectionPoint at() {
        return new InjectionPoint(AtKind.INVOKE, Optional.of(ANNOTATED), OptionalInt.empty(), Optional.empty(),
                OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
    }

    private static ParseContext context(TargetNameTranslation translation) {
        return new ParseContext(
                "net.fabricmc.fabric.mixin.item.ItemStackMixin",
                "hookGetAttributeModifiers",
                "(Lnet/minecraft/class_1792;Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;",
                List.of("net/minecraft/class_1792"),
                TargetMethodInventory.of(Map.of("net/minecraft/class_1792", Set.of("getAttributeModifiers"))),
                translation);
    }
}
