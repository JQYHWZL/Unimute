package net.minecraftforge.fml.loading.toposort;

import com.google.common.graph.Graph;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Tarjan 强连通分量（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public class StronglyConnectedComponentDetector<T> {
    private final Graph<T> graph;
    private Map<T, Integer> ids;
    private Object[] elements;
    private int[] dfn;
    private int[] low;
    private int[] stack;
    private int top;
    private BitSet onStack;
    private Set<Set<T>> components;

    public StronglyConnectedComponentDetector(Graph<T> graph) {
        this.graph = graph;
    }

    public Set<Set<T>> getComponents() {
        if (this.components == null) {
            this.calculate();
        }
        return this.components;
    }

    private void calculate() {
        this.components = new HashSet<>();
        int t = 0;
        this.ids = new HashMap<>();
        Set<T> nodes = this.graph.nodes();
        this.elements = new Object[nodes.size()];
        for (T node : nodes) {
            this.ids.put(node, t);
            this.elements[t] = node;
            t++;
        }
        int n = nodes.size();
        this.dfn = new int[n];
        this.low = new int[n];
        this.stack = new int[n];
        this.onStack = new BitSet(n);
        this.top = -1;
        for (int i = 0; i < n; i++) {
            if (this.dfn[i] != 0) {
                continue;
            }
            this.dfs(i, 1);
        }
    }

    private void dfs(int now, int depth) {
        this.dfn[now] = depth;
        this.low[now] = depth;
        this.top++;
        this.stack[this.top] = now;
        this.onStack.set(now);
        @SuppressWarnings("unchecked")
        T node = (T) this.elements[now];
        for (T each : this.graph.successors(node)) {
            int to = this.ids.get(each);
            if (this.dfn[to] != 0) {
                if (this.low[now] <= this.dfn[to]) {
                    continue;
                }
                this.low[now] = this.dfn[to];
                continue;
            }
            this.dfs(to, depth + 1);
            if (this.low[now] <= this.low[to]) {
                continue;
            }
            this.low[now] = this.low[to];
        }
        if (this.dfn[now] == this.low[now]) {
            Set<T> component = new HashSet<>();
            while (this.top >= 0) {
                int t = this.stack[this.top];
                @SuppressWarnings("unchecked")
                T element = (T) this.elements[t];
                component.add(element);
                this.onStack.clear(t);
                this.top--;
                if (t != now) {
                    continue;
                }
                break;
            }
            this.components.add(component);
        }
    }
}
