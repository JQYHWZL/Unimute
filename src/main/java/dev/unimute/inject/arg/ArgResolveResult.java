package dev.unimute.inject.arg;

import java.util.List;
import java.util.Objects;

/**
 * 把一条 {@link ArgPlan} 落到宿主字节码上的结果：要么携带全部注入点，要么携带全部拒绝记录。
 *
 * <p>一条计划可能落到多条指令上（{@code @At} 没有 {@code ordinal} 时 Mixin 会改写每一条匹配），
 * 因此成功侧是 {@link ArgPoint} 的列表而不是单点。零匹配分两档：作者要了（{@code require >= 1}）
 * 就是 {@link ArgRefusalCode#POINT_UNMATCHED} 的拒绝；作者没要（缺省 0）就是 {@link Skipped}。
 */
public sealed interface ArgResolveResult {

    /** 计划的注入点全部定位成功。 */
    record Resolved(ArgPlan plan, List<ArgPoint> points) implements ArgResolveResult {
        public Resolved {
            Objects.requireNonNull(plan, "argResolveResult.plan");
            points = List.copyOf(Objects.requireNonNull(points, "argResolveResult.points"));
            if (points.isEmpty()) {
                throw new IllegalArgumentException("Resolved 必须至少携带一个注入点");
            }
        }
    }

    /**
     * 注入点零匹配、而这条声明**没有**计数要求（{@code require} 未写 / 0）：上游 soft-fail，
     * 这条声明本次不落地、整件制品照常加载。
     *
     * <p>它与 {@link Refused} 是两件事：拒绝是「作者要的处数没到」（{@code require >= 1}），
     * 跳过是「作者没要」。折成拒绝会把上游的宽容翻成我们的失败，玩家看到的是加载器报错。
     */
    record Skipped(ArgPlan plan, String reason) implements ArgResolveResult {
        public Skipped {
            Objects.requireNonNull(plan, "argResolveResult.plan");
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("Skipped.reason 不得为空：跳过也要说清为什么");
            }
        }
    }

    /** 计划无法在给定宿主字节码上定位；不携带任何注入点。 */
    record Refused(ArgPlan plan, List<ArgRefusal> refusals) implements ArgResolveResult {
        public Refused {
            Objects.requireNonNull(plan, "argResolveResult.plan");
            refusals = List.copyOf(Objects.requireNonNull(refusals, "argResolveResult.refusals"));
            if (refusals.isEmpty()) {
                throw new IllegalArgumentException("Refused 必须至少携带一条拒绝");
            }
        }
    }
}
