package org.spongepowered.asm.util;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.Counter}：一个可变的计数器
 * （注入点统计命中数用）。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public final class org.spongepowered.asm.util.Counter {
 *   public int value;
 *   public org.spongepowered.asm.util.Counter();
 *   public boolean equals(java.lang.Object);
 *   public int hashCode();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。{@code value} 是**公开字段**（上游如此，调用方直接自增），
 * {@code equals}/{@code hashCode} 按 {@code value} 比较——上游的语义是「同值即相等」。
 *
 * <p><b>没实现</b>：无。
 */
public final class Counter {

    public int value;

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Counter counter && counter.value == value;
    }

    @Override
    public int hashCode() {
        return value;
    }
}
