package net.fabricmc.fabric.impl.base.toposort;

import java.util.ArrayList;
import java.util.List;

/**
 * 上游 {@code fabric-api 0.92.2} 的 {@code net.fabricmc.fabric.impl.base.toposort.SortableNode}
 * 的移植：拓扑排序图的节点基类，{@link NodeSorting#sort(List, String, java.util.Comparator)} 直接读写
 * 下面这三个包私有字段。
 *
 * <p><b>为什么这三个字段不是私有的</b>：上游把它们写成包私有，{@code NodeSorting} 与
 * {@code NodeSorting$NodeScc} 在同一包里直接 {@code getfield}/{@code putfield}。谁把它们改成私有再加访问器，
 * 就等于改上游语义——排序算法依赖「先置 visited 再递归」的原地状态，多一层拷贝会在环上死循环。
 *
 * <p>upstream: fabric-api 0.92.2 net/fabricmc/fabric/impl/base/toposort/SortableNode.java
 *
 * <p>实现情况：{@code subsequentNodes}、{@code previousNodes}、{@code visited}、{@link #link(SortableNode,
 * SortableNode)} 全部按上游实现；{@link #getDescription()} 是留给上游子类的抽象扩展点，不实现。
 */
public abstract class SortableNode<N extends SortableNode<N>> {

    /** 出边：{@code link(this, next)} 之后 {@code next} 会出现在这里。排序后仍保留，供二次排序复用。 */
    final List<N> subsequentNodes;

    /** 入边：与 {@link #subsequentNodes} 对偶，反向遍历（Tarjan 的强连通分量收集）走的就是它。 */
    final List<N> previousNodes;

    /** 一次排序过程内的访问标记。上游在排序前后各清一次（{@code clearStatus}）。 */
    boolean visited;

    protected SortableNode() {
        this.subsequentNodes = new ArrayList<>();
        this.previousNodes = new ArrayList<>();
        this.visited = false;
    }

    /**
     * 上游给日志用的节点描述；{@code NodeSorting} 报环时逐行打印它。
     *
     * <p>上游是 {@code protected abstract}，我们保持同一可见性与抽象性：子类必须自己作答，
     * 否则环告警里就会出现「某个节点」这种无用行。
     */
    protected abstract String getDescription();

    /**
     * 让 {@code first} 排在 {@code second} 之前。
     *
     * <p>上游在这里对「自己连自己」显式抛 {@link IllegalArgumentException}——自环在排序里是最常见的
     * 手误，静默接受会让整张图变成环，报错信息反而指不到真正的错处。异常文本与上游逐字相同。
     */
    public static <N extends SortableNode<N>> void link(N first, N second) {
        if (first == second) {
            throw new IllegalArgumentException("Cannot link a node to itself!");
        }

        first.subsequentNodes.add(second);
        second.previousNodes.add(first);
    }
}
