package dev.unimute.merge;

import dev.unimute.failure.LoadRefusal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合层面的唯一入口：四类合并一起算，结果分成「拒绝」「记录」「放行但留痕」三堆。
 *
 * <h2>为什么不许各自为政</h2>
 *
 * <p>四类冲突如果各写一份「算不算冲突」的判据，报表就会在四处各说一套。这里只做<b>拼装</b>：
 * 每一类由自己的类判（{@link AtMerge} / {@link InjectionMerge} / {@link ResourceMerge} /
 * {@link DependencyClosure}），本类负责把它们的结果落到同一个形状上，并给出玩家的那一行。
 *
 * <h2>三堆的边界</h2>
 *
 * <ul>
 *   <li>{@link Report#refusals()}：必须停下的（冲突 + 我们看不懂的区间）。每条都带最小见证或明确归因；</li>
 *   <li>{@link Report#resourceOverrides()}：上游本来就有确定语义的同名路径，<b>不拒</b>，但每条都说清谁盖了谁；</li>
 *   <li>{@link Report#stacked()}：同一落点上多家可叠加注入，<b>放行</b>，但记录在案。</li>
 * </ul>
 *
 * <p>「放行」与「静默」是两件事：放行的每一条都必须能在启动摘要里被读出来。
 */
public final class MergeAudit {

    private MergeAudit() {}

    /**
     * 一次审计的输入：全部由装配层交上来（本层不读 jar、不做命名投影）。
     *
     * @param candidatesByDependency 依赖 id → 本次装载集合可用的版本（含我们答的身份版本）
     */
    public record Inputs(
            List<AtMerge.Rule> atRules,
            List<InjectionMerge.Claim> injectionClaims,
            List<ResourceMerge.Claim> resources,
            List<DependencyClosure.Requirement> dependencies,
            Map<String, List<String>> candidatesByDependency) {

        public Inputs {
            atRules = List.copyOf(atRules);
            injectionClaims = List.copyOf(injectionClaims);
            resources = List.copyOf(resources);
            dependencies = List.copyOf(dependencies);
            candidatesByDependency = Map.copyOf(candidatesByDependency);
        }
    }

    /**
     * 一次审计的结果。
     *
     * @param conflicts        四类里必须停下的冲突（每条带最小见证）
     * @param unparsableRanges 读不懂的依赖区间（我方债，拒绝但不许当满足）
     * @param resourceOverrides 同名资源路径的覆盖与同 id 冲突（记录，不拒）
     * @param resourceMerged   同名资源路径里按并集对待的那些（记录，不拒）
     * @param stacked          同一落点上的可叠加注入（放行，留痕）
     * @param notes            不构成合并的事实（每件制品自己的 pack.mcmeta、同 modId 两件制品等）
     */
    public record Report(
            List<MergeFinding> conflicts,
            List<DependencyClosure.Unresolvable> unparsableRanges,
            List<ResourceMerge.PathOverride> resourceOverrides,
            List<ResourceMerge.PathOverride> resourceMerged,
            List<InjectionMerge.Stacked> stacked,
            List<String> notes) {

        public Report {
            conflicts = List.copyOf(conflicts);
            unparsableRanges = List.copyOf(unparsableRanges);
            resourceOverrides = List.copyOf(resourceOverrides);
            resourceMerged = List.copyOf(resourceMerged);
            stacked = List.copyOf(stacked);
            notes = List.copyOf(notes);
        }

        /** 必须停下的全部拒绝（顺序：先冲突，后我方解析缺口）。 */
        public List<LoadRefusal> refusals() {
            List<LoadRefusal> refusals = new ArrayList<>();
            for (MergeFinding conflict : conflicts) {
                refusals.add(conflict.toRefusal());
            }
            for (DependencyClosure.Unresolvable unresolvable : unparsableRanges) {
                refusals.add(unresolvable.toRefusal());
            }
            return List.copyOf(refusals);
        }

        /** 启动摘要的一行：四类各命中多少，读的人不必翻记录表。 */
        public String census() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (MergeSubject subject : MergeSubject.values()) {
                counts.put(subject.label(), 0);
            }
            for (MergeFinding conflict : conflicts) {
                counts.merge(conflict.subject().label(), 1, Integer::sum);
            }
            long unwitnessed = conflicts.stream().filter(finding -> !finding.witnessed()).count();
            return "merge-layer: conflicts=" + counts
                    + " unwitnessed=" + unwitnessed
                    + " unparsable-ranges=" + unparsableRanges.size()
                    + " resource=" + ResourceMerge.census(resourceOverrides)
                    + " merged-paths=" + resourceMerged.size()
                    + " stacked-points=" + stacked.size();
        }
    }

    public static Report run(Inputs inputs) {
        AtMerge.Result at = AtMerge.merge(inputs.atRules());
        InjectionMerge.Result injection = InjectionMerge.merge(inputs.injectionClaims());
        ResourceMerge.Result resource = ResourceMerge.merge(inputs.resources());
        DependencyClosure.Result dependency =
                DependencyClosure.solve(inputs.dependencies(), inputs.candidatesByDependency());

        List<MergeFinding> conflicts = new ArrayList<>();
        conflicts.addAll(at.conflicts());
        conflicts.addAll(injection.conflicts());
        conflicts.addAll(dependency.conflicts());

        List<String> notes = new ArrayList<>();
        notes.addAll(at.notes());
        notes.addAll(injection.unresolved());
        notes.addAll(injection.displaced());
        notes.addAll(resource.notes());
        return new Report(
                conflicts,
                dependency.unparsable(),
                resource.overrides(),
                resource.merged(),
                injection.stacked(),
                notes);
    }
}
