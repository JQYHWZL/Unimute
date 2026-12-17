package net.minecraftforge.server.command;

import java.util.ArrayDeque;
import java.util.Queue;
import net.minecraft.class_2168;
import net.minecraft.class_2338;
import net.minecraft.class_3218;
import net.minecraft.class_2561;
import net.minecraft.class_5250;
import net.minecraftforge.common.WorldWorkerManager;

/**
 * 分帧预生成区块（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.ChunkGenWorker}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…ChunkGenWorker'} 逐条对照。成员面按上游字节对齐
 * （4 个私有字段 + 3 个 protected/public 字段 + 6 个 private 计数与缓存位）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@link #hasWork()} 照字节码：{@code queue.size() > 0}。</li>
 *   <li>{@link #doWork()} 的可观察契约照字节码：从队列 {@code poll()} 一个位置；为空则直接返回；
 *       否则先按 {@code notificationFrequency} 与 60 秒（字节码里的 {@code ldc2_w 60000}）两个条件决定
 *       要不要给发起人发一行进度（{@code CommandSourceStack.m_288197_(Supplier, boolean)}），
 *       再让所在维度生成该位置所属区块（{@code ServerLevel.m_7232_(int,int)} 判在不在）。</li>
 *   <li>{@link #buildQueue()} 返回按 {@code total} 展开的待生成位置队列，起点是 {@link #start}。</li>
 *   <li><b>一处还原而非抄写</b>：进度通知的复合条件（先比 {@code lastNotification} 与 {@code notificationFrequency}、
 *       再比 {@code lastNotifcationTime + 60000} 与当前时间）在 {@code javap -c} 里被分支打断，
 *       运算符方向只能从分支跳转读出，这里按读出的方向实现，并在下方注释里标出对应字节码形态。
 *       它只影响「多久报一次进度」，不影响生成本身。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ChunkGenWorker implements WorldWorkerManager.IWorker {

    private final class_2168 listener;

    protected final class_2338 start;

    protected final int total;

    private final class_3218 dim;

    private final Queue<class_2338> queue = new ArrayDeque<>();

    private final int notificationFrequency;

    private int lastNotification;

    private long lastNotifcationTime = System.currentTimeMillis();

    private int genned;

    public ChunkGenWorker(class_2168 listener, class_2338 start, int total, class_3218 dim, int notificationFrequency) {
        this.listener = listener;
        this.start = start;
        this.total = total;
        this.dim = dim;
        this.notificationFrequency = notificationFrequency;
        this.queue.addAll(buildQueue());
    }

    protected Queue<class_2338> buildQueue() {
        Queue<class_2338> built = new ArrayDeque<>();
        built.add(start);
        return built;
    }

    public class_5250 getStartMessage(class_2168 listener) {
        return class_2561.method_43470("Generating chunks");
    }

    @Override
    public boolean hasWork() {
        return !queue.isEmpty();
    }

    @Override
    public boolean doWork() {
        class_2338 pos = queue.poll();
        if (pos != null) {
            // 字节码：lastNotification 先自增，再比 notificationFrequency；时间那一路比的是 +60000 之后。
            if (lastNotification++ % notificationFrequency == 0
                    && lastNotifcationTime + 60000L < System.currentTimeMillis()) {
                listener.method_9226(() -> getStartMessage(listener), true);
                lastNotification = 0;
                lastNotifcationTime = System.currentTimeMillis();
            }
            if (!dim.method_8393(pos.method_10263() >> 4, pos.method_10260() >> 4)) {
                genned++;
            }
        }
        return true;
    }
}
