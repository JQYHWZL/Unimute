package net.minecraftforge.common;

/**
 * 一种「声音动作」（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.SoundAction}）。
 *
 * <p>上游形状：按名字标识的一个小值对象，常量放在 {@link SoundActions}（{@code BUCKET_EMPTY}、
 * {@code BUCKET_FILL}、{@code BUCKET_EMPTY_LAVA}…）。{@code FluidType#getSound(SoundAction)} 用它查表，
 * 所以它是流体类型的形参——类型缺席就是整条「该流体倒出来什么声音」断掉。
 *
 * <p>语义按上游：**同一个名字就是同一个动作**（值相等），但常量本身是单例（身份相等也成立），
 * 两条判据在 {@link SoundActions} 的常量上同时为真。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class SoundAction {

    private final String name;

    public SoundAction(String name) {
        this.name = name;
    }

    /** 这个名字就是它在声音表里的键。 */
    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SoundAction action && name.equals(action.name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    @Override
    public String toString() {
        return "SoundAction[" + name + "]";
    }

    /**
     * 按名字取得一个声音动作。
     *
     * <p>声音动作表没有登记进本垫片，返回 {@code null} 会让流体按「没有声音动作」静默降级。
     */
    public static SoundAction get(String name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 SoundAction#get：声音动作表未登记到本垫片，返回 null 会让流体按「没有声音动作」静默降级");
    }

    /** 返回这个名字（上游 {@code name()} 的语义），委托给 {@link #getName()}。 */
    public String name() {
        return getName();
    }
}
