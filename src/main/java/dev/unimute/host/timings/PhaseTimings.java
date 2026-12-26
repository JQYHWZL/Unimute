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

    /** 九段基线：扫描（读制品字节与条目）。 */
    public static final String STAGE_SCAN = "scan";

    /** 九段基线：描述符（判来源格式、读模组描述符）。 */
    public static final String STAGE_DESCRIPTOR = "descriptor";

    /** 九段基线：转换（UMIR 转换与嵌套展开）。 */
    public static final String STAGE_CONVERT = "convert";

    /** 九段基线：预检（宿主索引 + 依赖/注入点预检）。 */
    public static final String STAGE_PREFLIGHT = "preflight";

    /** 九段基线：补丁（AT / access 位 / 补成员 / 接口注入）。 */
    public static final String STAGE_PATCH = "patch";

    /** 九段基线：注入（五类注解字节码变换）。 */
    public static final String STAGE_INJECT = "inject";

    /** 九段基线：类加载（宿主字节装载 + 宿主类加载器定义）。 */
    public static final String STAGE_CLASSLOAD = "classload";

    /** 九段基线：注册事件（入口点、注册表、事件与钩子）。 */
    public static final String STAGE_REGISTER_EVENTS = "register-events";

    /** 九段基线：装配完成（终态判决与摘要输出）。 */
    public static final String STAGE_ASSEMBLE_COMPLETE = "assemble-complete";

    /** 九段的固定输出顺序；缺哪一段也照样印 0，读者不需要猜「是没有还是没量」。 */
    public static final List<String> STAGE_ORDER = List.of(
            STAGE_SCAN, STAGE_DESCRIPTOR, STAGE_CONVERT, STAGE_PREFLIGHT, STAGE_PATCH,
            STAGE_INJECT, STAGE_CLASSLOAD, STAGE_REGISTER_EVENTS, STAGE_ASSEMBLE_COMPLETE);

    private static final Map<String, Accumulator> STAGES = new ConcurrentHashMap<>();
    private static final Map<String, Open> STAGE_OPEN = new ConcurrentHashMap<>();

    private static final AtomicLong IO_FILES = new AtomicLong();
    private static final AtomicLong IO_BYTES = new AtomicLong();
    private static final AtomicLong CLASSES = new AtomicLong();

    private static final Map<String, Accumulator> ACCUMULATORS = new ConcurrentHashMap<>();

    /** 缓存取用的读数（按 kind 聚合）：命中几次、未命中几次、真的读了多少、省了多少。 */
    private static final Map<String, CacheCounter> CACHES = new ConcurrentHashMap<>();

    private static final Map<String, Open> OPEN = new ConcurrentHashMap<>();

    /** 还没有任何一段被测量过的时间：从「进程进入 main」到「第一次 begin」的那一段。 */
    private static final long CLASS_INIT_NANOS = System.nanoTime();

    /** 进入 main 的时刻；{@link #enterMain()} 没被调用时保持 0，回落到类初始化时刻。 */
    private static volatile long mainEntryNanos;

    /** 进程创建到进入 main 的毫秒数（{@code -1} = 这个 JVM 不提供，不许猜一个数）。 */
    private static volatile long startupMillis = -1;

    /**
     * 已被某一段覆盖到的时间高水位（{@link System#nanoTime()} 口径）。
     *
     * <p>它存在的唯一目的：让「没有归到任何阶段的时间」有一个桶。做法是**并集**而不是加法——
     * 段与段可以嵌套，各段之和会大于墙钟，所以不能用「墙钟 − Σ段」当剩余。
     * 只要当前还有一段开着（{@link #depth} > 0），墙钟就一直在被覆盖。
     */
    private static final java.util.concurrent.atomic.AtomicLong coveredUntilNanos =
            new java.util.concurrent.atomic.AtomicLong();

    /** 同时开着的段数：>0 时不产生缺口。 */
    private static final java.util.concurrent.atomic.AtomicInteger depth =
            new java.util.concurrent.atomic.AtomicInteger();

    /** 已记录的缺口：{@code 从哪、到哪、前面是哪一段、后面是哪一段}。 */
    private static final List<Gap> GAPS = java.util.Collections.synchronizedList(new ArrayList<>());

    /** 上一段结束的 phase（缺口行要说清「这一段之后」是什么）。 */
    private static volatile String lastClosedPhase = "(none)";

    private static volatile boolean enabled = resolveEnabled();

    private PhaseTimings() {}

    /** 本次进程是否在计时。关着时本类所有方法都是空操作（除了 {@link #enabled()} 本身）。 */
    public static boolean enabled() {
        return enabled;
    }

    /**
     * 进程入口的第一句：记下「进入 main 的时刻」，以及「进程创建到这个时刻」花了多久。
     *
     * <p><b>与开关无关，永远记</b>：{@value #FLAG} 是在解析参数时才打开的，而这里要量的是它之前的时间；
     * 若这里也跟着开关走，恰恰把要量的那一段抹掉了。
     *
     * <p>进程创建时刻取 {@link ProcessHandle#info()}；这个 JVM 不提供时记 {@code -1} 并在报告里写
     * {@code unknown}——「量不出来」与「花了 0 毫秒」是两件事。
     */
    public static void enterMain() {
        mainEntryNanos = System.nanoTime();
        coveredUntilNanos.compareAndSet(0L, mainEntryNanos);
        java.util.Optional<java.time.Instant> start = ProcessHandle.current().info().startInstant();
        if (start.isPresent()) {
            startupMillis = System.currentTimeMillis() - start.get().toEpochMilli();
        }
    }

    /** 会话起点：进入 main 的时刻；没走 {@link #enterMain()}（测试直接调 execute）时回落到类初始化时刻。 */
    private static long origin() {
        long entry = mainEntryNanos;
        return entry == 0L ? CLASS_INIT_NANOS : entry;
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
        long now = System.nanoTime();
        // 深度从 0 变 1 的地方就是「上一段结束之后、这一段开始之前」的那一格：它是缺口。
        if (depth.getAndIncrement() == 0) {
            recordGapUntil(now, phase);
        }
        OPEN.put(phase, new Open(now, IO_FILES.get(), IO_BYTES.get(), CLASSES.get()));
    }

    /** 结掉 {@code phase} 这一段。没开着就什么都不做（早退路径上不要求调用方成对）。 */
    public static void end(String phase) {
        if (!enabled) {
            return;
        }
        // 「这一段没开着」是合法状态（早退路径上不要求调用方成对调 begin/end），所以它走 Optional 的缺席，
        // 而不是一条 null 守卫分支：缺席只有一种写法，也就没有「返回默认值」这个动作。
        java.util.Optional.ofNullable(OPEN.remove(phase)).ifPresent(open -> {
            long now = System.nanoTime();
            Accumulator accumulator = ACCUMULATORS.computeIfAbsent(phase, ignored -> new Accumulator());
            accumulator.add(now - open.startNanos,
                    IO_FILES.get() - open.ioFiles, IO_BYTES.get() - open.ioBytes, CLASSES.get() - open.classes);
            // 覆盖到「现在」：这一段刚刚在这里结束。高水位只许前进。
            advanceCovered(now);
            lastClosedPhase = phase;
            depth.decrementAndGet();
        });
    }

    /**
     * 九段基线的一段开始：与 {@link #begin(String)} 分开存，因为九段是**互斥汇总口径**的对外读数，
     * 而细粒度阶段允许嵌套、允许重复开。
     */
    public static void beginStage(String stage) {
        if (!enabled) {
            return;
        }
        endStage(stage);
        STAGE_OPEN.put(stage, new Open(System.nanoTime(), IO_FILES.get(), IO_BYTES.get(), CLASSES.get()));
    }

    /** 九段基线的一段结束：同一段开多次则累加（例如逐件扫描 / 逐件转换 / 类加载的两段）。 */
    public static void endStage(String stage) {
        if (!enabled) {
            return;
        }
        java.util.Optional.ofNullable(STAGE_OPEN.remove(stage)).ifPresent(open -> {
            Accumulator accumulator = STAGES.computeIfAbsent(stage, ignored -> new Accumulator());
            accumulator.add(System.nanoTime() - open.startNanos,
                    IO_FILES.get() - open.ioFiles, IO_BYTES.get() - open.ioBytes, CLASSES.get() - open.classes);
        });
    }

    /** 把覆盖高水位推到 {@code nanos}（只前进，不回退）。 */
    private static void advanceCovered(long nanos) {
        long current = coveredUntilNanos.get();
        while (nanos > current && !coveredUntilNanos.compareAndSet(current, nanos)) {
            current = coveredUntilNanos.get();
        }
    }

    /**
     * 记一格缺口：从当前高水位到 {@code until}，前面是 {@link #lastClosedPhase}、后面是 {@code next}。
     *
     * <p>必须**在**这一段开始时记：那时才知道它后面接的是哪一段。开始之后高水位就推到 {@code until}。
     */
    private static void recordGapUntil(long until, String next) {
        long from = coveredUntilNanos.get();
        if (from == 0L) {
            from = origin();
        }
        if (until > from) {
            GAPS.add(new Gap(from, until, lastClosedPhase, next));
        }
        advanceCovered(until);
    }

    /** 记一次读取：{@code files} 个文件 / 条目，共 {@code bytes} 字节。 */
    public static void noteIo(long files, long bytes) {
        if (!enabled) {
            return;
        }
        IO_FILES.addAndGet(files);
        IO_BYTES.addAndGet(bytes);
    }

    /**
     * 记一次缓存取用：{@code kind} 是缓存名，{@code hit} 是这次命中了吗，{@code files}/{@code bytes}
     * 是这一次**真的读了多少盘**，{@code bytesSaved} 是命中省下的解压/解析字节。
     *
     * <p>为什么缓存读数要进这份报告：当一段的 {@code bytes=} 掉下来时，读的人必须能分清「这一段变快了」
     * 与「这一段改从缓存取字节了」。少了这一格，前者只是数字变小，而后者才是事实。
     *
     * <p>同步的是这一格而非全局：索引段与装配段会并发取同一份字节，多个线程同时命中同一个 kind 时，
     * 非原子的自增会丢更新——而读数偏小正好是「省了多少」最容易被读错的方向。次数少，锁的代价看不见。
     */
    public static synchronized void noteCache(String kind, boolean hit, long files, long bytes, long bytesSaved) {
        if (!enabled) {
            return;
        }
        CacheCounter counter = CACHES.computeIfAbsent(kind, unused -> new CacheCounter());
        if (hit) {
            counter.hits++;
        } else {
            counter.misses++;
        }
        counter.files += files;
        counter.bytes += bytes;
        counter.saved += bytesSaved;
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
        for (String stage : new ArrayList<>(STAGE_OPEN.keySet())) {
            endStage(stage);
        }
        for (String stage : STAGE_ORDER) {
            Accumulator value = STAGES.get(stage);
            out.println("timings stage=" + stage
                    + " ms=" + (value == null ? "0.0" : millis(value.nanos))
                    + " runs=" + (value == null ? 0 : value.runs));
        }
        long now = System.nanoTime();
        long origin = origin();
        // 收尾那一格：最后一段结束之后到现在（含本报告自己的打印）。它同样没有归到任何阶段。
        List<Gap> gaps = new ArrayList<>(GAPS);
        long tailFrom = coveredUntilNanos.get();
        if (tailFrom == 0L) {
            tailFrom = origin;
        }
        if (now > tailFrom) {
            gaps.add(new Gap(tailFrom, now, lastClosedPhase, "(report/exit)"));
        }
        gaps.sort(Comparator.comparingLong((Gap gap) -> -gap.nanos()));
        long unattributed = 0;
        for (Gap gap : gaps) {
            unattributed += gap.nanos();
            out.println("timings gap ms=" + millis(gap.nanos())
                    + " after=" + gap.after + " before=" + gap.before);
        }
        // `unattributed` 是**并集差**：墙钟 − 被任一段覆盖过的时间。段可以嵌套，所以它不等于
        // 「墙钟 − 各段之和」——后者在有嵌套时会算成负数（外层段已含内层段）。
        out.println("timings unattributed ms=" + millis(unattributed) + " gaps=" + gaps.size());
        // 覆盖**并集**的长度：它与 `unattributed` 相加恰好等于 `total`，这是「谁都没认领」自查的那道等式。
        // 各 `phase` 行的 ms 之和**不是**这个数：外层段包含内层段，几段相加会重复计算。
        out.println("timings covered ms=" + millis(Math.max(0L, now - origin - unattributed))
                + " note=union-of-phases；它与 unattributed 相加等于 total");
        // 缓存读数按 kind 排序打出来（TreeMap 保证同一份数据两次运行的输出可逐字节 diff）。
        for (Map.Entry<String, CacheCounter> entry : new java.util.TreeMap<>(CACHES).entrySet()) {
            CacheCounter counter = entry.getValue();
            out.println("timings cache kind=" + entry.getKey()
                    + " hits=" + counter.hits
                    + " misses=" + counter.misses
                    + " files-read=" + counter.files
                    + " bytes-read=" + counter.bytes
                    + " bytes-saved=" + counter.saved);
        }
        out.println("timings jvm.startup ms="
                + (startupMillis >= 0 ? millis(startupMillis * 1_000_000L) : "unknown")
                + " from=process-start to=main-entry");
        out.println("timings total ms=" + millis(now - origin)
                + " origin=" + (mainEntryNanos == 0L ? "class-init" : "main-entry")
                + " io=" + IO_FILES.get()
                + " bytes=" + IO_BYTES.get()
                + " classes=" + CLASSES.get());
    }

    /** 一格没有归到任何阶段的时间：{@code after} 之后、{@code before} 之前。 */
    /**
     * 一格「没有归到任何阶段」的时间：{@code fromNanos} 到 {@code untilNanos} 之间，前面接 {@code after}、后面接 {@code before}。
     *
     * <p>{@code nanos()} 由两端算出来，不单独存一份——两个数各自存着就能对不上，而对不上的时长在报表上看起来一样正常。
     */
    private record Gap(long fromNanos, long untilNanos, String after, String before) {
        long nanos() {
            return untilNanos - fromNanos;
        }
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

    /** 一个缓存的一次读数：{@code hits}/{@code misses} 是次数，其余是字节与文件数。 */
    private static final class CacheCounter {
        private long hits;
        private long misses;
        private long files;
        private long bytes;
        private long saved;
    }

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
