package net.minecraftforge.server.timings;

import java.lang.ref.WeakReference;

/**
 * 一条计时统计（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.timings.ForgeTimings}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，{@code javap -p -c '…ForgeTimings'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：{@code object} 是**弱引用**（统计不该拦住被统计的对象被回收）；
 * {@link #getAverageTimings()} 把上游给的 {@code rawTimingData} 逐格求和再除以**数组长度**——
 * 注意上位是「含未填满的 0 也一起平均」，不是「只平均已填的格」（字节码里就是
 * {@code arraylength} 做分母），照抄不改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）。
 */
public class ForgeTimings<T> {

    private final WeakReference<T> object;

    private final int[] rawTimingData;

    public ForgeTimings(T object, int[] rawTimingData) {
        this.object = new WeakReference<>(object);
        this.rawTimingData = rawTimingData;
    }

    public WeakReference<T> getObject() {
        return object;
    }

    public double getAverageTimings() {
        double sum = 0.0D;
        for (int timing : rawTimingData) {
            sum += timing;
        }
        return sum / rawTimingData.length;
    }
}
