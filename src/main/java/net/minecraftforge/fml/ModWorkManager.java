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
 * <h2>形态（2026-12-21 按上游 access 列对齐）</h2>
 *
 * <p>上游的三条取执行器的方法是静态的（{@code parallelExecutor}/{@code syncExecutor}/{@code wrappedExecutor}，
 * access=9），{@link DrivenExecutor} 是**抽象基类**：{@code driveOne()}/{@code selfDriven()} 上游 access=1025
 * （{@code PUBLIC|ABSTRACT}），由具体子类作答。本类照此：三条方法改成静态，{@code queue} 改成静态（上游的驱动队列
 * 也是进程一份——{@code syncExecutor()} 每次拿到的都是同一个驱动式执行器），{@code driveOne}/{@code selfDriven}
 * 改成抽象方法，由文件内的 {@code Driven} 提供实现。
 *
 * <p>多实例语义核查：{@code wrappedExecutor(e)} 每次包一个新的执行器，包出来的实例把任务直接交给 {@code e}、
 * 不碰共享队列（{@code driveOne()} 恒答「没有剩余」），所以两个包装器之间不会互相偷任务；
 * 共享队列只由 {@code syncExecutor()} 那一个实例使用——与上游「驱动队列唯一」的形制一致。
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

    /** 驱动队列：进程一份（上游同样只有一条驱动队列，见类注释「形态」）。 */
    private static final Deque<Runnable> queue = new ArrayDeque<>();

    /** 上游 {@code syncExecutor()} 每次答同一个驱动式执行器；队列在静态字段里，所以一份实例就够。 */
    private static final DrivenExecutor SYNC = new Driven(null);

    public static Executor parallelExecutor() {
        return java.util.concurrent.ForkJoinPool.commonPool();
    }

    public static DrivenExecutor syncExecutor() {
        return SYNC;
    }

    public static DrivenExecutor wrappedExecutor(Executor wrapped) {
        if (wrapped == null) {
            throw new IllegalArgumentException("被包装的执行器不得为空：包一个 null 等于把任务丢掉");
        }
        return new Driven(wrapped);
    }

    /**
     * 上游的驱动式执行器：任务先入队，由外部调 {@link #driveOne()}/{@link #drive(Runnable)} 推进。
     *
     * <p>语义按上游：{@code driveOne()} 跑一个任务并答「还有没有剩余」；{@code drive(Runnable)} 在
     * 跑完队列后再跑给定的那个；{@code execute} 把任务入队而不是立刻跑。
     *
     * <p>上游把它写成抽象基类（{@code driveOne()}/{@code selfDriven()} 是 abstract，由 {@code SyncExecutor} /
     * {@code WrappingExecutor} 两个子类各自作答）；本宿主只需要一个子类，见 {@code Driven}。
     */
    public abstract static class DrivenExecutor implements Executor {

        /** 上游的构造器不是公开的（子类都在同一个包里），这里同样包内可见。 */
        DrivenExecutor() {
        }

        /** 跑一个排队中的任务；返回「队列里是否还有剩余」。 */
        public abstract boolean driveOne();

        /** 上游：这个执行器有没有自己的驱动线程。 */
        public abstract boolean selfDriven();

        /** 跑完整个队列，然后再跑 {@code finalTask}。 */
        public void drive(Runnable finalTask) {
            while (driveOne()) {
                // 队列推进由 driveOne() 自己完成，这里只负责推进到空。
            }
            if (finalTask != null) {
                finalTask.run();
            }
        }

        @Override
        public abstract void execute(Runnable command);
    }

    /**
     * 本宿主的驱动式执行器：{@code wrapped == null} 时排队等外部驱动（就是上游的 {@code syncExecutor}），
     * 否则把任务直接交给被包装的执行器（上游的 {@code wrappedExecutor}）。
     */
    private static final class Driven extends DrivenExecutor {

        private final Executor wrapped;

        Driven(Executor wrapped) {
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

        @Override
        public boolean driveOne() {
            if (wrapped != null) {
                // 任务已经在被包装的执行器那边跑了，共享队列里没有属于这一份的东西。
                return false;
            }
            java.util.Optional<Runnable> next;
            synchronized (queue) {
                next = java.util.Optional.ofNullable(queue.pollFirst());
            }
            next.ifPresent(Runnable::run);
            synchronized (queue) {
                return !queue.isEmpty();
            }
        }

        /**
         * 上游：这个执行器有没有自己的驱动线程。本宿主没有，所以答 {@code true}（由调用方驱动）——
         * 包装式与排队式在这件事上一样：谁的队列谁推。
         */
        @Override
        public boolean selfDriven() {
            return true;
        }
    }
}
