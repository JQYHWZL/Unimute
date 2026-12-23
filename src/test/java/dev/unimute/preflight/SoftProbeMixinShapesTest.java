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

    private static MixinPreflight.Result check(UmIr.Mod mod, InjectionTargetRegistry registry) {
        return new MixinPreflight().check(List.of(mod), registry);
    }

    /** 类级缺席的注册表：这一档才是探测成立的形态。 */
    private static InjectionTargetRegistry absentClass() {
        return registryReturning(dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code());
    }

    /** 类在、成员不在：适用但落不了地。 */
    private static InjectionTargetRegistry absentMember() {
        return registryReturning(
                dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code());
    }

    private static InjectionTargetRegistry registryReturning(String code) {
        return new InjectionTargetRegistry() {
            @Override
            public UmIr.Side hostSide() {
                return UmIr.Side.BOTH;
            }

            @Override
            public Resolution resolve(String targetClass, String member) {
                return new Resolution.Unresolved(dev.unimute.failure.Refusals.capabilityGap(
                        "mixin-preflight",
                        "夹具注册表：按指定码回答目标不可解析",
                        "CLS-005",
                        code,
                        targetClass + "#" + member,
                        "夹具注册表按 " + code + " 回答 " + targetClass + "#" + member));
            }
        };
    }

    @Test
    void pseudoMixinOnAnotherModsClassIsObservedAndKeepsItsSkipRow() {
        MixinPreflight.Result.Accepted accepted = assertInstanceOf(
                MixinPreflight.Result.Accepted.class, check(pseudo(mod(true, null)), absentClass()));

        // 两条通道并存、各数各的：跳过记录（可数）+ 探测观察（不计债）。
        assertEquals(1, accepted.plan().optionalInapplicable().size(),
                "类缺席的可选 mixin 仍要留一条跳过记录：既定裁定「跳过必须可数」不因为多了一条观察就作废");
        assertEquals(1, accepted.plan().conditionalSkipped());
        assertEquals(1, accepted.plan().softProbes().size());
        SoftProbe probe = accepted.plan().softProbes().get(0);
        assertEquals(SoftProbe.Shape.MIXIN_PSEUDO_TARGET_ABSENT, probe.shape());
        assertEquals(SoftProbe.Family.OTHER_MOD, probe.family());
    }

    @Test
    void requireZeroDoesNotExcuseAMissingTargetClass() {
        MixinPreflight.Result refused = check(mod(true, 0), absentClass());
        assertInstanceOf(MixinPreflight.Result.Refused.class, refused,
                "require=0 管的是注入点匹配数，不管目标类在不在：类缺席时上游照样硬失败（除非 @Pseudo）");
    }

    @Test
    void memberLevelAbsenceIsApplicableButUnlandableNotAProbe() {
        MixinPreflight.Result accepted = check(mod(false, null), absentMember());
        assertInstanceOf(MixinPreflight.Result.Accepted.class, accepted);

        MixinPreflight.Result.Accepted plan = (MixinPreflight.Result.Accepted) accepted;
        assertTrue(plan.plan().softProbes().isEmpty(),
                "类在、成员不在是「适用但落不了地」：这一档不许记成探测（既定裁定 ②）");
        assertEquals(1, plan.plan().optionalInapplicable().size(), "但仍要留跳过记录");
    }

    @Test
    void probesNeverEnterTheStaticPlan() {
        MixinPreflight.Result.Accepted accepted = assertInstanceOf(
                MixinPreflight.Result.Accepted.class, check(pseudo(mod(true, null)), absentClass()));

        assertTrue(accepted.plan().bySlot().isEmpty(),
                "探测的语义就是「这条注入不应用」：进了静态计划，计划说「要注入」而注入期说「零匹配放行」");
    }
}
