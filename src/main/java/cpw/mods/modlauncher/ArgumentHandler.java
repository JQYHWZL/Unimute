package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的公开类。
 *
 * <p>upstream: cpw.mods.modlauncher.ArgumentHandler（modlauncher 10.0.9）——把启动参数解析成
 * {@code (gameDir, launchTarget, arguments)}，并给出要交给游戏主类的参数列表。
 *
 * <p>本类<b>手写</b>：上游公开面只有 {@code buildArgumentList()}，它带着真实参数解析逻辑（要按 modlauncher
 * 自己的命令行动词表解释 {@code --launchTarget} 等开关），生成器只会写成拒绝；嵌套 record
 * {@code DiscoveryData} 属于"编译器隐式成员不声明"那一档。
 *
 * <p>已实现：嵌套 record {@link DiscoveryData} 的分量、构造器与访问器（javac 生成，与上游形态一致）。
 * 未实现：{@code ArgumentHandler()}、{@code buildArgumentList()} —— 抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。本宿主的启动参数由 {@code dev.unimute.boot} 自己解析，
 * 这里给一个"解析成功但内容空"的结果，会让拿它的模组按空参数继续走。
 */
public class ArgumentHandler {

    public ArgumentHandler() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.ArgumentHandler#<init>()V");
    }

    public String[] buildArgumentList() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.ArgumentHandler#buildArgumentList()[Ljava/lang/String;");
    }

    /** 上游 {@code ArgumentHandler$DiscoveryData}：发现阶段要的三样东西。 */
    record DiscoveryData(java.nio.file.Path gameDir, String launchTarget, String[] arguments) {
    }
}
