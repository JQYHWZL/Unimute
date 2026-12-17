package net.minecraftforge.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 分帧世界任务调度（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.WorldWorkerManager}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…WorldWorkerManager'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li><b>全部实现</b>，没有抛异常的成员。</li>
 *   <li>静态初值照字节码：{@code workers = new ArrayList<>()}、{@code startTime = -1L}、{@code index = 0}。</li>
 *   <li>{@link #tick} 的时间预算照字节码还原：{@code start} 为真时只记 {@code startTime} 并返回；
 *       否则 {@code index = 0}，取下一个 worker，预算
 *       {@code budget = 50 - (now - startTime)}，下限 {@code 10}，再折成截止时刻 {@code budget += now}，
 *       然后「在截止前且还有 worker」就 {@code doWork()}，返回 {@code false} 的 worker 被移出并继续取下一个。
 *       这三个常量（50 / 10）都是字节码里的字面量。</li>
 *   <li>三条集合修改入口（{@code addWorker}/{@code remove}/{@code clear}）在上游就是 {@code synchronized}
 *       的（字节码的 {@code ACC_SYNCHRONIZED}），这里保留——模组会在主线程注册 worker，
 *       但 {@link #tick} 期间别的线程可能清空它。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class WorldWorkerManager {

    private static List<IWorker> workers = new ArrayList<>();

    private static long startTime = -1L;

    private static int index = 0;

    public static void tick(boolean start) {
        if (start) {
            startTime = System.currentTimeMillis();
            return;
        }
        index = 0;
        IWorker worker = getNext();
        // 没有可用 worker 时什么都不做——写成嵌套块而不是早退，空分支就不存在了（SC003）。
        if (worker != null) {
            long budget = 50L - (System.currentTimeMillis() - startTime);
            if (budget < 10L) {
                budget = 10L;
            }
            budget += System.currentTimeMillis();
            while (worker != null && System.currentTimeMillis() < budget) {
                if (!worker.doWork()) {
                    remove(worker);
                }
                worker = getNext();
            }
        }
    }

    public static synchronized void addWorker(IWorker worker) {
        workers.add(worker);
    }

    private static synchronized IWorker getNext() {
        if (workers.isEmpty()) {
            return null;
        }
        IWorker next = null;
        while (next == null && !workers.isEmpty()) {
            if (index >= workers.size()) {
                index = 0;
                return null;
            }
            next = workers.get(index);
            index++;
            if (!next.hasWork()) {
                next = null;
            }
        }
        return next;
    }

    private static synchronized void remove(IWorker worker) {
        workers.remove(worker);
        if (index > 0) {
            index--;
        }
    }

    public static synchronized void clear() {
        workers.clear();
        index = 0;
    }

    public interface IWorker {

        boolean hasWork();

        boolean doWork();
    }
}
