package dev.unimute.merge;

import dev.unimute.failure.Refusals;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Access Transformer 的合并：<b>可见性取最宽，{@code final} 方向相反就是冲突</b>。
 *
 * <h2>上游依据（Forge 1.20.1 `net.minecraftforge.accesstransformer.AccessTransformer`）</h2>
 *
 * <p>所有模组的 AT 文件被喂进同一张「目标 → 修饰」表，最终修饰是逐项的：可见性取<b>最宽的那一档</b>
 * （{@code getFixedAccess} 把 {@code private/default/protected/public} 按序放宽，不会往回收），
 * 而 {@code final} 位只有两个终态（{@code -f} 去掉、{@code +f} 加上）。
 * 所以 {@code public} 与 {@code public-f} 这类「不同放宽幅度」不是冲突——它们收敛到同一个更宽的终态；
 * 只有一条要 {@code +f}、另一条要 {@code -f} 时才没有能同时满足两边的取值。
 *
 * <h2>见证为什么成立</h2>
 *
 * <p>规则集本身决定结论：只放 A 的规则不冲突、只放 B 的规则不冲突、两件一起才冲突。
 * 所以这里给出的是 {@link dev.unimute.failure.Attribution.ConflictWitness}，不是「我们判不了」。
 * 判不了的情形只有一种并写进 {@link Result#notes()}：同名方法的多条规则各带不同描述符时，
 * 它们指的是不同重载，按重载分别合并——这不是缺口，是必须说清「这一格为什么没合在一起」。
 */
public final class AtMerge {

    private AtMerge() {}

    /** 规则指向的字节形态：类级规则没有成员名。 */
    public enum Target {
        CLASS,
        FIELD,
        METHOD
    }

    /**
     * 可见性四档，<b>顺序即宽窄</b>。{@link #rank()} 用来做「取更宽的那个」（上游语义），
     * 不按到达顺序、也不按文件顺序。
     */
    public enum Visibility {
        PRIVATE,
        DEFAULT,
        PROTECTED,
        PUBLIC;

        public int rank() {
            return ordinal();
        }
    }

    /** {@code final} 后缀：没写后缀就不动这一位（{@code public} 不等于「顺手清 final」）。 */
    public enum Final {
        KEEP,
        REMOVE,
        ADD
    }

    /**
     * 一件制品的一条 AT 原文。
     *
     * @param artifact    制品名（{@code foo.jar} 或 {@code foo.jar!/META-INF/jars/bar.jar}）
     * @param origin      定位串 {@code <artifact>!<cfg 路径>:<行号>}
     * @param targetClass 类名（内部名或点分都可以，本层只做相等比较，不做命名投影）
     * @param member      成员名；类级规则为空串
     * @param descriptor  描述符；字段规则常常没写
     * @param kind        类 / 字段 / 方法
     * @param raw         去掉注释的原文行，见证里贴的就是它
     */
    public record Rule(
            String artifact,
            String origin,
            String targetClass,
            String member,
            String descriptor,
            Target kind,
            Visibility access,
            Final finalMode,
            String raw) {

        public Rule {
            artifact = Texts.require(artifact, "at.rule.artifact");
            origin = Texts.require(origin, "at.rule.origin");
            targetClass = Texts.require(targetClass, "at.rule.targetClass");
            member = Texts.orEmpty(member);
            descriptor = Texts.orEmpty(descriptor);
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(access, "access");
            Objects.requireNonNull(finalMode, "finalMode");
            raw = Texts.orEmpty(raw);
            if (kind == Target.CLASS && !member.isEmpty()) {
                throw new IllegalArgumentException("类级规则却带着成员名：" + raw);
            }
            if (kind != Target.CLASS && member.isEmpty()) {
                throw new IllegalArgumentException("成员级规则没有成员名：" + raw);
            }
        }

        /** 归并键：名字 + 描述符一起才算一格（只按名字会把重载合成一处）。 */
        String key() {
            return targetClass + "#" + member + (kind == Target.METHOD ? descriptor : "");
        }
    }

    /**
     * 合并后的一个目标。
     *
     * @param access       取宽后的可见性
     * @param finalMode    合并后的 {@code final} 方向；冲突时保留 {@link Final#KEEP} 并只在
     *                     {@link Result#conflicts()} 里出现
     * @param contributors 参与这件目标的制品（去重、升序）
     * @param origins      全部原文定位串，供自证行逐条打印
     */
    public record Combined(
            String key,
            Visibility access,
            Final finalMode,
            List<String> contributors,
            List<String> origins) {

        public Combined {
            contributors = List.copyOf(contributors);
            origins = List.copyOf(origins);
        }
    }

    /**
     * 一次合并的结果。
     *
     * @param combined  归并后的目标表（键有序，同一输入两次运行逐字相同）
     * @param conflicts 真冲突（{@code final} 方向相反）：每条都带最小见证
     * @param notes     不构成冲突但要写出来的事实（同名方法的不同重载分别合并）
     */
    public record Result(
            Map<String, Combined> combined, List<MergeFinding> conflicts, List<String> notes) {

        public Result {
            combined = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(combined));
            conflicts = List.copyOf(conflicts);
            notes = List.copyOf(notes);
        }
    }

    /**
     * 合并一批规则。
     *
     * <p><b>没写描述符的规则是通配</b>：上游对 {@code public X m_123_} 这种写法的落地就是「该类上所有同名重载」。
     * 所以通配规则与带描述符的规则一定指向同一批成员（可以冲突）；
     * 而两条<b>都带描述符、描述符又不同</b>的规则指的是不同重载，按重载分别合并，不判冲突。
     *
     * @param rules 全部制品的全部 AT 规则（顺序无关：结果按目标键排序）
     */
    public static Result merge(List<Rule> rules) {
        Map<String, List<Rule>> groups = new TreeMap<>();
        for (Rule rule : rules) {
            groups.computeIfAbsent(rule.targetClass() + "#" + rule.member() + "#" + rule.kind(),
                    unused -> new ArrayList<>()).add(rule);
        }
        Map<String, Combined> combined = new LinkedHashMap<>();
        List<MergeFinding> conflicts = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (Map.Entry<String, List<Rule>> entry : groups.entrySet()) {
            List<Rule> group = entry.getValue();
            boolean wildcard = group.stream().anyMatch(rule -> rule.descriptor().isEmpty());
            List<String> descriptors = group.stream().map(Rule::descriptor)
                    .filter(descriptor -> !descriptor.isEmpty()).distinct().sorted().toList();
            if (group.get(0).kind() == Target.METHOD && !wildcard && descriptors.size() > 1) {
                notes.add(entry.getKey() + " 有 " + descriptors.size()
                        + " 个不同描述符的同名方法规则，按重载分别合并（" + descriptors + "）");
                for (String descriptor : descriptors) {
                    mergeOne(group.stream().filter(rule -> rule.descriptor().equals(descriptor)).toList(),
                            combined, conflicts);
                }
                continue;
            }
            mergeOne(group, combined, conflicts);
        }
        return new Result(combined, conflicts, notes);
    }

    private static void mergeOne(
            List<Rule> group, Map<String, Combined> combined, List<MergeFinding> conflicts) {
        Visibility widest = group.stream().map(Rule::access)
                .max(java.util.Comparator.comparingInt(Visibility::rank)).orElse(Visibility.DEFAULT);
        boolean wantsFinal = group.stream().anyMatch(rule -> rule.finalMode() == Final.ADD);
        boolean wantsOpen = group.stream().anyMatch(rule -> rule.finalMode() == Final.REMOVE);
        List<String> contributors = distinctArtifacts(group);
        List<String> origins = group.stream().map(Rule::origin).distinct().sorted().toList();
        String key = group.get(0).key();
        if (wantsFinal && wantsOpen) {
            conflicts.add(conflict(key, group));
            combined.put(key, new Combined(key, widest, Final.KEEP, contributors, origins));
            return;
        }
        Final direction = wantsFinal ? Final.ADD : (wantsOpen ? Final.REMOVE : Final.KEEP);
        combined.put(key, new Combined(key, widest, direction, contributors, origins));
    }

    private static MergeFinding conflict(String key, List<Rule> group) {
        List<Rule> added = group.stream().filter(rule -> rule.finalMode() == Final.ADD).toList();
        List<Rule> removed = group.stream().filter(rule -> rule.finalMode() == Final.REMOVE).toList();
        List<String> minimalSet = new ArrayList<>(new LinkedHashSet<>(
                java.util.stream.Stream.concat(
                                added.stream().map(Rule::artifact), removed.stream().map(Rule::artifact))
                        .sorted()
                        .toList()));
        Map<String, Boolean> singletons = new LinkedHashMap<>();
        for (String artifact : minimalSet) {
            boolean wantsFinal = false;
            boolean wantsOpen = false;
            for (Rule rule : group) {
                if (!rule.artifact().equals(artifact)) {
                    continue;
                }
                wantsFinal |= rule.finalMode() == Final.ADD;
                wantsOpen |= rule.finalMode() == Final.REMOVE;
            }
            singletons.put(artifact, !(wantsFinal && wantsOpen));
        }
        String detail = "目标 " + key + " 的 final 同时被要求 +f 与 -f：+f 来自 "
                + added.stream().map(rule -> rule.artifact() + "@" + rule.origin()).distinct().toList()
                + "，-f 来自 "
                + removed.stream().map(rule -> rule.artifact() + "@" + rule.origin()).distinct().toList()
                + "；原文 " + group.stream().map(Rule::raw).filter(raw -> !raw.isEmpty()).distinct().toList()
                + "。final 只有两个终态，方向相反时没有任何取值能同时满足两边——"
                + "按任一边取都会让另一边在运行期撞 IllegalAccessError 或写不进去。"
                + "每一件单独存在时都不冲突（见 singletonVerdicts），两件一起才冲突";
        return new MergeFinding(
                MergeSubject.ACCESS_TRANSFORMER,
                Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT,
                "CLS-022",
                key,
                minimalSet,
                singletons,
                detail);
    }

    private static List<String> distinctArtifacts(List<Rule> group) {
        return group.stream().map(Rule::artifact).distinct().sorted().toList();
    }
}
