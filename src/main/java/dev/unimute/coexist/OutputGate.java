package dev.unimute.coexist;

import dev.unimute.merge.AtMerge;
import dev.unimute.merge.InjectionMerge;
import dev.unimute.merge.MergeFinding;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 共存房间的**同一个输出闸门**：注册项、网络通道、事件订阅、成员、Mixin 注入点、AT 规则都落在这里审。
 *
 * <h2>三种结局</h2>
 *
 * <ol>
 *   <li><b>重合</b>（同一规范化身份、同一声明）→ 只应用一次，并写一行 {@code COEXIST_DEDUP … 重合去重}；</li>
 *   <li><b>不重合</b> → 各应用一次；</li>
 *   <li><b>冲突</b> → 立刻 {@link Result.Stopped}：复用既有合并层（{@link InjectionMerge} / {@link AtMerge}）
 *       的 {@link MergeFinding}，经 {@link MergeFinding#toRefusal()} 交 {@code FailureClassifier} 定见证，
 *       不许静默取一个。</li>
 * </ol>
 *
 * <p><b>判据不另造</b>：注入点与 AT 的冲突结论完全来自既有合并层；注册项/通道/事件/成员只做身份去重，
 * 报文里不出现字节比较。
 */
public final class OutputGate {

    private OutputGate() {}

    /** 一次闸门审判的结论；两个分支都必须被消费。 */
    public sealed interface Result {

        /** 实际应用的一条输出（同一身份只出现一次）。 */
        record Entry(String identity, OutputKind kind, List<String> variants) {
            public Entry {
                variants = List.copyOf(variants);
            }
        }

        /** 重合去重记录：多个变体产出同一声明身份，只应用一次。 */
        record Coincided(String identity, OutputKind kind, List<String> variants) {
            public Coincided {
                variants = List.copyOf(variants);
            }
        }

        /** 放行：{@code entries} 是应用表，{@code coincided} 是重合去重记录，{@code log} 是摘要行。 */
        record Applied(List<Entry> entries, List<Coincided> coincided, List<String> log) implements Result {
            public Applied {
                entries = List.copyOf(entries);
                coincided = List.copyOf(coincided);
                log = List.copyOf(log);
            }
        }

        /** 冲突：立刻停止，{@code stops} 至少一条，每条带结构化错误行与可重算见证。 */
        record Stopped(List<CoexistStop> stops, List<String> log) implements Result {
            public Stopped {
                stops = List.copyOf(stops);
                log = List.copyOf(log);
            }
        }

        default boolean stopped() {
            return this instanceof Stopped;
        }
    }

    /**
     * 审一张输出表。
     *
     * @param claims 全部变体的全部输出（顺序无关：分组与日志按规范化键排序）
     */
    public static Result apply(List<OutputClaim> claims) {
        Objects.requireNonNull(claims, "claims");
        Map<String, List<OutputClaim>> groups = new TreeMap<>();
        for (OutputClaim claim : claims) {
            Objects.requireNonNull(claim, "claim");
            groups.computeIfAbsent(claim.kind().name() + "|" + claim.identity(), unused -> new ArrayList<>())
                    .add(claim);
        }
        List<OutputClaim> active = new ArrayList<>();
        List<Result.Coincided> coincided = new ArrayList<>();
        List<String> log = new ArrayList<>();
        for (List<OutputClaim> group : groups.values()) {
            OutputKind kind = group.get(0).kind();
            List<String> variants = variantsOf(group);
            if (group.size() > 1 && dedupeWhole(kind, group)) {
                OutputClaim canonical = canonical(group);
                active.add(canonical);
                coincided.add(new Result.Coincided(canonical.identity(), kind, variants));
                log.add("COEXIST_DEDUP key=" + CoexistErrorLine.encode(canonical.identity())
                        + " kind=" + kind.name()
                        + " variants=" + String.join(",", variants)
                        + " applied=once reason=重合去重");
            } else {
                active.addAll(group);
            }
        }

        List<OutputClaim.Injection> injections = new ArrayList<>();
        List<OutputClaim.At> ats = new ArrayList<>();
        List<OutputClaim> plain = new ArrayList<>();
        for (OutputClaim claim : active) {
            if (claim instanceof OutputClaim.Injection injection) {
                injections.add(injection);
            } else if (claim instanceof OutputClaim.At at) {
                ats.add(at);
            } else {
                plain.add(claim);
            }
        }

        List<MergeFinding> conflicts = new ArrayList<>();
        if (!injections.isEmpty()) {
            InjectionMerge.Result result =
                    InjectionMerge.merge(injections.stream().map(OutputClaim.Injection::toMergeClaim).toList());
            conflicts.addAll(result.conflicts());
            for (InjectionMerge.Stacked stacked : result.stacked()) {
                log.add("COEXIST_STACKED point=" + CoexistErrorLine.encode(stacked.point())
                        + " variants=" + String.join(",", stacked.artifacts()));
            }
            log.addAll(result.unresolved());
            log.addAll(result.displaced());
        }
        AtMerge.Result atResult = null;
        if (!ats.isEmpty()) {
            atResult = AtMerge.merge(ats.stream().map(OutputClaim.At::toRule).toList());
            conflicts.addAll(atResult.conflicts());
            log.addAll(atResult.notes());
        }
        if (!conflicts.isEmpty()) {
            List<CoexistStop> stops = new ArrayList<>();
            for (MergeFinding conflict : conflicts) {
                stops.add(CoexistStop.of(conflict));
            }
            return new Result.Stopped(stops, log);
        }

        List<Result.Entry> entries = new ArrayList<>();
        for (OutputClaim claim : plain) {
            entries.add(new Result.Entry(claim.identity(), claim.kind(), List.of(claim.variant())));
        }
        if (atResult != null) {
            for (AtMerge.Combined combined : atResult.combined().values()) {
                entries.add(new Result.Entry(combined.key(), OutputKind.ACCESS_TRANSFORMER, combined.contributors()));
            }
        }
        for (OutputClaim.Injection injection : injections) {
            entries.add(new Result.Entry(injection.identity(), OutputKind.INJECTION, List.of(injection.variant())));
        }
        return new Result.Applied(entries, coincided, log);
    }

    /**
     * 同一身份下是否整组合并成一条：非合并层类型（注册项/通道/事件/成员）按身份去重；
     * 注入点与 AT 只有「声明完全相同」才先合并，语义不同时留给合并层判冲突或合并。
     */
    private static boolean dedupeWhole(OutputKind kind, List<OutputClaim> group) {
        if (kind != OutputKind.INJECTION && kind != OutputKind.ACCESS_TRANSFORMER) {
            return true;
        }
        return distinctDeclarations(group).size() == 1;
    }

    private static List<String> distinctDeclarations(List<OutputClaim> group) {
        return group.stream().map(OutputClaim::declaration).distinct().sorted().toList();
    }

    private static OutputClaim canonical(List<OutputClaim> group) {
        return group.stream()
                .min(java.util.Comparator.comparing(OutputClaim::variant).thenComparing(OutputClaim::declaration))
                .orElseThrow();
    }

    private static List<String> variantsOf(List<OutputClaim> group) {
        return List.copyOf(new TreeSet<>(group.stream().map(OutputClaim::variant).toList()));
    }
}
