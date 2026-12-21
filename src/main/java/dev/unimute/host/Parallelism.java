package dev.unimute.host;

import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

/**
 * 并行度：按这台机器**当下**的核与可用内存算出能同时跑几个任务，而不是写死一个数。
 *
 * <h2>怎么算</h2>
 *
 * <pre>并行度 = min(核数, 可用内存 / 单任务峰值内存)，下限 1</pre>
 *
 * <ul>
 *   <li><b>核数</b>取 {@link Runtime#availableProcessors()}（容器里它就是被限到的核数）。</li>
 *   <li><b>可用内存</b>取操作系统的剩余物理内存（不是 JVM 堆上限）：并行的风险是整机被压死，
 *       而不是 JVM 自己 OutOfMemoryError。</li>
 *   <li><b>单任务峰值</b>是保守估计（见 {@link #PER_TASK_PEAK_MIB}），不是精密测量——宁可少开几路。</li>
 * </ul>
 *
 * <h2>水位守卫</h2>
 *
 * <p>开跑前先看一次可用内存；低于 {@link #RESERVE_MIB} 的水位就**不并行、改串行**执行这一批。
 * 这是「降到不崩」而不是「崩了再降」：等真的 OOM 时，进程已经晚了——项目里出现过两次
 * native OOM 把整台机器上所有构建一起打断。
 *
 * <h2>结果与并行度无关</h2>
 *
 * <p>{@link #mapOrdered} 保证输出顺序与输入顺序逐位对应，且每个任务的结果只依赖它自己的输入。
 * 调用方拿到的列表在 {@code parallelism=1} 与自动值下是同一份东西——这是「并行不改变判决」的实现保证，
 * 不是靠使用它的人自觉。
 *
 * <h2>开关</h2>
 *
 * <p>{@value #ENV} 显式指定并行度（{@code 1} 即完全串行）；环境变量 {@value #NO_PARALLEL_ENV}
 * 或系统属性 {@value #NO_PARALLEL_PROPERTY} 置 1 时一律按 1 跑（出问题时的回退开关）。
 */
public final class Parallelism {

    /** 覆盖并行度的环境变量。 */
    public static final String ENV = "UNIMUTE_PARALLELISM";

    /** 关掉并行（等价于并行度 1）的环境变量。 */
    public static final String NO_PARALLEL_ENV = "UNIMUTE_NO_PARALLEL";

    /** 关掉并行的系统属性（与 {@link #NO_PARALLEL_ENV} 同一个开关）。 */
    public static final String NO_PARALLEL_PROPERTY = "unimute.noParallel";

    /**
     * 单个并行任务的峰值内存估计（MiB）。
     *
     * <p>口径：一次「读一个 jar 并解析出类事实」的任务，峰值是这一个 jar 解压后的类字节加事实表。
     * 真实语料里最大的制品（create-fabric、fabric-api）解压后约 90–140 MB，事实表约三倍于此，
     * 取 512 MiB 是**上限侧**的估计：它让并行度偏保守，而不是乐观。
     */
    static final long PER_TASK_PEAK_MIB = 512;

    /** 低于这个可用内存水位就不再并行（MiB）。留出一份 JVM 堆给游戏与玩家其它程序。 */
    static final long RESERVE_MIB = 1536;

    private static final int CORES = Runtime.getRuntime().availableProcessors();

    /** 并行线程的编号：线程名里带它，出问题时的线程转储能一眼看出是谁起的。 */
    private static final AtomicInteger PARALLEL_THREADS = new AtomicInteger();

    private Parallelism() {}

    /** 这台机器现在的并行度（1 起）。 */
    public static int limit() {
        Integer override = override();
        if (override != null) {
            return override;
        }
        long availableMib = availableMib();
        if (availableMib < RESERVE_MIB) {
            return 1;
        }
        long byMemory = availableMib / PER_TASK_PEAK_MIB;
        long byCores = CORES;
        long chosen = Math.min(byCores, byMemory);
        return (int) Math.max(1, Math.min(chosen, 16));
    }

    /**
     * 并行度与它的理由，打一行日志。
     *
     * <p>为什么必须打：并行度是「这一次跑得快不快」的唯一可变因素，出了问题第一个要问的就是它。
     * 没有这一行，同一个 sha 的两次读数不一致时谁都说不清差别从哪来。
     */
    public static String announce() {
        Integer override = override();
        if (override != null) {
            return "parallelism=" + override + " reason=override(" + (override == 1 ? "serial" : ENV) + ")"
                    + " cores=" + CORES + " avail=" + gib(availableMib()) + " per-task≈" + PER_TASK_PEAK_MIB + "MiB";
        }
        long availableMib = availableMib();
        return "parallelism=" + limit()
                + " reason=min(cores=" + CORES + ", avail=" + gib(availableMib) + "/per-task≈" + PER_TASK_PEAK_MIB + "MiB)"
                + (availableMib < RESERVE_MIB ? " note=available-below-reserve-" + RESERVE_MIB + "MiB-serialized" : "");
    }

    /** 把这一行印出去（装配点调用一次即可）。 */
    public static void print(PrintStream out) {
        out.println("parallel " + announce());
    }

