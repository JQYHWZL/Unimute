package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * 实参族零匹配的两档：没写 {@code require} 是上游 soft-fail（跳过），写了 {@code require >= 1} 才拒绝。
 *
 * <p>上游 {@code defaultRequire} 缺省 0，含义是「这条注入不做计数要求」：目标方法里没有那个调用时
 * 声明不落地、整件制品照常加载。把它无条件判成 {@code POINT_UNMATCHED} 拒绝，同一形态写成
 * {@code @Inject} 得到 SKIPPED、写成 {@code @ModifyArg} 却整类回滚——一写法两种结局。
 */
class ArgZeroMatchSoftFailTest {

    private static final String HOST = "com.example.host.RenderBridge";
    private static final String MIX = "Lcom/example/host/Sink;mix(II)V";

    @Test
    void zeroMatchWithoutRequireIsSkippedNotRefused() {
        ArgResolveResult result = resolve(elements -> { });

        ArgResolveResult.Skipped skipped = assertInstanceOf(ArgResolveResult.Skipped.class, result,
                "没写 require 的零匹配是上游 soft-fail：跳过，不判死制品");
        assertTrue(skipped.reason().contains("require=0"), skipped.reason());
    }

    @Test
    void zeroMatchWithRequireOneIsRefused() {
        ArgResolveResult result = resolve(elements -> elements.number("require", 1));

        ArgResolveResult.Refused refused = assertInstanceOf(ArgResolveResult.Refused.class, result,
                "写了 require=1 的零匹配是硬失败：作者要的处数没到");
        assertEquals(List.of(ArgRefusalCode.POINT_UNMATCHED),
                refused.refusals().stream().map(ArgRefusal::code).toList());
    }

    /** 宿主 {@code call()} 里一次 {@code Sink.mix} 都没有：这条 at 必然零匹配。 */
    private static ArgResolveResult resolve(Consumer<ArgFixture.Elements> counts) {
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("call", "()V", steps -> steps.returnVoid())
                .build();
        byte[] mixin = ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArg", "(I)I", ArgFixture.MODIFY_ARG, elements -> {
                    elements.selectors("call()V");
                    elements.at("INVOKE", MIX, 0);
                    elements.index(0);
                    counts.accept(elements);
                })
                .build();
        ArgPlan plan = assertInstanceOf(ArgParseResult.Accepted.class,
                new ArgInjectionParser().parse(mixin)).plans().get(0);
        return new ArgPointResolver().resolve(plan, host);
    }
}
