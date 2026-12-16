package net.minecraftforge.common.util;

import java.util.Objects;

/**
 * 三参数谓词（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.TriPredicate}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c 'net/minecraftforge/common/util/TriPredicate'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>成员面按上游字节逐条对齐：{@code test}（抽象）+ {@code and} / {@code or} / {@code negate} 三个 default。</li>
 *   <li><b>全部实现</b>，没有抛异常的成员：三个 default 的原样行为是
 *       {@code Objects.requireNonNull(other)} 后返回一个常量捕获的 lambda（字节码里是
 *       {@code invokedynamic test:(…TriPredicate;…TriPredicate;)TriPredicate;}），这里是同形的 lambda。</li>
 *   <li>{@code and}/{@code or} 的短路语义照上游：预算 {@code a && b}、{@code a || b}，不是两边都求值。</li>
 * </ul>
 *
 * <p><b>为什么它必须在 9 条版本线上共用一份</b>：{@code cross-version.tsv} 里这条的
 * {@code names_verdict=ALL_LINES_SAME} —— 1.13.2 到 1.20.6 的成员名集合完全一致，没有任何 MC 类型出现在签名里，
 * 所以一份源码在每条线上都成立。
 */
@FunctionalInterface
public interface TriPredicate<T, U, V> {

    boolean test(T first, U second, V third);

    default TriPredicate<T, U, V> and(TriPredicate<? super T, ? super U, ? super V> other) {
        Objects.requireNonNull(other);
        return (first, second, third) -> test(first, second, third) && other.test(first, second, third);
    }

    default TriPredicate<T, U, V> negate() {
        return (first, second, third) -> !test(first, second, third);
    }

    default TriPredicate<T, U, V> or(TriPredicate<? super T, ? super U, ? super V> other) {
        Objects.requireNonNull(other);
        return (first, second, third) -> test(first, second, third) || other.test(first, second, third);
    }
}
