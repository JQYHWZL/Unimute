package net.minecraftforge.fml;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Forge 的「按 modId 惰性取模组实例」句柄（对标 {@code net.minecraftforge:fmlcore:1.20.1-47.4.28} 里同名类，
 * 逐成员按反编译源对齐）。
 *
 * <p>上游语义：{@link #of(String)} 只记住 modId，第一次取实例时才去
 * {@link ModList#get().getModObjectById(String)} 查一次并缓存结果（查不到缓存 null）。
 * 其余方法是 {@link Optional} 的子集，外加一个 {@link #getModId()}。
 * {@code equals}/{@code hashCode} 只比 modId（不比值）。
 *
 * <p>本类已按上游语义完整实现，没有留空壳成员。
 */
public final class OptionalMod<T> {
    private final String modId;
    private T value;
    private boolean searched;
    private static final OptionalMod<?> EMPTY = new OptionalMod<>(true);

    public static <M> OptionalMod<M> of(String modId) {
        return new OptionalMod<>(modId);
    }

    @SuppressWarnings("unchecked")
    private static <T> OptionalMod<T> empty() {
        return (OptionalMod<T>) EMPTY;
    }

    private OptionalMod(boolean searched) {
        this.searched = searched;
        this.modId = "";
    }

    private OptionalMod(String modId) {
        this.modId = modId;
    }

    @SuppressWarnings("unchecked")
    private T getValue() {
        if (!this.searched) {
            this.value = (T) ModList.get().getModObjectById(this.modId).orElse(null);
            this.searched = true;
        }
        return this.value;
    }

    public T get() {
        if (this.getValue() == null) {
            throw new NoSuchElementException("No value present");
        }
        return this.getValue();
    }

    public String getModId() {
        return this.modId;
    }

    public boolean isPresent() {
        return this.getValue() != null;
    }

    public void ifPresent(Consumer<? super T> consumer) {
        if (this.getValue() != null) {
            consumer.accept(this.getValue());
        }
    }

    public OptionalMod<T> filter(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate);
        if (!this.isPresent()) {
            return this;
        }
        return predicate.test(this.getValue()) ? this : OptionalMod.empty();
    }

    public <U> Optional<U> map(Function<? super T, ? extends U> mapper) {
        Objects.requireNonNull(mapper);
        if (!this.isPresent()) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.apply(this.getValue()));
    }

    public <U> Optional<U> flatMap(Function<? super T, Optional<U>> mapper) {
        Objects.requireNonNull(mapper);
        if (!this.isPresent()) {
            return Optional.empty();
        }
        return Objects.requireNonNull(mapper.apply(this.getValue()));
    }

    public T orElse(T other) {
        return this.getValue() != null ? this.getValue() : other;
    }

    public T orElseGet(Supplier<? extends T> other) {
        return this.getValue() != null ? this.getValue() : other.get();
    }

    public <X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X {
        if (this.getValue() != null) {
            return this.getValue();
        }
        throw exceptionSupplier.get();
    }

    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj instanceof OptionalMod) {
            return Objects.equals(((OptionalMod<?>) obj).modId, this.modId);
        }
        return false;
    }

    public int hashCode() {
        return Objects.hashCode(this.modId);
    }
}
