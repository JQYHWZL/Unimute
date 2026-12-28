package net.minecraftforge.common.util;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.Lazy}。
 *
 * <p><b>它不是能力句柄</b>（那是 {@link LazyOptional}）：没有失效概念，就是给 {@code Supplier} 套一层
 * 「只算一次」。create 拿它装了上百处（`registrate` 的 {@code NonNullSupplier#lazy}、方块实体缓存字段），
 * 所以这个类型缺席时停在链接期，报错指向模组。
 *
 * <p>上游形态：工厂返回两个具名嵌套类 {@link Fast}（不保证并发安全）与 {@link Concurrent}（双检锁只算一次）；
 * 两个类都在求值一次后把 supplier 置空，因此原 supplier 不再被调用，且**缓存 {@code null} 结果**。
 */
@FunctionalInterface
public interface Lazy<T> extends Supplier<T> {

    /** 惰性包装：求值一次并缓存，不保证并发安全（上游 {@code of} 同）。 */
    static <T> Lazy<T> of(Supplier<T> supplier) {
        return new Fast<>(supplier);
    }

    /** 惰性包装：并发下也只求值一次（上游 {@code concurrentOf} 同）。 */
    static <T> Lazy<T> concurrentOf(Supplier<T> supplier) {
        return new Concurrent<>(supplier);
    }

    /** 上游 {@code Lazy.Fast}：单线程路径用的惰性包装（求值一次后丢弃 supplier）。 */
    final class Fast<T> implements Lazy<T> {
        private Supplier<T> supplier;
        private T instance;

        private Fast(Supplier<T> supplier) {
            this.supplier = Objects.requireNonNull(supplier, "supplier");
        }

        @Override
        public final T get() {
            if (supplier != null) {
                instance = supplier.get();
                supplier = null;
            }
            return instance;
        }
    }

    /** 上游 {@code Lazy.Concurrent}：双检锁的惰性包装（并发下也只求值一次，缓存 null 结果）。 */
    final class Concurrent<T> implements Lazy<T> {
        private volatile Object lock = new Object();
        private volatile Supplier<T> supplier;
        private volatile T instance;

        private Concurrent(Supplier<T> supplier) {
            this.supplier = Objects.requireNonNull(supplier, "supplier");
        }

        @Override
        public final T get() {
            Object localLock = lock;
            if (supplier != null) {
                synchronized (localLock) {
                    if (supplier != null) {
                        instance = supplier.get();
                        supplier = null;
                        lock = null;
                    }
                }
            }
            return instance;
        }
    }
}
