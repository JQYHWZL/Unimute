package dev.unimute.merge;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 依赖闭包的合并：<b>同一个依赖被多件以不同区间要求时，先看本批有没有能同时满足的版本</b>。
 *
 * <h2>上游依据</h2>
 *
 * <p>Forge / Fabric 都没有 SAT 求解器：装载集合里同一 modId 只允许一个版本，
 * 然后<b>逐个制品</b>校验「这个版本是否落在它声明的区间里」。所以「合并」在这里的含义是求交：
 * {@code [1.0,)} 与 {@code [1.2,1.5)} 求交得 {@code [1.2,1.5)}，本批装的版本落在交集里就都满足；
 * 交集不含任何可用版本时，两件制品不可能同时满足——那是模组之间的冲突，不是谁写错了。
 *
 * <p>区间语法两种都是上游原有语义，这里不发明第三种：Forge 的 Maven 区间（{@code [1.20,1.21)}、
 * {@code [1,)}、{@code [1.0]}）与 Fabric 的谓词（{@code >=} / {@code ~} / {@code ^} / {@code x} 通配 /
 * 空格并列 / {@code ||} 取或）。<b>求值一律委托 {@link VersionRange#matchesOrNull}</b>，
 * 本层只做「并列项全成立」与「子句任一成立」的拼接——比较逻辑只有一个实现。
 *
 * <h2>三种结局，互相不许折</h2>
 *
 * <ol>
 *   <li>本批有版本同时满足全部要求 → 放行（{@link Resolution#satisfied()}）；</li>
 *   <li>每一件单独都能被某个可用版本满足，但没有任何版本满足全体 → 冲突，带最小见证；</li>
 *   <li>区间语法本身读不懂 → 拒绝，码 {@code DEPENDENCY_UNRESOLVABLE}，把原文贴出来。
 *       <b>「我们看不懂」绝不折成「满足」</b>，也不折成「模组写坏了」。</li>
 * </ol>
 */
public final class DependencyClosure {

    private DependencyClosure() {}

    /**
     * 一件制品对某个依赖的一条要求。
     *
     * @param artifact   制品名
     * @param modId      声明方模组标识（冲突见证的元素是它，不是制品名）
     * @param dependency 被要求的依赖 id
     * @param range      区间原文；{@code *} 与空串表示无约束
     */
    public record Requirement(String artifact, String modId, String dependency, String range) {
        public Requirement {
            artifact = Texts.require(artifact, "dependency.requirement.artifact");
            modId = Texts.require(modId, "dependency.requirement.modId");
            dependency = Texts.require(dependency, "dependency.requirement.dependency");
            range = Texts.orEmpty(range);
        }
    }

    /**
     * 一个依赖 id 的求值结果。
     *
     * @param candidates 本批可用版本（去重）
     * @param satisfied  同时满足全部要求的版本
     * @param violated   拿不到任何可用版本的那些要求（{@code artifact:range}）
     */
    public record Resolution(
            String dependency, List<String> candidates, List<String> satisfied, List<String> violated) {
        public Resolution {
            candidates = List.copyOf(candidates);
            satisfied = List.copyOf(satisfied);
            violated = List.copyOf(violated);
        }
    }

    /**
     * 区间读不懂的一条：<b>不是冲突，也不是模组缺陷</b>，是我们自己的解析缺口。
     *
     * @param artifact   制品名
     * @param dependency 依赖 id
     * @param range      原文
     * @param detail     人话理由（必须写明「本加载器无法解析该范围」）
     */
    public record Unresolvable(String artifact, String dependency, String range, String detail) {

        /** 归我方债：判据是我们的求值器给不出结论。 */
        public LoadRefusal toRefusal() {
            return Refusals.refuse(new FailureClassifier.Draft(
                    Refusals.DEPENDENCY_UNRESOLVABLE,
                    artifact + " -> " + dependency,
                    "CLS-006",
                    detail,
                    new Attribution.LoaderInternal(
                            "merge-layer/dependency-range",
                            "每个版本区间都必须能被本加载器求值；求不了就必须显式拒绝并说明是加载器没实现",
                            true)));
        }
    }

    /**
     * 一次求解的结果。
     *
     * @param conflicts  交集不含任何可用版本的依赖（带最小见证）
     * @param unparsable 区间读不懂的那些要求
     * @param resolved   其余依赖的求值结果，供报表核对「我们算过」
     */
    public record Result(
            List<MergeFinding> conflicts, List<Unresolvable> unparsable, List<Resolution> resolved) {

        public Result {
            conflicts = List.copyOf(conflicts);
            unparsable = List.copyOf(unparsable);
            resolved = List.copyOf(resolved);
        }
    }

    /**
     * 求解。
     *
     * @param requirements           全部制品的全部要求
     * @param candidatesByDependency 依赖 id → 本次装载集合里可用的版本清单（装配层提供；
     *                               包括我们答的身份版本，例如 {@code minecraft=1.20.1}）
     */
    public static Result solve(
            List<Requirement> requirements, Map<String, List<String>> candidatesByDependency) {
        Map<String, List<Requirement>> byDependency = new TreeMap<>();
        List<Unresolvable> unparsable = new ArrayList<>();
        for (Requirement requirement : requirements) {
            if (!parsable(requirement.range())) {
                unparsable.add(new Unresolvable(
                        requirement.artifact(),
                        requirement.dependency(),
                        requirement.range(),
                        requirement.artifact() + " 对 " + requirement.dependency() + " 写了版本区间 \""
                                + requirement.range() + "\"，本加载器无法解析该范围。"
                                + "这是加载器的解析缺口（码 DEPENDENCY_UNRESOLVABLE），"
                                + "不是把「读不懂」当成满足——按既定口径显式拒绝，并把原文贴出来"));
                continue;
            }
            byDependency.computeIfAbsent(requirement.dependency(), unused -> new ArrayList<>())
                    .add(requirement);
        }
        List<MergeFinding> conflicts = new ArrayList<>();
        List<Resolution> resolved = new ArrayList<>();
        for (Map.Entry<String, List<Requirement>> entry : byDependency.entrySet()) {
            List<String> candidates = candidatesByDependency.getOrDefault(entry.getKey(), List.of())
                    .stream().distinct().toList();
            List<Requirement> group = entry.getValue();
            List<String> satisfied = candidates.stream()
                    .filter(version -> group.stream()
                            .allMatch(requirement -> holds(requirement.range(), version)))
                    .toList();
            List<String> violated = group.stream()
                    .filter(requirement -> candidates.stream()
                            .noneMatch(version -> holds(requirement.range(), version)))
                    .map(requirement -> requirement.artifact() + ":" + requirement.range())
                    .distinct()
                    .toList();
            resolved.add(new Resolution(entry.getKey(), candidates, satisfied, violated));
            if (!satisfied.isEmpty() || candidates.isEmpty() || !violated.isEmpty()) {
                continue;
            }
            MergeFinding conflict = minimalConflict(entry.getKey(), group);
            if (conflict != null) {
                conflicts.add(conflict);
            }
        }
        return new Result(conflicts, unparsable, resolved);
    }

    /**
     * 最小冲突集：两件一对，判据是<b>两个区间集合没有公共版本</b>。
     *
     * <p>为什么不用「可用版本」判：区间不相交时，换哪个版本都不可能同时满足，
     * 那是两件制品之间的事实冲突；区间相交而只是本次装的版本不合适，是安装侧的问题
     * （由 {@link Resolution#satisfied()} 与 {@link Resolution#violated()} 讲，不进冲突桶）。
     *
     * @return 找不到这样一对时返回 {@code null}——那时「无解」讲不出来，不许硬说成冲突
     */
    private static MergeFinding minimalConflict(String dependency, List<Requirement> group) {
        for (int i = 0; i < group.size(); i++) {
            for (int j = i + 1; j < group.size(); j++) {
                Requirement left = group.get(i);
                Requirement right = group.get(j);
                if (left.modId().equals(right.modId())) {
                    continue;
                }
                RangeSet leftSet = RangeSet.parse(left.range()).orElse(RangeSet.any());
                RangeSet rightSet = RangeSet.parse(right.range()).orElse(RangeSet.any());
                if (leftSet.overlaps(rightSet)) {
                    continue;
                }
                Map<String, Boolean> singletons = new LinkedHashMap<>();
                singletons.put(left.modId(), true);
                singletons.put(right.modId(), true);
                String detail = left.artifact() + " 要 " + dependency + " " + left.range()
                        + "，" + right.artifact() + " 要 " + right.range()
                        + "：两个区间没有公共版本，所以无论本次装哪个版本都不可能同时满足。"
                        + "同一 modId 只能装一个版本，这是两件制品之间的冲突；"
                        + "各自单独存在时都能满足（见 singletonVerdicts）";
                return new MergeFinding(
                        MergeSubject.DEPENDENCY,
                        Refusals.DEPENDENCY_CONFLICT,
                        "CLS-006",
                        dependency + " ∈ " + left.range() + " ∩ " + right.range(),
                        List.of(left.modId(), right.modId()),
                        singletons,
                        detail);
            }
        }
        return null;
    }

    /** 一条区间在本批候选版本上是否成立（读不懂即不成立：调用方必须先判 {@link #parsable}）。 */
    static boolean holds(String range, String version) {
        return RangeSet.parse(range).map(set -> set.contains(version)).orElse(false);
    }

    /** 区间能不能被本加载器解析：{@code *} 与空串是「无约束」，算能。 */
    static boolean parsable(String range) {
        return RangeSet.parse(range).isPresent();
    }
}
