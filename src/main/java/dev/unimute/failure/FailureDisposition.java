package dev.unimute.failure;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 一枚码的**处置**：它属于哪一层（判决行 {@code subject=}、崩溃行 {@code source=} 用同一份答案），
 * 以及它在进程出口上算哪一档。
 *
 * <h2>为什么要有这张表</h2>
 *
 * <p>同一枚码「算不算崩溃」在本仓曾经有<b>三个</b>答复：{@link HostCodes} 的处置栏写「exit 3」、
 * {@code UnimuteEntry.FATAL_CODES} 是一张另抄的 8 枚集合、而实际出口由「抛点是
 * {@code main} 之前还是之后」决定。三者漂移的具体代价：{@code INTERFACE_INJECTION_ABSENT} 出现在装配期
 * （没进运行期），码表却写着 exit 3，实际给 exit 1——外部脚本按「三项同看」把它记成「模组被拒」，
 * 而它是我们的装配失败。反过来 {@code ENTRYPOINT_PENDING_MISMATCH} 发生在 {@code main.run()} **返回之后**，
 * 该记崩溃，曾经却被记成「模组被拒」。
 *
 * <p>所以口径写在这里一次，其余各处都读它：
 *
 * <ul>
 *   <li><b>装配期失败 = 没进运行期 = {@link Exit#REFUSED}</b>（exit 1）。抛点在 {@code main} 之前，
 *       玩家还没进游戏，按「带码拒绝」处置；</li>
 *   <li><b>已进运行期之后发现的加载器缺陷 = {@link Exit#CRASHED}</b>（exit 3 + 首帧）；</li>
 *   <li><b>运行期自报的诊断/异常 = {@link Exit#IN_PROCESS}</b>：这枚码不决定进程出口。
 *       它的失败若逃出加载器，进程以 {@code INTERNAL_DEFECT} 那一档结束（那才是崩溃行上的码），
 *       本码只说明「哪一步坏了」。把它写成 exit 3 会让读日志的人以为崩溃行上会出现它——从来不会。</li>
 * </ul>
 *
 * <p>未登记的码返回 {@link #defaultEntry()}（{@code host-loader} / {@link Exit#IN_PROCESS}），**不抛**：
 * 码表里绝大多数运行期观测码都属于这一档，逐个登记只会让表变成第二份码表的拷贝。真正重要的那一批
 * （会在判决行或崩溃行上被读到的）必须逐条登记，{@link #registered()} 给出它们的名字。
 */
public final class FailureDisposition {

    /**
     * 我们提供的包的根：引导链、宿主装配，以及上游包名前缀下的兼容垫片。
     *
     * <p>{@code host/HostBlame} 的归属判定读的也是这一份（那边只留一个别名）：两处各写一份，
     * 「垫片算不算我们的」会在两条路径上给出两个答案，而这两条路径都印进同一行日志。
     */
    public static final java.util.List<String> OUR_PACKAGES = java.util.List.of(
            "dev.unimute.",
            "net.minecraftforge.",
            "net.fabricmc.",
            "org.spongepowered.",
            "cpw.mods.",
            "org.apache.logging.log4j.");

    /** 这一条属于哪一层：三档的排查入口完全不同。 */
    public enum Layer {
        /** 游戏主类、原版引导、模组代码在游戏侧抛出。 */
        GAME_MAIN("game-main"),
        /** 我们的宿主装配：类加载器、垫片、注入、绑定、入口点调度。 */
        HOST_LOADER("host-loader"),
        /** 我们自己的引导链：入口、参数、退出路径。 */
        BOOT("boot"),
        /**
         * 码本身答不出位置（{@code INTERNAL_DEFECT} 就是这一档：它由**异常类型**决定，不由崩在哪决定）。
         *
         * <p>这时要用 {@link #layerOfThrown(Throwable)} 按首帧判，不许拿 {@code boot} 或 {@code host-loader}
         * 顶替——那会把「宿主装配里的 NPE」写成「引导链又坏了」，而首帧明明写着 {@code dev.unimute.host.*}。
         */
        UNDETERMINED("undetermined");

        private final String label;

        Layer(String label) {
            this.label = label;
        }

        /** 判决行与崩溃行印出去的那一档写法。 */
        public String label() {
            return label;
        }
    }

    /** 进程出口档位。 */
    public enum Exit {
        /** 已进运行期之后发现的加载器缺陷：exit 3，带首帧。 */
        CRASHED(3),
        /** 带码拒绝（含装配期失败）：exit 1。 */
        REFUSED(1),
        /** 参数错：exit 2，只写 stderr、不写判决行。 */
        USAGE(2),
        /**
         * 这枚码不决定进程出口：它是运行期自报的诊断/异常标记。
         *
         * <p>{@link #code()} 给 {@code -1} 表示「没有出口码可言」，读的人不该把它当成 0 或某个真值。
         */
        IN_PROCESS(-1);

        private final int code;

        Exit(int code) {
            this.code = code;
        }

        /** 进程退出码；{@link #IN_PROCESS} 为 {@code -1}（没有出口码）。 */
        public int code() {
            return code;
        }

        /** 这枚码自己决定进程出口吗？ */
        public boolean decidesProcessExit() {
            return this != IN_PROCESS;
        }
    }

    /** 一条登记：层 + 出口档。 */
    public record Entry(Layer layer, Exit exit) {}

    private static final Entry DEFAULT = new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS);

    private static final Map<String, Entry> TABLE = table();

    private FailureDisposition() {}

    private static Map<String, Entry> table() {
        Map<String, Entry> table = new LinkedHashMap<>();

        // ── 崩溃档（exit 3）：抛点在 `main` 之后，或已进运行期 ───────────────────────────
        // 这八枚与 `UnimuteEntry.FATAL_CODES` 必须逐字一致；`FailureDispositionTableTest` 按源码文本比对。
        table.put(CrashDiagnostic.CODE, new Entry(Layer.UNDETERMINED, Exit.CRASHED));
        table.put(HostCodes.GAME_MAIN_THREW, new Entry(Layer.GAME_MAIN, Exit.CRASHED));
        table.put(HostCodes.HOST_LOADER_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.CRASHED));
        table.put(HostCodes.SHIM_INSTALL_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.CRASHED));
        table.put(HostCodes.MOD_LOADER_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.CRASHED));
        table.put(HostCodes.GAME_BINDING_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.CRASHED));
        table.put(HostCodes.GAME_MAIN_NOT_INVOCABLE, new Entry(Layer.HOST_LOADER, Exit.CRASHED));
        table.put(HostCodes.ENTRYPOINT_PENDING_MISMATCH, new Entry(Layer.HOST_LOADER, Exit.CRASHED));

        // ── 装配期失败（exit 1）：抛点在 `main` 之前，没进运行期 ────────────────────────
        table.put(HostCodes.INTERFACE_INJECTION_ABSENT, new Entry(Layer.HOST_LOADER, Exit.REFUSED));
        table.put(HostCodes.GAME_MAIN_ABSENT, new Entry(Layer.HOST_LOADER, Exit.REFUSED));
        table.put(HostCodes.BOOTSTRAP_FALLBACK_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.REFUSED));
        // 原版 Bootstrap 抛出：代码是游戏侧的，所以层记 game-main；但抛点在 `main` 之前，出口仍是拒绝。
        table.put(HostCodes.BOOTSTRAP_FALLBACK_THREW, new Entry(Layer.GAME_MAIN, Exit.REFUSED));

        // ── 运行期自报（不决定进程出口）────────────────────────────────────────────────
        // 这一批是「我们自己的某一步坏了」的标记：抛成 IllegalStateException/IllegalArgumentException，
        // 或直接进日志。逃出加载器时进程走 INTERNAL_DEFECT 那一档（崩溃行上的码是它，不是本码），
        // 所以它们的处置栏不许再写「exit 3」。
        table.put(HostCodes.INTERFACE_INJECTION_SUPER_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_PROVENANCE_MISMATCH, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_SELF_PROOF_FAILED, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_APPLIED_TWICE, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_TABLE_EMPTY_ROW, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_TABLE_MALFORMED, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.INTERFACE_INJECTION_TABLE_TWICE, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.HOST_CLASS_ABSENT, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.HOST_REBUILD_FAILED, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CLIENT_COMMAND_DISPATCHER_ABSENT, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CLIENT_PERMISSION_LEVEL_INACCESSIBLE, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CLIENT_PERMISSION_LEVEL_THREW, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CLIENT_PLAYER_ABSENT, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CREATIVE_TAB_SEARCH_BAR_INACCESSIBLE, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.CREATIVE_TAB_SEARCH_BAR_THREW, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.FLUID_REGISTRY_KEY_ABSENT, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.HOLDER_SET_SERIALIZATION_UNRESOLVED, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));
        table.put(HostCodes.SHIM_PATCH_MEMBER_INVOKE, new Entry(Layer.HOST_LOADER, Exit.IN_PROCESS));

        return Collections.unmodifiableMap(table);
    }

    /** 全部显式登记的码（自检与用例用；未登记的码落在 {@link #defaultEntry()}）。 */
    public static Map<String, Entry> registered() {
        return TABLE;
    }

    /**
     * 走崩溃档（exit 3）的全部码——**入口那份 {@code FATAL_CODES} 就是从这里派生的**。
     *
     * <p>不另存一份手写集合：此前它是一张另抄的八枚 {@code Set.of(...)}，于是「这枚码算不算崩溃」
     * 在两个地方各有一个答案，而漂移只在真跑的时候显形（{@code ENTRYPOINT_PENDING_MISMATCH} 就是那样丢了档）。
     *
     * <p>顺序按登记顺序，便于用例逐项比对。
     */
    public static java.util.Set<String> crashedCodes() {
        java.util.Set<String> crashed = new java.util.LinkedHashSet<>();
        for (Map.Entry<String, Entry> each : TABLE.entrySet()) {
            if (each.getValue().exit() == Exit.CRASHED) {
                crashed.add(each.getKey());
            }
        }
        return Collections.unmodifiableSet(crashed);
    }

    /** 未登记时的答案：宿主装配里的运行期自报，不决定进程出口。 */
    public static Entry defaultEntry() {
        return DEFAULT;
    }

    /** 这一枚码的处置；未登记返回 {@link #defaultEntry()}。 */
    public static Entry of(String code) {
        Entry entry = code == null ? null : TABLE.get(code);
        return entry == null ? DEFAULT : entry;
    }

    /** 这一枚码属于哪一层。{@link Layer#UNDETERMINED} 表示要按首帧判（见 {@link #layerOfThrown(Throwable)}）。 */
    public static Layer layerOf(String code) {
        return of(code).layer();
    }

    /** 判决行 {@code subject=} 与崩溃行 {@code source=} 该印的那一档写法。 */
    public static String layerLabelOf(String code) {
        return layerOf(code).label();
    }

    /** 这一枚码的出口档。 */
    public static Exit exitOf(String code) {
        return of(code).exit();
    }

    /** 显式登记时用的构造入口（表里一行一条，不做默认值推导）。 */
    public static Optional<Entry> tryOf(String code) {
        return Optional.ofNullable(code == null ? null : TABLE.get(code));
    }

    /**
     * 崩在哪：按**首帧**判，不按码判。
     *
     * <p>{@link CrashDiagnostic} 已经算出「属于我们的帧」，这里用最内那一帧的类名分档：
     * {@code dev.unimute.boot.**} → {@link Layer#BOOT}，其余我们的实现（{@code dev.unimute.**} 与
     * {@link #OUR_PACKAGES} 里那些上游包名前缀的垫片）→ {@link Layer#HOST_LOADER}，
     * 落在别人家里 → {@link Layer#GAME_MAIN}（崩在游戏或模组代码里）。
     *
     * <p>为什么必须按首帧：{@code INTERNAL_DEFECT} 这个码对**任何**非 {@code LinkageError} 的崩溃都成立，
     * 于是「按码判层」只能得到「一律 boot」——而崩溃的首帧明明写着 {@code dev.unimute.host.*}。
     *
     * <p>这与崩溃行 {@code source=} 是同一个问题，所以判据只在这里一份：
     * {@code host/CrashSource} 已删，{@code dev.unimute.boot.BootJudgement#layerOf} 读的就是这里。
     */
    public static Layer layerOfThrown(Throwable thrown) {
        if (thrown == null) {
            return Layer.UNDETERMINED;
        }
        // 取**根因**的首帧：逃到进程边界的那条异常常常是我们自己包的 `InvocationTargetException`，
        // 它的首帧永远是 `dev.unimute.host.*`（反射执行器那一段）——拿它判，等于把所有游戏崩溃都认成
        // 我们的。
        Throwable root = thrown;
        for (int guard = 0; root.getCause() != null && root.getCause() != root && guard < 64; guard++) {
            root = root.getCause();
        }
        StackTraceElement[] frames = root.getStackTrace();
        if (frames.length == 0) {
            // 证据不足归加载器（规则 3）：读不出帧时不许把锅推给游戏或模组。
            return Layer.HOST_LOADER;
        }
        return layerOfThrowingClass(frames[0].getClassName());
    }

    /**
     * 单个抛出类名属于哪一层。
     *
     * <p>{@link #OUR_PACKAGES} 里那些上游包名前缀（{@code net.minecraftforge.**}、{@code org.spongepowered.**} …）
     * 下是**我们写的兼容垫片**（唯一主导原则：上游 jar 不进运行期），崩在那里是我们的实现，不是游戏的。
     * 少了这一条，垫片自己的 {@code SHIM_MEMBER_UNIMPLEMENTED} 会被记成 {@code game-main}——
     * 把我们的债记到游戏或模组头上，是归因上最不能接受的方向。
     */
    static Layer layerOfThrowingClass(String throwingClass) {
        if (throwingClass == null || throwingClass.isBlank()) {
            return Layer.HOST_LOADER;
        }
        String name = throwingClass.replace('/', '.');
        if (name.startsWith("dev.unimute.boot.")) {
            return Layer.BOOT;
        }
        if (OUR_PACKAGES.stream().anyMatch(name::startsWith)) {
            return Layer.HOST_LOADER;
        }
        return Layer.GAME_MAIN;
    }
}
