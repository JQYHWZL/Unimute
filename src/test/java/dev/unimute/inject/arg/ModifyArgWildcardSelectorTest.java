package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.inject.TargetMethodInventory;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * {@code @ModifyArg} 一族的通配选择器同样要展开成逐方法的计划。
 *
 * <p>实参族与注入点族共用 {@link dev.unimute.inject.BareNameExpansion} 的展开规则，但载体各自一份
 * （{@link ArgPlan} / {@code InjectionPlan}）。只让注入点族支持通配、实参族仍记缺口，同一个
 * {@code name*} 会在两份台账上得到两种结局——那正是「同一件事两处判据」。
 */
class ModifyArgWildcardSelectorTest {

    private static final String HOST = "com.example.host.RenderBridge";
    private static final String SINK = "com/example/host/Sink";
    private static final String MIX = "Lcom/example/host/Sink;mix(II)V";

    @Test
    void wildcardExpandsToEveryMatchingHostMethod() {
        byte[] mixin = ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArg", "(I)I", ArgFixture.MODIFY_ARG, elements -> {
                    elements.selectors("call*");
                    elements.at("INVOKE", MIX, 0);
                    elements.index(0);
                })
                .build();
        TargetMethodInventory inventory = TargetMethodInventory.of(Map.of(
                HOST, Set.of("call()V", "call(I)V", "callOther()V", "tick()V")));

        ArgParseResult.Accepted accepted = assertInstanceOf(ArgParseResult.Accepted.class,
                new ArgInjectionParser().parse(mixin, inventory));

        List<String> members = accepted.plans().stream().map(ArgPlan::targetSelector).toList();
        assertEquals(List.of("call()V", "call(I)V"), new java.util.TreeSet<>(members).stream().toList(),
                "`call*` 命中的是名为 call 的全部重载；callOther 名字不同，不在命中里：" + accepted.plans());
    }

    @Test
    void plusWildcardWithZeroMatchesIsRefusedLikeTheInjectionPointFamily() {
        byte[] mixin = ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArg", "(I)I", ArgFixture.MODIFY_ARG, elements -> {
                    elements.selectors("nope+");
                    elements.at("INVOKE", MIX, 0);
                    elements.index(0);
                })
                .build();
        TargetMethodInventory inventory = TargetMethodInventory.of(Map.of(
                HOST, Set.of("call()V", "call(I)V")));

        ArgParseResult.Rejected rejected = assertInstanceOf(ArgParseResult.Rejected.class,
                new ArgInjectionParser().parse(mixin, inventory),
                "量词 + 零命中是上游硬失败，与注入点族同一结局（不是只记跳过）");
        assertEquals(ArgRefusalCode.TARGET_METHOD_ABSENT, rejected.refusals().get(0).code());
    }

    @Test
    void wildcardWithoutAnInventoryIsAnHonestGapNotSilence() {
        byte[] mixin = ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArg", "(I)I", ArgFixture.MODIFY_ARG, elements -> {
                    elements.selectors("call*");
                    elements.at("INVOKE", MIX, 0);
                    elements.index(0);
                })
                .build();

        ArgParseResult.Accepted accepted = assertInstanceOf(ArgParseResult.Accepted.class,
                new ArgInjectionParser().parse(mixin));
        assertEquals(1, accepted.gaps().size(),
                "没有成员清单时这条声明不注入，但必须留一行缺口：" + accepted.gaps());
    }
}
