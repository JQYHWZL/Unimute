package dev.unimute.host.timings;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 分阶段计时：把一次启动切成若干段，逐段记「墙钟毫秒 + 读了几个文件 / 多少字节 / 多少个类」。
 *
 * <h2>为什么要有它</h2>
 *
 * <p>「加载慢」是一句没有信息量的抱怨：慢在索引、慢在转换、慢在注入还是慢在注册，四种原因四种修法。
 * 这个类只做一件事——把每一段的耗时与它消耗的 IO 量分别记下来，让「哪一段值得改」变成读数而不是猜测。
 *
 * <h2>门控</h2>
 *
 * <p><b>默认完全不启用</b>：{@code --timings} 命令行开关、环境变量 {@value #ENV}（值为 {@code 1}）、
 * 或系统属性 {@value #PROPERTY} 三者任一即可打开。关着的时候 {@link #begin(String)} 立刻返回、
 * 一行输出都不产生——既有判决输出逐字节不变，这是它能进产品路径的前提。
 *
 * <h2>口径</h2>
 *
 * <ul>
 *   <li><b>时间</b>是 {@link System#nanoTime()} 的墙钟差，含等待 IO 的时间：玩家等的是墙钟，不是 CPU 时间。</li>
 *   <li><b>段可以互相嵌套</b>（外段的时间自然包含内段），所以各段之和可以大于总耗时。总数 {@code total}
 *       单独记，不拿各段相加冒充。</li>
 *   <li><b>IO 计数是累计量的差分</b>：{@link #noteIo(long, long)} 与 {@link #noteClasses(long)} 累加到全局计数，
 *       每段结束时取差分。因此嵌套段里的读取会被父子两段各记一次——这是有意的（父段的量就是包含子段的量），
 *       但读者拿它做加法时要知道这一点。</li>
 *   <li><b>同一段开多次</b>（例如逐件转换）：毫秒与计数累加，{@code runs} 记打开了几次。中位数与单件耗时都从它读。</li>
 * </ul>
 */
public final class PhaseTimings {

    /** 命令行开关。 */
    public static final String FLAG = "--timings";

    /** 环境变量名；值为 {@code 1} 时启用。 */
    public static final String ENV = "UNIMUTE_TIMINGS";

    /** 系统属性名；值为 {@code 1} 时启用。 */
    public static final String PROPERTY = "unimute.timings";

    private static final AtomicLong IO_FILES = new AtomicLong();
    private static final AtomicLong IO_BYTES = new AtomicLong();
    private static final AtomicLong CLASSES = new AtomicLong();

    private static final Map<String, Accumulator> ACCUMULATORS = new ConcurrentHashMap<>();
    private static final Map<String, Open> OPEN = new ConcurrentHashMap<>();

    private static final long START_NANOS = System.nanoTime();

    private static volatile boolean enabled = resolveEnabled();

    private PhaseTimings() {}

    /** 本次进程是否在计时。关着时本类所有方法都是空操作（除了 {@link #enabled()} 本身）。 */
    public static boolean enabled() {
        return enabled;
    }

    /**
     * 打开计时，并从此刻起记 {@code phase} 这一段。已开着同一段时重新开始（把之前那段先结掉），
     * 所以「漏了一次 end」不会让下一次 begin 静默吞掉整段。
     */
    public static void begin(String phase) {
        if (!enabled) {
            return;
        }
        end(phase);
        OPEN.put(phase, new Open(System.nanoTime(), IO_FILES.get(), IO_BYTES.get(), CLASSES.get()));
    }

    /** 结掉 {@code phase} 这一段。没开着就什么都不做（早退路径上不要求调用方成对）。 */
    public static void end(String phase) {
        if (!enabled) {
            return;
        }
        // 「这一段没开着」是合法状态（早退路径上不要求调用方成对调 begin/end），所以它走 Optional 的缺席，
        // 而不是一条 null 守卫分支：缺席只有一种写法，也就没有「返回默认值」这个动作。
        java.util.Optional.ofNullable(OPEN.remove(phase)).ifPresent(open -> {
            Accumulator accumulator = ACCUMULATORS.computeIfAbsent(phase, ignored -> new Accumulator());
            accumulator.add(System.nanoTime() - open.startNanos,
                    IO_FILES.get() - open.ioFiles, IO_BYTES.get() - open.ioBytes, CLASSES.get() - open.classes);
        });
    }

    /** 记一次读取：{@code files} 个文件 / 条目，共 {@code bytes} 字节。 */
    public static void noteIo(long files, long bytes) {
        if (!enabled) {
            return;
        }
        IO_FILES.addAndGet(files);
        IO_BYTES.addAndGet(bytes);
    }

    /** 记读进来（或解出来）的类个数。 */
    public static void noteClasses(long count) {
        if (!enabled) {
            return;
        }
        CLASSES.addAndGet(count);
    }

    /**
     * 把还没结掉的段落结掉，然后打印一行一段。
     *
     * <p>早退路径（参数错、拒绝）不会走到原本的 {@code end}，所以这里把它们当作「到此为止」结掉——
     * 不结的话那段时间会凭空消失，读者会以为那一段没花时间。
     */
    public static void report(PrintStream out) {
        if (!enabled) {
            return;
        }
        for (String phase : new ArrayList<>(OPEN.keySet())) {
            end(phase);
        }
        List<String> lines = new ArrayList<>();
        List<Map.Entry<String, Accumulator>> entries = new ArrayList<>(ACCUMULATORS.entrySet());
        entries.sort(Comparator.comparingDouble(entry -> -entry.getValue().nanos));
        for (Map.Entry<String, Accumulator> entry : entries) {
            Accumulator value = entry.getValue();
            lines.add("timings phase=" + entry.getKey()
                    + " ms=" + millis(value.nanos)
                    + " runs=" + value.runs
                    + " io=" + value.ioFiles
                    + " bytes=" + value.ioBytes
                    + " classes=" + value.classes
                    + (value.runs > 1 ? " ms-per-run=" + millis(value.nanos / value.runs) : ""));
        }
        for (String line : lines) {
            out.println(line);
        }
        out.println("timings total ms=" + millis(System.nanoTime() - START_NANOS)
                + " io=" + IO_FILES.get()
                + " bytes=" + IO_BYTES.get()
                + " classes=" + CLASSES.get());
    }

    private static String millis(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1_000_000.0);
    }

    private static boolean resolveEnabled() {
        if ("1".equals(System.getProperty(PROPERTY, "").trim())) {
            return true;
        }
        String environment = System.getenv(ENV);
        return environment != null && "1".equals(environment.trim());
    }

    /** 命令行开关走到这里：与两个环境入口同一个开关（三者任一打开即可，没有「谁覆盖谁」）。 */
    public static void enable() {
        enabled = true;
    }

    private record Open(long startNanos, long ioFiles, long ioBytes, long classes) {}

    private static final class Accumulator {
        private long nanos;
        private long ioFiles;
        private long ioBytes;
        private long classes;
        private int runs;

        void add(long nanosDelta, long ioFilesDelta, long ioBytesDelta, long classesDelta) {
            nanos += nanosDelta;
            ioFiles += ioFilesDelta;
            ioBytes += ioBytesDelta;
            classes += classesDelta;
            runs++;
        }
    }
}
