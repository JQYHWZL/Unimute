package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.extras.ExtrasKind;
import org.junit.jupiter.api.Test;

/**
 * {@code @ModifyArgs} 没有「第几个实参」这一维——这条判据现在只在 extras 侧生效。
 *
 * <p>上游 {@code ModifyArgs} 的元素只有 {@code method}/{@code at}/{@code slice}/{@code remap}/
 * {@code require}/{@code expect}/{@code allow}：它拿到的是整次调用的 {@code Args} 包装器，改哪个实参由
 * 处理器自己按 {@code get(i)} 决定。<b>没有 {@code index}</b>——那是 {@code @ModifyArg}（单实参）才有的元素。
 *
 * <p>本条用例钉两件：实参族读到 {@code @ModifyArgs}（写没写 {@code index} 都一样）都不产出计划、不产出拒绝；
 * 而「它确实有主人」由 {@link ExtrasKind#MODIFY_ARGS} 在注册表里证明。{@code index} 必须被拒这条判据
 * 搬到了 extras 侧（{@code ExtrasModifyArgsHandlerShapeTest}），判据本身没有消失。
 */
class ModifyArgsIndexTest {

    private static final String HOST = "com.example.host.RenderBridge";
    private static final String SINK = "com/example/host/Sink";

    private static byte[] mixin(Integer index) {
        return ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArgs", "(" + ArgFixture.ARGS + ")V", ArgFixture.MODIFY_ARGS, elements -> {
                    elements.selectors("call()V")
                            .at("INVOKE", "Lcom/example/host/Sink;mix(II)V", 0);
                    if (index != null) {
                        elements.index(index);
                    }
                })
                .build();
    }

    @Test
    void theArgFamilySaysNothingAboutModifyArgsEvenWhenItCarriesIndex() {
        ArgParseResult result = new ArgInjectionParser().parse(mixin(0));

        ArgParseResult.Accepted accepted = assertInstanceOf(ArgParseResult.Accepted.class, result);
        assertTrue(accepted.plans().isEmpty(), "实参族不该认领 @ModifyArgs：" + accepted.plans());
        assertTrue(accepted.gaps().isEmpty(), "也不该记缺口：" + accepted.gaps());
        assertTrue(ExtrasKind.byDescriptor(ArgFixture.MODIFY_ARGS).isPresent(),
                "「有主人」必须是真的：描述符要在 ExtrasKind 注册表里");
    }

    @Test
    void aPlainModifyArgsIsAlsoLeftToItsOwner() {
        ArgParseResult result = new ArgInjectionParser().parse(mixin(null));

        ArgParseResult.Accepted accepted = assertInstanceOf(ArgParseResult.Accepted.class, result);
        assertEquals(0, accepted.plans().size(),
                "不写 index 的 @ModifyArgs 同样不归实参族，计划数必须是 0：" + accepted.plans());
    }
}
