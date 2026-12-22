package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.SoftProbe;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 预检里的探测闸（UNIM-385）：目标是别的模组的包、模组自己也声明了可以缺 → 只留一条探测，
 * <b>既不拒，也不进「本次放弃了什么」</b>。
 *
 * <p>三条分支各自一条用例：{@code @Pseudo}、注解 {@code require=0}、配置 {@code required=false}。
 * 合成一条会让「哪条分支没接上」在红的时候看不出来。
 */
class SoftProbeMixinShapesTest {

    private static final String OTHER_TARGET = "com.othermod.api.Hook";
    private static final String OTHER_MEMBER = "attach()V";

    private static UmIr.Mod mod(boolean required, Integer require) {
        return IrFixtures.mod("examplemod",
                List.of(IrFixtures.target(OTHER_TARGET, OTHER_MEMBER, UmIr.InjectionStrategy.INJECT, require)),
                required);
    }

    /** 把每一份配置里的 mixin 标成「目标类可以不存在」（= 转换层读到 {@code @Pseudo} 时的形态）。 */
    private static UmIr.Mod pseudo(UmIr.Mod source) {
        List<UmIr.MixinConfig> configs = source.mixins().stream()
                .map(config -> new UmIr.MixinConfig(
                        config.configId(),
                        config.configEntry(),
                        config.packageName(),
                        config.required(),
                        config.ignoredKeys(),
                        config.mixins().stream().map(UmIr.MixinClass::asOptional).toList(),
                        config.origin()))
                .toList();
        return new UmIr.Mod(source.umirVersion(), source.sourceLoader(), source.side(), source.artifact(),
                source.mod(), source.entrypoints(), configs, source.dependencies(), source.unmappedDeclarations());
    }

    private static MixinPreflight.Result check(UmIr.Mod mod) {
        return new MixinPreflight().check(List.of(mod), IrFixtures.registryContaining(Set.of()));
    }

    @Test
    void pseudoMixinOnAnotherModsClassIsAProbeNotAGap() {
        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, check(pseudo(mod(true, null))));

        assertEquals(1, accepted.plan().softProbes().size());
        SoftProbe probe = accepted.plan().softProbes().get(0);
        assertEquals(SoftProbe.Shape.MIXIN_PSEUDO_TARGET_ABSENT, probe.shape());
        assertEquals(SoftProbe.Family.OTHER_MOD, probe.family());
        assertTrue(accepted.plan().optionalInapplicable().isEmpty(),
                "探测不是「放弃了什么」：进 optionalInapplicable 会被启动摘要列成少了一处功能");
        assertEquals(0, accepted.plan().skipped());
    }

    @Test
    void requireZeroOnAnotherModsMemberIsAProbeEvenWhenTheConfigIsRequired() {
        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, check(mod(true, 0)),
                        "注解写 require=0 + 目标是别的模组的包：上游零匹配不报错，我们也不许拒");

        assertEquals(SoftProbe.Shape.ANNOTATION_REQUIRE_ZERO_NO_MATCH,
                accepted.plan().softProbes().get(0).shape());
        assertTrue(accepted.plan().optionalInapplicable().isEmpty());
    }

    @Test
    void requiredFalseOnAnotherModsClassIsAProbeNotAGiveUp() {
        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, check(mod(false, null)));

        assertEquals(SoftProbe.Shape.MIXIN_CONFIG_NOT_REQUIRED, accepted.plan().softProbes().get(0).shape());
        assertTrue(accepted.plan().optionalInapplicable().isEmpty(),
                "required=false + 别的模组的包：我们没有放弃任何东西，不许进放弃清单");
    }

    @Test
    void probesNeverEnterTheStaticPlan() {
        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, check(mod(false, null)));

        assertTrue(accepted.plan().bySlot().isEmpty(),
                "探测的语义就是「这条注入不应用」：进了静态计划，计划说「要注入」而注入期说「零匹配放行」");
    }
}
