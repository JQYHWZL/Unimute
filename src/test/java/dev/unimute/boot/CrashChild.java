package dev.unimute.boot;

import dev.unimute.boot.ui.BootFailure;
import dev.unimute.failure.CrashDiagnostic;

/**
 * 子 JVM 侧的崩溃档：走的**就是产品那条路**（{@link UnimuteEntry#printVerdict} + 崩溃退出码）。
 *
 * <p>为什么要有这个替身而不是直接抛异常：这条用例要钉的是「崩溃档印什么」。抛未捕获异常时
 * 印出来的是 JVM 的 {@code Exception in thread "main"}，那一条父进程本来就会认——真正的坑在
 * 「我们自己的失败页」那条路：栈打在 stdout、没有 JVM 那一行，只剩我们印的标记。
 * 用替身把那条路原样走一遍，父进程的判据才有东西可认。
 */
public final class CrashChild {

    /** 崩溃档的退出码：与 {@code UnimuteEntry} / 契约 §2 的第三档同一个数。 */
    static final int EXIT_CRASHED = 3;

    private CrashChild() {}

    public static void main(String[] args) {
        UnimuteEntry.printVerdict(System.out, BootFailure.Kind.CRASHED, CrashDiagnostic.CODE,
                "子 JVM 模拟崩溃：这一条本来会带着首帧打进失败页");
        System.out.flush();
        System.exit(EXIT_CRASHED);
    }
}
