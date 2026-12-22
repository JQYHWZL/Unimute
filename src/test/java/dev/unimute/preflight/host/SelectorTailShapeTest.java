package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.selector.SelectorResolver;
import org.junit.jupiter.api.Test;

/**
 * 选择器解析阶梯的**尾支**只能是显式 {@code name(descriptor)}，别的变体必须当场抛出。
 *
 * <p>缺陷形态（审② G1）：{@code resolveIn} 把七个 {@code Parsed} 变体判了六个，最后那一段是**隐式 else**——
 * 直接 {@code indexOf('(')} 从原串重切名字与描述符。于是「新增一个变体」会静默落进这条手工解析，
 * 而编译器不会有任何提示；同一个 sealed 类型在 {@code HostLauncher} 里用的是穷尽 switch，两处口径相反。
 *
 * <p>能红的读法：把尾支改回「从原串切」并删掉 {@link JarInjectionTargetRegistry#explicitParts}，
 * 本类编译不过；把那个 `throw` 换成兜底返回，{@link #aVariantWithoutItsOwnJudgementMustNotFallIntoTheTail} 红。
 */
class SelectorTailShapeTest {

    @Test
    void explicitSelectorKeepsItsOwnNameAndDescriptor() {
        String[] parts = JarInjectionTargetRegistry.explicitParts(
                new SelectorResolver.Parsed.Explicit(
                        "innerTexture", "()Lnet/minecraft/class_2960;"),
                "innerTexture()Lnet/minecraft/class_2960;");

        assertArrayEquals(
                new String[] {"innerTexture", "()Lnet/minecraft/class_2960;"},
                parts,
                "名字与描述符必须取自变体自己的字段，而不是从原串里重新切");
    }

    @Test
    void aVariantWithoutItsOwnJudgementMustNotFallIntoTheTail() {
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> JarInjectionTargetRegistry.explicitParts(
                        new SelectorResolver.Parsed.Descriptorless("innerTexture"), "innerTexture"),
                "裸名变体自己有一条判据；它落到尾支就说明阶梯漏了一格，这里必须炸而不是替它解析");

        assertTrue(
                thrown.getMessage().contains("Descriptorless"),
                "炸出来要说清是哪个变体没判据，读的人才知道该去阶梯里补哪一格: " + thrown.getMessage());
    }
}
