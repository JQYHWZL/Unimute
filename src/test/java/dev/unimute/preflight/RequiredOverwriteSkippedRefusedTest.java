package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 目标链断在第三方类型上（{@link InjectionTargetRegistry.Resolution.Skipped}）时，
 * required=true / {@code @Overwrite} 也必须经过拒绝判定，不许静默当「可选目标缺席」。
 *
 * <p><b>这条用例在证什么</b>（审② E2，最贵的一条）：{@code Skipped} 此前在 {@code required||@Overwrite}
 * 判定**之前**就 {@code continue}，于是「{@code @Overwrite} 一律拒绝」只写在 {@code Unresolved} 那条出口上，
 * 另一条静默跳过——玩家的整块功能消失，而日志写的是「可选目标缺席」。修完两条出口共用同一份判据。
 *
 * <p>三条用例只改一个变量（策略 / required）：{@code @Overwrite} 与 required=true 拒，
 * required=false 的 {@code @Inject} 仍只跳过——否则「一律拒绝」会被写成「一律都拒」，把本该缺席的也判死。
 */
class RequiredOverwriteSkippedRefusedTest {

    /** 每个目标都返回「链断在不在集合的第三方类型上」——这正是触发 Skipped 的那一形态。 */
    private static InjectionTargetRegistry skippedRegistry() {
        return new InjectionTargetRegistry() {
            @Override
            public Resolution resolve(String targetClass, String member) {
                return new Resolution.Skipped(
                        targetClass,
                        member,
                        dev.unimute.failure.LedgerCodes.SKIPPED_OPTIONAL_TARGET,
                        "继承链断在第三方类型 cofh.example.Absent 上（不在本次集合）");
            }
        };
    }

    @Test
    void anOverwriteWhoseChainBreaksOnAnAbsentThirdPartyIsRefused() {
        UmIr.Mod mod = IrFixtures.mod("skippedmod", List.of(IrFixtures.overwriteTick()), true);

        MixinPreflight.Result result = new MixinPreflight().check(List.of(mod), skippedRegistry());

        MixinPreflight.Result.Refused refused = assertInstanceOf(
                MixinPreflight.Result.Refused.class, result,
                "@Overwrite 的目标解析被跳过时不许静默放行，必须拒绝：" + result);
        assertEquals(1, refused.refusals().size(), "一处目标只该产出一条拒绝：" + refused.refusals());
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals(
                CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT.code(),
                refusal.code(),
                "链断在第三方类型上、又是不可缺席的 @Overwrite ⇒ 记「我们证不了它不存在」那一档");
        assertTrue(refusal.detail().contains("@Overwrite"),
                "理由要点名它是不许缺席的 @Overwrite：" + refusal.detail());
    }

    @Test
    void aRequiredInjectWhoseChainBreaksIsAlsoRefused() {
        UmIr.Mod mod = IrFixtures.mod(
                "skippedmod",
                List.of(IrFixtures.target(IrFixtures.MINECRAFT, IrFixtures.TICK, UmIr.InjectionStrategy.INJECT)),
                true);

        assertInstanceOf(
                MixinPreflight.Result.Refused.class,
                new MixinPreflight().check(List.of(mod), skippedRegistry()),
                "required=true 的注入目标解析被跳过时同样不许静默放行");
    }

    @Test
    void anOptionalInjectWhoseChainBreaksIsStillJustSkipped() {
        UmIr.Mod mod = IrFixtures.mod(
                "skippedmod",
                List.of(IrFixtures.target(IrFixtures.MINECRAFT, IrFixtures.TICK, UmIr.InjectionStrategy.INJECT)),
                false);

        MixinPreflight.Result result = new MixinPreflight().check(List.of(mod), skippedRegistry());

        MixinPreflight.Result.Accepted accepted = assertInstanceOf(
                MixinPreflight.Result.Accepted.class, result,
                "required=false 的 @Inject 允许缺席：跳过而不拒绝：" + result);
        assertEquals(1, accepted.plan().optionalInapplicable().size(),
                "跳过仍要留一行可见记录——不许把「这次少做了什么」藏起来");
    }
}
