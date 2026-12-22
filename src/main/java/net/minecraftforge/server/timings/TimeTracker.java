package net.minecraftforge.server.timings;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 按对象累计一段时间的耗时（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.timings.TimeTracker}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，{@code javap -p -c '…TimeTracker'} 逐条对照
 * （dump 存 {@code ~/.capy/work/forge-shims/tt.txt}）。{@code /forge track} 的四个子命令都挂在它上面。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@code timings} 是 {@code MapMaker().weakKeys()} 建的并发弱键表：被统计的对象被回收，
 *       它的统计也随之消失（统计不该延长对象寿命）。</li>
 *   <li>每个对象一份 {@code int[101]}：下标 {@code 0..98} 是耗时（纳秒，取值时只取这一段），
 *       下标 {@code 100} 是**环形写指针**——每记一次就 {@code (p+1) % 100}。第 100 格本身不参与统计。</li>
 *   <li>时间窗照字节码：{@link #trackStart(Object)} 第一次把 {@code trackTime} 置为当前时刻；
 *       之后若 {@code trackTime + 时长} 已经早于当前时刻，就**关掉** {@code enabled} 并把
 *       {@code trackTime} 归零（下一次重新开窗）。照抄分支方向，不改判据。</li>
 *   <li>{@link #trackEnd(Object)} 只有在「当前正在跟踪的正是这个对象」时才记账；否则清掉
 *       {@code currentlyTracking} 并返回（字节码里那条 {@code if_acmpeq} 的反向分支）。</li>
 *   <li>{@code BLOCK_ENTITY_UPDATE} / {@code ENTITY_UPDATE} 两个静态单例在 {@code static {}} 里建立，
 *       顺序与字节码一致。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）。
 */
public class TimeTracker<T> {

    public static final TimeTracker<net.minecraft.class_2586> BLOCK_ENTITY_UPDATE = new TimeTracker<>();

    public static final TimeTracker<net.minecraft.class_1297> ENTITY_UPDATE = new TimeTracker<>();

    private boolean enabled;

    private int trackingDuration;

    private final Map<T, int[]> timings = new MapMaker().weakKeys().makeMap();

    private WeakReference<T> currentlyTracking;

    private long trackTime;

    private long timing;

    public TimeTracker() {
    }

    public ImmutableList<ForgeTimings<T>> getTimingData() {
        ImmutableList.Builder<ForgeTimings<T>> builder = ImmutableList.builder();
        for (Map.Entry<T, int[]> entry : timings.entrySet()) {
            builder.add(new ForgeTimings<>(entry.getKey(), Arrays.copyOfRange(entry.getValue(), 0, 99)));
        }
        return builder.build();
    }

    public void reset() {
        enabled = false;
        trackTime = 0L;
        timings.clear();
    }

    public void trackEnd(T object) {
        if (!enabled) {
            return;
        }
        trackEnd(object, System.nanoTime());
    }

    public void enable(int duration) {
        trackingDuration = duration;
        enabled = true;
    }

    public void trackStart(T object) {
        if (!enabled) {
            return;
        }
        trackStart(object, System.nanoTime());
    }

    private void trackEnd(T object, long time) {
        // 上游字节码是 `ifnull 18`：**currentlyTracking 为 null（从没 trackStart 过）也走清空并返回**。
        // 写成 `currentlyTracking != null && get() != object` 会把「没 start 过就 end」放进记账分支，
        // 于是记下一笔 `now - timing`（timing 还是 0 或是上一个对象的时刻）——不崩，只悄悄记错账。
        if (currentlyTracking == null || currentlyTracking.get() != object) {
            currentlyTracking = null;
            return;
        }
        int[] raw = timings.computeIfAbsent(object, key -> new int[101]);
        int index = raw[100] = (raw[100] + 1) % 100;
        raw[index] = (int) (time - timing);
    }

    private void trackStart(T object, long time) {
        if (trackTime == 0L) {
            trackTime = time;
        } else if (trackTime + TimeUnit.NANOSECONDS.convert(trackingDuration, TimeUnit.SECONDS) < time) {
            enabled = false;
            trackTime = 0L;
        }
        currentlyTracking = new WeakReference<>(object);
        timing = time;
    }
}