    /**
     * 按输入顺序产出结果：{@code task(i)} 在 {@code [0, items)} 上并行求值，结果列表的第 i 个元素恒等于
     * 串行执行 {@code task(i)} 的结果。
     *
     * <p>取不到可用内存、或水位不足、或并行度为 1 时**就在当前线程串行跑完**——
     * 这条路上没有线程池，也就没有「线程池建不出来」这一档要处理。
     *
     * @param items 任务数
     * @param task  第 i 个任务；它只许读自己的输入、不许改任何共享状态
     */
    public static <T> List<T> mapOrdered(int items, IntFunction<T> task) {
        int parallelism = limit();
        if (items <= 1 || parallelism <= 1) {
            List<T> serial = new ArrayList<>(items);
            for (int index = 0; index < items; index++) {
                serial.add(task.apply(index));
            }
            return serial;
        }
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(parallelism, items), runnable -> {
            Thread thread = new Thread(runnable, "unimute-parallel-" + PARALLEL_THREADS.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        try {
            List<Future<T>> futures = new ArrayList<>(items);
            for (int index = 0; index < items; index++) {
                int slot = index;
                futures.add(pool.submit(() -> task.apply(slot)));
            }
            List<T> ordered = new ArrayList<>(items);
            for (Future<T> future : futures) {
                ordered.add(await(future));
            }
            return ordered;
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * 有界窗口的按序消费：同时最多 {@code parallelism} 个任务在飞，结果**按输入顺序**交给 {@code sink}。
     *
     * <p>与 {@link #mapOrdered} 的差别只有内存：{@code mapOrdered} 会把全部结果留在内存里，
     * 这条只留「在飞的那几个」。索引建库那种「每个任务都有几十 MB 事实表」的场合必须用它——
     * 否则并行度换来的速度会被同时驻留的全部结果吃回去（16 GB 机器上那是直接 OOM）。
     *
     * <p>失败在**第一个**失败任务被消费到时抛出，与串行跑到那一个时抛的是同一个异常：
     * 后面的任务可能已经算完，但结论只取到失败点为止，与串行逐位一致。
     */
    public static <T> void forEachOrdered(int items, IntFunction<T> task, java.util.function.Consumer<T> sink) {
        if (items <= 0) {
            return;
        }
        int parallelism = limit();
        if (items == 1 || parallelism <= 1) {
            for (int index = 0; index < items; index++) {
                sink.accept(task.apply(index));
            }
            return;
        }
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(parallelism, items), runnable -> {
            Thread thread = new Thread(runnable, "unimute-parallel-" + PARALLEL_THREADS.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        java.util.ArrayDeque<Future<T>> window = new java.util.ArrayDeque<>();
        try {
            int next = 0;
            while (next < items || !window.isEmpty()) {
                while (next < items && window.size() < parallelism) {
                    int slot = next++;
                    window.addLast(pool.submit(() -> task.apply(slot)));
                }
                sink.accept(await(window.removeFirst()));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** 等一个任务的结果，把三种结局折成「抛出」或「返回值」——与 {@link #mapOrdered} 同一套折算。 */
    private static <T> T await(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("并行任务被中断：这一批结果不完整，不许当成跑完", interrupted);
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("并行任务失败：" + cause, cause);
        }
    }

    /**
     * 读覆盖开关：没写返回 {@code null}（按机器自动算）；写了 {@value #ENV} 就按它；
     * 关并行那两个开关（属性取 1 / 环境取 1）一律按 1——回退档必须永远可读，且读不懂的值按 1 处理。
     */
    private static Integer override() {
        java.util.Optional<Integer> forced = forcedSerial();
        if (forced.isPresent()) {
            return forced.get();
        }
        // 「没有写覆盖」是一个合法状态（按机器自动算），所以它走 Optional 的缺席，而不是一条 null 守卫分支：
        // 字符串为空与键不存在是同一件事（配置缺席），让它们只有一种写法。
        return java.util.Optional.ofNullable(System.getenv(ENV))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(Parallelism::widthOf)
                .orElse(null);
    }

    /**
     * 回退档：属性 {@value #NO_PARALLEL_PROPERTY} 或环境 {@value #NO_PARALLEL_ENV} 取 {@code 1} 时并行度强制为 1。
     *
     * <p>两者都没有是**配置缺席**（{@link java.util.Optional#empty()}），不是错误——回退档必须永远可读。
     */
    private static java.util.Optional<Integer> forcedSerial() {
        if ("1".equals(System.getProperty(NO_PARALLEL_PROPERTY, "").trim())) {
            return java.util.Optional.of(1);
        }
        return java.util.Optional.ofNullable(System.getenv(NO_PARALLEL_ENV))
                .map(String::trim)
                .filter("1"::equals)
                .map(ignored -> 1);
    }

    /** 一个人写出来的宽度：读不懂的一律按 1（回退档永远可读），上限 16。 */
    private static int widthOf(String trimmed) {
        if (!trimmed.matches("\\d{1,3}")) {
            return 1;
        }
        int parsed = Integer.parseInt(trimmed);
        return parsed < 1 ? 1 : Math.min(parsed, 16);
    }

    /**
     * 剩余物理内存（MiB）；拿不到时返回 -1，调用方据此退回串行。
     *
     * <p>不用 try/catch 兜：{@code com.sun.management} 是 JDK 自带的扩展接口，非 HotSpot 实现上
     * 它不是这个类型——那种情况由 {@code instanceof} 明确落到「读不到」这一档，而不是靠吞异常。
     */
    static long availableMib() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (!(bean instanceof com.sun.management.OperatingSystemMXBean extended)) {
            return -1;
        }
        long free = extended.getFreeMemorySize();
        return free > 0 ? free / (1024L * 1024L) : -1;
    }

    private static String gib(long mib) {
        if (mib < 0) {
            return "unknown";
        }
        return String.format(Locale.ROOT, "%.1fG", mib / 1024.0);
    }
}
