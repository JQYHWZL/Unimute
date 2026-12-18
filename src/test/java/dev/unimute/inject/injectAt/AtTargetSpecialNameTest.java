package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * {@code @At(target = …)} 里的构造器名：**裸 {@code <init>}/{@code <clinit>} 是合法的**，不需要描述符。
 *
 * <p>真机形态（2026-12-18 组 5，日志 `atTarget.name 不是合法的方法名: <init>()V`）：refmap 的**键**是裸
 * {@code <init>}、值才带描述符；翻译器把整串（`<init>(L…;)V`）当名字交回来，校验看到那个 `(` 就按非法名拒，
 * 于是一条目标把整批 20 件一起拒了。两条判据在这里钉住：
 *
 * <ol>
 *   <li>裸 {@code <init>}/{@code <clinit>} 通过（构造器注入不需要描述符也成立）；</li>
 *   <li>真非法名（含空格、括号但不是特殊方法名形态）仍然拒——收窄的是「描述符可以缺席」，
 *       不是「名字随便写」。</li>
 * </ol>
 */
class AtTargetSpecialNameTest {

    @Test
    void aBareConstructorNameIsAccepted() {
        AtTarget parsed = AtTarget.parse("Lnet/minecraft/class_1792;<init>")
                .orElseThrow(() -> new AssertionError("裸 <init> 被拒了：refmap 的键就是这种形态"));

        assertEquals("net/minecraft/class_1792", parsed.owner());
        assertEquals("<init>", parsed.name());
        assertEquals("", parsed.descriptor(), "裸构造器名没有描述符，不许凭空补一个");
    }

    @Test
    void aBareClassInitializerNameIsAccepted() {
        AtTarget parsed = AtTarget.parse("Lnet/minecraft/class_1792;<clinit>")
                .orElseThrow(() -> new AssertionError("裸 <clinit> 同样合法"));

        assertEquals("<clinit>", parsed.name());
    }

    @Test
    void aConstructorWithItsOwnDescriptorStillParses() {
        AtTarget parsed = AtTarget.parse("Lnet/minecraft/class_1792;<init>(Lnet/minecraft/class_1793;)V")
                .orElseThrow(() -> new AssertionError("带描述符的构造器目标一直合法"));

        assertEquals("<init>", parsed.name());
        assertEquals("(Lnet/minecraft/class_1793;)V", parsed.descriptor());
    }

    @Test
    void theRefmapKeyFormWithoutOwnerIsAccepted() {
        AtTarget bare = AtTarget.parse("<init>")
                .orElseThrow(() -> new AssertionError("refmap 的键可以是裸 \"<init>\"，不许拒"));
        assertEquals("", bare.owner(), "无 owner 形态：owner 就是空");
        assertEquals("<init>", bare.name());
        assertEquals("", bare.descriptor());

        AtTarget withDescriptor = AtTarget.parse("<init>()V")
                .orElseThrow(() -> new AssertionError("refmap 的键也可以是 \"<init>()V\""));
        assertEquals("<init>", withDescriptor.name());
        assertEquals("()V", withDescriptor.descriptor());
        assertEquals("<init>()V", withDescriptor.describe(), "无 owner 时 describe 不带 L…; 前缀");
    }

    @Test
    void theRefmapValueFormWithOwnerIsAccepted() {
        AtTarget value = AtTarget.parse("Lnet/minecraft/class_1792;<init>(Lnet/minecraft/class_1793;)V")
                .orElseThrow(() -> new AssertionError("refmap 的值形态一直合法"));

        assertEquals("net/minecraft/class_1792", value.owner());
        assertEquals("<init>", value.name());
        assertEquals("(Lnet/minecraft/class_1793;)V", value.descriptor());
        assertEquals("Lnet/minecraft/class_1792;<init>(Lnet/minecraft/class_1793;)V", value.describe());
    }

    @Test
    void aBareOrdinaryNameIsNotAnAtTarget() {
        assertTrue(AtTarget.parse("tick()V").isEmpty(),
                "无 owner 的形态只对 <init>/<clinit> 成立；tick()V 是选择器，不是 @At 目标");
    }

    @Test
    void anIllegalNameIsStillRefused() {
        assertTrue(AtTarget.parse("Lnet/minecraft/class_1;bad name()V").isEmpty(),
                "含空格的名字不是合法 JVM 名，必须仍然拒");
        assertTrue(AtTarget.parse("Lnet/minecraft/class_1;<init>x()V").isEmpty(),
                "<init>x 不是特殊方法名形态，必须仍然拒");
    }

    @Test
    void aNonSpecialNameWithoutDescriptorIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> new AtTarget("net/minecraft/class_1", "tick", ""));

        assertTrue(refused.getMessage().contains("descriptor"),
                "普通方法缺席描述符是「不知道指哪条重载」，仍然按非法拒：" + refused.getMessage());
    }
}
