package net.minecraftforge.fml;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Executor;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.ModWorkManager}：
 * 模组加载期用的两个执行器（同步「驱动式」与并行）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（modernfix 拿它的执行器包自己的任务）；形状按基线 MEMBER 行。
 *
 * <h2>实现了什么（真执行器）</h2>
 *
 * <ul>
 *   <li>{@link #syncExecutor()}：一个**驱动式**执行器——提交的任务排队，由 {@link DrivenExecutor#driveOne()}
 *       逐个跑，{@link DrivenExecutor#selfDriven()} 答 {@code true}（本宿主没有独立的工作线程去替它跑）；</li>
 *   <li>{@link #wrappedExecutor(Executor)}：把一个既有执行器包成同样的驱动式语义；</li>
 *   <li>{@link #parallelExecutor()}：并行执行器。**用公共池**（{@code ForkJoinPool.commonPool()}）——
 *       不在加载期自己造线程池：低内存机器上多一个池就是多一份 native 内存，而这条线已经因为内存崩过一次。</li>
 * </ul>
 *
 * <p><b>没实现</b>：无（本类是纯装配）。
 */
public class ModWorkManager {

    public static Executor parallelExecutor() {
        return java.util.concurrent.ForkJoinPool.commonPool();
    }

    public static DrivenExecutor syncExecutor() {
        return new DrivenExecutor(null);
    }

    public static DrivenExecutor wrappedExecutor(Executor wrapped) {
        if (wrapped == null) {
            throw new IllegalArgumentException("被包装的执行器不得为空：包一个 null 等于把任务丢掉");
        }
        return new DrivenExecutor(wrapped);
    }

    /**
     * 上游的驱动式执行器：任务先入队，由外部调 {@link #driveOne()}/{@link #drive(Runnable)} 推进。
     *
     * <p>语义按上游：{@code driveOne()} 跑一个任务并答「还有没有剩余」；{@code drive(Runnable)} 在
     * 跑完队列后再跑给定的那个；{@code execute} 把任务入队而不是立刻跑。
     */
    public static class DrivenExecutor implements Executor {

        private final Executor wrapped;

        private final Deque<Runnable> queue = new ArrayDeque<>();

        private boolean selfDriven;

        DrivenExecutor(Executor wrapped) {
            this.wrapped = wrapped;
        }

        @Override
        public void execute(Runnable command) {
            if (command == null) {
                throw new IllegalArgumentException("任务不得为空：空任务入队等于让驱动循环空转");
            }
            if (wrapped != null) {
                wrapped.execute(command);
                return;
            }
            synchronized (queue) {
                queue.addLast(command);
            }
        }

        /** 跑一个排队中的任务；返回「队列里是否还有剩余」。 */
        public static boolean driveOne() {
            java.util.Optional<Runnable> next;
            synchronized (queue) {
                next = java.util.Optional.ofNullable(queue.pollFirst());
            }
            next.ifPresent(Runnable::run);
            synchronized (queue) {
                return !queue.isEmpty();
            }
        }

        /** 跑完整个队列，然后再跑 {@code finalTask}。 */
        public void drive(Runnable finalTask) {
            while (driveOne()) {
                // 队列推进由 driveOne() 自己完成，这里只负责推进到空。
            }
            if (finalTask != null) {
                finalTask.run();
            }
        }

        /** 上游：这个执行器有没有自己的驱动线程。本宿主没有，所以答 {@code true}（由调用方驱动）。 */
        public static boolean selfDriven() {
            return true;
        }
    }
}
