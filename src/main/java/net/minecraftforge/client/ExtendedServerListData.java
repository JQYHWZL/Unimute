package net.minecraftforge.client;

/**
 * 多人游戏服务器列表里的「Forge 扩展数据」（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.client.ExtendedServerListData}，成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code record ExtendedServerListData(String type, boolean isCompatible, int numberOfMods,
 * String extraReason, boolean truncated)}，另有一个不传 {@code truncated} 的 4 参构造器（转调 5 参并给
 * {@code false}）。这里同组件同顺序，record 的构造器 / 访问器 / {@code equals} / {@code hashCode} /
 * {@code toString} 全部由 javac 生成，与上游字节一致。
 *
 * <p><b>实现了</b>：整份数据面（纯数据）。
 * <b>没实现</b>：无。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public record ExtendedServerListData(String type, boolean isCompatible, int numberOfMods, String extraReason,
        boolean truncated) {

    public ExtendedServerListData(String type, boolean isCompatible, int numberOfMods, String extraReason) {
        this(type, isCompatible, numberOfMods, extraReason, false);
    }
}
