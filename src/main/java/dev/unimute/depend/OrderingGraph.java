package dev.unimute.depend;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 顺序图：**谁先装**。与 {@link DependencyGraph}（谁缺了、谁和谁撞车）是两张图，环只在<b>本图</b>致命。
 *
 * <h2>为什么必须拆开</h2>
 *
 * <p>2026-12-20 之前只有一张图：必需依赖边既用来判「缺件」，又被当成拓扑边判环。于是「A 必需 B、B 必需 A」
 * 被判成致命环并整批拒绝——而这批依赖在集合里一件不缺，两侧都装着，两边都能加载。
 * 上游的事实是：
 *
 * <ul>
 *   <li><b>Fabric 没有全序拓扑</b>：入口点按发现顺序执行，加载器不保证「A 一定在 B 之前」；</li>
 *   <li><b>FML 只把显式 {@code before}/{@code after} 当边</b>：依赖强弱本身不进拓扑
 *       （Forge 的 {@code ModSorter.addDependency} 用 {@code ordering} 加边，{@code None} 就是不加）。</li>
 * </ul>
 *
 * <p>所以「依赖成环」不是加载器的事，是模组作者写了互指（在主流加载器上通常也能装）；
 * 真正会让装载顺序无解的是<b>显式顺序边</b>成环（A 要在 B 之后、B 又要在 A 之后）。
 * 结论按此分档：
 *
 * <table>
 *   <caption>两种环的结局</caption>
 *   <tr><th>形态</th><th>结局</th></tr>
 *   <tr><td>必需依赖成环、没有显式顺序边</td><td>不致命；由 {@link DependencyGraph} 记一条
 *       {@code CycleNote} 留痕继续（玩家不缺功能，只是作者把两条依赖写成互指）</td></tr>
 *   <tr><td>显式 {@code BEFORE}/{@code AFTER} 边成环</td><td>致命：{@link #CODE_ORDERING_CYCLE} 拒绝，
 *       并写出环上的边序列——那时「谁先装」确实没有解</td></tr>
 * </table>
 *
 * <p>判据只看<b>组内</b>的边：平台身份（{@code minecraft}/{@code forge}/{@code fabricloader}）由我们作答，
 * 不在组里，不构成边。
 */
public final class OrderingGraph {

    /** 顺序边成环的拒绝码：与依赖环同名同码（它本来就是「循环依赖」这件事），但只有本图产它。 */
    public static final String CODE_ORDERING_CYCLE = Refusals.DEPENDENCY_CYCLE;

    /** 一条顺序边：{@code fromModId} 必须在 {@code toModId} 之后装。 */
    public record Edge(String fromModId, String toModId, String ordering) {}

    private OrderingGraph() {}

    /**
     * 显式顺序边：{@code ordering="AFTER"} 说明本模组在那条依赖之后，{@code "BEFORE"} 说明在它之前。
     *
     * <p>其余取值（{@code NONE}、缺省、我们没认出来的）不产生边：没有顺序约束就是没有约束，
     * 不许按「读不懂就当约束」处理，那会把正常制品判成环。
     */
    public static List<Edge> edgesOf(List<UmIr.Mod> mods) {
        Map<String, UmIr.Mod> byId = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            byId.putIfAbsent(mod.mod().id(), mod);
        }
        List<Edge> edges = new ArrayList<>();
        for (UmIr.Mod mod : byId.values()) {
            String from = mod.mod().id();
            mod.dependencies().stream()
                    .filter(dependency -> byId.containsKey(dependency.modId()))
                    .map(dependency -> edgeOf(from, dependency))
                    .flatMap(java.util.Optional::stream)
                    .forEach(edges::add);
        }
        return List.copyOf(edges);
    }

    /** 一条依赖产生的顺序边：只有显式 {@code AFTER}/{@code BEFORE} 才产生，其余取值没有边。 */
    private static java.util.Optional<Edge> edgeOf(String from, UmIr.Dependency dependency) {
        return switch (orderingOf(dependency)) {
            case "AFTER" -> java.util.Optional.of(new Edge(from, dependency.modId(), "AFTER"));
            case "BEFORE" -> java.util.Optional.of(new Edge(dependency.modId(), from, "BEFORE"));
            default -> java.util.Optional.empty();
        };
    }

    /** {@code null}（没写）与空白折成空串：下游只按「有没有约束」判一次。 */
    private static String orderingOf(UmIr.Dependency dependency) {
        return java.util.Optional.ofNullable(dependency.ordering()).orElse("");
    }

    /** 顺序图判环：有环给一条带完整边序列的拒绝，无环给空表。 */
    public static List<LoadRefusal> refusals(List<UmIr.Mod> mods) {
        List<Edge> edges = edgesOf(mods);
        if (edges.isEmpty()) {
            return List.of();
        }
        Map<String, TreeSet<String>> later = new LinkedHashMap<>();
        for (Edge edge : edges) {
            later.computeIfAbsent(edge.fromModId(), key -> new TreeSet<>()).add(edge.toModId());
        }
        for (String start : new TreeSet<>(later.keySet())) {
            List<String> cycle = walk(start, later, new ArrayList<>(), new TreeSet<>());
            if (!cycle.isEmpty()) {
                return List.of(refusalOf(cycle));
            }
        }
        return List.of();
    }

    private static List<String> walk(
            String current, Map<String, TreeSet<String>> later, List<String> path, TreeSet<String> done) {
        int seenAt = path.indexOf(current);
        if (seenAt >= 0) {
            List<String> cycle = new ArrayList<>(path.subList(seenAt, path.size()));
            cycle.add(current);
            if (cycle.size() > 2) {
                return cycle;
            }
            return List.of();
        }
        if (!done.add(current)) {
            return List.of();
        }
        path.add(current);
        for (String next : later.getOrDefault(current, new TreeSet<>())) {
            List<String> found = walk(next, later, path, done);
            if (!found.isEmpty()) {
                return found;
            }
        }
        path.remove(path.size() - 1);
        return List.of();
    }

    private static LoadRefusal refusalOf(List<String> sequence) {
        return Refusals.refuse(new FailureClassifier.Draft(
                CODE_ORDERING_CYCLE,
                sequence.get(0),
                "CLS-006",
                "显式装载顺序边构成环：" + String.join(" → ", sequence)
                        + "——每一条都是 mods.toml 里写死的 ordering，谁先装没有解；"
                        + "依赖强弱本身不进拓扑（FML 只把 before/after 当边），所以这一条不是依赖环，是顺序环",
                new Attribution.SingleModArtifact(sequence.get(0), "显式 ordering 边环", List.of("ordering#" + sequence.get(0)))));
    }
}
