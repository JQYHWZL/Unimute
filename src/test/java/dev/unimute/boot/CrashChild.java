package dev.unimute.boot;

import dev.unimute.boot.ui.BootFailure;
import dev.unimute.failure.CrashDiagnostic;

/**
 * 子 JVM 侧的崩溃档替身：印出**产品崩溃档那两行**，然后以 {@code 3} 退出。
 *
 * <h2>为什么不直接调 {@code printVerdict} 就算了</h2>
 *
 * <p>第一版就是这么写的，结果这条用例红了、而产品是对的：D-03 修完之后 {@code printVerdict}
 * 在崩溃档**一个字节都不输出**（拒绝标记交给它是错的），崩溃的两行由 {@code refuse} 那一侧产出——
 * 替身只调 {@code printVerdict} 就等于什么都没印，父进程拿不到崩溃行，只能按「没跑起来」处置。
 *
 * <p>所以替身要把 {@code refuse} 在崩溃档印的那两行原样打出来：
 * stderr 的 {@code ERROR 加载器自身崩溃 …}（契约 §2 给第三档的形态）与 stdout 的
 * {@code UNIMUTE_CRASH …}（父进程 {@code DecisionWatch#crashLine} 认的那一行）。
 * 其中「哪一层」这一格取自产品自己的三分表 {@link BootJudgement#layerOf(String)}，不另写一份。
 *
 * <p>同时它**故意**先调一次 {@code printVerdict}：如果哪天有人又把拒绝标记塞回崩溃档，
 * 它会出现在子进程的 stdout 上——`EntryVerdictFaceTest#aCrashNeverClaimsARefusal` 那条
 * `noneMatch(UNIMUTE_LAUNCH_REFUSED)` 会在单元层先红，端到端这一条则证明父进程不会被它骗。
 */
public final class CrashChild {

    /** 崩溃档的退出码：与 {@code UnimuteEntry} / 契约 §2 的第三档同一个数。 */
    static final int EXIT_CRASHED = 3;

    private CrashChild() {}

    public static void main(String[] args) {
        String code = CrashDiagnostic.CODE;
        String layer = BootJudgement.layerOf(code);
        String firstFrame = "CrashChild.main(CrashChild.java:1)（替身自己给的首帧）";

        // 崩溃档的 printVerdict 必须什么都不印（真有人把拒绝标记塞回来时，下面那条断言会红）。
        UnimuteEntry.printVerdict(System.out, BootFailure.Kind.CRASHED, code,
                "子 JVM 模拟崩溃：这一条本来会带着首帧打进失败页");

        System.err.println("ERROR 加载器自身崩溃 code=" + code + " [" + code + "] subject=" + layer
                + " first-frame=" + firstFrame);
        System.err.flush();
        System.out.println("UNIMUTE_CRASH source=" + layer + " code=" + code + " first-frame=" + firstFrame);
        System.out.flush();
        System.exit(EXIT_CRASHED);
    }
}
