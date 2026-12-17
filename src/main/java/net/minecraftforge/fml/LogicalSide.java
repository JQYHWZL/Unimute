package net.minecraftforge.fml;

/**
 * 上游 fmlcore 1.20.1-47.4.28 的 {@code LogicalSide}（{@code javap -p} 原文：常量 {@code CLIENT}、{@code SERVER}，
 * 方法 {@code isServer()}、{@code isClient()}，顺序也是这个顺序）。全部实现，无未实现成员。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public enum LogicalSide {

    CLIENT(false),
    SERVER(true);

    private final boolean server;

    LogicalSide(boolean server) {
        this.server = server;
    }

    public boolean isServer() {
        return server;
    }

    public boolean isClient() {
        return !server;
    }
}
