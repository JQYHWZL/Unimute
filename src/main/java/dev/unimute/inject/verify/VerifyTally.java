package dev.unimute.inject.verify;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 一次装载里「校验了几类、坏了几类、坏在哪一项」的汇总。
 *
 * <p>分母写死在这张汇总里而不是留给读者去猜：{@code frames=12/12} 读作「12 个类都过了帧这一项」，
 * {@code member-index=10/12} 读作「12 个类里有 2 个在这一项上没过去或被判不了」。
 *
 * <p>为什么「零作用」也要记一行：没有这一行，「我们验过了、一个都没坏」与「校验器根本没被调用」
 * 在日志里长得一模一样——而这两种情况要做的下一件事完全相反。
 */
public record VerifyTally(int classes, int failed, int unjudged, Map<VerifyCheck, Integer> passes,
        Map<VerifyCheck, Integer> counts, List<String> failureLines, List<String> refusedClasses) {

    public VerifyTally {
        passes = Map.copyOf(passes);
        counts = Map.copyOf(counts);
        failureLines = List.copyOf(failureLines);
        refusedClasses = List.copyOf(refusedClasses);
    }

    /** 按一批判定结果算汇总。 */
    public static VerifyTally of(List<ClassVerdict> verdicts) {
        Map<VerifyCheck, Integer> passes = new EnumMap<>(VerifyCheck.class);
        Map<VerifyCheck, Integer> counts = new EnumMap<>(VerifyCheck.class);
        List<String> lines = new java.util.ArrayList<>();
        List<String> refused = new java.util.ArrayList<>();
        int unjudged = 0;
        for (ClassVerdict verdict : verdicts) {
            for (VerifyStep step : verdict.steps()) {
                counts.merge(step.check(), 1, Integer::sum);
                if (step.result() == VerifyStep.Result.PASS) {
                    passes.merge(step.check(), 1, Integer::sum);
                }
            }
            unjudged += verdict.unjudged().size();
            verdict.failureLine().ifPresent(lines::add);
            if (verdict.failed()) {
                refused.add(verdict.classInternal());
            }
        }
        return new VerifyTally(verdicts.size(), refused.size(), unjudged, passes, counts, lines, refused);
    }

    /** {@code injection verify verified classes=N failed=M unjudged=U frames=a/b …}：分母逐项写出。 */
    public String reportLine() {
        StringBuilder text = new StringBuilder("injection verify verified classes=")
                .append(classes)
                .append(" failed=")
                .append(failed)
                .append(" unjudged=")
                .append(unjudged);
        for (VerifyCheck check : VerifyCheck.values()) {
            text.append(' ').append(check.wire()).append('=')
                    .append(passes.getOrDefault(check, 0)).append('/').append(counts.getOrDefault(check, 0));
        }
        return text.toString();
    }

    /** 失败按检查项的分布：{@code frames=0 lvt=1 exception-table=0 member-index=1}（只有失败的类才进这张表）。 */
    public String failureDistribution() {
        StringBuilder text = new StringBuilder();
        for (VerifyCheck check : VerifyCheck.values()) {
            if (!text.isEmpty()) {
                text.append(' ');
            }
            text.append(check.wire()).append('=').append(failuresOf(check));
        }
        return text.toString();
    }

    /** 某一项检查上失败的类数。 */
    public int failuresOf(VerifyCheck check) {
        return counts.getOrDefault(check, 0) - passes.getOrDefault(check, 0);
    }

    /**
     * 计数自洽：每一项检查的分母都必须等于类数，且「失败类数」与「失败行数」对得上。
     *
     * <p>两条不是纯粹的洁癖：分母小于类数说明某一项漏跑（漏跑等于这一项从来没生效过），
     * 失败类数与失败行数不等说明某个坏类没被打出来——那正是这一层要防的「静默通过」。不满足就抛出。
     */
    public void requireConsistent() {
        for (VerifyCheck check : VerifyCheck.values()) {
            int counted = counts.getOrDefault(check, 0);
            if (counted != classes) {
                throw new IllegalStateException("校验汇总对不上：" + check.wire() + " 只跑了 " + counted
                        + " 个类，而这批有 " + classes + " 个类——漏跑的那几个等于没有检查");
            }
            if (passes.getOrDefault(check, 0) > counted) {
                throw new IllegalStateException("校验汇总对不上：" + check.wire() + " 过了 "
                        + passes.get(check) + " 个类，却只跑了 " + counted + " 个");
            }
        }
        if (refusedClasses.size() != failed || failureLines.size() != failed) {
            throw new IllegalStateException("校验汇总对不上：failed=" + failed + " 但拒绝类 "
                    + refusedClasses.size() + " 条、失败行 " + failureLines.size() + " 条");
        }
    }
}
