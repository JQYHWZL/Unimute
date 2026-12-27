package net.minecraftforge.common;

/**
 * 上游那批声音动作常量（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.SoundActions}）。
 *
 * <p>create 侧只引用了两个（{@code BUCKET_EMPTY}、{@code BUCKET_FILL}），但公开面按上游保留：
 * 常量在这里一次性声明完，缺了它们的模组不会因为我们「语料里没见人用」而拿到
 * {@code NoSuchFieldError}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class SoundActions {

    /** 桶倒空。 */
    public static final SoundAction BUCKET_EMPTY = new SoundAction("bucket_empty");

    /** 桶装满。 */
    public static final SoundAction BUCKET_FILL = new SoundAction("bucket_fill");

    /** 岩浆桶倒空。 */
    public static final SoundAction BUCKET_EMPTY_LAVA = new SoundAction("bucket_empty_lava");

    /** 岩浆桶装满。 */
    public static final SoundAction BUCKET_FILL_LAVA = new SoundAction("bucket_fill_lava");

    /** 流体蒸发（上游 {@code SoundAction.get("fluid_vaporize")}）。 */
    public static final SoundAction FLUID_VAPORIZE = new SoundAction("fluid_vaporize");

    private SoundActions() {}
}
