package net.minecraftforge.logging;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.logging.CrashReportAnalyser}：
 * 「从崩溃栈里猜是哪几个模组干的」（写进崩溃报告的那一行）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是类型引用（modernfix 的崩溃增强路径）；证据在
 * {@code handoffs/UNIM-279/gap-ledger.tsv} 的 forge 段。
 *
 * <h2>对齐情况（基线 MEMBER 行：{@code M appendSuspectedMods(Throwable, StackTraceElement[])String}）</h2>
 *
 * <p><b>实现了</b>：{@code appendSuspectedMods} —— 真按栈帧的类名做**归属前缀匹配**：
 * 帧里出现模组自己的包（我们这边只知道 <b>非</b> {@code java.}/{@code jdk.}/{@code net.minecraft.}/
 * {@code net.minecraftforge.} 的前缀），就把它列成「疑似来源」。
 * 有一点必须说清：**这只是「疑似」，不是判定**——上游同样只把结果写进崩溃报告的一行，不参与拒绝。
 *
 * <p><b>没实现</b>：上游对每条可疑行追加的模组名/版本映射（要读 FML 的模组表）。本宿主没有 FML 的
 * 模组表，这里返回「包前缀 + 帧数」的可复核摘要，而不是编一个模组名。
 */
public final class CrashReportAnalyser {

    private CrashReportAnalyser() {
    }

    public static String appendSuspectedMods(Throwable throwable, StackTraceElement[] stackTrace) {
        StackTraceElement[] frames = stackTrace == null ? new StackTraceElement[0] : stackTrace;
        java.util.Map<String, Integer> suspects = new java.util.LinkedHashMap<>();
        for (StackTraceElement frame : frames) {
            String owner = frame.getClassName();
            if (owner.startsWith("java.") || owner.startsWith("jdk.") || owner.startsWith("sun.")
                    || owner.startsWith("net.minecraft.") || owner.startsWith("net.minecraftforge.")
                    || owner.startsWith("cpw.mods.") || owner.startsWith("org.spongepowered.")) {
                continue;
            }
            String prefix = owner.indexOf('.') < 0 ? owner : owner.substring(0, owner.indexOf('.'));
            suspects.merge(prefix, 1, Integer::sum);
        }
        if (suspects.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder("\nSuspected mod packages (heuristic, stack frames only):");
        suspects.forEach((prefix, count) -> text.append("\n\t").append(prefix).append(" (")
                .append(count).append(" frames)"));
        if (throwable != null) {
            text.append("\n\troot cause: ").append(throwable.getClass().getName());
        }
        return text.toString();
    }
}
