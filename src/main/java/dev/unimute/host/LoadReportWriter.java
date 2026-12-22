package dev.unimute.host;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.LoadReport;
import dev.unimute.inject.InjectionDetails;
import dev.unimute.inject.InjectionEngine;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 启动结束时把本次加载报告落到 {@code <gameDir>/unimute-report.json}。
 *
 * <p>这是 {@link LoadReport} 的第二个出口（第一个是启动摘要里「本次加载我们放弃了什么」那一节）：
 * 摘要会滚出屏幕，文件不会。L6 的 Mods 屏读的是同一个对象、同一个 shape，不许各自再数一遍。
 *
 * <p>四件事写死在这里，各只有一份实现：
 *
 * <ol>
 *   <li><b>制品行的 {@code name} 是模组 id</b>（{@code create}、{@code sodium}），不是 jar 文件名——
 *       报表是给玩家看的，文件名（{@code create-1.20.1-0.5.1.f.jar}）读不出「哪个模组」。
 *       进运行期那一侧取 {@code UmIr.Identity#id()}（schema 保证非空）；被拒那一侧取
 *       {@link Attribution.SingleModArtifact#modId()}（元数据缺失时它本身就是制品标识），
 *       两者都拿不到时用 {@code 未声明 id（<jar 文件名>）}，不许留空、不许编一个。</li>
 *   <li><b>{@code REFUSED} 严格等于「没进运行期」</b>：写 {@code REFUSED} 而该制品其实被交给了加载器，
 *       就直接抛（{@link #write} 里的不变式）。反过来，被拒的制品必须占一行——报表里缺席等于把拒绝藏起来。</li>
 *   <li><b>写不出来不阻断启动</b>：报告是游戏跑完之后给人读的辅助产物，拿一次成功启动换一份文件是拿大换小。
 *       但绝不静默：码、路径、原因一起进台账（{@link HostFailure#REPORT_WRITE_FAILED}）。</li>
 *   <li><b>拿不到 gameDir 就不写</b>：只按透传参数取 {@code --gameDir}，与
 *       {@code dev.unimute.boot.UnimuteEntry} 同一取法，不替玩家猜目录。</li>
 * </ol>
 *
 * <p>依赖方向：本类只读 {@code failure/**} 的模型与注入层的装配结果，反向不成立。
 */
public final class LoadReportWriter {

    /** 报告文件名：放在游戏目录根下，玩家反馈时直接附加。 */
    public static final String FILE_NAME = "unimute-report.json";

    /** 启动参数里游戏目录的旗标：原版 profile 与 {@code UnimuteEntry} 用的是同一个拼写。 */
    public static final String GAME_DIR_FLAG = "--gameDir";

    /** 取不到模组 id 时的可读形态前缀，完整形态见 {@link #undeclaredId(String)}。 */
    public static final String UNDECLARED_ID_PREFIX = "未声明 id";

    /** 来源格式标识：与三个转换器写进 {@code UmIr.Mod#sourceLoader()} 的那三个串一致。 */
    private static final String LOADER_FABRIC = "fabric";
    private static final String LOADER_FORGE = "forge";
    private static final String LOADER_NEOFORGE = "neoforge";

    private LoadReportWriter() {}

    /**
     * 从透传的启动参数里取 {@code --gameDir}。
     *
     * <p>取法与 {@code UnimuteEntry#valueAfter} 逐字一致：第一个出现处紧随的一项。旗标缺席、
     * 后面没有值、值是空白，都算缺席——不猜 {@code "."}，也不替玩家造一个目录。
     *
     * <p><b>它不是判据</b>：这条只回答「能用哪条路径」，把「没给」与「读不懂」折成同一个空。
     * 要拒绝、要写判决行的一律用 {@link #gameDirChoice}（三态），否则一段坏路径会被报成「没给」。
     *
     * @param gameArgs 原样透传给游戏主类的参数
     * @return 游戏目录；取不到（含读不懂）时为空
     */
    public static Optional<Path> gameDirOf(List<String> gameArgs) {
        return switch (gameDirChoice(gameArgs)) {
            case GameDirectory.Given given -> Optional.of(given.path());
            // 缺席与「读不懂」在这里都折成空，但**它们不是一件事**：判决要按 gameDirChoice 走，
            // 否则段坏路径会被当成「没给」，报出来的理由是假的。见 gameDirChoice 的 javadoc。
            case GameDirectory.Absent absent -> Optional.empty();
            case GameDirectory.Unparsable unparsable -> Optional.empty();
        };
    }

    /**
     * {@code --gameDir} 的**唯一判据**：给/缺/读不懂三态，不抛、不猜、不返回哨兵。
     *
     * <p>为什么必须三态：{@code Path.of} 对非法路径抛 {@link java.nio.file.InvalidPathException}
     * （Windows 上含 {@code :}、{@code *}、NUL 的串就是），此前这一句没有任何人接——从写报告、
     * 崩溃页路径这些「旁路入口」走时它变成一次未捕获异常（exit 3「加载器崩了」），而同一个坏参数
     * 在引导链那一侧是 exit 2「参数错」。同一段输入两种结局，验收脚本分不清谁在说话。
     *
     * <p>三态的消费者各有一个：{@link HostLauncher#gameDirFor} 把「缺」与「读不懂」分别折成两枚码；
     * {@link #gameDirOf} 只回答「能用哪条路径」（缺席与读不懂都为空，但**判决不许用它**）。
     */
    public static GameDirectory gameDirChoice(List<String> gameArgs) {
        Objects.requireNonNull(gameArgs, "gameArgs");
        int index = gameArgs.indexOf(GAME_DIR_FLAG);
        if (index < 0 || index + 1 >= gameArgs.size()) {
            return new GameDirectory.Absent("");
        }
        String value = gameArgs.get(index + 1);
        if (value.isBlank()) {
            return new GameDirectory.Absent(value);
        }
        try {
            return new GameDirectory.Given(Path.of(value));
        } catch (java.nio.file.InvalidPathException unparsable) {
            // 这一格必须**留下证据**（SC002）：读不懂与「没给」是两件事，而三态把判断交给了调用方，
            // 若这里既不留账也不拒绝，日志上就只剩「启动怎么就没起来」。
            HostBridge.recordGap(
                    HostFailure.REPORT_GAME_DIR_UNPARSABLE,
                    "game-directory",
                    GAME_DIR_FLAG + " 的值读不懂（原文 <" + value + ">，" + unparsable.getMessage()
                            + "）：原样透传、不替玩家改一个字节，判决码由调用方给（参数错）",
                    HostBridge.ATTRIBUTION_UNATTRIBUTED);
            return new GameDirectory.Unparsable(value, unparsable);
        }
    }

    /** {@code --gameDir} 的三态：给了能用的路径 / 没给 / 给了但解析不了。 */
    public sealed interface GameDirectory {
        /** 能用：{@code --gameDir} 后面那一项是一条合法路径。 */
        record Given(Path path) implements GameDirectory {}

        /** 没给（旗标缺席、后面没有值、值空白）；{@code rawValue} 原样留着，便于说清是哪一段。 */
        record Absent(String rawValue) implements GameDirectory {}

        /** 给了但解析不了：原文与异常一起留着，拒绝时把两样都贴出来，不猜它想指哪儿。 */
        record Unparsable(String rawValue, java.nio.file.InvalidPathException cause) implements GameDirectory {}

    }

    /**
     * 已经进入运行期的制品 → 每件制品一行。
     *
     * <p>逐条明细来自三处、各按制品分：注入记录表（按 Mixin 声明类归到声明它的制品）、
     * 它真的执行过的入口点、以及宿主没有承载的声明（{@link HostRunner.Gap}）。注入那一栏复用
     * {@link InjectionDetails}，状态映射与「空台账等于未观察」都在那边，这里不写第二份判据。
     *
     * @param mods             这次真的交给加载器的制品（预检放行的全部）
     * @param injectionLedger  注入记录表原样：宿主自有注入源（{@code TitleScreenHook}/{@code BootstrapHook}）
     *                         不属于任何模组，不占制品行，它们的状态在启动摘要的 {@code injection} 行里
     * @param entrypointsByMod 模组 id → 真的执行过的入口点（{@code 类#方法描述符}）
     * @param entrypoints      每个入口点的结局（{@link PendingEntrypoints#outcomesSnapshot()}）：
     *                         跑过、跑败带它自己的码、登记了没跑三档由登记簿定，
     *                         报表不另算一遍
     * @param gaps             宿主没有承载的声明
     */
    public static LoadReport delivered(
            List<UmIr.Mod> mods,
            List<InjectionEngine.LedgerEntry> injectionLedger,
            List<PendingEntrypoints.EntrypointOutcome> entrypoints,
            List<HostRunner.Gap> gaps) {
        return delivered(mods, injectionLedger, entrypoints, gaps, Map.of());
    }

    /**
     * 同上，并带上**随包依赖的来源**（{@link LoaderPipeline#nestedOrigins()}）。
     *
     * <p><b>一行 = 一件外层制品</b>：嵌套模块是随包依赖，折进夹带它的那一行（{@link LoadReport.Kind#BUNDLED}），
     * 它自己的注入/入口点明细也留在那一行里，只加 {@code [id@版本]} 前缀。
     *
     * <p>为什么必须这样：两件 jar 各夹带同一份 {@code night-config} 时，按「一件模组一行」建表会得到两行同 id
     * 的制品，{@link LoadReport} 的不变式当场抛 {@code IllegalArgumentException}，整批 20 件一件报表都没有、
     * 退出码 3——玩家看到「加载器崩了」。那不是模组冲突，是我们把「随包依赖」当成了「制品」。
     * 「这两件都夹带了同一份库」这条玩家排查时最关键的信息，落在 {@code report.bundled} 与每一行的
     * {@code 随包依赖} 明细里，而不是靠「跳过重复」把它抹掉。
     */
    public static LoadReport delivered(
            List<UmIr.Mod> mods,
            List<InjectionEngine.LedgerEntry> injectionLedger,
            List<PendingEntrypoints.EntrypointOutcome> entrypoints,
            List<HostRunner.Gap> gaps,
            Map<String, LoaderPipeline.NestedOrigin> nestedOrigins) {
        Objects.requireNonNull(mods, "mods");
        Objects.requireNonNull(injectionLedger, "injectionLedger");
        Objects.requireNonNull(entrypoints, "entrypoints");
        Objects.requireNonNull(gaps, "gaps");
        Objects.requireNonNull(nestedOrigins, "nestedOrigins");
        Fold fold = Fold.of(mods, nestedOrigins);
        // 台账按**装载单元**归账（不是按行名）：同一行里外层与它夹带的库各有各的 mixin 配置，
        // 按行名归账会让外层替它夹带的库把明细再记一遍。
        Map<String, String> unitOfMixin = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            String unit = LoaderPipeline.unitKey(mod);
            for (UmIr.MixinConfig config : mod.mixins()) {
                for (UmIr.MixinClass mixin : config.mixins()) {
                    unitOfMixin.put(mixin.className(), unit);
                }
            }
        }
        Map<String, List<InjectionEngine.LedgerEntry>> injectionByUnit = new LinkedHashMap<>();
        for (InjectionEngine.LedgerEntry entry : injectionLedger) {
            String unit = unitOfMixin.get(entry.mixinClass());
            if (unit != null) {
                injectionByUnit.computeIfAbsent(unit, unused -> new ArrayList<>()).add(entry);
            }
        }
        List<LoadReport.Artifact> artifacts = new ArrayList<>();
        for (Fold.Group group : fold.groups()) {
            String name = group.row();
            List<LoadReport.Detail> details = new ArrayList<>();
            try {
                addDetailsOf(group.outer(), LoaderPipeline.unitKey(group.outer()),
                        injectionByUnit, entrypoints, gaps, details);
                for (Fold.Carried carried : group.carried()) {
                    List<LoadReport.Detail> inner = new ArrayList<>();
                    addDetailsOf(carried.mod(), LoaderPipeline.unitKey(carried.mod()),
                            injectionByUnit, entrypoints, gaps, inner);
                    details.add(carriedDetail(carried, fold, group.carried()));
                    details.addAll(prefixed(carried.label(), inner));
                }
                artifacts.add(artifactOf(name, loaderOf(group.outer().sourceLoader()), details,
                        identityOf(group.outer()), group.outer().artifact().fileName()));
            } catch (RuntimeException broken) {
                // 「描述这次加载」失败，不许等于「这次加载不发生」。
                // 真实事故：台账里一条配置级拒绝（`targetClass` 为空）让 Detail 的不变式抛出来，
                // 于是整次启动被归成 INTERNAL_DEFECT，玩家看到游戏起不来——真因是一行报表没拼出来。
                // 这一件留下自证，其余制品照旧出报表；台记录表身不合规由产出侧修，两边都要有。
                //
                // **已经拼出来的明细不许丢**：此前这里整份替换成「报表缺陷」一行，于是台账里一条未登记的码
                // 就把这一件其余所有注入明细一起吞掉（sodium 那 30 条拒绝、refused=60 全落进这个洞）。
                // 现在把缺陷行**追加**在已拼出的明细之后：能读的照旧能读，坏掉的那一条自己占一行。
                details.add(reportDefect(name, broken));
                artifacts.add(new LoadReport.Artifact(
                        name,
                        loaderOf(group.outer().sourceLoader()),
                        LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                        List.copyOf(details),
                        LoadReport.Identity.unknown(),
                        group.outer().artifact().fileName()));
            }
        }
        return new LoadReport(artifacts, java.util.Optional.empty(), fold.bundled());
    }

    /**
     * 一件**装载单元**的明细：注入记录表、入口点结局、宿主缺口，三档分开落账。
     *
     * @param unitKey 这个单元在注入记录表里的键（{@link LoaderPipeline#unitKey}）：外层与它夹带的库各算各的，
     *                按行名归账会让同一行里的两件单元互相把明细记一遍
     */
    private static void addDetailsOf(
            UmIr.Mod mod,
            String unitKey,
            Map<String, List<InjectionEngine.LedgerEntry>> injectionByUnit,
            List<PendingEntrypoints.EntrypointOutcome> entrypoints,
            List<HostRunner.Gap> gaps,
            List<LoadReport.Detail> details) {
            int declaredMixinClasses = 0;
            for (UmIr.MixinConfig config : mod.mixins()) {
                declaredMixinClasses += config.mixins().size();
            }
            details.addAll(InjectionDetails.of(
                    new InjectionEngine.Outcome(Map.of(), injectionByUnit.getOrDefault(unitKey, List.of())),
                    declaredMixinClasses));
            // 入口点这一维：声明的逐个落账——执行过是正例，没声明是「不适用」（正面事实），
            // 声明了却没执行必须带码记成负例。三档分开的理由与注入那一维完全相同：
            // 「没声明」与「我们没跑到」混一个值，读者会去查一个并不存在的缺口。
            // 对齐用的键两侧必须是同一个拼法：这里早先按「类#方法」建声明键、结局那边带着描述符，
            // 于是跑成功的入口点同时落一条 APPLIED 与一条「没跑到」的假债，健康制品被判成部分生效。
            List<PendingEntrypoints.EntrypointOutcome> modOutcomes = new ArrayList<>();
            for (PendingEntrypoints.EntrypointOutcome outcome : entrypoints) {
                if (outcome.modId().equals(mod.mod().id())) {
                    modOutcomes.add(outcome);
                }
            }
            Set<String> declaredEntrypoints = new LinkedHashSet<>();
            for (UmIr.Entrypoint entrypoint : mod.entrypoints()) {
                declaredEntrypoints.add(entrypointKey(entrypoint));
            }
            Set<String> reportedEntrypoints = new LinkedHashSet<>();
            for (PendingEntrypoints.EntrypointOutcome outcome : modOutcomes) {
                reportedEntrypoints.add(outcome.entrypoint());
                details.add(entrypointDetail(outcome));
            }
            for (String declared : declaredEntrypoints) {
                if (!reportedEntrypoints.contains(declared)) {
                    details.add(new LoadReport.Detail(
                            LoadReport.Kind.ENTRYPOINT,
                            "入口点 " + declared,
                            LoadReport.StepStatus.NOT_DISPATCHED,
                            dev.unimute.failure.Refusals.ENTRYPOINT_NOT_REACHED,
                            "这件制品声明了这个入口点，本次启动连登记都没到它；码只陈述这个事实，原因由同一制品上更具体的明细去说"));
                }
            }
            if (declaredEntrypoints.isEmpty() && modOutcomes.isEmpty()) {
                details.add(new LoadReport.Detail(
                        LoadReport.Kind.ENTRYPOINT,
                        "（本制品未声明入口点）",
                        LoadReport.StepStatus.NOT_APPLICABLE,
                        null,
                        "本制品没有声明任何入口点，这一维对它不适用（不是「加载器没跑到」）"));
            }
            for (HostRunner.Gap gap : gaps) {
                if (gap.modId().equals(mod.mod().id())) {
                    details.add(new LoadReport.Detail(
                            LoadReport.Kind.GAP,
                            gap.declaration(),
                            LoadReport.StepStatus.GAP,
                            gap.code(),
                            "宿主没有承载这条声明，它对这个模组的那部分功能没有生效"));
                }
            }
    }

    /**
     * 本次交给加载器的模组 → 「外层制品各一行 + 随包依赖折进夹带它的那一行」。
     *
     * <p>为什么必须折成一个结构而**不是**在若干处各写一遍「跳过重复的」：报表有三条装配路径
     * （{@code delivered}、{@code refused}、报表自身的托底 {@code reportDefect}），任何一条按「一件模组一行」
     * 建表都会在两件外层夹带同一份嵌套库时抛同名异常。判据只有这一份，三条路径共用。
     *
     * <p>「哪些模组是嵌套的、外层是谁」来自 {@link LoaderPipeline#nestedOrigins()}——判据的产地是
     * {@code NestedModules}，这里只搬结论，不从 {@code outer!/inner} 字符串反推。
     */
    private record Fold(List<Group> groups, Map<String, String> rowOfUnit, List<LoadReport.Bundled> bundled) {

        /**
         * 一行：一件外层制品，连同它夹带的随包依赖。
         *
         * @param row     报表里这一行的名字（外层制品的 mod id；同 id 两件不同文件时带上文件名区分）
         * @param outer   这一行对应的外层模组
         * @param carried 折进本行的随包依赖，按容器内路径定序
         */
        record Group(String row, UmIr.Mod outer, List<Carried> carried) {}

        /** 一件随包依赖：模组本身 + 它在容器里的位置。 */
        record Carried(UmIr.Mod mod, LoaderPipeline.NestedOrigin origin) {

            /** 明细前缀 {@code id@版本}：读者要能分清这条注入属于外层自己还是它夹带的那一份库。 */
            String label() {
                return mod.mod().id() + "@" + mod.mod().version();
            }
        }

        static Fold of(List<UmIr.Mod> mods, Map<String, LoaderPipeline.NestedOrigin> origins) {
            Map<String, UmIr.Mod> outerByFile = new LinkedHashMap<>();
            List<UmIr.Mod> outerMods = new ArrayList<>();
            List<Carried> carried = new ArrayList<>();
            for (UmIr.Mod mod : mods) {
                LoaderPipeline.NestedOrigin origin = origins.get(LoaderPipeline.unitKey(mod));
                if (origin == null) {
                    outerMods.add(mod);
                    outerByFile.putIfAbsent(mod.artifact().fileName(), mod);
                } else {
                    carried.add(new Carried(mod, origin));
                }
            }
            Map<String, Group> groups = new LinkedHashMap<>();
            Map<String, String> rowOfUnit = new LinkedHashMap<>();
            // 行名去重只有 {@link #uniqueName} 一份判据（裸 id 先到先得，撞名才带外层文件名、再撞才加序号）：
            // 本类里「行名怎么取」出现第二份实现，报表与拒绝/缺口归行就会各说一套。
            Set<String> used = new LinkedHashSet<>();
            // 撞名的**双方**都要带外层文件名，不是只有后到的那一条：报表里出现
            // 「mod」与「mod（b.jar）」两行时，第一行仍然指不明是哪一件，玩家照样分不出。
            // 所以先数一遍裸名出现次数，撞过名的那些一律带文件名。
            Map<String, Integer> baseCounts = new LinkedHashMap<>();
            for (UmIr.Mod mod : outerMods) {
                baseCounts.merge(artifactNameOf(mod), 1, Integer::sum);
            }
            for (UmIr.Mod mod : outerMods) {
                String row = uniqueName(mod, used, baseCounts);
                groups.put(row, new Group(row, mod, new ArrayList<>()));
                rowOfUnit.put(LoaderPipeline.unitKey(mod), row);
            }
            for (Carried item : carried) {
                UmIr.Mod owner = outerByFile.get(item.origin().outerArtifact());
                String ownerRow = owner == null ? null : rowOfUnit.get(LoaderPipeline.unitKey(owner));
                if (ownerRow == null) {
                    // 夹带它的外层这次不在装载集里（外层被拒或被并成同一句声明）：这一件此刻就是一个独立单元，
                    // 只能自己占一行。来源仍留在台账的 nested 行里，但**不**写进 bundled——
                    // 那里每一处来源都必须折进一件真实的外层行，编一个折进关系等于让报表说出不存在的事实。
                    String row = uniqueName(item.mod(), used, baseCounts);
                    groups.put(row, new Group(row, item.mod(), new ArrayList<>()));
                    rowOfUnit.put(LoaderPipeline.unitKey(item.mod()), row);
                    continue;
                }
                groups.get(ownerRow).carried().add(item);
                rowOfUnit.put(LoaderPipeline.unitKey(item.mod()), ownerRow);
            }
            for (Group group : groups.values()) {
                group.carried().sort(java.util.Comparator.comparing(carrier -> carrier.origin().origin()));
            }
            return new Fold(List.copyOf(groups.values()), Map.copyOf(rowOfUnit), bundledOf(groups.values()));
        }

        /** 按 (modId, 版本) 归组的夹带来源：同一份被两件外层带上时，两条来源都在这里。 */
        private static List<LoadReport.Bundled> bundledOf(java.util.Collection<Group> groups) {
            Map<String, List<LoadReport.Bundled.Carrier>> byModule = new java.util.TreeMap<>();
            for (Group group : groups) {
                for (Carried item : group.carried()) {
                    String key = item.mod().mod().id() + "\u0000" + item.mod().mod().version();
                    byModule
                            .computeIfAbsent(key, unused -> new ArrayList<>())
                            .add(new LoadReport.Bundled.Carrier(
                                    item.origin().outerArtifact(), item.origin().origin(), group.row()));
                }
            }
            List<LoadReport.Bundled> bundled = new ArrayList<>();
            byModule.forEach((key, carriers) -> {
                int split = key.indexOf('\u0000');
                bundled.add(new LoadReport.Bundled(
                        key.substring(0, split), key.substring(split + 1), carriers));
            });
            return List.copyOf(bundled);
        }

        /** 同一份（id 与版本都相同）、但不是本处的那些来源：{@code 这两件都夹带了同一份} 就靠它说出来。 */
        List<String> samePayloadCarriers(String origin, String moduleId, String version) {
            List<String> carriers = new ArrayList<>();
            for (LoadReport.Bundled entry : bundled) {
                if (!entry.moduleId().equals(moduleId) || !entry.version().equals(version)) {
                    continue;
                }
                for (LoadReport.Bundled.Carrier carrier : entry.carriers()) {
                    if (!carrier.origin().equals(origin)) {
                        carriers.add(carrier.origin());
                    }
                }
            }
            return carriers;
        }

        /** 同一个 id 的其它来源（版本可以不同）：夹带同一个库的不同版本，是另一条要看见的事实。 */
        List<String> sameIdCarriers(String origin, String moduleId, String version) {
            List<String> carriers = new ArrayList<>();
            for (LoadReport.Bundled entry : bundled) {
                if (!entry.moduleId().equals(moduleId) || entry.version().equals(version)) {
                    continue;
                }
                for (LoadReport.Bundled.Carrier carrier : entry.carriers()) {
                    if (!carrier.origin().equals(origin)) {
                        carriers.add(carrier.origin() + "（" + entry.version() + "）");
                    }
                }
            }
            return carriers;
        }
    }

    /**
     * 一条随包依赖的来源行：由本制品的哪个容器夹带、以及**还有谁夹带了同一份**。
     *
     * <p>这条不只是记录：玩家排查「两个模组都带了 night-config」时，缺了它就只能去翻日志。
     * 所以正文里必须写出另一处来源，且「同一份」与「同一 id 的其它版本」分开说——
     * 两个版本并存和两份一模一样的载荷，玩家要采取的动作完全不同。
     */
    private static LoadReport.Detail carriedDetail(
            Fold.Carried carried, Fold fold, List<Fold.Carried> siblings) {
        String moduleId = carried.mod().mod().id();
        String version = carried.mod().mod().version();
        String origin = carried.origin().origin();
        List<String> same = fold.samePayloadCarriers(origin, moduleId, version);
        List<String> otherVersions = new ArrayList<>();
        for (String other : fold.sameIdCarriers(origin, moduleId, version)) {
            if (!same.contains(other)) {
                otherVersions.add(other);
            }
        }
        List<String> siblingsSameId = new ArrayList<>();
        for (Fold.Carried sibling : siblings) {
            if (sibling != carried && sibling.mod().mod().id().equals(moduleId)) {
                siblingsSameId.add(sibling.label());
            }
        }
        StringBuilder detail = new StringBuilder("由本制品的 ").append(carried.origin().innerPath())
                .append(" 夹带，随外层一起装载：它是随包依赖，不单独占制品行；它自己的明细以 [")
                .append(carried.label())
                .append("] 开头");
        if (!same.isEmpty()) {
            detail.append("；同一份（id 与版本都相同）还由 ").append(String.join("、", same)).append(" 夹带");
        }
        if (!otherVersions.isEmpty()) {
            detail.append("；同一 id 另有 ").append(String.join("、", otherVersions)).append(" 夹带");
        }
        if (!siblingsSameId.isEmpty()) {
            detail.append("；同一件制品里还夹带了同 id 的其它版本 ").append(String.join("、", siblingsSameId))
                    .append("（运行期只能装一份，留下的那份按最浅层优先）");
        }
        return new LoadReport.Detail(
                LoadReport.Kind.BUNDLED,
                "随包依赖 " + moduleId + "@" + version,
                LoadReport.StepStatus.CARRIED,
                null,
                detail.toString());
    }

    /** 给随包依赖自己的明细加 {@code [id@版本]} 前缀：同一行里两件单元的明细不能长一个样。 */
    private static List<LoadReport.Detail> prefixed(String label, List<LoadReport.Detail> details) {
        List<LoadReport.Detail> prefixed = new ArrayList<>();
        for (LoadReport.Detail detail : details) {
            prefixed.add(new LoadReport.Detail(
                    detail.kind(),
                    "[" + label + "] " + detail.subject(),
                    detail.status(),
                    detail.code(),
                    detail.detail()));
        }
        return prefixed;
    }

    /**
     * 报表装配自身失败的那一行：归**加载器缺陷**，并且必须自己出现在报表与「放弃了什么」那一节里。
     *
     * <p>名字取 {@code reportDefect} 是刻意的：它是静态检查认的失败汇，所以这里既不是空 catch、
     * 也不是「降级为默认值」——失败留下了一条带码的明细。
     */
    private static LoadReport.Detail reportDefect(String artifact, RuntimeException broken) {
        StackTraceElement[] frames = broken.getStackTrace();
        return new LoadReport.Detail(
                LoadReport.Kind.INJECTION,
                "（报表装配失败）",
                LoadReport.StepStatus.GAP,
                dev.unimute.failure.CrashDiagnostic.CODE,
                artifact + " 的报表行拼不出来：" + broken + "；首帧 "
                        + (frames.length == 0 ? "?" : frames[0])
                        + "。台账已经产出、加载照常进行，失败的只是把它写成一行报表");
    }

    /**
     * 组模式：**已放行的制品只占一行**，被逐条拒绝的声明并进同一行的明细里。
     *
     * <p>真机 A 组实测的缺陷：两件附属 + 本体一次加载，绑定阶段有逐条失败，装配时先把放行的那几件
     * 出了一遍行（{@link #delivered}），再走整批拒绝那一路（{@link #refused}）——而后者按「每一件都被拒」
     * 给**所有** jar 都开了一行，于是同一件制品在一份报表里出现两次，
     * {@code LoadReport} 的不变式直接抛 {@code IllegalArgumentException}，整份报表退回
     * 「每件一行 INTERNAL_DEFECT」的托底。这不是冲突，是我们自己的记录 bug。
     *
     * <p>处置按两条轴分开：这件制品**已经进了运行期**（它在 {@code delivered} 里），所以它的拒绝明细记
     * {@code GAP}——{@code REFUSED} 严格等于「没进运行期」，并把那一行折成
     * {@code PARTIALLY_EFFECTIVE}；真正没进运行期的那些（报表里没有同名行）照旧各占一行 {@code REFUSED}。
     * 一条都归不到任何制品的拒绝不许丢：它们合成一行「未归属」，条数与首条原文都写在里面。
     *
     * @param delivered 已经出好的、放行制品的报表
     * @param refusals  组模式里逐条被拒的声明（这些制品**已放行**）
     */
    public static LoadReport withPartialRefusals(LoadReport delivered, List<LoadRefusal> refusals) {
        Objects.requireNonNull(delivered, "delivered");
        Objects.requireNonNull(refusals, "refusals");
        Map<String, List<LoadReport.Detail>> merge = new LinkedHashMap<>();
        Map<String, LoadReport.Loader> loaders = new LinkedHashMap<>();
        for (LoadReport.Artifact artifact : delivered.artifacts()) {
            loaders.put(artifact.name(), artifact.loader());
        }
        // 身份 → 行 的索引由报表自己出（{@link LoadReport#rowsByIdentity()}）：随包依赖折进外层行之后，
        // 一条点名嵌套模块 id 的拒绝仍要能找到夹带它的那一行。只按行名查会让这类拒绝变成「未归属」，
        // 等于把一条真实事实丢在日志里。
        Map<String, List<String>> rowsByIdentity = delivered.rowsByIdentity();
        List<LoadRefusal> unplaced = new ArrayList<>();
        for (LoadRefusal refusal : refusals) {
            Set<String> hits = new LinkedHashSet<>();
            for (String identity : identitiesOf(refusal)) {
                for (String row : rowsByIdentity.getOrDefault(identity, List.of())) {
                    if (loaders.containsKey(row)) {
                        hits.add(row);
                    }
                }
            }
            if (hits.isEmpty()) {
                unplaced.add(refusal);
                continue;
            }
            for (String hit : hits) {
                merge.computeIfAbsent(hit, unused -> new ArrayList<>()).add(partialRefusalDetail(refusal));
            }
        }
        List<LoadReport.Artifact> artifacts = new ArrayList<>();
        for (LoadReport.Artifact artifact : delivered.artifacts()) {
            List<LoadReport.Detail> extra = merge.get(artifact.name());
            if (extra == null || extra.isEmpty()) {
                artifacts.add(artifact);
                continue;
            }
            List<LoadReport.Detail> details = new ArrayList<>(artifact.details());
            details.addAll(extra);
            artifacts.add(new LoadReport.Artifact(artifact.name(), artifact.loader(),
                    LoadReport.Artifact.deriveDelivered(details), List.copyOf(details), artifact.identity(),
                    artifact.artifactFile()));
        }
        if (!unplaced.isEmpty()) {
            List<LoadReport.Detail> details = new ArrayList<>();
            for (LoadRefusal refusal : unplaced) {
                details.add(new LoadReport.Detail(
                        LoadReport.Kind.ARTIFACT,
                        dev.unimute.failure.RefusalLine.fields()
                                .clause(refusal.clause()).subject(refusal.subject()).render(),
                        LoadReport.StepStatus.NOT_DISPATCHED,
                        refusal.code(),
                        refusal.detail() + templateNote(refusal)));
            }
            artifacts.add(new LoadReport.Artifact(
                    "（未归属的逐条拒绝）" + unplaced.size() + " 条",
                    LoadReport.Loader.UNKNOWN,
                    LoadReport.Verdict.REFUSED,
                    List.copyOf(details)));
        }
        return new LoadReport(artifacts, java.util.Optional.empty(), delivered.bundled());
    }

    /**
     * 报告里补一句「模板哪一格没填上」：屏幕上玩家读到的是通用句，报告里必须能看出为什么退到通用句，
     * 否则「填不满」这件事只活在渲染器的内存里。没缺记号时返回空串（报告不因此多一行）。
     */
    private static String templateNote(LoadRefusal refusal) {
        String note = dev.unimute.host.report.RefusalViews.of(refusal, "").developer().templateNote();
        return note.isBlank() ? "" : " | " + note;
    }

    /** 一条「已放行的制品里被拒的声明」：记 GAP，不记 REFUSED——REFUSED 严格等于没进运行期。 */
    private static LoadReport.Detail partialRefusalDetail(LoadRefusal refusal) {
        return new LoadReport.Detail(
                LoadReport.Kind.ARTIFACT,
                dev.unimute.failure.RefusalLine.fields()
                        .clause(refusal.clause()).subject(refusal.subject()).render(),
                LoadReport.StepStatus.GAP,
                refusal.code(),
                refusal.detail() + "（制品已放行：这条声明没有落地，其余照常加载）" + templateNote(refusal));
    }

    /**
     * 一件制品的报表行拼不出来时它占的那一行：制品仍在报表里，不许缺席。
     *
     * <p>结论写死 {@code PARTIALLY_EFFECTIVE}，不许由明细推：这一件**已经进了运行期**（它在
     * {@code delivered} 名单里），只是账算不出来。推出来的结论会是 {@code REFUSED}，而
     * {@code REFUSED} 严格等于「没进运行期」——那样写盘那一步的不变式会立刻抛，等于换个地方把启动打死。
     */
    private static LoadReport.Artifact unassembledArtifact(
            UmIr.Mod mod, String row, List<LoadReport.Detail> details) {
        return new LoadReport.Artifact(
                row,
                loaderOf(mod.sourceLoader()),
                LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                List.copyOf(details),
                LoadReport.Identity.unknown(),
                mod.artifact().fileName());
    }

    /**
     * 整份报表都装配不出来时的托底：**每件外层制品仍占一行**，各带一条报表侧自证。
     *
     * <p>只在 {@code delivered} 的逐件兜底也失效时才会走到这里（例如报表模型构造本身拒绝）。
     * 它存在的理由只有一个：报告拼不出来是我们自己的缺陷，不该让玩家连游戏都进不去。
     */
    public static LoadReport reportDefect(RuntimeException broken, List<UmIr.Mod> mods) {
        return reportDefect(broken, mods, Map.of());
    }

    /**
     * 同上，带上随包依赖的来源：托底也**必须走同一套折法**。
     *
     * <p>托底按「一件模组一行」建表正是这条缺陷的另一半——逐件兜底失效之后，兜底自己也抛同名异常，
     * 于是异常穿过 {@code ReportSource#get}，整次启动以退出码 3 结束。兜底的意义是「报表还能出来」，
     * 一个必然再抛的兜底不算兜底。
     */
    public static LoadReport reportDefect(
            RuntimeException broken, List<UmIr.Mod> mods, Map<String, LoaderPipeline.NestedOrigin> nestedOrigins) {
        Objects.requireNonNull(broken, "broken");
        Objects.requireNonNull(mods, "mods");
        Objects.requireNonNull(nestedOrigins, "nestedOrigins");
        Fold fold = Fold.of(mods, nestedOrigins);
        List<LoadReport.Artifact> artifacts = new ArrayList<>();
        for (Fold.Group group : fold.groups()) {
            List<LoadReport.Detail> details = new ArrayList<>();
            details.add(reportDefect(group.row(), broken));
            for (Fold.Carried carried : group.carried()) {
                details.add(carriedDetail(carried, fold, group.carried()));
            }
            artifacts.add(unassembledArtifact(group.outer(), group.row(), details));
        }
        return new LoadReport(artifacts, java.util.Optional.empty(), fold.bundled());
    }

    /** 入口点的唯一键：{@code 类名#方法名+描述符}。两侧照这一个拼法，才不会一半带描述符、一半不带。 */
    static String entrypointKey(UmIr.Entrypoint entrypoint) {
        return entrypoint.className() + "#" + entrypoint.methodName() + entrypoint.descriptor();
    }

    /**
     * 一条入口点结局 → 一行明细。
     *
     * <p>失败那一档带的是<b>它自己的码</b>（{@code ENTRYPOINT_UNEXPECTED_FAILURE} 之类），不是笼统的
     * 「没跑到」：码是玩家与我们唯一能据以判断「为什么少了功能」的东西，报表里把它换成一句通用话，
     * 等于把那次失败的原因丢在日志里、报表上留个坑。
     */
    private static LoadReport.Detail entrypointDetail(PendingEntrypoints.EntrypointOutcome outcome) {
        return switch (outcome.state()) {
            case RAN -> new LoadReport.Detail(
                    LoadReport.Kind.ENTRYPOINT,
                    "入口点 " + outcome.entrypoint(),
                    LoadReport.StepStatus.APPLIED,
                    null,
                    "登记后由原版引导的返回点触发，真的执行过（slot=" + outcome.slot() + "）");
            case FAILED -> new LoadReport.Detail(
                    LoadReport.Kind.ENTRYPOINT,
                    "入口点 " + outcome.entrypoint(),
                    LoadReport.StepStatus.NOT_DISPATCHED,
                    outcome.code(),
                    "这个入口点执行时失败，码是它自己的失败形态（slot=" + outcome.slot() + "）");
            case DEFERRED -> new LoadReport.Detail(
                    LoadReport.Kind.ENTRYPOINT,
                    "入口点 " + outcome.entrypoint(),
                    LoadReport.StepStatus.NOT_DISPATCHED,
                    dev.unimute.failure.Refusals.ENTRYPOINT_NOT_REACHED,
                    "登记了但本次没有执行（同一制品前面有入口点失败就停下来了，slot=" + outcome.slot() + "）");
        };
    }

    /**
     * 被卡在加载之前的制品 → 每件一行 {@code REFUSED}。
     *
     * <p>行来自「这次到底被要求加载了什么」而不是「拒绝记录里写了什么」：拒绝记录的 subject 形态太杂
     * （制品名、模组 id、{@code "a,b"} 最小冲突集、{@code "mod -> dep"}），拿它直接当制品身份会造出
     * 不存在的制品。所以先按制品建行，再用每条拒绝记录自己的归因（{@link Attribution}）去找它该挂在哪一行：
     *
     * <ul>
     *   <li>{@link Attribution.SingleModArtifact}：挂在它的 {@code modId} 那一行；</li>
     *   <li>{@link Attribution.ConflictWitness}：冲突是双向的，挂在最小冲突集的每一行；</li>
     *   <li>{@link Attribution.LoaderInternal}：按 subject 找行（{@code refuseIncompleteConversion}
     *       之类把制品文件名写在 subject 里），找不到就落进「随整批被拒」那一行。</li>
     * </ul>
     *
     * <p>没有一条拒绝记录点名、而确实没进运行期的制品，仍然占一行：码
     * {@link HostFailure#ARTIFACT_REFUSED_WITH_LOAD}，写明这是「不部分加载」口径造成的结局。
     *
     * @param refusals  加载被拒绝时的全部记录（定序）
     * @param converted 已经转换成功的制品（转换阶段就失败时为空）：用来把制品文件名对回模组 id
     * @param modJars   这次被要求加载的制品：报表的行集合由它定，不由拒绝记录定
     */
    public static LoadReport refused(List<LoadRefusal> refusals, List<UmIr.Mod> converted, List<Path> modJars) {
        Objects.requireNonNull(refusals, "refusals");
        if (refusals.isEmpty()) {
            // 空集合不是一次拒绝。走这一路会把每一件都盖上 REFUSED + 「本次加载整体拒绝」，
            // 而事实是「一件都没被交给加载器」——那是两件不同的事，混起来就是项目明令禁止的
            // 「没跑起来记成被拒绝」。那种结局走 {@link #nothingAssembled}。
            throw new IllegalArgumentException(
                    "空拒绝集合不是一次拒绝：一件都没装配出来时走 nothingAssembled(code, detail)，"
                            + "不许把空集合摊成「每件都拒」");
        }
        Objects.requireNonNull(converted, "converted");
        Objects.requireNonNull(modJars, "modJars");
        Rows rows = rowsOf(converted, modJars);
        Map<String, List<LoadReport.Detail>> detailRows =
                detailsOfRow(refusals, rows, LoadReport.Kind.ARTIFACT, LoadReport.StepStatus.REFUSED);
        List<LoadReport.Artifact> artifacts = new ArrayList<>();
        for (Map.Entry<String, LoadReport.Loader> row : rows.loaders().entrySet()) {
            List<LoadReport.Detail> details = detailRows.getOrDefault(row.getKey(), List.of());
            if (details.isEmpty()) {
                details = List.of(new LoadReport.Detail(
                        LoadReport.Kind.ARTIFACT,
                        row.getKey(),
                        LoadReport.StepStatus.REFUSED,
                        HostFailure.ARTIFACT_REFUSED_WITH_LOAD,
                        "本次加载整体拒绝（CLS-006：转换要么完整要么拒绝，不部分加载），这一件没有单独的责任记录；"
                                + firstRefusalLine(refusals)));
            }
            // 结论由明细推出，不是在这里填一个字面量：填值的人可以填错，推导不会。
            // 这一路每一件都没进运行期，所以推出 REFUSED 是唯一合法的结果；推出别的值说明
            // 明细里混进了「生效」的记录，那份报表自相矛盾——自相矛盾的报表比没有报表更糟。
            LoadReport.Verdict verdict = LoadReport.Artifact.deriveVerdict(details);
            if (verdict != LoadReport.Verdict.REFUSED) {
                throw new IllegalStateException("整批拒绝时报到 " + row.getKey() + " 的结论是 " + verdict
                        + "：这一路每一件都没进运行期，明细只能推出 REFUSED；"
                        + "推出别的值说明明细里混进了「生效」的记录（L1 的不变式：REFUSED 严格等于没进运行期）");
            }
            artifacts.add(new LoadReport.Artifact(row.getKey(), row.getValue(), verdict, details,
                    LoadReport.Identity.unknown(), rows.files().get(row.getKey())));
        }
        return new LoadReport(artifacts);
    }

    /**
     * 绑定阶段的失败（{@code game-binding}：同模组重复注册 / 重复订阅 / 重复客户端钩子）挂到**已经进运行期**的那一行上。
     *
     * <p><b>为什么它们不能走 {@link #refused}</b>：那条通道的每一行都是 {@code REFUSED}，而不变式
     * 「{@code REFUSED} 严格等于没进运行期」（见 {@link #requireRefusedNotDelivered}）会在第一份报告写盘前直接抛——
     * 任何有重复注册的模组都会把整场启动打成 {@code EXIT=3}「加载器崩了」，而真因只是模组自己写重了一条。
     * 这些制品的类加载器早就建好、入口点也早就登记了，它们是**已交付**的。
     *
     * <p>所以结论按两条轴记：落地程度是 {@code PARTIALLY_EFFECTIVE}（这一项没生效，其余照跑），
     * 明细是 {@link LoadReport.Kind#GAP} + {@link LoadReport.StepStatus#GAP}（进缺口记录表）。
     * 一条明细三处出口：启动摘要的 {@code abandoned} 一节、{@code unimute-report.json}、Mods 屏，
     * 三处读的是同一个 {@link LoadReport.Detail}，所以「玩家会看到什么」不需要另写一份文案。
     *
     * <p>挂不上任何一行的失败**不吞**：它们原样交回调用方去打（{@code unattached}）。
     * 编一行制品、或塞进别人的行，都会让报表说出不存在的事实。
     *
     * @param delivered 已经按「进运行期」装配好的报表
     * @param refusals  绑定阶段失败（{@code HostRunner.GameBinding#failures()}）
     * @return 合并后的报表 + 没能挂到任何制品行的失败
     */
    public static BindFailures bindingFailures(
            LoadReport delivered, List<LoadRefusal> refusals, List<UmIr.Mod> converted, List<Path> modJars) {
        Objects.requireNonNull(delivered, "delivered");
        Objects.requireNonNull(refusals, "refusals");
        Objects.requireNonNull(converted, "converted");
        Objects.requireNonNull(modJars, "modJars");
        if (refusals.isEmpty()) {
            return new BindFailures(delivered, List.of());
        }
        // 行集合以「这次到底加载了什么」为准，再补上报表自己的身份索引：一条点名随包依赖（嵌套模块 id）的
        // 绑定失败，必须挂到夹带它的那一行上，否则它会被记成「未归属」——事实还在，但玩家在报表里看不到。
        Rows rows = rowsOf(converted, modJars).with(delivered.rowsByIdentity());
        Map<String, List<LoadReport.Detail>> extra =
                detailsOfRow(refusals, rows, LoadReport.Kind.GAP, LoadReport.StepStatus.GAP);
        Map<String, List<LoadReport.Detail>> detailsByName = new LinkedHashMap<>();
        for (LoadReport.Artifact artifact : delivered.artifacts()) {
            detailsByName.put(artifact.name(), new ArrayList<>(artifact.details()));
        }
        // 挂不上的（这条拒绝点的制品不在这份报表里）不在这里编一行，也不塞给别人：交给调用方去打。
        Set<String> touched = new LinkedHashSet<>();
        for (Map.Entry<String, List<LoadReport.Detail>> addition : extra.entrySet()) {
            List<LoadReport.Detail> details = detailsByName.get(addition.getKey());
            if (details != null) {
                details.addAll(addition.getValue());
                touched.add(addition.getKey());
            }
        }
        List<LoadReport.Artifact> merged = new ArrayList<>();
        for (LoadReport.Artifact artifact : delivered.artifacts()) {
            List<LoadReport.Detail> details = detailsByName.get(artifact.name());
            merged.add(touched.contains(artifact.name())
                    ? new LoadReport.Artifact(
                            artifact.name(),
                            artifact.loader(),
                            LoadReport.Artifact.deriveDelivered(details),
                            details,
                            artifact.identity(),
                            artifact.artifactFile())
                    : artifact);
        }
        List<LoadRefusal> unattached = new ArrayList<>();
        for (LoadRefusal refusal : refusals) {
            boolean attached = identitiesOf(refusal).stream().anyMatch(touched::contains);
            if (!attached) {
                unattached.add(refusal);
            }
        }
        return new BindFailures(
                new LoadReport(merged, java.util.Optional.empty(), delivered.bundled()), List.copyOf(unattached));
    }

    /**
     * 一次 {@link #bindingFailures} 的结果：合并后的报表，以及没能挂到任何制品行的失败。
     *
     * @param report     合并后的报表（被挂上的那几件结论变成 {@code PARTIALLY_EFFECTIVE}）
     * @param unattached 没有对应制品行的失败：调用方必须自己打出来，不许静默丢掉
     */
    public record BindFailures(LoadReport report, List<LoadRefusal> unattached) {

        public BindFailures {
            Objects.requireNonNull(report, "bindFailures.report");
            unattached = List.copyOf(Objects.requireNonNull(unattached, "bindFailures.unattached"));
        }
    }

    /**
     * 拒绝记录的身份 → 制品行：{@link #refused} 与 {@link #bindingFailures} 共用同一套映射，不各写一份。
     *
     * <p>值是一组行名：同一个身份（尤其是一份被两件外层夹带的库）可以落到多行，只挂一行等于替另一件隐去责任。
     */
    private record Rows(Map<String, LoadReport.Loader> loaders, Map<String, List<String>> rowsByIdentity,
                        Map<String, String> files) {

        /** 并进报表自己的身份索引（随包依赖的 mod id 与实际行名的对应只在那份报表里有）。 */
        Rows with(Map<String, List<String>> extra) {
            Map<String, List<String>> merged = new LinkedHashMap<>();
            rowsByIdentity.forEach((identity, rows) -> merged.put(identity, new ArrayList<>(rows)));
            extra.forEach((identity, rows) -> {
                List<String> target = merged.computeIfAbsent(identity, unused -> new ArrayList<>());
                for (String row : rows) {
                    if (!target.contains(row)) {
                        target.add(row);
                    }
                }
            });
            return new Rows(loaders, merged, files);
        }
    }

    private static Rows rowsOf(List<UmIr.Mod> converted, List<Path> modJars) {
        Map<String, UmIr.Mod> convertedByFile = new LinkedHashMap<>();
        for (UmIr.Mod mod : converted) {
            convertedByFile.put(mod.artifact().fileName(), mod);
        }
        Map<String, LoadReport.Loader> loaders = new LinkedHashMap<>();
        Map<String, List<String>> rowsByIdentity = new LinkedHashMap<>();
        Map<String, String> files = new LinkedHashMap<>();
        // 行名去重沿用 main 的 {@link #uniqueName}：裸 id 先到先得，撞名才带外层文件名、再撞才加序号。
        Set<String> used = new LinkedHashSet<>();
        for (Path jar : modJars) {
            String fileName = jar.getFileName().toString();
            UmIr.Mod mod = convertedByFile.get(fileName);
            String name;
            if (mod == null) {
                name = undeclaredId(fileName);
                used.add(name);
            } else {
                name = uniqueName(mod, used);
            }
            loaders.putIfAbsent(name, mod == null ? LoadReport.Loader.UNKNOWN : loaderOf(mod.sourceLoader()));
            files.put(name, fileName);
            identity(rowsByIdentity, fileName, name);
            identity(rowsByIdentity, undeclaredId(fileName), name);
            if (mod != null) {
                identity(rowsByIdentity, mod.mod().id(), name);
            }
        }
        return new Rows(loaders, rowsByIdentity, files);
    }

    /** 一个身份落到一行；同一身份多处出现时按首次出现序累积，重复的不重记。 */
    private static void identity(Map<String, List<String>> rowsByIdentity, String identity, String row) {
        List<String> rows = rowsByIdentity.computeIfAbsent(identity, unused -> new ArrayList<>());
        if (!rows.contains(row)) {
            rows.add(row);
        }
    }

    /** 每条拒绝记录按归因找到它该挂的行，并写成一条明细；状态由调用方定（拒绝那一路是 REFUSED，绑定那一路是 GAP）。 */
    private static Map<String, List<LoadReport.Detail>> detailsOfRow(
            List<LoadRefusal> refusals,
            Rows rows,
            LoadReport.Kind kind,
            LoadReport.StepStatus status) {
        Map<String, List<LoadReport.Detail>> detailsOfRow = new LinkedHashMap<>();
        for (LoadRefusal refusal : refusals) {
            Set<String> hit = new LinkedHashSet<>();
            for (String identity : identitiesOf(refusal)) {
                hit.addAll(rows.rowsByIdentity().getOrDefault(identity, List.of()));
            }
            for (String row : hit) {
                detailsOfRow
                        .computeIfAbsent(row, unused -> new ArrayList<>())
                        .add(new LoadReport.Detail(
                                kind,
                                dev.unimute.failure.RefusalLine.fields()
                                        .clause(refusal.clause()).subject(refusal.subject()).render(),
                                status,
                                refusal.code(),
                                refusal.detail()));
            }
        }
        return detailsOfRow;
    }

    /**
     * 本次**没有装配出任何制品**：没有制品行，一条整体状态（触发它的码 + 原因）。
     *
     * <p>与 {@link #refused} 的分界：那个方法管「装配被拒、且我们知道拒绝记录」；这一条管
     * 「装配根本没走到产物那一步」——启动死在自己的前提上（例如 `HOST_LOADER_UNRESOLVED`）、
     * 或者报告在装配完成前就被取走。这两种情形下，任何一件制品都**没有被交给加载器**，
     * 所以它们不占 REFUSED 那一栏：那会把我们的错误记到每一件模组头上。
     */
    public static LoadReport nothingAssembled(String code, String detail) {
        return new LoadReport(List.of(), java.util.Optional.of(new LoadReport.NothingAssembled(code, detail)));
    }

    /**
     * 写盘。
     *
     * <p><b>不变式先过，再落盘</b>：{@code REFUSED} 严格等于「没进运行期」，所以被写进
     * {@code delivered} 的制品不许以 {@code REFUSED} 出现。不一致直接抛——抛是让错误无处可写，
     * 比加一个给人看的布尔可靠。
     *
     * <p>写盘失败（目录不可建、磁盘不可写、路径被占用）只记一行台账并返回空，不抛：
     * 这份报告发生在游戏已经跑完之后，让它换一次启动失败是拿大换小。码与路径、原因都在那一行里，
     * 所以「这次没有报表」在日志上看得见，不是静默。
     *
     * @param report    本次报表
     * @param delivered 真的被交给加载器的制品名（与报表行的 {@code name} 同一套写法）
     * @param gameDir   游戏目录（{@link #gameDirOf} 的结果）
     * @param ledger    记录行落点（生产是 {@code System.out}，夹具收进列表）
     * @return 落盘的报告路径；写盘失败时为空
     * @throws IllegalStateException 一条 {@code REFUSED} 制品其实被交给了加载器
     */
    /** 不带 phase 的调用点按「主循环已结束」写：这是这条接口出现之前的唯一时刻。 */
    public static Optional<Path> write(
            LoadReport report, Set<String> delivered, Path gameDir, Consumer<String> ledger) {
        return write(report, delivered, gameDir, ledger, Phase.EXITED, null);
    }

    /** 不带摘要的调用点：文件里不写 {@code path}/{@code landing}，读的人看得出这一份没带上它们。 */
    public static Optional<Path> write(
            LoadReport report, Set<String> delivered, Path gameDir, Consumer<String> ledger, Phase phase) {
        return write(report, delivered, gameDir, ledger, phase, null);
    }

    public static Optional<Path> write(
            LoadReport report,
            Set<String> delivered,
            Path gameDir,
            Consumer<String> ledger,
            Phase phase,
            RegistryBridge.Summary survey) {
        return write(report, delivered, gameDir, ledger, phase, survey, ClientDeclarationsReport.empty());
    }

    /**
     * 带客户端声明读数的出口：读数与 stdout 摘要行是**同一批扫描对象**，报告侧不再算一遍。
     *
     * <p>{@code clientDeclarations.mods[]} 的键与 stdout 行一一对应（{@code name}/{@code scanned}/
     * {@code subscriberClasses}/{@code hookClasses}/{@code registrations}/{@code modelFiles}/
     * {@code simpleModels}/{@code modelUnreferenced}/{@code unmapped}/{@code closure}）；{@code closure} 四态
     * 互斥（{@code complete}/{@code none}/{@code partial,nested-unscanned=N}/{@code unscanned}），
     * 未扫描时 {@code modelUnreferenced} 写 {@code N/A(unscanned)}，**不写 0**。
     */
    public static Optional<Path> write(
            LoadReport report,
            Set<String> delivered,
            Path gameDir,
            Consumer<String> ledger,
            Phase phase,
            RegistryBridge.Summary survey,
            ClientDeclarationsReport clientDeclarations) {
        return write(report, delivered, gameDir, ledger, phase, survey, clientDeclarations, List.of());
    }

    /**
     * 带「缺依赖照装清单」的出口：{@code missingDependencies} 一栏的唯一来源。
     *
     * <p>为什么这一栏由写盘处独占而不是塞进 {@link LoadReport}：{@code LoadReport} 是 L1 定的制品行形状
     * （一件制品一行），而照装清单是**跨制品**的（一条缺失可以由多件制品声明），往里塞就得编一行制品。
     * 本仓库既有做法（{@code clauseGaps}、{@code clientDeclarations}）就是把这类数据挂在根对象的同级键上。
     *
     * <p>空表照写（空数组）：**空数组 = 我们算过、确实没有缺件**；整栏缺席 = 这一节没跑。
     * 两者在文件里必须能分开，否则「没缺件」与「没算」长得一样。
     */
    public static Optional<Path> write(
            LoadReport report,
            Set<String> delivered,
            Path gameDir,
            Consumer<String> ledger,
            Phase phase,
            RegistryBridge.Summary survey,
            ClientDeclarationsReport clientDeclarations,
            List<dev.unimute.depend.MissingDependencyPlan.Need> missingDependencies) {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(missingDependencies, "missingDependencies");
        Objects.requireNonNull(delivered, "delivered");
        Objects.requireNonNull(gameDir, "gameDir");
        Objects.requireNonNull(ledger, "ledger");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(clientDeclarations, "clientDeclarations");
        requireRefusedNotDelivered(report, delivered);
        Path target = gameDir.resolve(FILE_NAME);
        try {
            writeWithPhase(report, target, phase, survey, clientDeclarations, missingDependencies);
        } catch (IOException unwritable) {
            reportDefect(
                    HostFailure.REPORT_WRITE_FAILED,
                    "path=" + target.toAbsolutePath() + " reason=" + unwritable,
                    ledger);
            return Optional.empty();
        }
        ledger.accept("report-write ok path=" + target.toAbsolutePath()
                + " artifacts=" + report.artifacts().size() + " phase=" + phase.text()
                + " client-declarations=" + clientDeclarations.mods().size());
        return Optional.of(target);
    }

    /**
     * 这份文件是在哪一刻写的：玩家关窗口、强杀、崩在中途时，看这个字段就知道读到的是哪一段。
     *
     * <p>{@code loaded} = 加载阶段已结束、主循环还没开始（此时入口点计数与落地数可能还是 0，那是实情）；
     * {@code exited} = 主循环正常返回，计数补全；{@code shutdown} = 进程结束钩子里补写的最后一份。
     */
    public enum Phase {
        LOADED("loaded"),
        EXITED("exited"),
        SHUTDOWN("shutdown");

        private final String text;

        Phase(String text) {
            this.text = text;
        }

        /** JSON 里的取值；固定小写，不随语言环境变。 */
        public String text() {
            return text;
        }
    }

    /**
     * 写文件：正文仍由 {@link LoadReport#toJson()} 独占（那是明细的唯一来源），本方法只在外面加一个
     * {@code phase} 字段。**不加时间戳**——输出要保持可比，同一份输入必须给出同一个文件。
     */
    private static void writeWithPhase(
            LoadReport report,
            Path target,
            Phase phase,
            RegistryBridge.Summary survey,
            ClientDeclarationsReport clientDeclarations,
            List<dev.unimute.depend.MissingDependencyPlan.Need> missingDependencies) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        com.fasterxml.jackson.databind.node.ObjectNode root = report.toJson();
        root.put("phase", phase.text());
        // 客户端读数：与 stdout 摘要行同一批扫描对象（{@link ClientDeclarationLedger} 搬过来的，不是重算）。
        root.set("clientDeclarations", clientDeclarations.toJson());
        // 条款表取不到时的登记：没有这一栏，读的人分不清「每条 refusal 的 clause 都核对过」与「一条都没核对」。
        // 空数组 = 我们查过、没有缺口；整栏缺席 = 没人问过。两者必须能分开，所以无缺口时也写。
        root.set(
                "clauseGaps",
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .valueToTree(dev.unimute.contract.ClauseRegistry.unavailableGaps()));
        // 缺依赖的照装清单：空数组 = 我们算过、确实没有缺件。这一栏**永远写**，因为「没缺件」与「没算」
        // 在文件里必须能分开——前者是结论，后者是这一节没跑。
        root.set("missingDependencies", missingDependenciesJson(missingDependencies));
        // 同一对象的两处投影：日志那一行里的 path/landing 必须在文件里也读得到，
        // 否则「界面/文件说 X、日志说 Y」这种裂缝又回来了。
        if (survey != null) {
            root.put("path", survey.route().text());
            root.put("landing", survey.landing().text());
        }
        String body = new com.fasterxml.jackson.databind.ObjectMapper()
                .writerWithDefaultPrettyPrinter().writeValueAsString(root);
        // 先写同目录的临时文件再原子替换：`Files.writeString` 直接写目标，进程被强杀（点关闭、强杀、崩溃）
        // 就会在盘上留下半截 JSON，而读方（L6 的启动屏）只能在「读不出来」那一侧容忍——每次强杀都再生产一个坏文件，
        // 容忍永远追不上。临时文件必须在 finally 里删掉：失败路径不该把 .tmp 留在玩家的游戏目录里。
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, body, StandardCharsets.UTF_8);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * 照装清单的 JSON 形态：一条缺失一个对象，六栏齐全。
     *
     * <p>键名与 stdout 那一段**同一份来源**（{@link dev.unimute.depend.MissingDependencyPlan.Need}），
     * 这里只做搬运，不重新推导任何一栏——报表两处各算一遍，迟早一处说「未收录」、一处说「modrinth」。
     * 来源没有条目时 {@code source} 写 {@code null} 并保留 {@code sourceNote}（说明这一栏本应是什么），
     * 不许因为「没有来源」就把整个对象省掉：那会让这条缺失在文件里消失。
     */
    private static com.fasterxml.jackson.databind.node.ArrayNode missingDependenciesJson(
            List<dev.unimute.depend.MissingDependencyPlan.Need> needs) {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.node.ArrayNode rows = mapper.createArrayNode();
        for (dev.unimute.depend.MissingDependencyPlan.Need need : needs) {
            com.fasterxml.jackson.databind.node.ObjectNode row = rows.addObject();
            row.put("modId", need.missingModId());
            com.fasterxml.jackson.databind.node.ArrayNode requiredBy = row.putArray("requiredBy");
            for (dev.unimute.depend.MissingDependencyPlan.Requirer requirer : need.requiredBy()) {
                com.fasterxml.jackson.databind.node.ObjectNode each = requiredBy.addObject();
                each.put("artifact", requirer.artifact());
                each.put("modId", requirer.modId());
                each.put("version", requirer.version());
                each.put("kind", requirer.kind());
                each.put("range", requirer.range().orElse(null));
                each.put("pointer", requirer.pointer());
            }
            row.put("suggestedVersion", need.suggestedVersion());
            row.put("versionBasis", need.versionBasis());
            need.supply().ifPresentOrElse(
                    entry -> {
                        com.fasterxml.jackson.databind.node.ObjectNode source = row.putObject("source");
                        source.put("kind", entry.source().label());
                        source.put("projectId", entry.projectId());
                        source.put("versionId", entry.versionId());
                        source.put("version", entry.version());
                        source.put("fileName", entry.fileName());
                        source.put("sizeBytes", entry.sizeBytes());
                        source.put("sha256", entry.sha256());
                        entry.page().ifPresent(page -> source.put("page", page));
                    },
                    () -> row.putNull("source"));
            row.put("sourceNote", need.supplyNote());
            row.put("targetDirectory", need.targetDirectory());
            row.put("installLine", need.installLine());
        }
        return rows;
    }

    /** 不变式：写了 {@code REFUSED} 的制品必须确实没被交给加载器。 */
    private static void requireRefusedNotDelivered(LoadReport report, Set<String> delivered) {
        for (LoadReport.Artifact artifact : report.artifacts()) {
            if (artifact.verdict() == LoadReport.Verdict.REFUSED && delivered.contains(artifact.name())) {
                throw new IllegalStateException("报表把 " + artifact.name()
                        + " 写成 REFUSED，但它的类加载器已经建好、入口点也已经交给加载器执行："
                        + "REFUSED 严格等于「没进运行期」，写 REFUSED 的制品必须确实没被交给加载器");
            }
        }
    }

    /**
     * 已经进运行期的制品的结论：<b>这里不可能出现 {@code REFUSED}</b>。
     *
     * <p>用 L1 的「已交付」推导（{@link LoadReport.Artifact#deriveDelivered}）拿到结论。
     * 这里曾经是「推导出 REFUSED 就折成 UNKNOWN」：那个折法的代价是实测里 cloth_config 那种
     * 「入口点因缺垫片失败、游戏继续」被报表说成「算不清」——**它算得清，是把轴记错了**：
     * 进了运行期又有缺口是 {@code PARTIALLY_EFFECTIVE}，不是 {@code UNKNOWN}。
     */
    static LoadReport.Verdict verdictFor(List<LoadReport.Detail> details) {
        return LoadReport.Artifact.deriveDelivered(details);
    }

    /** 按已进运行期的语义建一行：{@code REFUSED} 永远不出现在这里，出现就补一行理由判成未知。 */
    /**
     * 报告里的身份三栏：id 与版本取转换结果（UMIR），**不回头再解析 jar**——那是第二个产出方。
     *
     * <p>作者与 id、版本同一个产地：IR 的 {@code Identity}（L2 把 Forge 的 authors 从「展示性留痕」
     * 移进了承载面）。三栏都从转换结果来，所以这里不带缺口码——只有真的缺字段时才该带。
     */
    private static LoadReport.Identity identityOf(UmIr.Mod mod) {
        return new LoadReport.Identity(
                mod.mod().id(),
                mod.mod().version(),
                mod.mod().authors(),
                null);
    }

    private static LoadReport.Artifact artifactOf(
            String name, LoadReport.Loader loader, List<LoadReport.Detail> details,
            LoadReport.Identity identity, String artifactFile) {
        LoadReport.Verdict verdict = verdictFor(details);
        List<LoadReport.Detail> reported = new ArrayList<>(details);
        if (verdict == LoadReport.Verdict.UNKNOWN
                && details.stream().noneMatch(item -> item.status() == LoadReport.StepStatus.UNKNOWN)) {
            reported.add(new LoadReport.Detail(
                    LoadReport.Kind.ARTIFACT,
                    name,
                    LoadReport.StepStatus.UNKNOWN,
                    null,
                    "已交给加载器，但没有任何一条注入或入口点落到生效状态（明细里全是「有意跳过」），"
                            + "所以不能判它生效"));
        }
        return new LoadReport.Artifact(name, loader, verdict, reported, identity, artifactFile);
    }

    /** 制品行的名字：模组 id（schema 保证非空），不是 jar 文件名。 */
    private static String artifactNameOf(UmIr.Mod mod) {
        return mod.mod().id();
    }

    /**
     * 一行一个名：裸 mod id 先到先得，撞名才带上外层 jar 文件名，再撞才加序号——**不许静默把两件的记录并成一行**。
     *
     * <p><b>同一个 mod id 可以合法地出现两次</b>：两件不同的 jar 各夹带同一份嵌套模块（{@code night-config}
     * 这类库被多件模组各带一份）时，转换会产出两个 {@code UmIr.Mod}，id 相同、{@code artifact.fileName()} 不同。
     * 随包依赖正常由 {@code Fold} 折进外层那一行；**能走到这里撞名的**，都是没有来源可折的独立单元
     * （夹带它的外层不在本次装载集里，或两件不同的外层文件声明了同一个 id），这时带上文件名区分，
     * 让「两件不同的东西」在报表里是两行而不是一行。
     *
     * <p>此前这里直接返回裸 id，于是整批装配在 {@code LoadReport} 的「一件制品一行」不变式上抛
     * {@code IllegalArgumentException}，托底 {@link #reportDefect} 再抛一次，20 件 Fabric 制品全部变成 `没跑起来`
     * （CI run 50606189131，`LOAD_NOT_RUN … 同一件制品在一份报表里只能出现一次: com_electronwill_night-config_core`）。
     */
    static String uniqueName(UmIr.Mod mod, Set<String> used) {
        return uniqueName(mod, used, Map.of());
    }

    /**
     * 同一个 id 的两行**都**带外层文件名（{@code baseCounts} 里那个裸名出现不止一次时）。
     *
     * <p>只给后到的那一条加后缀是不够的：报表里出现「mod」与「mod（b.jar）」时，第一行仍然指不明，
     * 玩家看到的还是「两个一样的名字里有一个带文件名的」。所以撞名的双方一起带。
     *
     * @param baseCounts 裸行名 → 本批出现次数（空表示不做双带，等价于旧行为）
     */
    static String uniqueName(UmIr.Mod mod, Set<String> used, Map<String, Integer> baseCounts) {
        String base = artifactNameOf(mod);
        boolean collides = baseCounts.getOrDefault(base, 1) > 1;
        if (!collides && used.add(base)) {
            return base;
        }
        String qualified = base + "（" + mod.artifact().fileName() + "）";
        String name = qualified;
        for (int n = 2; !used.add(name); n++) {
            name = qualified + "#" + n;
        }
        return name;
    }

    /** 取不到模组 id 时的可读形态：{@code 未声明 id（<jar 文件名>）}。 */
    static String undeclaredId(String fileName) {
        return UNDECLARED_ID_PREFIX + "（" + fileName + "）";
    }

    /** 来源格式 → 报表口径的加载器。判不出来就是 {@code UNKNOWN}，不猜。 */
    static LoadReport.Loader loaderOf(String sourceLoader) {
        return switch (sourceLoader.toLowerCase(Locale.ROOT)) {
            case LOADER_FABRIC -> LoadReport.Loader.FABRIC;
            case LOADER_FORGE -> LoadReport.Loader.FORGE;
            case LOADER_NEOFORGE -> LoadReport.Loader.NEOFORGE;
            default -> LoadReport.Loader.UNKNOWN;
        };
    }

    /**
     * 一条拒绝记录能指向哪些制品身份。
     *
     * <p>归因是 L1 的唯一证据形态，不在这里另判：单制品归因给它的模组标识，冲突归因给最小冲突集，
     * 加载器内部归因没有制品语义，退回 subject 去对行。
     */
    private static List<String> identitiesOf(LoadRefusal refusal) {
        return switch (refusal.attribution()) {
            case Attribution.SingleModArtifact single -> List.of(single.modId());
            // 身份表矛盾：责任方是声明的那一件制品（不是两侧），所以它的行与单制品缺陷同一形态。
            case Attribution.IdentityContradiction contradiction -> List.of(contradiction.modId());
            case Attribution.ConflictWitness conflict -> conflict.minimalConflictSet();
            // 环境缺件：它的行与单制品同一形态——声明方是我们能给出行归属的那一件；
            // 缺的那一件不在集合里，没有行可归（它的 id 已经写在理由里）。
            case Attribution.EnvironmentFact environment -> List.of(environment.modId());
            case Attribution.LoaderInternal internal -> List.of(refusal.subject());
        };
    }

    /** 首条拒绝的一行摘要：码 + 条款 + 条数，够人从报表跳到日志去对。 */
    private static String firstRefusalLine(List<LoadRefusal> refusals) {
        if (refusals.isEmpty()) {
            return "拒绝记录为空";
        }
        LoadRefusal first = refusals.get(0);
        return "首条 " + first.code() + " clause=" + first.clause() + "（共 " + refusals.size() + " 条）";
    }

    /**
     * 报告写不出来：一行台账（码 + 路径 + 原因），然后继续。
     *
     * <p>归 {@code LOADER_DEFECT}（{@link HostFailure#REPORT_WRITE_FAILED}）：写盘路径与序列化都是我们
     * 自己的装配，模组没参与这一步。写不出不报错，但绝不静默——这一行是「本次没有报表」的唯一证据。
     */
    private static void reportDefect(String code, String detail, Consumer<String> ledger) {
        ledger.accept("report-write FAILED code=" + code + " " + detail);
    }
}
