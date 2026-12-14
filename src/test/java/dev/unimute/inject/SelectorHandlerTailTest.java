package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 选择器描述符的**尾部 handler 形参**必须在查成员前剥掉，但只剥尾部连续的。
 *
 * <p>现场（`run 49326541171` / head `afd69fed`，`fabric-api-0.92.12+1.20.1.jar.detail.txt`）：
 * `@Inject(method = "endWorldTick(Ljava/util/function/BooleanSupplier;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")`
 * 被记成 `TARGET_MEMBER_UNRESOLVED`「没有任何同名方法」，而宿主类的真实声明是
 * `method_18762(Ljava/util/function/BooleanSupplier;)V` —— 描述符里尾部那些 `CallbackInfo` 由引擎提供，
 * 不参与目标成员匹配。同形态 296 条。
 *
 * <p><b>证伪形态</b>：中间位置的 `CallbackInfo`（{@code (LCallbackInfo;I)V}）**不许剥**——那不是 handler 形参，
 * 剥了会把两个真实重载配到一起去。
 */
class SelectorHandlerTailTest {

    private static final String CALLBACK =
            "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    @Test
    void aTrailingCallbackInfoIsStripped() {
        assertEquals("(Ljava/util/function/BooleanSupplier;)V",
                SelectorParser.stripHandlerTail("(Ljava/util/function/BooleanSupplier;" + CALLBACK + ")V"));
    }

    @Test
    void aTrailingCallbackInfoReturnableIsStrippedToo() {
        assertEquals("()V", SelectorParser.stripHandlerTail(
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V"));
    }

    @Test
    void severalTrailingHandlerArgumentsAreAllStripped() {
        assertEquals("(I)V", SelectorParser.stripHandlerTail(
                "(ILorg/spongepowered/asm/mixin/injection/callback/LocalCapture;" + CALLBACK + ")V"));
    }

    /** 中间位置的 handler 形参不许剥：那是作者真写的参数，剥了会把重载配错。 */
    @Test
    void aHandlerArgumentInTheMiddleIsNotStripped() {
        String descriptor = "(" + CALLBACK + "I)V";
        assertEquals(descriptor, SelectorParser.stripHandlerTail(descriptor));
    }

    @Test
    void aDescriptorWithoutHandlerArgumentsIsUnchanged() {
        assertEquals("(Ljava/lang/String;I)V", SelectorParser.stripHandlerTail("(Ljava/lang/String;I)V"));
    }

    @Test
    void arraysOfPrimitivesDoNotConfuseTheParser() {
        assertEquals("([[I[Ljava/lang/String;)V",
                SelectorParser.stripHandlerTail("([[I[Ljava/lang/String;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V"));
    }
}
