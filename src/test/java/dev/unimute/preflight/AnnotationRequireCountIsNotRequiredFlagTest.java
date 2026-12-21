package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 注解级 {@code @Inject(require = N)} 与配置级 {@code required} 是两件事，判定不许互相折。
 *
 * <p>{@code required=false} 管的是「目标类不在就跳过这份配置」；{@code require=N} 管的是「这条注入至少匹配
 * N 处」。写了 {@code require >= 1} 的注入点在目标成员不存在时是硬失败——按 {@code required=false} 静默跳过，
 * 就是把作者明确要求的计数断言扔掉。
 *
 * <p>反向的错同样不许：{@code require=0} 是「不做计数要求」，不是「必需」。把它读成必需，正常的软注入
 * 会在目标缺席时被我们判死（sodium 的 {@code sodium.mixins.json} 就同时有 {@code defaultRequire=1} 与
 * 一个 {@code require=0} 的注入点）。
 */
class AnnotationRequireCountIsNotRequiredFlagTest {

    private static final String MOD = "examplemod";
    private static final String TARGET_CLASS = "test.host.Present";
    private static final String MEMBER = "tick()V";

    @Test
    void requireTwoTurnsAMissingTargetIntoAHardFailureEvenWhenRequiredIsFalse() {
        MixinPreflight.Result result = check(target(2));

        MixinPreflight.Result.Refused refused =
                assertInstanceOf(MixinPreflight.Result.Refused.class, result,
                        "注解写了 require=2 而目标不存在：硬失败，不许按 required=false 跳过");
        assertTrue(refused.refusals().get(0).detail().contains("require=2"),
                "触发原因必须写清是注解级计数要求：" + refused.refusals().get(0).detail());
    }

    @Test
    void requireZeroIsNotTheSameAsRequired() {
        MixinPreflight.Result result = check(target(0));

        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, result,
                        "require=0 是「不做计数要求」，不是「必需」：required=false 时仍按可选跳过");
        assertEquals(1, accepted.plan().optionalInapplicable().size(),
                "跳过必须在计划里留一行，不许静默少做");
    }

    @Test
    void absentRequireKeepsFollowingTheConfigurationFlag() {
        MixinPreflight.Result result = check(target(null));

        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, result,
                        "没写 require 的注入点沿用配置级 required=false 的语义");
        assertFalse(accepted.plan().optionalInapplicable().isEmpty(),
                "配置级允许缺席时，目标不在是跳过而不是拒绝");
    }

    /** 注解级 {@code require}：{@code null} 表示没写，{@code 0} 表示明确不做计数要求。 */
    private static UmIr.InjectionTarget target(Integer requiredCount) {
        return new UmIr.InjectionTarget(
                TARGET_CLASS, MEMBER, UmIr.InjectionStrategy.INJECT,
                new UmIr.Origin("FABRIC", "class#member", "#" + MEMBER),
                null, UmIr.MemberNamespace.UNKNOWN, requiredCount);
    }

    private static MixinPreflight.Result check(UmIr.InjectionTarget target) {
        UmIr.Mod mod = IrFixtures.mod(MOD, List.of(target), false);
        return new MixinPreflight().check(List.of(mod), IrFixtures.registryContaining(Set.of()));
    }
}
