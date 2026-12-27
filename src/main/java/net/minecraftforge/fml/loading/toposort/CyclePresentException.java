package net.minecraftforge.fml.loading.toposort;

import java.util.Set;

/**
 * 拓扑排序发现环时抛出（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public final class CyclePresentException extends IllegalArgumentException {
    private final Set<? extends Set<?>> cycles;

    CyclePresentException(Set<? extends Set<?>> cycles) {
        super("Cycles present in graph: " + cycles);
        this.cycles = cycles;
    }

    @SuppressWarnings("unchecked")
    public <T> Set<Set<T>> getCycles() {
        return (Set<Set<T>>) (Set<?>) this.cycles;
    }
}
