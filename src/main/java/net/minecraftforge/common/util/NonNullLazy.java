package net.minecraftforge.common.util;

import java.util.Objects;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.NonNullLazy}：与 {@link Lazy} 同形，
 * 但要求算出来的值非 null（调用 {@code get()} 时以 {@link Objects#requireNonNull} 兜底）。
 *
 * <p>工厂两个：{@code of} 走 {@link Lazy#of}，{@code concurrentOf} 走 {@link Lazy#concurrentOf}。
 */
public interface NonNullLazy<T> extends NonNullSupplier<T> {

    static <T> NonNullLazy<T> of(NonNullSupplier<T> supplier) {
        Lazy<T> lazy = Lazy.of(supplier::get);
        return () -> Objects.requireNonNull(lazy.get(), "NonNullLazy 的值是 null");
    }

    static <T> NonNullLazy<T> concurrentOf(NonNullSupplier<T> supplier) {
        Lazy<T> lazy = Lazy.concurrentOf(supplier::get);
        return () -> Objects.requireNonNull(lazy.get(), "NonNullLazy 的值是 null");
    }
}
