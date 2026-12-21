package dev.unimute.boot;

import dev.unimute.boot.launchchoice.LaunchChoiceWindow;
import dev.unimute.boot.ui.BootFailureWindow;
import dev.unimute.boot.ui.BrandPack;

/**
 * 子进程探针：在真 JVM 里让 {@link HeadlessMode} 看见 {@code --headless}，再问四个「要不要摆界面」的判据。
 *
 * <p>为什么必须起真进程：{@code HeadlessMode} 的开关是<b>进程级静态状态</b>，在测试 JVM 里把它打开
 * 会让同进程里其它需要窗口的用例跟着走无头路径——一条用例的副作用改掉别人的读数，比用例本身红更糟。
 *
 * <p>跑这条探针的用例见 {@code HeadlessDecisionSingleSourceTest}。
 */
public final class HeadlessDecisionProbe {

    private HeadlessDecisionProbe() {}

    public static void main(String[] args) {
        String[] kept = HeadlessMode.parse(new String[] {"--headless", "--version", "1.20.1"});
        System.out.println("PROBE active=" + HeadlessMode.active()
                + " requested=" + HeadlessMode.requested()
                + " source=" + HeadlessMode.source()
                + " kept=" + kept.length);
        UnimuteEntry.installChoiceWindow();
        System.out.println("PROBE choice=" + LaunchChoiceWindow.showable()
                + " brand=" + BrandPack.drawable()
                + " failure=" + BootFailureWindow.showable());
    }
}
