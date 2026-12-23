package net.fabricmc.fabric.impl.base.toposort;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 上游 {@code fabric-api 0.92.2} 的 {@code net.fabricmc.fabric.impl.base.toposort.NodeSorting}
 * 的移植：Fabric API 各模块（{@code fabric-lifecycle-events-v1}、{@code fabric-events-interaction-v0}
 * 等）在模块初始化时用它给事件阶段做拓扑排序。
 *
 * <p><b>依据</b>：{@code javap -p -c} 的完整字节码（含 {@code Signature} 属性与全部常量池字面量），
 * 排序算法逐条对齐上游：正向 DFS 出后序 → 反转 → 反向 DFS 收强连通分量（Tarjan 的「按入边反向走」
 * 写法）→ 分量内按调用方给的比较器排序 → 分量之间用优先队列做 Kahn 拓扑。返回值的含义是
 * 「这次排序有没有遇到环」，不是「排序成不成功」：遇到环时也照样把节点排完，并把环逐行写日志。
 *
 * <p>upstream: fabric-api 0.92.2 net/fabricmc/fabric/impl/base/toposort/NodeSorting.java
 *
 * <p>实现情况：{@link #ENABLE_CYCLE_WARNING}、{@link #sort(List, String, Comparator)} 按上游实现；
 * 未实现成员：无（上游该类只有这两个成员是公开面，其余 {@code forwardVisit}/{@code clearStatus}/
 * {@code backwardVisit} 与嵌套 {@code NodeScc} 都是私有实现细节，这里同样私有）。
 */
public class NodeSorting {

    private static final Logger LOGGER = LoggerFactory.getLogger("fabric-api-base");

    /**
     * 遇到环时要不要打告警。上游默认 {@code true}；模组作者可以关掉，也可以自己接管日志。
     *
     * <p>这是**公开可变**的静态字段（上游就是 {@code public static boolean}），不是常量——
     * 写成 {@code final} 会让模组对它赋值时抛 {@code IllegalAccessError}。
     */
    public static boolean ENABLE_CYCLE_WARNING = true;

    public NodeSorting() {
    }

    /**
     * 就地把 {@code nodes} 排成「依赖在前」的顺序。
     *
     * @param nodes      待排序节点；排序结果直接写回这个列表（上游会先 {@code clear()}）
     * @param name       排序用途的名字，只出现在环告警里（如 {@code "event phase ordering"}）
     * @param comparator 同一强连通分量内部的定序；环内的节点相对顺序由它决定
     * @return {@code true} 表示没有遇到环；{@code false} 表示遇到了至少一个多节点环（此时节点仍被排完）
     */
    public static <N extends SortableNode<N>> boolean sort(List<N> nodes, String name, Comparator<N> comparator) {
        List<N> sorted = new ArrayList<>(nodes.size());

        for (N node : nodes) {
            forwardVisit(node, null, sorted);
        }

        clearStatus(sorted);
        Collections.reverse(sorted);

        // 同一实例必须落在同一个键上，所以用 IdentityHashMap：equals 相同的两个节点在图里是两个节点。
        Map<N, NodeScc<N>> sccs = new IdentityHashMap<>();

        for (N node : sorted) {
            if (!node.visited) {
                List<N> sccNodes = new ArrayList<>();
                backwardVisit(node, sccNodes);
                sccNodes.sort(comparator);

                NodeScc<N> scc = new NodeScc<>(sccNodes);

                for (N sccNode : sccNodes) {
                    sccs.put(sccNode, scc);
                }
            }
        }

        clearStatus(sorted);

        // 分量之间的边：指向别的分量才计数，环内自边不计（那正是环本身）。
        for (NodeScc<N> scc : sccs.values()) {
            for (N node : scc.nodes) {
                for (N subsequent : node.subsequentNodes) {
                    NodeScc<N> subsequentScc = sccs.get(subsequent);

                    if (subsequentScc != scc) {
                        scc.subsequentSccs.add(subsequentScc);
                        subsequentScc.inDegree++;
                    }
                }
            }
        }

        PriorityQueue<NodeScc<N>> queue = new PriorityQueue<>(
                Comparator.comparing(scc -> scc.nodes.get(0), comparator));

        nodes.clear();

        for (NodeScc<N> scc : sccs.values()) {
            if (scc.inDegree == 0) {
                queue.add(scc);
                // 上游用 -1 记「已入队」，这样第二次遇到同一个分量时不会被重复加入。
                scc.inDegree = -1;
            }
        }

        boolean noCycles = true;

        while (!queue.isEmpty()) {
            NodeScc<N> scc = queue.poll();

            nodes.addAll(scc.nodes);

            if (scc.nodes.size() > 1) {
                noCycles = false;

                if (ENABLE_CYCLE_WARNING) {
                    StringBuilder builder = new StringBuilder("Found cycle while sorting " + name + ":\n");

                    for (N node : scc.nodes) {
                        builder.append("\t").append(node.getDescription()).append("\n");
                    }

                    LOGGER.warn(builder.toString());
                }
            }

            for (NodeScc<N> subsequentScc : scc.subsequentSccs) {
                if (--subsequentScc.inDegree == 0) {
                    queue.add(subsequentScc);
                }
            }
        }

        return noCycles;
    }

    /** 正向 DFS：走 {@code subsequentNodes}，出栈时进后序表。 */
    private static <N extends SortableNode<N>> void forwardVisit(N node, N previous, List<N> out) {
        if (!node.visited) {
            node.visited = true;

            for (N subsequent : node.subsequentNodes) {
                forwardVisit(subsequent, node, out);
            }

            out.add(node);
        }
    }

    /** 把一次排序留下的访问标记清掉，让同一张图可以被再排一次。 */
    private static <N extends SortableNode<N>> void clearStatus(List<N> nodes) {
        for (N node : nodes) {
            node.visited = false;
        }
    }

    /** 反向 DFS：走 {@code previousNodes}，入栈时进分量表——和正向那张后序表配合就是 Tarjan 的分量切分。 */
    private static <N extends SortableNode<N>> void backwardVisit(N node, List<N> out) {
        if (!node.visited) {
            node.visited = true;
            out.add(node);

            for (N previous : node.previousNodes) {
                backwardVisit(previous, out);
            }
        }
    }

    /**
     * 一个强连通分量。上游是包私有的静态嵌套类，构造器私有；分量内节点已按调用方比较器排好序，
     * 所以 {@code nodes.get(0)} 就是该分量的排序键。
     */
    private static final class NodeScc<N extends SortableNode<N>> {

        final List<N> nodes;
        final List<NodeScc<N>> subsequentSccs;
        int inDegree;

        private NodeScc(List<N> nodes) {
            this.nodes = nodes;
            this.subsequentSccs = new ArrayList<>();
            this.inDegree = 0;
        }
    }
}
