package net.minecraftforge.fml.loading.toposort;

import com.google.common.base.Preconditions;
import com.google.common.graph.Graph;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;

/**
 * Kahn 拓扑排序（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）：
 * 要求有向且无自环；有环时把长度 ≥2 的强连通分量按 {@link CyclePresentException} 抛出。
 */
public final class TopologicalSort {

    private TopologicalSort() {
    }

    public static <T> List<T> topologicalSort(Graph<T> graph, Comparator<? super T> comparator) {
        Preconditions.checkArgument(graph.isDirected(), "Cannot topologically sort an undirected graph!");
        Preconditions.checkArgument(!graph.allowsSelfLoops(), "Cannot topologically sort a graph with self loops!");
        Queue<T> queue = comparator == null
                ? new ArrayDeque<T>() : new PriorityQueue<T>(comparator);
        HashMap<T, Integer> degrees = new HashMap<>();
        List<T> results = new ArrayList<>();
        for (T node : graph.nodes()) {
            int degree = graph.inDegree(node);
            if (degree == 0) {
                queue.add(node);
                continue;
            }
            degrees.put(node, degree);
        }
        while (!queue.isEmpty()) {
            T current = queue.remove();
            results.add(current);
            for (T successor : graph.successors(current)) {
                int updated = degrees.compute(successor,
                        (node, degree) -> Objects.requireNonNull(degree, () -> "Invalid degree present for " + node) - 1);
                if (updated != 0) {
                    continue;
                }
                queue.add(successor);
                degrees.remove(successor);
            }
        }
        if (!degrees.isEmpty()) {
            Set<Set<T>> components = new StronglyConnectedComponentDetector<>(graph).getComponents();
            components.removeIf(set -> set.size() < 2);
            throwCyclePresentException(components);
        }
        return results;
    }

    private static <T> void throwCyclePresentException(Set<Set<T>> components) {
        throw new CyclePresentException(components);
    }
}
