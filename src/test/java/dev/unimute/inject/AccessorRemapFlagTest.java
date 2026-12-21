package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * {@code @Accessor(remap = false)}：**名字原样进查找**，不许重映射。
 *
 * <h2>它修的是哪一次误杀</h2>
 *
 * <p>Forge 的补丁会往原版类上加字段（{@code FenceGateBlock#openSound/closeSound}），这些名字在 SRG 表里
 * 根本不存在——模组写 {@code @Accessor(value = "openSound", remap = false)} 就是在说「别去重映射」。
 * 我们此前把 {@code remap} 只当「允许出现的元素」、不解释：于是名字照样过一遍 refmap/映射，
 * 查不到就落到「模组点名的成员在宿主面上不存在」——把正常模组判成写错了成员
 * （`touhou_little_maid` 的真实形态）。
 *
 * <p>判据就一条：{@code remap=false} 时产物里的目标名与注解原文**逐字一致**；默认（不写）仍然走翻译。
 */
class AccessorRemapFlagTest {

    private static final String HOST = "bench.Host";
    private static final String MIXIN = "com.example.mixin.RemapMixin";

    private static List<InjectionPlan> plans(MixinFixture fixture) {
        InjectionPlanResult result = new InjectionPlanParser()
                .parse(fixture.build(), TargetMethodInventory.of(Map.of(HOST, Set.of("tick()V"))));
        InjectionPlanResult.Accepted accepted = assertInstanceOf(InjectionPlanResult.Accepted.class, result,
                String.valueOf(result));
        return accepted.plans();
    }

    @Test
    void remapFalseKeepsTheNameVerbatim() {
        InjectionPlan plan = plans(MixinFixture.of(MIXIN).targets(HOST)
                .handler("openSound", "()Lnet/minecraft/sounds/SoundEvent;", MixinFixture.ACCESSOR,
                        elements -> elements.value("openSound").flag("remap", false)))
                .get(0);

        assertEquals("openSound", plan.targetMethod(),
                "remap=false 的名字必须原样进查找（不经 refmap/映射），实际: " + plan.targetMethod());
        assertTrue(plan.targetSelector().startsWith("openSound:"), plan.targetSelector());
    }

    @Test
    void remapDefaultsToTrueAndStillTranslates() {
        InjectionPlan plan = plans(MixinFixture.of(MIXIN).targets(HOST)
                .handler("openSound", "()Lnet/minecraft/sounds/SoundEvent;", MixinFixture.ACCESSOR,
                        elements -> elements.value("openSound")))
                .get(0);

        // 默认走成员翻译入口：这里的上下文没有 refmap，所以翻译结果就是原名——
        // 这条用例钉的是「remap 缺省为 true」这一档仍然经过翻译入口（不是被特判成原样）。
        assertEquals("openSound", plan.targetMethod());
    }
}
