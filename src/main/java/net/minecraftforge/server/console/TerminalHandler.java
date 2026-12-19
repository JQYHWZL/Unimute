package net.minecraftforge.server.console;

import net.minecraft.class_3176;

/**
 * 专用服务器的命令终端（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.console.TerminalHandler}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…TerminalHandler'} 逐条对照。成员面只有一个 {@code private} 构造器与
 * {@code public static boolean handleCommands(DedicatedServer)}。
 *
 * <p><b>未实现（抛 {@link UnsupportedOperationException}），理由是可执行的前置条件不在</b>：
 * 上游这个方法体要建一个 {@code org.jline} 的 {@code Terminal}/{@code LineReader} 并挂到
 * {@code ServerConsoleHandler} 上；而编译期 classpath 里没有 jline，运行期我们的宿主也不提供它。
 * 按仓库口径「没实现的成员宁可抛也不返回假值」——返回 {@code false} 会让调用方以为「终端已就绪、
 * 只是没有命令」，那是假话。
 *
 * <p>前置依赖与 {@code ConsoleCommandCompleter} 是同一个债，见
 * {@code handoffs/jline-not-on-compile-classpath.md}（债主是构建配置，不是索引）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class TerminalHandler {

    /** 缺前置时的常量，便于报表按码聚合。 */
    private static final String JLINE_ABSENT = "JLINE_ABSENT";

    private TerminalHandler() {}

    public static boolean handleCommands(class_3176 server) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                JLINE_ABSENT + " TerminalHandler#handleCommands：上游要 org.jline 的 Terminal/LineReader，"
                        + "our compile classpath has no jline and the host does not provide it; "
                        + "按「不返回假值」抛，而不是返回 false 让调用方以为终端已就绪。"
                        + " upstream=net.minecraftforge.server.console.TerminalHandler#handleCommands");
    }
}
