package dev.unimute.host;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.CrashDiagnostic;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.HostCodes;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.LoadReport;
import dev.unimute.failure.Refusals;
import dev.unimute.coexist.CoexistAlert;
import dev.unimute.coexist.CoexistConflictException;
import dev.unimute.coexist.CoexistMode;
import dev.unimute.coexist.CoexistPath;
import dev.unimute.coexist.CoexistStop;
import dev.unimute.host.builtin.BootstrapHook;
import dev.unimute.host.packs.PackStackState;
import dev.unimute.inject.InjectionEngine;
import dev.unimute.ir.UmIr;
import dev.unimute.boot.IdentityAnchors;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.preflight.host.NameQuery;
import dev.unimute.report.GapNotice;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 启动接缝：把**我们自己的类加载器**架在游戏主类前面，整条游戏生命周期都在它的 TCCL 里跑。
 *
 * <p>为什么需要它：{@code aa52b71a} 那次启动把参数原样交给原版的 {@code net.minecraft.client.main.Main}，
 * 于是注入管线一次都没执行（{@code injection applied} 0 条、零个 {@code UI_BUTTON_*} 码），
 * 游戏起来了但起它的不是我们。接缝就是把这条路堵死：主类只在本加载器里解析、只由它定义，
 * 参数原样透传，TCCL 从进入前设到进程结束。
 *
 * <p>三条边界写死在这里：
 *
 * <ol>
 *   <li><b>加载器不许提前关</b>：整个游戏生命周期都在它里面，任何 try-with-resources 都会让运行期
 *       的类解析在半路炸掉。本方法自己不开也不关它。</li>
 *   <li><b>参数原样透传</b>：不筛、不改、不补。启动器的参数里有 {@code --gameDir} 这类由玩家决定的位置，
 *       我们改一个字节就等于替玩家搬家。<b>游戏目录也不回退</b>：给了就用它，缺了就带码拒绝
 *       （{@code GAME_DIRECTORY_MISSING}），**不落进程当前目录**——同一个 CWD 起两次会把两份产物叠在一起，
 *       「这份报告属于哪一次启动」就再也答不出来。判据只有一处：{@link #gameDirFor}。</li>
 *   <li><b>一码一事实</b>：{@value HostCodes#HOST_LOADER_UNRESOLVED}（宿主加载器建不起来）/
 *       {@value HostCodes#SHIM_INSTALL_UNRESOLVED}（垫片装不进已建好的加载器）/
 *       {@value HostCodes#MOD_LOADER_UNRESOLVED}（模组类加载器建不起来）/
 *       {@value HostCodes#GAME_BINDING_UNRESOLVED}（游戏内加载期绑定建不起来）/
 *       {@value HostCodes#GAME_MAIN_ABSENT}（宿主加载器里解析不到主类）/
 *       {@value HostCodes#GAME_MAIN_NOT_INVOCABLE}（主类找到了但 {@code main} 不可调用）/
 *       {@value HostCodes#GAME_MAIN_THREW}（主类 {@code main} 抛出，带首帧）/
 *       {@value #INTERNAL_DEFECT}（我们自己的装配或记录被破坏）。</li>
 * </ol>
 *
 * <p>入口点的触发点也在这一层定：② 的钩子（{@code BootstrapHook}）装上了，就由
 * {@code Bootstrap.bootStrap()} 的 RETURN 触发；没装上则在调 {@code Main} 之前由我们反射引导一次，
 * 然后走同一个触发器（① 兜底）。引导状态是我们自己记的布尔，不从原版私有字段猜——猜错一次就是引导两遍。
 * 兜底失败各有一个码：{@value #BOOTSTRAP_FALLBACK_UNRESOLVED} / {@value #BOOTSTRAP_FALLBACK_THREW}。
 *
 * <p><b>接缝的顺序是固定的，且由本类自己走完</b>：
 *
 * <pre>
 *   建加载器 → 登记本次加载的入口点（记录表 entrypoints deferred pending=N）→ 调 Main
 *   → 游戏自己走到 Bootstrap.bootStrap() 的 RETURN → 点火（记录表 entrypoints ran=N）→ 核对 pending==ran
 *   → 落报告 {@code <gameDir>/unimute-report.json}（写不出只记录，不改变这次的判决）
 * </pre>
 *
 * <p>核对不是日志：两个数不相等就以 {@value HostCodes#ENTRYPOINT_PENDING_MISMATCH} 拒绝，绝不带着「一半入口点没跑」
 * 继续往下——那在玩家眼里是「模组装了却不生效」，而日志里两条数字挨着印出来，没人会去看。
 */
public final class HostLauncher {

    /**
     * 我们自己的装配或记录被破坏（报告来源没登记、拒绝判决却没有任何拒绝记录）。
     *
     * <p>不用 {@link HostCodes#HOST_LOADER_UNRESOLVED}：那会把「我们的前提被破坏」写进「加载器建不起来」那一栏，
     * 而玩家看到的就此变成一句他去查不了的话。
     *
     * <p>值只从 {@link CrashDiagnostic#CODE} 取，本处不再写第二份字面量：
     * 同一个码在两个文件里各定义一次，改名时会在报表里静默分叉成「未登记码」，
     * 而 {@code CodeTableUniquenessTest} 专门抓这一形态（本处曾各写一份字面量，被判红后归并到这里）。
     */
    public static final String INTERNAL_DEFECT = CrashDiagnostic.CODE;
    /**
     * 本次启动没有提供映射表：无法把 intermediary 名解析成官方名，游戏类改不出来。
     *
     * <p>为什么单独立一个码：裸 {@code NullPointerException} 在「三项同看」的判据里与「我们崩了」分不开
     * （退出码一样、都没有判决行），而这条其实是「我们知道缺什么」。归 {@code LOADER_DEFECT}：
     * 映射表由启动方提供，模组没参与这一步。
     */
    public static final String MAPPINGS_ABSENT = "MAPPINGS_ABSENT";
    /**
     * 能力数据不落盘：我们既没有写出点也没有读入点，任何一次存档重载都会把挂在物品/方块实体上的能力清零。
     *
     * <p>归 {@code LOADER_DEFECT} 一侧的债（模组没做错任何事），产出点在
     * {@code capabilityPersistenceGap(Set.of())}：容器真的注入过才产，否则本次启动没有能力可丢。
     * 归属分 {@code scope=host|artifact} 两级，默认宿主级——逐件归属等监听者→模组归属落地。
     * 同一条事实在启动摘要里另有一行 {@code capability-storage}——两处是同一件事的两个出口，
     * 不是两份判据（摘要给人看，记录表给统计用）。
     */
    public static final String CAPABILITY_PERSISTENCE_GAP =
            dev.unimute.failure.CapabilityGapCodes.Code.CAPABILITY_DATA_NOT_PERSISTED.code();

    /**
     * 「往原版类里补静态成员」这条路我们还没接：机制在（{@link StaticMemberPatch}），接线不在。
     *
     * <p>证据形态：{@code StaticMemberPatch.install(...)} 在产品里零调用点、全仓零实现，于是
     * {@code Installed.byClass} 永远是空表——上游补在原版类上的那些成员（{@code class_4696#getRenderLayers}
     * 这类）一个都不会长出来，需要它们的模组在链接期撞 {@code NoSuchMethodError}，而报错指向模组自己。
     *
     * <p>这不是死代码而是能力缺口：它必须出现在启动摘要「本次加载我们放弃了什么」里，否则
     * 「我们没做到」与「模组写错了」在日志上完全同形。接线（扫描声明 → 生成字节 → 装表）另立一件。
     *
     * <p>码已在 {@code CapabilityGapCodes} 登记（缺口家族、加载器自己的问题、默认 {@code scope=host}）：这里只引用，
     * 不再持字面量——同一枚码两处各持一份，改一次名就会静默分成两个值，报表会把其中一个算成「未登记码」。
     */
    public static final String STATIC_MEMBER_PATCH_UNAVAILABLE =
            dev.unimute.failure.CapabilityGapCodes.Code.STATIC_MEMBER_PATCH_UNAVAILABLE.code();
    /** ② 的钩子没装上，兜底也找不到原版引导类或它的 {@code bootStrap()V}：入口点没有可用的触发点。 */
    public static final String BOOTSTRAP_FALLBACK_UNRESOLVED = dev.unimute.failure.HostCodes.BOOTSTRAP_FALLBACK_UNRESOLVED;
    /** 兜底引导时原版 {@code bootStrap()} 自己抛了，证据带首帧。 */
    public static final String BOOTSTRAP_FALLBACK_THREW = dev.unimute.failure.HostCodes.BOOTSTRAP_FALLBACK_THREW;

    /** 游戏主类的官方（混淆/mojmap）内部名：接缝唯一的入口。 */
    static final String GAME_MAIN = "net/minecraft/client/main/Main";

    private HostLauncher() {}

    /**
     * 落 {@code <gameDir>/unimute-arbitration.txt}：界面上「本次启动说明」那一格读的就是它。
     *
     * <p>此前唯一的写方是 {@code LoaderMain} 这条验收入口，而产品走 {@code assemble}/{@code launch}——
     * 文件不存在，界面就读成「loader wrote no status」，玩家看到的是一句「加载器没说话」。
     * 这里与那条入口**同目录、同格式**：内容是 {@link ArbitrationSummary#playerLines}，没有发现时也写（clean 行），
     * 这样「没写」与「没发现」在文件层面就能分开。
     */
    /**
     * 裁决摘要落盘之后的通知：界面在启动早期就要读这一格，而文件是装配阶段才有的——
     * 那个「读早于写」只能靠写方在写完时叫醒读者来消，不能靠改文案。
     */
    private static volatile java.util.function.Consumer<Path> arbitrationWritten = file -> { };

    /** 登记裁决摘要写完之后的回调（界面重读用；只有一个读者，后登记者覆盖）。 */
    public static void onArbitrationWritten(java.util.function.Consumer<Path> sink) {
        arbitrationWritten = java.util.Objects.requireNonNull(sink, "sink");
    }

    /**
     * 落裁决摘要，并**把拦下启动的那几条交回来**。
     *
     * <p>为什么要有返回值：仲裁的结论此前只写进 {@code unimute-arbitration.txt} 和一行计数——
     * 而「哪几条把启动拦下了」是我们放弃加载的直接原因，它必须和放弃清单进同一份事实
     * （{@link AbandonedFacts}），否则摘要会说「没放弃任何东西」而游戏其实没起来。
     *
     * <p><b>写不出来不算接缝失败</b>：落盘交给 {@link ArbitrationFile}，那里只记码
     * （{@link HostFailure#ARBITRATION_SUMMARY_UNWRITABLE}）与一行台账，不抛 {@link IOException}——
     * 这个方法此前声明 {@code throws IOException}，于是一份写不下去的文本被入口折成
     * {@code LIBRARY_JAR_UNUSABLE}，玩家看到的是「某个库 jar 坏了」。拦截清单不依赖这份文件，
     * 所以它照样原样返回，启动照常继续。
     *
     * @return 每条被拦下的结论一行原文；没有拦截时为空
     * @throws LaunchRefused 缺 {@code --gameDir} 或裁决表读不出来（裁决本身拒了，与写盘无关）
     */
    public static List<String> writeArbitrationFile(
            List<String> gameArgs, List<Path> modJars, List<UmIr.Mod> mods, Consumer<String> out)
            throws LaunchRefused {
        Path gameDir = gameDirFor(gameArgs);
        Path modsRoot = modJars.isEmpty() ? gameDir.resolve("mods") : modJars.get(0).toAbsolutePath().getParent();
        Map<String, Path> byFileName = new java.util.TreeMap<>();
        for (Path jar : modJars) {
            byFileName.put(jar.getFileName().toString(), jar);
        }
        dev.unimute.host.arbitration.LaunchArbitration.Inputs inputs =
                new dev.unimute.host.arbitration.LaunchArbitration.Inputs(
                        modsRoot,
                        Path.of("rules/compat-families.json"),
                        Path.of("rules/overlap-scope.json"),
                        injectionSurfaceFor(gameDir),
                        Path.of("contracts/domain-ledgers.json"),
                        gameDir.resolve("config/unimute")
                                .resolve(dev.unimute.host.arbitration.LaunchArbitration.CHOICES_FILE));
        for (Path table : List.of(inputs.rules(), inputs.overlapScope(), inputs.domainLedger())) {
            out.accept("arbitration table " + dev.unimute.paths.ShippedData.logicalOf(table)
                    + " source=" + dev.unimute.paths.ShippedData.sourceOf(table));
        }
        dev.unimute.host.arbitration.LaunchArbitration.Prepared prepared =
                dev.unimute.host.arbitration.LaunchArbitration.prepare(
                        inputs, dev.unimute.host.arbitration.ArbitrationArtifact.fromIr(mods, byFileName),
                        List.of(), java.time.Instant.now());
        Path file = gameDir.resolve("unimute-arbitration.txt");
        java.util.Optional<Path> written = ArbitrationFile.write(file, String.join(System.lineSeparator(),
                dev.unimute.host.arbitration.ArbitrationSummary.playerLines(
                        prepared.result(), dev.unimute.host.arbitration.ArbitrationSummary.Text.EN)), out);
        // 只有真写下去了才叫醒读者：拿一个不存在的路径去读，界面那一格会多出一条「读不出来」的账。
        written.ifPresent(path -> {
            out.accept("arbitration file=" + path + " findings=" + prepared.result().findings().size());
            arbitrationWritten.accept(path);
        });
        List<String> blocked = new ArrayList<>();
        for (dev.unimute.host.arbitration.ArbitrationFinding finding : prepared.result().blockingFindings()) {
            blocked.add("arbitration BLOCKED " + finding.kind() + " subject=" + finding.subject()
                    + " 证据=" + String.join(" | ", finding.evidence()) + " 怎么改=" + finding.remedy());
        }
        return List.copyOf(blocked);
    }

    /**
     * 注入面目录的默认位置：**游戏目录里**，不是进程当前目录。
     *
     * <p>原先这里是 {@code Path.of("preflight/injection-surface")}——那是「工作目录就是仓库根」的假设，
     * 发行件在玩家机器上永远没有这个目录，于是全局影响这一路判据从不生效，而日志只说「未提供开关」。
     * 注入面是**本次启动算出来的产物**，它的自然位置就是游戏目录；写成当前目录的相对路径，
     * 等于把「这次算的」和「上次别处留下的」混成同一个槽。
     */
    private static Path injectionSurfaceFor(Path gameDir) {
        return gameDir.resolve("preflight/injection-surface");
    }

    /**
     * 游戏目录：**只认命令行给的 {@code --gameDir}**，缺了就带码拒绝。
     *
     * <p>此前这里回退 {@code Path.of(".").toAbsolutePath()}，于是运行期产物（{@code unimute-report.json}、
     * 崩溃报告、模组配置、界面缓存）落到**进程当前目录**：同一个 CWD 起两次，两份输出叠在一起，
     * 「这份报告是哪一次启动的」就再也答不出来——而报告正是我们判断误归因的唯一入口。
     * 182 用 {@code .gitignore} 兜了一手，那是治表：真正的修法是**不接受缺参**。
     *
     * <p>码用 {@code BootCode.GAME_DIRECTORY_MISSING}（语义唯一匹配：「游戏目录不存在，命令行
     * {@code --gameDir} 不允许由我们代建"）。不新登一枚同义码：同一件事两个码，报表按码聚合时会分叉。
     * {@code host} 已经在别处引用 {@code dev.unimute.boot.*}（{@code ClientBrand}、{@code HealthMonitor}、
     * {@code HostClassLoader}），这一处不引入新的依赖方向。
     */
    /**
     * 七来源快照 + 被服务类的引用解析（CREW 23）。
     *
     * <p>前置：宿主加载器已建好——快照描述的是它此刻的可见面。被服务的类 = 注入产物 + 模组类表，
     * 也就是「我们即将交给游戏的东西」；不在这一集里的原版/库类只当来源，不当引用者。
     */
    private static ClassReferenceSweep.Result sweepClassReferences(
            LoaderPipeline.Verdict.Planned planned,
            InjectionWiring.Applied injection,
            Path hostJar,
            List<Path> libraries,
            Map<String, Path> jarsByFileName) {
        Map<String, byte[]> served = new LinkedHashMap<>(injection.transformedClasses());
        for (String internal : planned.classSet().internalNames()) {
            byte[] bytes = planned.classSet().bytesOf(internal);
            if (bytes != null) {
                served.putIfAbsent(internal, bytes);
            }
        }
        ClassReferenceSweep.Snapshot snapshot = ClassSpaceAssembly.snapshot(
                hostJar, libraries, served, List.copyOf(jarsByFileName.values()), Map.of());
        List<ClassReferenceSweep.Referrer> referrers = new java.util.ArrayList<>();
        for (Map.Entry<String, byte[]> entry : served.entrySet()) {
            referrers.add(new ClassReferenceSweep.Referrer(entry.getKey(), true,
                    ClassReferenceSweep.referencesOf(entry.getValue())));
        }
        return ClassReferenceSweep.sweep(snapshot, referrers, "");
    }

    /**
     * 游戏目录的唯一判决点：三态各自一枚码，**不折成一枚**。
     *
     * <p>「没给」与「给了但读不懂」是两件事：前者缺参数，后者参数本身是坏的（Windows 上含 {@code :}、
     * {@code *}、NUL 的串）。把它们折成同一个结局，玩家会按错的那条去改——而 {@code LoadReportWriter.gameDirOf}
     * 此前连异常都没接，从旁路入口走时同一个坏参数会变成一次未捕获异常（exit 3「加载器崩了」），
     * 与引导链那一侧的 exit 2「参数错」对不上。所以判据只在这里、只按三态走。
     */
    static Path gameDirFor(List<String> gameArgs) throws LaunchRefused {
        return switch (LoadReportWriter.gameDirChoice(gameArgs)) {
            case LoadReportWriter.GameDirectory.Given given -> given.path();
            case LoadReportWriter.GameDirectory.Absent absent -> throw new LaunchRefused(
                    dev.unimute.boot.BootCode.GAME_DIRECTORY_MISSING.name(),
                    "缺 --gameDir：运行期产物（unimute-report.json、崩溃报告、模组配置）会落到进程当前目录，"
                            + "这会让两次运行共用同一份输出、分不清哪份报告属于哪一次启动；"
                            + "请在命令行给出 --gameDir",
                    null);
            case LoadReportWriter.GameDirectory.Unparsable unparsable -> throw new LaunchRefused(
                    // 参数错就是参数错：与引导链那一侧的 exit 2 同码同档，不许在这里长出一枚「路径坏了」的新码。
                    dev.unimute.boot.BootCode.USAGE.name(),
                    "--gameDir 的值不是一条合法路径：" + unparsable.rawValue()
                            + "（" + unparsable.cause().getMessage() + "）；"
                            + "原样透传、不替玩家改，请修正启动参数里的这一段",
                    unparsable.cause());
        };
    }

    public static final class LaunchRefused extends Exception {

        private static final long serialVersionUID = 1L;

        private final String code;
        private final FailureKind kind;
        private final List<String> parties;

        LaunchRefused(String code, String evidence, Throwable cause) {
            this(code, evidence, cause, FailureKind.LOADER_DEFECT, List.of());
        }

        LaunchRefused(String code, String evidence, Throwable cause, FailureKind kind) {
            this(code, evidence, cause, kind, List.of());
        }

        /**
         * 带「参与方」的拒绝：冲突类必须能指认到**具体两侧**（{@code a.jar} 与 {@code b.jar}），
         * 否则日志上只有一句「撞车了」，读的人不知道该卸哪一个。
         *
         * @param parties 参与方：冲突两边、或同一 id 的两件制品；不是冲突时为空
         */
        LaunchRefused(String code, String evidence, Throwable cause, FailureKind kind, List<String> parties) {
            super(code + ": " + evidence, cause);
            this.code = code;
            this.kind = Objects.requireNonNull(kind, "kind");
            this.parties = List.copyOf(Objects.requireNonNull(parties, "parties"));
        }

        public String code() {
            return code;
        }

        /**
         * 参与方（冲突两边 / 同一 id 的两件制品）：装配出口把它写进拒绝行。
         *
         * <p>为什么它必须结构化地留在这里，而不是留在 {@code detail} 那句话里：那句话是给人读的，
         * 里面既有参与方也有理由，事后从字符串里切「哪两件」迟早出错。两件制品名是机器要用的字段，
         * 产出点本来就手里有（{@code ConflictWitness#minimalConflictSet}）。
         */
        public List<String> parties() {
            return parties;
        }

        /**
         * 从一条拒绝记录里取参与方：只有**冲突见证**带「互不相同的两个以上制品」，
         * 其余归因（单件制品 / 加载器自身 / 环境）没有「两边」可言，返回空。
         */
        public static List<String> partiesOf(dev.unimute.failure.LoadRefusal refusal) {
            if (refusal != null
                    && refusal.attribution() instanceof dev.unimute.failure.Attribution.ConflictWitness witness) {
                return List.copyOf(witness.minimalConflictSet());
            }
            return List.of();
        }

        /**
         * 三分法标签。接缝上的失败默认归加载器缺陷：薄启动之外的一切都是我们自己的装配（加载器、类表、注入、
         * 登记记录表），证据不足时归 {@code LOADER_DEFECT} 而不是推给模组（规则 3：不确定就默认拒绝）。
         */
        public FailureKind kind() {
            return kind;
        }

        /**
         * 归属 → 判决行 {@code subject=} 那一格：**只有这一张表**，入口与装配面读同一份。
         *
         * <p>为什么必须由归属算，而不能由码名算：{@code LaunchRefused} 的归属是**抛出点**给的证据
         * （{@code AT} 冲突记 {@code MOD_CONFLICT}、模组 id 重名记 {@code MOD_DEFECT}），而入口只拿码串
         * 去问 {@code BootJudgement.layerOf}——那一层回答的是「崩/拒在哪一层」（{@code game-main} /
         * {@code host-loader} / {@code boot}），它**答不出**「是不是两件模组撞了」——于是「两件模组撞车」
         * 在判决行上会变成「加载器坏了」，玩家根本看不到是哪两件。
         * 两个问题的答案分别是「哪一层」与「谁的锅」，各有一张表，不互相顶替。
         *
         * <p>四个值各有排查入口：{@code host-loader}（我们的装配）、{@code mod-artifact}（单件制品内部）、
         * {@code mod-conflict}（两件撞车，两边都要点出来）、{@code install}（这一次装了哪些件）。
         * 用 switch 表达式而不是查表：{@link FailureKind} 新增一档时这里**编译不过**，这张表不可能悄悄缺一行。
         *
         * <p>调用方约定：先取 {@link #kind()}（异常对象就在手里），**不要**再按码名重算归属。
         */
        public static String subjectOf(FailureKind kind) {
            Objects.requireNonNull(kind, "kind");
            return switch (kind) {
                case LOADER_DEFECT -> "host-loader";
                case MOD_DEFECT -> "mod-artifact";
                case MOD_CONFLICT -> "mod-conflict";
                case ENVIRONMENT -> "install";
            };
        }
    }

    /**
     * 用我们的加载器拉起客户端。
     *
     * @param gameArgs 启动参数，原样透传给主类 {@code main}
     * @param hostJar  客户端 jar（给了 {@code mappings} 时是官方混淆名）
     * @param mappings official→intermediary 的 Tiny v2 映射；不为 {@code null} 时宿主类会被改写成 intermediary
     * @param libraries 第三方库 jar：游戏类的父链、帧计算与 {@code ClassLoader} 的父范围都要它
     * @param modJars  待加载的模组 jar；零个是合法调用（只加载宿主类与内置注入源）
     * @throws LaunchRefused 接缝上的失败之一（码见本类常量），带证据：加载器/主类/兜底/入口点记录表不齐
     * @throws IOException   <b>只表示输入不可读</b>（坏 jar、坏映射表），由调用方按 {@code LIBRARY_JAR_UNUSABLE} 处理。
     *                       运行期产物写不出来**不走这条**：裁决摘要记 {@link HostFailure#ARBITRATION_SUMMARY_UNWRITABLE}、
     *                       报表记 {@link HostFailure#REPORT_WRITE_FAILED}，两者都在原地留账后继续启动
     */
    public static void launch(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars)
            throws LaunchRefused, IOException {
        launch(gameArgs, hostJar, mappings, libraries, modJars, false, System.out::println);
    }

    /**
     * 接缝本体，并带上玩家的严格模式（{@code --strict}）。
     *
     * <p><b>为什么这个布尔必须由接缝的调用方（引导层）给，而不是宿主自己判。</b>严格与否是玩家的选择：
     * 「这份配置要求至少几处匹配」（{@code defaultRequire}）是模组的声明，跟玩家要不要冒险是两件事。
     * 宿主从别的数去推，就等于替玩家做了决定——而结局是整件被拒，日志里只会写「缺口」，写不出「谁开的严格模式」。
     *
     * @param strict 玩家的 {@code --strict}；{@code false} 是默认（缺口逐条打印、继续加载）
     */
    public static void launch(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            boolean strict)
            throws LaunchRefused, IOException {
        launch(gameArgs, hostJar, mappings, libraries, modJars, strict, System.out::println);
    }

    /**
     * 接缝本体，报告落点由调用方给：生产是 {@code System.out}，夹具收进列表。
     *
     * <p>为什么把落点做成参数而不是写死 {@code System.out}：{@code launch} 在夹具里没法跑到起游戏那一步
     * （那需要一份真实的客户端 jar），但「摘要里有没有那几行」必须能在不起游戏的情况下验。这与
     * {@link #seamedRun} 的包内可见同一个理由：验的是事实，不是推断。
     */
    static void launch(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        launch(gameArgs, hostJar, mappings, libraries, modJars, false, out);
    }

    /**
     * 装配到「装载阶段结束、报告已落 {@code phase=LOADED}」为止，**不调游戏主类**。
     *
     * <p><b>为什么这个入口必须存在，而且必须与 {@link #launch} 共用同一段代码</b>：装载面的验收要读的正是
     * 那份 {@code LoadReport}，而报告本来就产生在起游戏之前。此前这段装配只有 {@code launch} 一个出口，
     * 于是「验收走的路」只能要么真起一次 MC、要么另写一条装配（镜像入口——那正是本项目反复吃亏的形态）。
     * 现在 {@code launch} = {@code assemble} + {@link #seamedRun} + {@code invokeMain}，验收与游戏读的是同一段装配。
     *
     * <p>返回值里的 {@link Assembly#report()} 与运行期落盘的那一份**同类型同语义**（同一个 {@code LoadReport}
     * 来源求值出来的对象），不是为验收造的瘦身版。
     *
     * @throws LaunchRefused 接缝上的失败之一（码见本类常量）；缺外部依赖时同样带码，不静默
     */
    public static Assembly assemble(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            boolean strict,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        return assemble(gameArgs, hostJar, mappings, libraries, modJars, strict, null, out);
    }

    /**
     * 同上，另带**目标命名空间**（{@code LoaderMain --target-namespace} 那一个开关）。
     *
     * <p>为什么要这个重载：装载面验收要与计划面对齐，而计划面是逐件按制品声明喂命名空间的
     * （forge/neoforge 面制品写的是 mojmap 名）。不喂它时，装载面会在这些制品上少一层成员投影，
     * 缺口码分布就与计划面不可比——那时两栏只能看方向，不能下结论。
     *
     * @param targetNamespace 模组把目标名写在哪个命名空间；{@code null} 或 {@code intermediary} 与不带这个开关等价
     */
    public static Assembly assemble(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            boolean strict,
            String targetNamespace,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        return assemble(gameArgs, hostJar, mappings, libraries, modJars, modJars, strict, targetNamespace, out);
    }

    /**
     * 同上，另带**提供方清单**（判定集合与提供方集合分开）。
     *
     * <p>为什么要分开：逐件面判一件时，它的提供方常常在别的件里（同一批的其余制品，或它们夹带的模块）。
     * 不给这份清单，「提供方不在本次判定集合里」就只能记成「没人提供」——玩家装了 fabric-api 却被告知
     * 「没装必需依赖」，那句话是假的。{@code inventory} 的件只当提供方：不判、不进 {@code LOAD_ARTIFACT}、
     * 不进分母（细节见 {@link LoaderPipeline#convert(List, List)}）。
     *
     * @param inventory 只当提供方的制品；传 {@code modJars} 与不传这个开关等价
     */
    public static Assembly assemble(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            List<Path> inventory,
            boolean strict,
            String targetNamespace,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        Prepared prepared = prepare(
                gameArgs, hostJar, mappings, libraries, modJars, inventory, strict, targetNamespace, out);
        ReportSource reportSource = prepared.reportSource();
        IntermediaryNames names = prepared.names();
        Map<String, byte[]> hostClasses = prepared.hostClasses();
        Map<String, byte[]> classTable = prepared.classTable();
        LoaderPipeline.Verdict.Planned planned = prepared.planned();
        Map<String, Path> jarsByFileName = prepared.jarsByFileName();
        List<String> arbitrationBlocked = prepared.arbitrationBlocked();
        List<LoadRefusal> partialRefusals = prepared.partialRefusals();
        InjectionWiring.Applied injection = prepared.injection();
        List<String> indexLines = prepared.indexLines();
        LoaderPipeline pipeline = prepared.pipeline();

        // 看门狗：打开客户端 jar 这一段——它是整个引导链里最可能卡住的一段（几万条类级行 + AT 解析）。
        WatchdogHooks.stage("STAGE_CLIENT_JAR",
                "hostJar=" + hostJar.getFileName() + " libraries=" + libraries.size(), classTable.size());
        // 注入产物按**归属**切开：宿主类交给宿主加载器，模组自有类交给各自的模组加载器。
        // 不切开就是本缺陷的原形——整张表只交给宿主加载器，而模组类走 child-first 读 jar 原字节，
        // 于是「算出来了、记了 APPLIED、字节没人装」。判据在类集合（本次加载的全部制品类）上，
        // 不在命名空间前缀上：模组可以打任何包名。
        Map<String, byte[]> modClassProducts = new LinkedHashMap<>();
        Map<String, byte[]> hostClassProducts = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> product : injection.transformedClasses().entrySet()) {
            if (planned.classSet().find(product.getKey()).isPresent()) {
                modClassProducts.put(product.getKey(), product.getValue());
            } else {
                hostClassProducts.put(product.getKey(), product.getValue());
            }
        }
        out.accept("injection class-products host=" + hostClassProducts.size()
                + " mod=" + modClassProducts.size()
                + "（模组自有类的那一份交给各自的模组加载器定义；宿主那一份交给宿主加载器）");
        HostClassLoader loader;
        try {
            loader = HostClassLoader.openRemapped(hostJar, hostClassProducts, names, libraries);
        } catch (IOException | RuntimeException | LinkageError unusable) {
            throw new LaunchRefused(HostCodes.HOST_LOADER_UNRESOLVED, "宿主加载器建不起来: " + unusable, unusable);
        }
        // 放宽（AW + AT 的同一份计划）必须在**任何宿主类被定义之前**落到视图上：装载面不定义那些原版类，
        // 只有提前落地才让「声明了多少、落了多少」在装配阶段就有读数，而不是恒为 applied=0。
        out.accept("host view prepared classes=" + loader.prepareHostView()
                + "（装配期已把放宽与接口注入落到宿主自己的类视图上；运行期定义的也是这一份）");
        // 整个游戏生命周期都在这个 TCCL 里：不关、不恢复。恢复成父加载器会让运行期后加载的类
        // 走回原版字节，等于接缝只在前几秒存在。
        Thread.currentThread().setContextClassLoader(loader);
        // 「不许缺类」（CREW 23）：装载结束后一次性取类空间快照，再把被服务类的类型引用逐个解析。
        // 快照而不是实时查加载器：清单要进报告、要能被人复算，实时查会让同一个制品两次跑出两份清单。
        ClassReferenceSweep.Result classReferences =
                sweepClassReferences(planned, injection, hostJar, libraries, jarsByFileName);
        ClassReferenceSweep.publish(classReferences);
        for (String line : classReferences.lines()) {
            out.accept(line);
        }
        if (!classReferences.clean()) {
            HostBridge.recordGap(ClassReferenceSweep.CLASS_REFERENCE_UNRESOLVED, "类引用",
                    classReferences.unresolved() + " 个类型在运行期类空间里解析不到（逐条见 class-reference 行）",
                    HostBridge.ATTRIBUTION_OURS);
        }
        HostLoaderHandle.set(loader);
        try {
            ForgeCompat.install();
            FabricCompat.install();
        } catch (RuntimeException | LinkageError unusable) {
            throw new LaunchRefused(HostCodes.SHIM_INSTALL_UNRESOLVED, "兼容垫片装不进宿主加载器: " + unusable, unusable);
        }

        Class<?> mainClass;
        Method main;
        String intermediaryName = names.mapClass(GAME_MAIN);
        try {
            mainClass = Class.forName(intermediaryName.replace('/', '.'), false, loader);
        } catch (WrittenBytecodeVerification.WrittenBytecodeInvalid invalid) {
            throw new LaunchRefused(invalid.code(), invalid.detail(), invalid);
        } catch (ClassNotFoundException | LinkageError absent) {
            throw new LaunchRefused(HostCodes.GAME_MAIN_ABSENT,
                    GAME_MAIN + " → " + intermediaryName + " 在宿主加载器里不存在: " + absent, absent);
        }
        try {
            main = mainClass.getMethod("main", String[].class);
        } catch (NoSuchMethodException absent) {
            throw new LaunchRefused(HostCodes.GAME_MAIN_ABSENT,
                    mainClass.getName() + " 没有 public static void main(String[]): " + absent, absent);
        }
        // 入口点必须在原版引导之后才跑，而 Main 自己会调 Bootstrap.bootStrap()——所以触发点只有两个：
        // ② 的 RETURN 注入（装上了就什么都不做，等它来触发），或这里在调 Main 之前自己引导一次（① 兜底）。
        // 登记与点火之间的顺序由 seamedRun 一处写死，launch 不自己排第二遍。
        Map<String, ModClassLoader> modLoaders;
        try {
            ContainerChoices.Choice normalChoice = ContainerChoices.resolver(
                    gameDirFor(gameArgs), LaunchChoice.installed(), strict);
            CoexistPath coexistPath = CoexistPath.open(
                    planned.mods(), jarsByFileName, CoexistMode.fromProcess(gameArgs),
                    CoexistAlert.installed().orElseGet(CoexistAlert::noDisplay), out);
            ContainerChoices.Choice choice = coexistChoice(coexistPath, normalChoice);
            modLoaders = HostRunner.openModLoaders(
                    planned.mods(), jarsByFileName, loader, planned.classSet(), choice, modClassProducts,
                    coexistPath.roomModIds());
        } catch (CoexistConflictException conflict) {
            CoexistStop stop = conflict.stop();
            throw new LaunchRefused(stop.refusal().code(), conflict.line(), conflict,
                    stop.refusal().kind(), stop.finding().minimalSet());
        } catch (ContainerChoices.Unreadable unreadable) {
            // 我们自己的选择记录坏了：不沿用半份记录、也不替玩家决定，带码拒绝并把文件路径印出来。
            throw new LaunchRefused(LaunchChoice.UNAVAILABLE, unreadable.getMessage(), unreadable,
                    FailureKind.LOADER_DEFECT);
        } catch (HostRunner.DuplicateModIdUnits duplicate) {
            // 同一个 id 的多份 payload 不同：容器只有一个，这是判定（重复声明），不是装配失败。
            // 落到下面的通用兜底会把它记成 HostCodes.MOD_LOADER_UNRESOLVED——那读起来像「我们建不起加载器」，
            // 而事实是这件制品自己的两个副本冲突。
            // 同一 id 的两件制品也是「参与方」：出口行要能点名这两件，否则玩家不知道删哪一个。
            throw new LaunchRefused(duplicate.code(), duplicate.getMessage(), duplicate, FailureKind.MOD_DEFECT,
                    duplicate.parties());
        } catch (IOException | RuntimeException | LinkageError unusable) {
            throw new LaunchRefused(HostCodes.MOD_LOADER_UNRESOLVED, "模组类加载器建不起来: " + unusable, unusable);
        }
        EntrypointArgumentProvider arguments = ForgeEntrypointArguments.combined(
                NeoForgeEntrypointArguments.declared(), ForgeEntrypointArguments.on(loader));
        EntrypointInvoker invoker = new EntrypointInvoker(arguments);
        // 扫描一次，两处共用：摘要行与加载期绑定读的是同一份 declarations（`sites` 是同一个 Scan 对象），
        // 不另算一份，否则「行上的数」与「绑定用的数」会各说各话。
        Map<String, HostRunner.ModDeclarations> declarations;
        HostRunner.GameBinding binding;
        List<HostRunner.Gap> subscriberGaps;
        try {
            declarations = HostRunner.declarationsOf(planned.mods(), jarsByFileName);
            // `@Mod.EventBusSubscriber` 的**发现与注册**：Forge 最常见的订阅写法此前一条也收不到事件
            // （全仓没有任何代码登记这些类，而扫描结果只喂了报告）。登记必须在入口点之前、模组类加载器建好之后：
            // 上游也是模组构造期完成登记，而 FMLCommonSetupEvent 紧接着就要投递。
            subscriberGaps = EventBusSubscribers.register(
                    planned.mods(), declarations, modLoaders, true, out);
            // 游戏目录用**判决过的那一份**（{@link Prepared#gameDirectory}）：这里再取一次就得再 `orElse(null)`，
            // 而「拿不到就传 null」会把上面已经判过的缺失悄悄放过去——同一个参数两种结论。
            binding = HostRunner.bindInGame(planned.mods(), declarations, modLoaders, jarsByFileName,
                    prepared.gameDirectory(), arguments, planned.classSet());
        } catch (IOException | RuntimeException | LinkageError unusable) {
            throw new LaunchRefused(HostCodes.GAME_BINDING_UNRESOLVED, "游戏内加载期绑定建不起来: " + unusable, unusable);
        }
        // 模组配置：目录是 <游戏目录>/config（上游 FMLPaths.CONFIGDIR 同一位置），读盘时机是「入口点全部跑完」
        // ——模组要到自己的构造器里才 registerConfig，早了记录表是空的。两处装配都放在这一层：
        // PendingEntrypoints 与 HostRunner 会被「编译视图生成器」的闭包带进另一条 classpath 编译，
        // 在那条 classpath 上没有 nightconfig，直接引用会把整族拖进去而 compileAtgenJava 当场红。
        ModConfigLoading.bindGameDir(prepared.gameDirectory());
        PendingEntrypoints.onEntrypointsFinished(ModConfigLoading::afterEntrypoints);
        // Forge 线的注册表解冻窗口：入口点就是模组构造（CONSTRUCT），上游在构造期到落地结束之间让原版
        // MappedRegistry 处于解冻状态（GameData.unfreezeData → postRegisterEvents → freezeData）。游戏路径在这里
        // 装「入口点开跑前开窗」的钩子（命令行路径由 HostRunner#execute 自己开）；关闭点在 RegistryBridge#land
        // 的 finally（落地完成即重新冻结，之后普通写入仍被原版冻结判据拒绝）。只对含 Forge 线制品的加载装。
        if (anyForgeLine(planned.mods())) {
            final HostClassLoader windowLoader = loader;
            PendingEntrypoints.onBeforeEntrypoints(() -> ForgeRegistryWindow.openForConstruct(windowLoader));
        }
        // 事实到这里就齐了（注入记录表 + 适配面缺口），**必须在第一次要报告之前**交给已登记好的来源：
        // 标题屏要读的数字与落盘写的是同一个对象，两边各算一遍就是「界面说 0 项、文件里 3 条」的土壤。
        // 适配面的缺口（认不出的注册/订阅/钩子形态）与注入面的缺口进同一份报告：
        // 「缺口是债」这条要求只认一个地方能查到全部债，分两个来源就没人能数清。
        List<HostRunner.Gap> adapterGaps = new ArrayList<>(subscriberGaps);
        adapterGaps.addAll(binding.gaps());
        // 空集合 = 归属暂时算不出来（宿主级）；接入监听者→模组归属后只改这个实参。
        List<HostRunner.Gap> capabilityGaps = capabilityPersistenceGap(Set.of());
        // 绑定阶段的逐条失败（同模组重复注册 / 重复订阅 / 重复客户端钩子）：这些制品**已经在运行期**——
        // 上面的模组类加载器建好了、入口点也登记了，所以它们**不许**进 partialRefusals 那条「没进运行期」的通道：
        // 写盘前的不变式 requireRefusedNotDelivered 见到「REFUSED 且已交付」会直接抛，于是任何有重复注册的模组
        // 都会把整场启动打成 EXIT=3「加载器崩了」，而真因只是模组自己写重了一条。
        // 正确的那一栏是「已交付 + 部分生效」：报告里它们仍是进运行期的一行（结论 PARTIALLY_EFFECTIVE），
        // 每条失败进缺口记录表——启动摘要的 abandoned 一节、unimute-report.json、Mods 屏读的是同一份明细，
        // 所以「玩家会看到什么」在这里只印一行指路，不另写一份文案。
        List<LoadRefusal> bindingFailures = binding.failures();
        if (!bindingFailures.isEmpty()) {
            out.accept("game-binding failures=" + bindingFailures.size() + " codes="
                    + bindingFailures.stream()
                            .map(LoadRefusal::code)
                            .distinct()
                            .sorted()
                            .collect(java.util.stream.Collectors.joining(","))
                    + "（制品已放行、启动不中止：游戏照常进；重复的那几项只生效先声明的一份，其余功能不受影响"
                    + "（结论 PARTIALLY_EFFECTIVE，逐条在报告的 artifacts 段与 abandoned 段）");
        }
        reportSource.partialRefusals(partialRefusals);
        reportSource.deliveredFailures(bindingFailures);
        // 五路事实在这里合成**一批**，并且当场断言 declared == carried + refused + absent。
        // 此前只有注入记录表/适配面/落地这三路进得去，`pipeline.unmappedDebts()` 与 `abandonedInjections()`
        // ——「我们摘掉了一整块 mixin 配置继续加载」的那两路——在产品面零读者：玩家少一整块功能，
        // 而摘要 / unimute-report.json / Mods 屏三处都说「没放弃任何东西」。合成点只有一个，就在这一行。
        List<HostRunner.Gap> hostGaps = combine(injection.gaps(), adapterGaps, capabilityGaps,
                nestedGaps(pipeline.nestedNotes(), planned.mods()));
        AbandonedFacts abandoned = AbandonedFacts.of(
                pipeline, planned.mods(), hostGaps, InterfaceInjection.absenceReason(), arbitrationBlocked);
        out.accept(abandoned.accounting().line());
        for (String line : abandoned.groupLevel()) {
            // 归不到制品的按既有口径照打一行、不塞进行里（模型只有制品行，编一行等于让报表说不存在的事）。
            // 断言保证「照打」的是全集而不是残渣。
            out.accept("abandoned-unattributed " + line);
        }
        reportSource.facts(
                planned.mods(),
                injection.ledger(),
                PendingEntrypoints::outcomesSnapshot,
                abandoned.reportable(),
                pipeline.nestedOrigins());
        // 「缺依赖怎么装」紧跟在「放弃了什么」之后：上面那一节说的是我们少了什么，这一节说的才是玩家能做什么。
        // 清单在这里算一次、装进快照，之后每一次写报告都读同一份（{@link MissingDependencyLedger}）。
        reportMissingDependencies(
                dev.unimute.depend.MissingDependencyPlan.of(
                        reportSource.refusals(),
                        planned.mods(),
                        dev.unimute.depend.DependencySupplyIndex.empty(),
                        modsDirectoryOf(gameArgs)),
                out);
        // 落地挂在这里而不是 launch 末尾：入口点刚跑完、引导已过，正是延迟项能落进原版注册表的那一格。
        java.util.concurrent.atomic.AtomicReference<RegistryBridge.Summary> registry =
                new java.util.concurrent.atomic.AtomicReference<>(binding.survey());
        // **报表在入口点跑完之后才第一次求值**：入口点那一维的结局是那时候才有的。
        // 先前这里提前求值并缓存（LoadReportHandle 只求值一次），于是真启动的 unimute-report.json 里
        // kind 只有 ARTIFACT、没有 ENTRYPOINT——模型里有、单测里有，唯独运行路径上没有。
        Set<String> armedModIds = Set.copyOf(planned.modIds());
        RegistryBridge.armAfterEntrypoints(() -> {
            // 落地缺口、读回快照缺口、落地后核对差异：只有走到这一格才存在，而报告此刻还没被取走。
            // 收下来并进**同一份**报告（`ReportSource#moreGaps`），与 CLI 路 `HostRunner.execute`
            // 把 `landing.gaps()` 并进 `Report#gaps()` 是同一个集合概念——两条路各说一套数的老病，
            // 就死在「缺口只打印、不进报告」这一格上。
            List<HostRunner.Gap> landingGaps = new ArrayList<>();
            List<RegistryBridge.Conflict> landingConflicts = new ArrayList<>();
            // 模组生命周期阶段按上游次序推进（Forge 47.4.28 的 ModLoadingStage）：
            //   CONSTRUCT（构造完成，模组在这里只登记延迟项）→ 落地 → COMMON_SETUP → SIDED_SETUP →
            //   ENQUEUE_IMC → PROCESS_IMC → COMPLETE。
            // 此前只有 COMMON_SETUP 一支：其余四个阶段的订阅者被记成 EVENT_UNMAPPED，而它们的处理器一次都不跑——
            // 那是真缺口（不是记录表问题）。投递方式与 COMMON_SETUP 逐字同构（按模组各投一次、owner 过滤），
            // 阶段事件投不出去时由 RegistryBridge 记缺口并返回一行，不把整场启动打死。
            HostJournal.out().println(RegistryBridge.postLifecycleStage("FMLConstructModEvent", armedModIds));
            // 上游紧随 CONSTRUCT 的 CAPABILITIES 阶段：CapabilityManager.injectCapabilities 在 mod 总线上
            // 发 RegisterCapabilitiesEvent（mod 在这里 register 自己的能力接口）。位置必须在 COMMON_SETUP 之前，
            // 因为模组 setup 回调里常常已经 @CapabilityInject/取 token。
            HostJournal.out().println(RegistryBridge.postRegisterCapabilities(armedModIds));
            // 读模组配置文件并投 ModConfigEvent.Loading：上游在 CONSTRUCT 之后、COMMON_SETUP 之前读完配置，
            // 因为模组的 setup 回调（以及落地时的工厂）经常就在读配置值。此前这条链是死的——
            // ConfigTracker#loadConfigs 实现了 reader → setConfigData → fireEvent(Loading) → save 四步，
            // 但产品里**没有调用方**，于是订阅 ModConfigEvent$Loading 的模组一次也收不到，
            // 而日志里一切正常（这正是「已定义但无人消费」的形状）。
            ModConfigLoading.afterEntrypoints(out::accept);
            RegistryBridge.Summary landed =
                    HostRunner.landNow(binding, loader, landingGaps, landingConflicts, out);
            for (String unattributed : reportSource.moreGaps(landingGaps)) {
                out.accept("abandoned-unattributed " + unattributed);
            }
            // 运行期（RegisterEvent#register / DeferredRegister#register(bus)）攒下的冲突也并进同一份报告：
            // 那条路在模组字节码里被调用，冲突此前没有消费方，等于「两个模组抢同一个 id」在报表里不存在。
            landingConflicts.addAll(RegistryBridge.drainRuntimeConflicts());
            reportSource.moreConflicts(landingConflicts);
            registry.set(landed);
            // 落地之后再投 FMLCommonSetupEvent：上游的次序是 RegisterEvent（落地）→ COMMON_SETUP，
            // 而模组的 setup 回调里常常就在用刚落地的东西，反过来会让它们读到空表。
            // 回调自己抛异常不吞：上游同样让模组的初始化异常冒到启动失败，吞掉才是把「模组坏了」写成「一切正常」。
            HostJournal.out().println(RegistryBridge.postCommonSetup(armedModIds));
            // 实体属性注册窗口紧跟 COMMON_SETUP：上游在模组 setup 之后让模组把 AttributeSupplier 交上来，
            // 落到原版 DefaultAttributes；不投的话模组那一行 put 永远不执行，实体的属性一个都没有。
            HostJournal.out().println(RegistryBridge.postEntityAttributeCreation(armedModIds));
            // COMMON_SETUP 之后的三个阶段：客户端侧 setup（SIDED_SETUP）、模组间通信入队与处理。
            // 上游在这三处让模组做「依赖别的模组已经初始化好的东西」的工作（客户端渲染登记、IMC 收发），
            // 次序错了模组读到的是空表，所以次序写死在这里、不散到调用点。
            HostJournal.out().println(RegistryBridge.postLifecycleStage("FMLClientSetupEvent", armedModIds));
            // 上游客户端序列里紧跟着 setup 的是「按键登记」：它由 ClientModLoader 自己发，不是原版锚点事件。
            // 位置必须在这里——推到第一次 tick 的话，原版已经把按键表交给「控制」界面，模组登记的键不会出现。
            HostJournal.out().println(RegistryBridge.postKeyMappingsRegistration(armedModIds));
            // 上游 ForgeHooksClient 在客户端初始化阶段 post 的无参登记事件（实体渲染器/模型层定义/GUI 浮层）。
            HostJournal.out().println(RegistryBridge.postClientRegistrationEvents(armedModIds));
            HostJournal.out().println(RegistryBridge.postLifecycleStage("InterModEnqueueEvent", armedModIds));
            HostJournal.out().println(RegistryBridge.postLifecycleStage("InterModProcessEvent", armedModIds));
            HostJournal.out().println(RegistryBridge.postLifecycleStage("FMLLoadCompleteEvent", armedModIds));
            // 自证行在**定义完成之后**再印一次：构造期那一行只能证明表装上了，计数器必然还是 0。
            HostJournal.out().println(InterfaceInjection.line("loaded"));
            // 落盘这一步跑在注入钩子里：这里抛受检异常等于把玩家的初始化打断，所以报告取不到时
            // 只带码留一行、游戏继续（报告缺席是债，不是停机的理由）。
            optionalReport(out).ifPresent(armedReport -> {
                // 落地之后再落一份 phase=loaded：落地之前的快照必然 registered=0，
                // 没有这一份，「落地到底发生没发生」在文件里与日志里都没有证据。
                writeReport(gameArgs, armedReport, armedModIds, out, LoadReportWriter.Phase.LOADED, landed);
                reportAbandoned(armedReport, java.util.Optional.of(planned.plan()), out);
                reportMatrixArtifacts(armedReport, out);
            });
        });
        // 注册表在这一刻之后才「已激活」：模组构造期读 ForgeRegistries.ITEMS 拿到的是句柄（我们不给 null），
        // 但真正能落地的注册表是这一刻装好的。状态位与阶段心跳一起给，缺一个就说不出「卡在激活前还是激活后」。
        WatchdogHooks.note("NOTE_REGISTRY_ACTIVE", "true");
        WatchdogHooks.stage("STAGE_REGISTRY_ACTIVE", "registry bridge installed", 0);
        RegistryBridge.Summary survey = announceRegistrySurvey(binding, out);
        GameCrashReport.Context crashContext = new GameCrashReport.Context(
                String.join(",", planned.modIds()),
                indexLines.isEmpty() ? "host-index UNKNOWN（索引自述行没取到）" : String.join(" | ", indexLines),
                survey.line(),
                reportPathOf(gameArgs));
        // 加载阶段到此结束（注入、扫描、入口点都已登记），主循环还没开始：**就在这里落第一份报告**。
        // 放在 seamedRun 之后等于把报告挂在「玩家正常退出」上——关窗口、强杀、崩在中途都会让它永远不存在，
        // 而报告正是「缺口是债、必须看得见」那条要求的载体。此刻落地数可能还是 0，那是实情，不是缺省值。
        java.util.concurrent.atomic.AtomicBoolean exited = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.Optional<LoadReport> available = optionalReport(out);
        // 报告取不到不是停机的理由（与上面钩子里那条政策同一条）：`optionalReport` 已经留了一行带码记录，
        // 装配照常往下走。此前这里直接 `resolvedReport()`，取不到就抛 `INTERNAL_DEFECT` → 游戏一次都没启动
        // 就被记成「加载器崩了」。
        available.ifPresent(armed -> writeReport(
                gameArgs, armed, Set.copyOf(planned.modIds()), out, LoadReportWriter.Phase.LOADED, survey));
        installShutdownWrite(gameArgs, Set.copyOf(planned.modIds()), out, exited);
        return new Assembly(
                planned.mods(),
                modLoaders,
                invoker,
                injection.bootstrapHook(),
                loader,
                main,
                crashContext,
                available,
                Set.copyOf(planned.modIds()),
                registry,
                exited);
    }

    /**
     * 共存模式（{@code UNIMUTE_COEXIST=1}）下的容器选择：房间里的 mod id 由房间的规范变体装载，
     * 其余 mod id 仍走原来的 {@code normal} 选择。
     *
     * <p><b>未开启时原样返回 {@code normal}</b>——同一实例、同一行为，接线前后没有可观察差异。
     */
    static ContainerChoices.Choice coexistChoice(CoexistPath path, ContainerChoices.Choice normal) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(normal, "normal");
        if (!path.active()) {
            return normal;
        }
        return (modId, units) -> {
            String picked = path.canonicalArtifact(modId);
            if (picked.isEmpty()) {
                return normal.decide(modId, units);
            }
            HostJournal.out().println("coexist-room-pick mod=" + modId + " kept=" + picked
                    + " variants=" + units.stream().map(unit -> unit.artifact().fileName()).sorted().toList()
                    + " —— 房间输出已过闸，宿主容器按规范变体装载");
            return Optional.of(picked);
        };
    }

    /** 本次加载集合里有没有 Forge 线制品（判据只认 {@link IdentityAnchors#forgeLine} 一处）。 */
    private static boolean anyForgeLine(List<UmIr.Mod> mods) {
        for (UmIr.Mod mod : mods) {
            if (IdentityAnchors.forgeLine(mod.sourceLoader())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 装配的前半段：**从映射到注入面**，止于 {@code reportInjection} 打完之后、建宿主加载器之前。
     *
     * <p>{@link #assemble} 从这里继续往下走（建加载器 → 缺类扫描 → 修模组类加载器 → 绑定 → 落报告），
     * {@link #injectionFace} 就停在这里。分成两段的唯一理由是**注入面要能被单独量到**：
     * 此前这一段只有「起一次游戏」一个出口，于是 45 件真实制品的注入读数只能是 {@code not_reached}；
     * 而另写一条装配（镜像入口）就是本项目反复吃亏的形态——两边的数会分叉，分叉之后谁也说不清哪个是真的。
     *
     * <p>因此这里不做任何「验收专用」的裁剪：它就是启动路径那一段，返回的 {@link InjectionWiring.Applied}
     * 与启动路径是同一个类型、同一批记录行、同一个打印函数（{@link #reportInjection}）。
     */
    private static Prepared prepare(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            List<Path> inventory,
            boolean strict,
            String targetNamespace,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        // 报告来源在**装配之前**登记：任何一条拒绝路径都要能报告。放在注入与绑定之后是错的——
        // 第二次真启动就死在「报告来源没有登记」，那条拒绝把一次走到注入的启动判成了加载器缺陷。
        LoadReportHandle.startNewSession();
        // 早期窗口：上游在发现阶段最前面就起来（ModDirTransformerDiscoverer.java:39-48 的
        // earlyInitialization → ImmediateWindowHandler.load），比任何模组扫描都早；这里同位置。
        // 交接点（原版 Window 构造器）属 313 的补丁面，所以状态最多到「已初始化、未交接」，并带码说明。
        dev.unimute.host.early.EarlyWindow.reset();
        dev.unimute.host.early.EarlyWindow.load("unimuteclient", new String[0], List.of());
        // 启动服务阶段记录表：次序照上游 initialize → beginScanning → completeScan → onLoad → transformers。
        dev.unimute.host.early.LaunchServices.reset();
        // 监听器失败的行跟着本次启动的输出走：派发机默认打标准输出，那是「宁可吵」，不是「接得上」。
        EventDispatch.failureSink(out);
        ReportSource reportSource = new ReportSource(modJars);
        LoadReportHandle.publish(reportSource);
        // 参数级缺失最便宜就能判（D13）：**在最前面**把游戏目录定死，后面所有需要它的地方共用这一份。
        // 此前这里取不到就只是「不起看门狗、继续」，而仲裁那一侧（`writeArbitrationFile`）取不到直接抛，
        // 于是缺一个 `--gameDir` 会先把整批模组转换完、索引建好，才在最后被告知缺参数；两处政策还不一样。
        // 现在只有一处判据：缺了就在这里带码拒绝，游戏目录也不再各自 `orElse(null)` 往下传。
        Path gameDirectory = gameDirFor(gameArgs);
        // 看门狗：它要的是「从这一步之后每一步都留心跳」。
        WatchdogHooks.start(gameDirectory);
        // 先判映射表在不在，再去读它：缺失时给出带码的拒绝，而不是让下一条语句抛裸 NPE。
        if (mappings == null) {
            throw new LaunchRefused(MAPPINGS_ABSENT,
                    "本次启动没有提供映射表（mappings=null）：无法把 intermediary 名解析成官方名，"
                            + "游戏类无法改写，于是在这里拒绝而不是带着未改写的字节继续",
                    null);
        }
        // 宿主字节段：与 LoaderMain 那条路同一个名字，两条入口的读数可以并列比较。
        dev.unimute.host.timings.PhaseTimings.begin("hostload.bytes");
        dev.unimute.host.timings.PhaseTimings.beginStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_CLASSLOAD);
        IntermediaryNames names = IntermediaryNames.load(mappings, hostJar);
        Map<String, byte[]> hostClasses;
        try {
            hostClasses = RemappedGameClasses.prepare(HostClassLoader.readClasses(hostJar), names, libraries)
                    .allBytes();
        } catch (WrittenBytecodeVerification.WrittenBytecodeInvalid invalid) {
            // 游戏类改写出不来是我们自己写坏了字节（单类兜底已删，不再产出弱化字节）：按写回校验的码拒绝。
            // 这个异常不许从装配里裸逃出去——接缝上的失败一律带码，码与被拒的类/条目一起给出。
            throw new LaunchRefused(invalid.code(), invalid.detail(), invalid);
        }
        // 这一行现在读的是**我们自己的解析器**对同一张映射表的看法，不是重写的依据：字节由 tiny-remapper
        // 整份重写（GameClassRemap），歧义在我们这边保留原名、在上游那边由它自己裁决。留这行是因为
        // 它是唯一能把「映射表本身对这类成员有多个答案」与上游的安静结果对上号的证据；
        // 双份名字一旦在运行期变成 AbstractMethodError，这里就是第一现场。
        List<String> ambiguities = names.ambiguities();
        out.accept("intermediary ambiguities=" + ambiguities.size());
        for (String ambiguity : ambiguities) {
            out.accept("intermediary ambiguous " + ambiguity);
        }
        // 注入的类表 = 宿主字节 + 库字节：帧计算要解析父链，而 netty、brigadier、datafixerupper
        // 这些父类只在库里。少了它们，注入会以 FRAME_HIERARCHY_UNRESOLVED 收场——那是我们的类表不全。
        Map<String, byte[]> classTable = new LinkedHashMap<>(hostClasses);
        for (Path library : libraries) {
            for (Map.Entry<String, byte[]> entry : HostClassLoader.readClasses(library).entrySet()) {
                classTable.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
        // 索引与注入用同一份视野：客户端 jar + 版本 json 声明的全部库。库不进索引时，继承链会在
        // netty / brigadier 这类父类型上断掉，注入目标被判成「继承推断不支持」——我们自己类表不全，
        // 报出来却像模组的问题。这一行同时打出 coverage / libs / source / provenance，供归因时读。
        List<String> indexLines = new ArrayList<>();
        // 目标命名空间的成员投影：与 LoaderMain 走同一个构造器（不另写一份），null/intermediary 时为空、行为不变。
        java.util.function.Consumer<String> indexLog = line -> {
            indexLines.add(line);
            out.accept(line);
        };
        dev.unimute.preflight.host.HostMemberProjection targetProjection = null;
        if (targetNamespace != null) {
            // 名字表的全对视图与投影同源：LoaderMain 那条路也是先建它再建投影，这里不另造一份。
            dev.unimute.preflight.host.HostNameMappings.NamespaceViews views =
                    dev.unimute.preflight.host.HostNameMappings.fromTinyV2AllPairs(mappings);
            java.util.Optional<dev.unimute.preflight.host.HostMemberProjection> projection =
                    LoaderMain.projectionFromTiny(mappings, targetNamespace, views);
            targetProjection = projection.orElse(null);
            // 「投影建不出来」与「没要求投影」是两件事，不许都塌成一句没有理由的空（D12）：
            // 前者会让官方名成员被答成「不存在」，于是模组背上一个假缺口，而日志上一点痕迹都没有。
            out.accept("host-index target-namespace " + targetNamespace
                    + " namespaces=" + String.join(",", views.namespaces())
                    + (projection.isPresent()
                            ? " projection=present"
                            : " projection=absent reason=source-namespace-column-missing"
                                    + "（目标命名空间没有可用的来源列，本轮成员名退回未投影）"));
            if (projection.isEmpty()) {
                HostBridge.recordGap(dev.unimute.failure.LedgerCodes.MEMBER_PROJECTION_UNAVAILABLE, "索引投影",
                        "目标命名空间 " + targetNamespace + " 的成员投影建不起来：这一轮官方名成员只能按未投影回答",
                        "host/index");
            }
        }
        dev.unimute.host.timings.PhaseTimings.endStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_CLASSLOAD);
        dev.unimute.host.timings.PhaseTimings.end("hostload.bytes");
        // 索引段：与 LoaderMain 那条路同名。
        dev.unimute.host.timings.PhaseTimings.begin("preflight.index");
        dev.unimute.host.timings.PhaseTimings.beginStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_PREFLIGHT);
        JarInjectionTargetRegistry index = LoaderMain.intermediaryIndex(
                hostJar, mappings, libraries, java.util.Optional.of(LoaderMain.LibraryManifest.of(libraries)),
                indexLog, targetProjection);
        dev.unimute.host.timings.PhaseTimings.endStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_PREFLIGHT);
        dev.unimute.host.timings.PhaseTimings.end("preflight.index");
        // 看门狗：模组扫描（转换 + 预检装配）这一段。classCount 用制品数——这一段的工作量本来就按制品算，
        // 而按类算的预算在这里拿不到（还没读字节）。
        dev.unimute.host.early.LaunchServices.run(
                dev.unimute.host.early.LaunchServices.Stage.INITIALIZE,
                new dev.unimute.host.early.LaunchServices.Facts(modJars.size(), 0, 0, 0));
        dev.unimute.host.early.LaunchServices.run(
                dev.unimute.host.early.LaunchServices.Stage.BEGIN_SCANNING,
                new dev.unimute.host.early.LaunchServices.Facts(modJars.size(), 0, 0, 0));
        WatchdogHooks.stage("STAGE_MODS_SCAN", "jars=" + modJars.size(), modJars.size());
        // 快照先清空：它描述的是「这一次启动」，同一个 JVM 里跑第二次启动时不许读到上一次的清单。
        MissingDependencyLedger.install(List.of());
        LoaderPipeline pipeline = new LoaderPipeline();
        dev.unimute.host.timings.PhaseTimings.begin("convert+preflight");
        LoaderPipeline.Verdict verdict = pipeline.load(modJars, inventory, index);
        dev.unimute.host.timings.PhaseTimings.end("convert+preflight");
        // 装配返回值的**每一档都要有归宿**，写成一个穷尽的 switch：sealed 接口多出一档时这里编译不过，
        // 而不是静默落到一条「未登记的判决形态」把整次启动打死。真实事故：iris 打出 PartiallyRefused，
        // 那一档此前没有消费者，于是一律落成「宿主加载器建不起来」——任何走到「部分拒绝」的制品都会撞同一扇门。
        List<LoadRefusal> partialRefusals = new ArrayList<>();
        LoaderPipeline.Verdict.Planned planned = switch (verdict) {
            case LoaderPipeline.Verdict.Refused refused -> {
                // 拒绝也要落一份报表：被拒的制品不出现在 artifacts[] 里，就等于把拒绝藏起来——
                // REFUSED 严格等于「没进运行期」，正是 L6 的 Mods 屏最该显示的一行。
                reportSource.refused(
                        refused.refusals(),
                        refused.converted(),
                        HostCodes.HOST_LOADER_UNRESOLVED,
                        "预检拒绝但没有给出拒绝记录：一件制品都没有被交给加载器");
                // 整批被拒也照样给照装清单：这是缺依赖最常见的结局，玩家最需要的就是这一段。
                reportMissingDependencies(
                        dev.unimute.depend.MissingDependencyPlan.of(
                                refused.refusals(),
                                refused.converted(),
                                dev.unimute.depend.DependencySupplyIndex.empty(),
                                modsDirectoryOf(gameArgs)),
                        out);
                writeReport(gameArgs, reportSource.get(), Set.of(), out, LoadReportWriter.Phase.LOADED);
                // 预检整批拒绝：一件都没放行，没有静态计划可报，所以三节里的 plugin-gated 只能是「0 条」。
                reportAbandoned(reportSource.get(), java.util.Optional.empty(), out);
                reportMatrixArtifacts(reportSource.get(), out);
                throw new LaunchRefused(
                        refused.refusals().isEmpty() ? INTERNAL_DEFECT : refused.refusals().get(0).code(),
                        refused.refusals().isEmpty() ? "预检拒绝但没有给出拒绝记录" : refused.refusals().get(0).detail(),
                        null);
            }
            case LoaderPipeline.Verdict.PartiallyRefused partial -> {
                // 既定口径：缺口与局部拒绝**默认继续加载**，被拒的那几件各自一行 REFUSED 进报表，
                // 其余照常进运行期。组级判决不进通过率——通过率永远按制品算。
                partialRefusals.addAll(partial.refusals());
                out.accept("assembly partial accepted=" + partial.mods().size()
                        + " refused=" + partial.refusals().size()
                        + "（被拒的那几件各自一行，其余照常进运行期）");
                yield new LoaderPipeline.Verdict.Planned(
                        partial.modIds(), partial.plan(), partial.mods(),
                        partial.reconciliations(), partial.classSet());
            }
            case LoaderPipeline.Verdict.Planned accepted -> accepted;
        };
        Map<String, Path> jarsByFileName = new LinkedHashMap<>();
        for (Path modJar : modJars) {
            jarsByFileName.put(modJar.getFileName().toString(), modJar);
        }
        // 扫后与校验：读数取「判决之后、注入之前」那一刻的真实条数（扫前那两个阶段还没有这些数，
        // 所以那两行写 0——那是当时的事实，不是缺省值）。
        dev.unimute.host.early.LaunchServices.run(
                dev.unimute.host.early.LaunchServices.Stage.COMPLETE_SCAN,
                new dev.unimute.host.early.LaunchServices.Facts(
                        modJars.size(), planned.mods().size(), partialRefusals.size(),
                        dev.unimute.host.early.EarlyTransforms.size()));
        dev.unimute.host.early.LaunchServices.run(
                dev.unimute.host.early.LaunchServices.Stage.ON_LOAD,
                new dev.unimute.host.early.LaunchServices.Facts(
                        modJars.size(), planned.mods().size(), partialRefusals.size(),
                        dev.unimute.host.early.EarlyTransforms.size()));
        // 裁决摘要在装配之前落盘：界面「本次启动说明」那一格读的就是这份文件，产品路径不写就等于没说话。
        // 返回值是「哪几条把启动拦下了」——它与放弃清单进同一份事实，否则摘要会说「没放弃任何东西」而游戏没起来。
        List<String> arbitrationBlocked =
                writeArbitrationFile(gameArgs, List.copyOf(jarsByFileName.values()), planned.mods(), out);
        // 资源栈的输入就位：被接受的每个制品一份（mod id + 制品名 + jar）。列表顺序即包优先级顺序（靠后者胜），
        // 与入口点/注册用的是同一个装载序，玩家看到的顺序才不会在「谁盖住谁」与「谁先初始化」之间错位。
        List<PackStackState.Accepted> packInputs = new ArrayList<>();
        for (UmIr.Mod mod : planned.mods()) {
            String fileName = mod.artifact().fileName();
            Path jar = jarsByFileName.get(fileName);
            if (jar != null) {
                packInputs.add(new PackStackState.Accepted(mod.mod().id(), fileName, jar));
            }
        }
        PackStackState.install(packInputs);
        out.accept("pack-stack input accepted=" + packInputs.size()
                + " of=" + planned.mods().size()
                + (packInputs.size() == planned.mods().size()
                        ? ""
                        : "（缺 jar 路径的那几件不进资源栈，原因在装配段已逐条记）"));
        // Access Transformer：必须在任何原版类被定义之前就位（模组假设自己的 AT **和 Forge 那批 widening**
        // 都已生效）。Forge 那份是我们随加载器发布的数据资产，parse 从 classpath 读，不碰玩家磁盘上的上游 jar。
        // 装配的自证（files=/classes=/rules=/sources=）由 HostClassLoader 打开时无条件打印——
        // 曾经这一行只挂在 LoaderMain 这条入口上，而产品走 HostLauncher.launch，于是日志里连「AT 读了 0 个文件」
        // 都看不见，与「AT 根本没被装配」长得一模一样。
        // 补丁层段（AT / access 位 / 补成员 / 接口注入）：与 LoaderMain 那条路同名。
        dev.unimute.host.timings.PhaseTimings.begin("patch");
        dev.unimute.host.timings.PhaseTimings.beginStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_PATCH);
        try {
            dev.unimute.inject.at.AccessTransformerEngine.install(mappings,
                    List.copyOf(jarsByFileName.values()), index.hostView().internalNames(),
                    dev.unimute.inject.at.AccessTransformerEngine.versionKey());
        } catch (dev.unimute.inject.at.AccessTransformerConflict conflict) {
            // 冲突类硬失败：两件制品对同一成员的 final 要求相反，没有能同时满足两边的终态。
            // 归因随记录一起出去（MOD_CONFLICT），接缝上不重新拼理由。
            throw new LaunchRefused(
                    conflict.refusal().code(), conflict.refusal().detail(), conflict, FailureKind.MOD_CONFLICT,
                    LaunchRefused.partiesOf(conflict.refusal()));
        }
        // access 位白名单（Ingredient 的 FINAL、EnchantmentCategory 的 ABSTRACT）：与 AT 同一个时机。
        ClassTransforms.install();
        // coremod：上游在扫描期就把 META-INF/coremods.json 读出来（ModFileParser.java:58-76），
        // 再交给 ICoreModProvider 由 Nashorn 执行脚本产出变压器。我们读到同一份声明，
        // 但**不执行脚本**：执行器在上游（coremods-5.2.6 的 CoreModEngine，无源码且依赖 nashorn），
        // 而脚本改的每一处都落在原版方法体上——那属 UNIM-313 的补丁面。
        // 所以这里只做「读得到 + 逐条点名 + 带码记缺口」，不静默跳过。
        dev.unimute.host.early.EarlyTransforms.reset();
        int coreModEntries = 0;
        for (Path jar : jarsByFileName.values()) {
            dev.unimute.host.early.CoreMods.Result declared =
                    dev.unimute.host.early.CoreMods.read(jar, jar.getFileName().toString());
            if (!declared.clean()) {
                HostBridge.recordGap(declared.problemCode(), "coremod", declared.problemDetail(), HostBridge.ATTRIBUTION_OURS);
                out.accept("early-coremod artifact=" + jar.getFileName()
                        + " state=UNREADABLE code=" + declared.problemCode());
                continue;
            }
            for (dev.unimute.host.early.CoreMods.Declaration declaration : declared.declarations()) {
                coreModEntries++;
                out.accept("early-coremod artifact=" + declaration.artifact() + " name=" + declaration.name()
                        + " script=" + declaration.scriptPath() + " state=DECLARED executed=no");
                HostBridge.recordGap(dev.unimute.host.early.CoreMods.SCRIPT_UNSUPPORTED,
                        "coremod:" + declaration.artifact(),
                        "coremod " + declaration.name() + " 的脚本 " + declaration.scriptPath()
                                + " 读到了，但本加载器不执行 coremod JS（上游用 Nashorn 的 CoreModEngine，"
                                + "且脚本改的是原版方法体）；脚本效果不计入本次加载",
                        HostBridge.ATTRIBUTION_OURS);
            }
        }
        out.accept("early-coremod artifacts=" + jarsByFileName.size() + " entries=" + coreModEntries + " executed=0");
        // 往原版类里补成员（Forge 补丁面）：与 AT 同一个时机——任何原版类被定义之前。装晚了就是静默少补，
        // 模组撞 NoSuchMethodError 而报错指向它自己。
        // 补丁面要先落成产物再装：宿主类字节交给装配点，装配点按补丁表把它补完、按内容寻址落成一份 jar、
        // 再**从那份 jar 里读回来**给 define 用（内存里补完就丢掉的那一版没有产物可复核、也没有逐类 sha）。
        try {
            dev.unimute.host.patch.HostPatches.install(planned.mods().size(), hostClasses,
                    List.copyOf(jarsByFileName.values()));
        } catch (dev.unimute.host.patch.UpstreamPatchLayer.Refused conflict) {
            // 上游补丁的需求冲突：两件制品对同一目标要求相反的终态（一条要摘 final、另一条自己的 AT 要保住它）。
            // 归 MOD_CONFLICT，带码拒绝并点名两侧；挑一个继续跑只会让另一个在链接期炸，而报错指向那个模组。
            // 参与方暂时只在 detail 句子里：{@code UpstreamPatchDemand.Refusal} 目前只有码与理由两个字段，
            // 要把它拆成两侧得先让那个类型带结构化字段（属它自己的判据，不在本笔）。at/dedup 两处已经结构化。
            throw new LaunchRefused(conflict.code(), conflict.getMessage(), conflict, FailureKind.MOD_CONFLICT);
        }
        // Forge 的 interface injection（给原版类补 implements IForge*）：与 AT/HostPatches 同一个时机——
        // 任何原版类被定义之前，字节一旦 define 就定死了。**这是一个此前只挂在 LoaderMain 上的装配步骤**：
        // 产品路径一次都不调，于是产品上 table 恒 absent、IForge* 一个都不补，模组在 cast 处链接期失败，
        // 而日志里只有一行 table=absent。两条路现在都走 installForStartup 这一处，装不上带码拒绝、不静默。
        try {
            InterfaceInjection.installForStartup(java.util.Optional.empty());
        } catch (IOException unusable) {
            throw new LaunchRefused(HostCodes.INTERFACE_INJECTION_ABSENT, unusable.getMessage(), unusable);
        }
        // 按需：只注入本次真的有人用的接口——「本次制品引用了它」或「加载器自己的垫片引用了它」。
        // 两路缺一路都会错：少了制品那一路是能力缺口，少了加载器那一路是我们自己在运行期 ClassCastException。
        java.util.Set<String> interfaceDemand =
                new java.util.TreeSet<>(dev.unimute.host.patch.UpstreamPatchLayer.plan().referencedClasses());
        interfaceDemand.addAll(dev.unimute.host.patch.UpstreamPatchDemand.ownCodeReferences());
        InterfaceInjection.retainReferenced(name -> interfaceDemand.contains(name.replace('.', '/')));
        // 身份来源自证：我们答的版本读的是哪一份契约。`absent` 也要打——那时模组问版本会在它自己那一步抛，
        // 而日志里先有一行说明「我们连自己的身份声明都没找到」，比事后从栈里猜便宜得多。
        out.accept(identitySelfEvidence());
        // mod 类重映射的默认来源：宿主索引自带的别名表（mojmap → intermediary）；
        // -Dunimute.modMappings 降级为覆盖项——玩家与启动器都不会传那个属性。
        // 先自证「我打算读哪几张表」再装：表缺失时读者要能一眼分开「表没打进来」与「我们站错了目录」。
        for (String line : ModByteProjection.mappingEvidence()) {
            out.accept(line);
        }
        ModByteProjection.installStartupMappings(hostJar, mappings);
        // 投影校验要用的那份索引：与下面给类型层级的**是同一份**（`index`，不另建）。
        // 没装它时 HOST_INDEX_TARGET_ABSENT 那一档答不出来，自证行会说 absent，而不是装作「一条都没缺」。
        ProjectedTargetCoverage.install(index.hostView());
        out.accept(ProjectedTargetCoverage.evidence());
        // 类型层级端口接本次启动真正在用的那份索引：{@code @Coerce} 的宽返回靠它判三态，
        // 没有它就永远落 UNKNOWN（加载器自己的问题），有它才能在确知可赋值时补 CHECKCAST。
        // 玩家的 --strict 原样往下传：宿主不解释它，引擎按这一个布尔定结局（缺口继续记 vs 带同一个码拒绝）。
        // 模组表要在注入之前就位：mixin 配置插件判的第一件事几乎都是「某个模组在不在」
        // （sodium 在场就开、缺席就整份关），而这些答案由我们的垫片作答、来源就是这张表。
        // 装配晚一步的话，插件拿到的是「表还没装」——那是我们自己的时序缺陷，症状却出现在模组分支上。
        // 装载期绑定随后会再装一次（同一个来源、同一批数据，gameDir 从 null 补成真实目录），不另造一份。
        dev.unimute.host.early.LaunchServices.run(
                dev.unimute.host.early.LaunchServices.Stage.TRANSFORMERS,
                new dev.unimute.host.early.LaunchServices.Facts(
                        modJars.size(), planned.mods().size(), partialRefusals.size(),
                        dev.unimute.host.early.EarlyTransforms.size()));
        FabricModIndex.install(planned.mods(), jarsByFileName, gameDirectory);
        // 类型层级那一侧再过一道「取不取得到字节」的闸：索引里有条目 ≠ 运行期能定义。
        // 少了这道闸，{@code @Coerce} 的收窄转换会把对缺席垫片的引用写进原版类（真机 IForgeFluidState）。
        dev.unimute.host.timings.PhaseTimings.endStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_PATCH);
        dev.unimute.host.timings.PhaseTimings.end("patch");
        // 注入段：与 LoaderMain 那条路同名。
        dev.unimute.host.timings.PhaseTimings.begin("inject");
        dev.unimute.host.timings.PhaseTimings.beginStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_INJECT);
        InjectionWiring.Applied injection = InjectionWiring.apply(
                planned.mods(), jarsByFileName, classTable,
                HostTypeAssignability.requiringSuppliable(
                        HostTypeAssignability.of(index),
                        internal -> HostClassLoader.hasShimBytes(internal) || classTable.containsKey(internal)),
                strict);
        // mixin 配置插件的记录表（每份配置一行 + 每条否决一行）：与注入面其余各节同源同时序，
        // 紧跟在注入自证之前印，读者不必翻两处才能把「谁把哪些类关了」对上。
        for (String pluginLine : dev.unimute.host.early.MixinPluginHost.evidenceLines()) {
            out.accept(pluginLine);
        }
        for (String earlyLine : dev.unimute.host.early.EarlyTransforms.evidenceLines()) {
            out.accept(earlyLine);
        }
        for (String windowLine : dev.unimute.host.early.EarlyWindow.evidenceLines()) {
            out.accept(windowLine);
        }
        for (String stageLine : dev.unimute.host.early.LaunchServices.evidenceLines()) {
            out.accept(stageLine);
        }
        HostClassLoader.reportNamespaceOwnership(out);
        dev.unimute.host.timings.PhaseTimings.endStage(
                dev.unimute.host.timings.PhaseTimings.STAGE_INJECT);
        dev.unimute.host.timings.PhaseTimings.end("inject");
        reportInjection(injection, classTable.size(), hostClasses.size(), libraries.size(), out);
        // 缺类扫描自成一段、与上面四段之间留一行空行：那四段的条数被冻结用例钉着，多一行就会让
        // 「摘要说了什么」的既有断言假红；而这一节回答的是另一个问题（装载后还有哪些类型引用解析不到）。
        out.accept("");
        // 这一段必须在主线程上跑完（D11）：此前把它扔进守护线程，于是「自成一段」的排版是假的——
        // 扫描的每一行会在任意时刻插进后续日志，而夹具里的 `out` 是普通 ArrayList，两个线程同时加就是数据竞争。
        // 代价是这一段挡在主路径上；要让窗口先出来，正确做法是把这一节落到独立文件，而不是并发写同一条流。
        reportReferenceScan(gameArgs, classTable, planned.classSet(), mappings, out);
        // 缺席与内置站点各占一节，排在模组行之后：两者都不占制品的判决账。
        // 为什么不放进 {@link #reportInjection}：那四段的条数是冻结用例钉着的（2 + ledgerLines + gaps），
        // 多一段就会让「摘要说了什么」的既有断言假红——归到哪一栏是产品口径，不该顺手改摘要的形状。
        for (String line : injection.absentLines()) {
            out.accept(line);
        }
        for (String line : injection.builtinSites()) {
            out.accept(line);
        }
        return new Prepared(reportSource, names, hostClasses, classTable, planned, jarsByFileName,
                arbitrationBlocked, partialRefusals, injection, indexLines, pipeline, gameDirectory);
    }

    /**
     * 注入面：{@link #prepare} 跑完就返回，**不调游戏主类、也不建宿主加载器**。
     *
     * <p>给 {@code LoaderMain --assemble-only} 用。它与真启动读的是同一段装配：注入自证行、记录表汇总、
     * 缺席与内置站点那两节都由 {@code prepare} 里的 {@link #reportInjection} 打出来，
     * 这里只是把结论（模组清单 + 注入记录表）交回调用方，由它决定退出码。
     *
     * @throws LaunchRefused 装配面上的失败之一（码见本类常量）；拒绝事实在这条路上由调用方落成判决行
     */
    static InjectionFace injectionFace(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            boolean strict,
            String targetNamespace,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        return injectionFace(gameArgs, hostJar, mappings, libraries, modJars, modJars,
                strict, targetNamespace, out);
    }

    /**
     * 同一件事，但分开「这一批被判定的制品」与「依赖解析时算作在场的制品」。
     *
     * <p>为什么必须分开：{@code --keep-going} 逐件装配时，被判定的只有一件，而**其余制品仍在场**——
     * 但它们不在场时，跨件依赖会被判成「缺依赖」，那是把「装配面受限」记成模组缺陷，正是我们要挡的误归因。
     * 所以判定的名单逐件收，inventory 始终是整批。
     */
    static InjectionFace injectionFace(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            List<Path> inventory,
            boolean strict,
            String targetNamespace,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        Prepared prepared = prepare(
                gameArgs, hostJar, mappings, libraries, modJars, inventory, strict, targetNamespace, out);
        return new InjectionFace(prepared.planned().mods(), prepared.injection(),
                prepared.pipeline().unmappedDebts());
    }

    /**
     * 注入面的结论：被接受的模组与那一份注入记录表（{@code LoaderMain} 只读这两个）。
     *
     * <p>{@code injection().refusal()} 是**注入阶段自己判出的拒绝**（例如 {@code --strict} 下的落点冲突）。
     * 启动路径今天不看它（{@code assemble} 继续往下走），命令行那条路看——两处的差别写在
     * {@code LoaderMain --assemble-only} 那边，不在这个记录里折。
     */
    /**
     * 注入面交回的那组事实。
     *
     * @param mods      这次被接受的模组
     * @param injection 注入记录表（含自报拒绝）
     * @param gaps      本次的加载器侧缺口（未映射声明 / 不支持的写法），一条一句——装配面拿它判
     *                  {@code --strict}（D15）：严格档下「我们没做到」必须中止，而判据只许从这里读，
     *                  不许在装配面再数一遍（同一条事实两处各算一遍，迟早给出两个数）
     */
    record InjectionFace(List<UmIr.Mod> mods, InjectionWiring.Applied injection, List<String> planDebts) {
        InjectionFace {
            mods = List.copyOf(mods);
            Objects.requireNonNull(injection, "injection");
            planDebts = List.copyOf(planDebts);
        }

        /**
         * 装配面的落地程度：与判决路径同一个判据（{@link LandingConclusion}）。
         *
         * <p>这一档没有 {@code HostRunner.Report}，所以 {@code gaps} 恒为 0；另外两个数都是真的——
         * {@code injectionRefused} 来自注入记录表，{@code planDebts} 是计划期记下的债
         * （本记录的第三个分量就是 {@code LoaderPipeline#unmappedDebts()}）。
         * 三个数只有一处判据、一处取法：装配面与 {@code --run} 不各写一份。
         */
        LandingConclusion landing() {
            return LandingConclusion.of(0, injection.refused(), planDebts.size());
        }
    }

    /** {@link #prepare} 交出的那一组事实：{@link #assemble} 的后半段只读它，不重算。 */
    private record Prepared(
            ReportSource reportSource,
            IntermediaryNames names,
            Map<String, byte[]> hostClasses,
            Map<String, byte[]> classTable,
            LoaderPipeline.Verdict.Planned planned,
            Map<String, Path> jarsByFileName,
            List<String> arbitrationBlocked,
            List<LoadRefusal> partialRefusals,
            InjectionWiring.Applied injection,
            List<String> indexLines,
            LoaderPipeline pipeline,
            // 判决过的游戏目录：装配后半段（绑定、模组配置）都用这一份，不再各自按参数重取一遍。
            Path gameDirectory) {}

    /**
     * 装配完成后交给 {@link #launch} 尾部的那组事实：**只装一次**，不重算。
     *
     * @param mods          这一轮被接受的模组（与报告里的 artifacts 同源）
     * @param modLoaders    模组类加载器（按制品名）
     * @param invoker       入口点调用器（实参来源已装配好）
     * @param bootstrapHook ② 的落地状态：装上了、由它的 RETURN 触发；没装上则 launch 自己兜底引导
     * @param loader        宿主类加载器（整条游戏生命周期的 TCCL）
     * @param main          游戏主类的那一个 {@code main(String[])} 方法
     * @param crashContext  崩溃页要的上下文（模组清单 / 索引自述 / 注册扫描 / 报告路径）
     * @param report        {@code phase=LOADED} 那份 {@code LoadReport}（与落盘同一个对象）
     * @param deliveredModIds 已经交给运行期的模组 id：`REFUSED` 与「已交付」的不变式按它判
     * @param registry      注册落地摘要（入口点跑完之后 {@code get()} 才是补齐的那份）
     * @param exited        「第二份已经写过」的标记，供进程结束钩子判
     */
    public record Assembly(
            List<UmIr.Mod> mods,
            Map<String, ModClassLoader> modLoaders,
            EntrypointInvoker invoker,
            InjectionWiring.HookStatus bootstrapHook,
            HostClassLoader loader,
            Method main,
            GameCrashReport.Context crashContext,
            java.util.Optional<LoadReport> report,
            Set<String> deliveredModIds,
            java.util.concurrent.atomic.AtomicReference<RegistryBridge.Summary> registry,
            java.util.concurrent.atomic.AtomicBoolean exited) {

        public Assembly {
            mods = List.copyOf(mods);
            modLoaders = Map.copyOf(modLoaders);
            deliveredModIds = Set.copyOf(deliveredModIds);
        }
    }

    /**
     * 起游戏的完整路径：{@link #assemble} 之后登记入口点、兜底引导、调 {@code Main}，再补一份
     * {@code phase=EXITED} 报告。装配不在这里重写一遍——两条路共用同一段，验收读的数才不会与游戏读的分叉。
     */
    static void launch(
            List<String> gameArgs,
            Path hostJar,
            Path mappings,
            List<Path> libraries,
            List<Path> modJars,
            boolean strict,
            Consumer<String> out)
            throws LaunchRefused, IOException {
        // 登记主线程：注册表是单线程的，之后 `RegistryBridge#registerNow` 在别的线程上被调用时走安全排队
        // （没登记过就不判断线程：测试与旧行为不变）。
        RegistryBridge.markMainThread(Thread.currentThread());
        Assembly assembled = assemble(gameArgs, hostJar, mappings, libraries, modJars, strict, out);
        try {
            seamedRun(
                    assembled.mods(),
                    assembled.modLoaders(),
                    assembled.invoker(),
                    assembled.bootstrapHook(),
                    () -> ensureBootstrappedBeforeMain(assembled.loader(), assembled.bootstrapHook(), out),
                    () -> invokeMain(assembled.main(), gameArgs, assembled.crashContext(), out),
                    out);
        } catch (WrittenBytecodeVerification.WrittenBytecodeInvalid invalid) {
            // 兜底引导那一段会懒加载游戏类：撞上我们写坏的字节一样按写回失败拒绝。
            throw new LaunchRefused(invalid.code(), invalid.detail(), invalid);
        }
        // 接缝跑完（pending==ran 已核对）再刷新一次：这一份把入口点执行计数补上。
        // 第一份（phase=loaded）已经在 Main 之前落过了，所以玩家中途被杀也有报告可读。
        // 同上：游戏已经跑到正常退出，这一步取不到报告只留一行、不许把「跑完了」改成「我们崩了」。
        assembled.report().ifPresent(available -> writeReport(
                gameArgs, available, assembled.deliveredModIds(), out, LoadReportWriter.Phase.EXITED,
                assembled.registry().get()));
        assembled.exited().set(true);
    }

    /**
     * 记下「第二份已经写过」，并注册进程结束钩子。
     *
     * <p>钩子只做一件事：**把内存里已经有的那个对象再写一次**（{@code phase=shutdown}）。
     * 它不许求值、不许加载类、不许碰网络——钩子里抛出去等于什么都没有，而这份文件正是
     * 「玩家强杀进程」时唯一的证据。
     */
    private static void installShutdownWrite(
            List<String> gameArgs, Set<String> delivered, Consumer<String> out,
            java.util.concurrent.atomic.AtomicBoolean exited) {
        Runtime.getRuntime().addShutdownHook(
                new Thread(() -> writeOnShutdown(gameArgs, delivered, out, exited), "unimute-report-shutdown"));
    }

    /**
     * 钩子体：第二份还没写就把内存里那份再落一次（{@code phase=shutdown}）。
     *
     * <p>单独成一个方法是为了能在不起真进程的情况下验它——「钩子里到底做了什么」只有能直接调到，
     * 才有判据可写。
     */
    static void writeOnShutdown(
            List<String> gameArgs, Set<String> delivered, Consumer<String> out,
            java.util.concurrent.atomic.AtomicBoolean exited) {
        if (exited.get()) {
            return;
        }
        LoadReportHandle.current().ifPresent(report ->
                writeReport(gameArgs, report, delivered, out, LoadReportWriter.Phase.SHUTDOWN));
    }

    /**
     * 加载阶段的注册扫描自述：扫一遍制品字节，把七项摘要行打出来并记住（崩溃页与界面读同一行）。
     *
     * <p>此刻还没有任何一条注册真的落地——{@code registered=0} 是实情：落地要等引导跑过、
     * 延迟项在入口点里登记之后（{@code landing=pending}）。**空着不打那一行才是失败**：那一行是
     * 「我们看见了什么」的唯一证据。
     *
     * <p>印的就是绑定那一次算出来的对象，不重新折一遍；记住的也是它，于是崩溃页、落盘、界面读到的
     * 与这一行是同一个 {@link RegistryBridge.Summary}。
     */
    private static RegistryBridge.Summary announceRegistrySurvey(HostRunner.GameBinding binding, Consumer<String> out) {
        RegistryBridge.Summary survey = binding.survey();
        RegistryBridge.remember(survey);
        out.accept(survey.line());
        for (RegistryBridge.Landed landed : survey.landed()) {
            out.accept(landed.line());
        }
        return survey;
    }

    /** 宿主级缺口的归属标识：把它记成某个模组的名字，就是拿模组的名字替我们背债。 */
    private static final String HOST_SCOPE = "host";

    /**
     * 「能力数据不落盘」这条债进缺口记录表。
     *
     * <p><b>归属分两级</b>：受影响的是**我们的容器**，不是某个模组写错了，所以默认按
     * {@code scope=host} 记（{@code mod=host}）。逐件归属要等「监听者→模组归属」
     * （{@code ModLoader#postEventWithWrapInModOrder} 那条语义）落地——在那之前按看起来相关的模组点数就是编造，
     * 而编造的归属代价最高：玩家会去找模组作者，作者会说不是他的问题，两边都输。
     *
     * @param affectedModIds 受影响制品的模组标识。**空集合表示「归属暂时算不出来」，不是「没有受影响者」**；
     *        那一天的改动只在这个实参的来源上（把归属数据接进来），判据与产出点都不动。
     *        非空时一个模组一条，{@code scope=artifact}。
     */
    private static List<HostRunner.Gap> capabilityPersistenceGap(Set<String> affectedModIds) {
        if (!InterfaceInjection.capabilityContainerInjected()) {
            return List.of();
        }
        String consequence = "能力数据不落盘：世界保存并重载后，挂在物品/方块实体上的能力全部消失"
                + "（加载器没有 serializeCaps/deserializeCaps 的调用点，也没有写出点）。"
                + "这不是上游存档格式兼容问题，是加载器没实现；"
                + "附带一句：载入已有 Forge 存档同样读不回。";
        if (affectedModIds.isEmpty()) {
            return List.of(new HostRunner.Gap(
                    CAPABILITY_PERSISTENCE_GAP, HOST_SCOPE, "scope=" + HOST_SCOPE + " " + consequence));
        }
        List<String> mods = new ArrayList<>(affectedModIds);
        mods.sort(java.util.Comparator.naturalOrder());
        List<HostRunner.Gap> gaps = new ArrayList<>();
        for (String modId : mods) {
            gaps.add(new HostRunner.Gap(
                    CAPABILITY_PERSISTENCE_GAP, modId, "scope=artifact " + consequence));
        }
        return List.copyOf(gaps);
    }

    /** 两份缺口合成一份，按模组与码排序：报告里同一件事只出现一次。 */
    private static List<HostRunner.Gap> combine(
            List<HostRunner.Gap> injected, List<HostRunner.Gap> adapter, List<HostRunner.Gap> capability,
            List<HostRunner.Gap> conversion) {
        List<HostRunner.Gap> all = new ArrayList<>(injected);
        all.addAll(adapter);
        all.addAll(capability);
        all.addAll(conversion);
        all.sort(java.util.Comparator.comparing(HostRunner.Gap::modId)
                .thenComparing(HostRunner.Gap::code)
                .thenComparing(HostRunner.Gap::declaration));
        return List.copyOf(all);
    }

    /**
     * 这一段的行首是不是一枚**已登记**的码。
     *
     * <p>判据是「码表是唯一入口」的直接执行：只有形状对（{@code ^[A-Z][A-Z0-9_]*$}）**且**在
     * 宿主码表或能力缺口码表里登记过的 token 才算码。中文句子、观测标签（{@code INSTANCE_NONE} 这类）
     * 一律不算——它们进 GAP 明细只会变成「未登记码」，把真实缺口从按码聚合里抹掉。
     */
    private static boolean isGapCode(String token) {
        if (!token.matches("^[A-Z][A-Z0-9_]*$")) {
            return false;
        }
        return dev.unimute.failure.HostCodes.all().contains(token)
                || dev.unimute.failure.CapabilityGapCodes.all().contains(token);
    }

    /**
     * 转换侧留下的嵌套观测 → 报表缺口。
     *
     * <p>此前这一整段丢在 {@code NestedModules.Result.Collected#notes()} 里：只有测试读过它，于是
     * 「这一个内嵌 jar 我们没装」在启动摘要、{@code unimute-report.json}、Mods 屏三处出口里一个字都没有——
     * 玩家的模组少了一块功能，而三处都说「没有任何放弃」。归属由 {@code NestedModules} 写在行内（按 jar 文件名），
     * 这里只把它挂到产出它的那件制品上，**不解析正文**：码是行首那一段（L2 的格式约定），其余整段当证据。
     */
    static List<HostRunner.Gap> nestedGaps(Map<String, List<String>> notesByArtifact, List<UmIr.Mod> mods) {
        Map<String, String> modIdOfArtifact = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            modIdOfArtifact.putIfAbsent(mod.artifact().fileName(), mod.mod().id());
        }
        List<HostRunner.Gap> gaps = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : notesByArtifact.entrySet()) {
            String modId = modIdOfArtifact.getOrDefault(entry.getKey(), LoadReportWriter.undeclaredId(entry.getKey()));
            for (String note : entry.getValue()) {
                // 这里**不抛**：报表这一步抛出去就是又一处「描述加载失败 → 加载不发生」。
                // 没有分隔符（L2 的格式破了）时整行当码、整行当证据——行在报表里会出现两遍，
                // 一眼看得出格式不对，而这比崩掉或静默丢掉都便宜。
                int split = note.indexOf(' ');
                String code = split <= 0 ? note : note.substring(0, split);
                String body = split <= 0 ? note : note.substring(split + 1);
                if (!isGapCode(code)) {
                    // 观测不是缺口：这一行没有码（或码是中文句子），它属于「我们看到的形态」而不是
                    // 「模组少了什么」。塞进 GAP 明细会让按码聚合把它算成「未登记码」——一条真实缺口
                    // 就从报表里消失了。观测走自己的一行，不静默丢。
                    HostJournal.out().println("nested-observation artifact=" + entry.getKey()
                            + " mod=" + modId + " text=" + note);
                    continue;
                }
                gaps.add(new HostRunner.Gap(code, modId, body));
            }
        }
        return List.copyOf(gaps);
    }

    /**
     * 装配期事实的持有器：**来源先登记、事实随后填进来**。
     *
     * <p>为什么需要它：「界面与落盘不能各算一份」这条判据要求报告只有一个来源，但登记发生在装配之后时，
     * 装配期的任何一条拒绝都会让「报告来源没有登记」把这次启动判成 {@code INTERNAL_DEFECT}——
     * <b>拒绝路径本身成了新的崩溃点</b>。持有器把「已登记」与「已填满」拆开：登记永远成功，
     * 填不满时报告照实说「本次没有装配出任何制品」，那就是此刻的事实。
     */
    static final class ReportSource implements Supplier<LoadReport> {

        private final List<Path> modJars;
        private volatile LoadReport fixed;
        private volatile boolean filled;
        private volatile List<UmIr.Mod> mods = List.of();
        private volatile List<InjectionEngine.LedgerEntry> ledger = List.of();
        /**
         * 入口点结局用**取值函数**而不是快照：报表可能在入口点跑之前与之后各求值一次
         * （{@code phase=loaded} 与 {@code phase=exited}），拿快照会让「跑过了」的那份报表
         * 仍然写着「没派发 [ENTRYPOINT_NOT_REACHED]」——同一份日志里两处相反，读者无法判断谁对。
         */
        private volatile Supplier<List<PendingEntrypoints.EntrypointOutcome>> entrypoints = List::of;
        private volatile List<HostRunner.Gap> gaps = List.of();
        private volatile List<LoadRefusal> partialRefusals = List.of();
        /**
         * 绑定阶段失败：制品**已经进了运行期**，所以它们不改「进没进运行期」这一轴，
         * 只把「这一项没生效」挂到对应制品行上（{@link LoadReportWriter#bindingFailures}）。
         *
         * <p>与 {@link #partialRefusals} 分成两个字段的理由写死在这里：混成一个列表，就等于允许一条
         * 「已交付」的失败被写成 {@code REFUSED}——那是本仓库明令禁止的并轨，而它的显形方式是启动直接崩。
         */
        private volatile List<LoadRefusal> deliveredFailures = List.of();
        /**
         * 随包依赖的来源：报表把嵌套模块折进夹带它的外层那一行时读它。
         *
         * <p>唯一产地是 {@link LoaderPipeline#nestedOrigins()}（判据在 {@code NestedModules}）。缺了它，
         * 两件外层夹带同一份嵌套库时报表会给出两行同名制品、{@code LoadReport} 的不变式当场抛，
         * 整批一件报表都没有；所以它不是可选的装饰，是装配点必须交上来的事实。
         */
        private volatile Map<String, LoaderPipeline.NestedOrigin> nestedOrigins = Map.of();
        /**
         * 装配被拒时那批记录（{@link #refused} 收下的那一批）。
         *
         * <p>单独存一份而不是并进 {@link #partialRefusals}：那一位的语义是「组模式里被拒的那几件」，
         * 两批混起来，「整批拒绝」与「部分拒绝」在记录里就分不出来了。这里只给照装清单读。
         */
        private volatile List<LoadRefusal> refusedRefusals = List.of();

        ReportSource(List<Path> modJars) {
            this.modJars = List.copyOf(modJars);
        }

        /**
         * 装配被拒：这份报告固定成拒绝形态，之后不再被事实覆盖。
         *
         * <p>拒绝记录为空时不许走「每件都拒」那条：那是「没有一件被交给加载器」，与「每一件都被拒」
         * 是两件不同的事。空集合改成一条整体状态，码由调用方给（就是它接下来要抛的那个码）。
         */
        void refused(List<LoadRefusal> refusals, List<UmIr.Mod> converted, String emptyCode, String emptyDetail) {
            this.refusedRefusals = List.copyOf(refusals);
            this.fixed = refusals.isEmpty()
                    ? LoadReportWriter.nothingAssembled(emptyCode, emptyDetail)
                    : LoadReportWriter.refused(refusals, converted, modJars);
        }

        /**
         * 本次启动的全部制品级拒绝记录：整批被拒 + 局部被拒 + 已交付但没生效的。
         *
         * <p>照装清单要读这三路的原因是同一件事可能落在任一路里：整批被拒时缺依赖在 {@code refused}，
         * 部分被拒时在 {@code partialRefusals}，而已进运行期的那件仍可能因为绑定失败少东西。
         * 少读一路，那一批缺件就在报告里整行消失。
         */
        List<LoadRefusal> refusals() {
            List<LoadRefusal> all = new ArrayList<>(refusedRefusals);
            all.addAll(partialRefusals);
            all.addAll(deliveredFailures);
            return List.copyOf(all);
        }

        /** 组模式里有几件被拒、其余放行：被拒的那几件在报表里各自一行，不许因为整组装上了就消失。 */
        void partialRefusals(List<LoadRefusal> refusals) {
            this.partialRefusals = List.copyOf(refusals);
        }

        /**
         * 已交付制品的绑定阶段失败：合并进「进运行期」的那份报表，不另起一份、也不改判决轴。
         *
         * <p>与 {@link #partialRefusals} 的分界只有一条判据：这张纸到底进没进运行期。
         * 这里进来的都是进过的（类加载器已建、入口点已登记），所以它们只能是
         * {@code PARTIALLY_EFFECTIVE} + 缺口记录表。
         */
        void deliveredFailures(List<LoadRefusal> refusals) {
            this.deliveredFailures = List.copyOf(refusals);
        }

        /**
         * 装配之后才产生的缺口（目前只有运行期落地与读回核对那一批）：并进同一份报告，不另起一份。
         *
         * <p>为什么不重调 {@link #facts}：那要求调用方把「装配期缺口」那几路 {@code combine} 再算一遍，
         * 于是同一份缺口集合有两个拼装点，迟早分叉。这里只追加，拼装点仍然只有一个。
         */
        /**
         * 运行期模组间冲突（同一个注册 id 两件模组都注册）：并进同一份报表，挂到后注册那件的行上。
         *
         * <p>为什么不折成缺口：缺口是「我们还没做到」，冲突是模组之间自己打架——把它记成我们的债，
         * 坏的那件制品就永远查不出来。两个来源都写进理由里，报表读的人才知道是谁和谁。
         *
         * <p>走 {@code deliveredFailures} 而不是 {@code refused}：制品已经进了运行期（入口点都跑完了），
         * 「REFUSED 严格等于没进运行期」这条不变式不许为了好看被折。
         */
        void moreConflicts(List<RegistryBridge.Conflict> conflicts) {
            if (conflicts.isEmpty()) {
                return;
            }
            List<LoadRefusal> merged = new ArrayList<>(deliveredFailures);
            for (RegistryBridge.Conflict conflict : conflicts) {
                merged.add(conflictRefusal(conflict));
            }
            this.deliveredFailures = List.copyOf(merged);
        }

        /**
         * 一条冲突的拒绝记录。
         *
         * <p>两种来源分开归因：两件模组 → {@code MOD_CONFLICT}（带最小见证：这两件、各自单独可过——
         * 前者本轮已经落进去了，后者失败的原因是「键已存在」，不是工厂或可见性问题）；一件模组压在原版条目上
         * → {@code MOD_DEFECT}（原版自带的东西不是我方缺口，也不是冲突）。
         */
        private static LoadRefusal conflictRefusal(RegistryBridge.Conflict conflict) {
            String detail = "注册重名 " + conflict.identifier() + "：先 " + conflict.firstModId()
                    + "，后 " + conflict.secondModId() + "；" + conflict.detail();
            Attribution attribution = conflict.origin() == RegistryBridge.Origin.MOD_VS_MOD
                    ? new Attribution.ConflictWitness(
                            List.of(conflict.firstModId(), conflict.secondModId()),
                            Map.of(conflict.firstModId(), true, conflict.secondModId(), true))
                    : new Attribution.SingleModArtifact(
                            conflict.secondModId(),
                            "注册声明 " + conflict.identifier(),
                            List.of(conflict.detail()));
            return Refusals.refuse(new FailureClassifier.Draft(
                    conflict.code(), conflict.identifier(), "CLS-022", detail, attribution));
        }

        /**
         * 落地阶段之后才产生的缺口。
         *
         * <p><b>返回值是「没挂上任何一行的那几条」</b>：报表按模组 id 找行，找不到就等于这条事实蒸发。
         * 所以这里先按行集合分档，挂不上的原样交回调用方去打一行（与 {@code AbandonedFacts} 的组级行
         * 同一个形态）。返回值不是残渣而是**这些事实的唯一出口**——丢了它，落地阶段的「我们没做到」
         * 就只剩下一句没人读的字符串。
         */
        List<String> moreGaps(List<HostRunner.Gap> extra) {
            if (extra.isEmpty()) {
                return List.of();
            }
            Set<String> rows = new LinkedHashSet<>();
            for (UmIr.Mod mod : mods) {
                rows.add(mod.mod().id());
            }
            List<HostRunner.Gap> mergeable = new ArrayList<>();
            List<String> unattributed = new ArrayList<>();
            for (HostRunner.Gap gap : extra) {
                if (rows.contains(gap.modId())) {
                    mergeable.add(gap);
                    continue;
                }
                unattributed.add("归不到哪个制品：这条缺口写的是 mod=" + gap.modId()
                        + "，而本次进运行期的制品里没有这个标识（证据在落地阶段才产生，不是编一行制品就能挂上的）；"
                        + "它不挂任何一行，所以谁都不许因为它在账上就被算成「完全生效」 —— " + gap.line());
            }
            if (mergeable.isEmpty()) {
                return List.copyOf(unattributed);
            }
            List<HostRunner.Gap> merged = new ArrayList<>(gaps);
            merged.addAll(mergeable);
            this.gaps = List.copyOf(merged);
            return List.copyOf(unattributed);
        }

        /** 装配完成：把事实交进来。 */
        /**
         * 「本次没有任何随包依赖来源」的形态：等价于{@code nestedOrigins=空}。
         *
         * <p>空表不是「跳过判据」：{@link LoadReportWriter} 遇到同名行会给行名带上文件名区分
         * （{@code id（xxx.jar）}），所以它读起来是「这两件没被认出是同一份夹带」，而不是抛异常。
         * 产品路径只会走带来源的那个重载——这里的来源表由装配层交上来。
         */
        void facts(
                List<UmIr.Mod> mods,
                List<InjectionEngine.LedgerEntry> ledger,
                Supplier<List<PendingEntrypoints.EntrypointOutcome>> entrypoints,
                List<HostRunner.Gap> gaps) {
            facts(mods, ledger, entrypoints, gaps, Map.of());
        }

        void facts(
                List<UmIr.Mod> mods,
                List<InjectionEngine.LedgerEntry> ledger,
                Supplier<List<PendingEntrypoints.EntrypointOutcome>> entrypoints,
                List<HostRunner.Gap> gaps,
                Map<String, LoaderPipeline.NestedOrigin> nestedOrigins) {
            this.mods = List.copyOf(mods);
            this.ledger = List.copyOf(ledger);
            this.entrypoints = java.util.Objects.requireNonNull(entrypoints, "entrypoints");
            this.gaps = List.copyOf(gaps);
            this.nestedOrigins = Map.copyOf(nestedOrigins);
            this.filled = true;
        }

        @Override
        public LoadReport get() {
            LoadReport settled = fixed;
            if (settled != null) {
                return settled;
            }
            if (!filled) {
                // 还没走到装配完成：零制品是事实，不是缺省值——报告里一件制品都没有，正是因为一件都没装配出来。
                // 但它不许写成「每一件都被拒」：那些制品一次都没被交给加载器。
                return LoadReportWriter.nothingAssembled(
                        dev.unimute.failure.HostCodes.LOAD_REPORT_NOTHING_ASSEMBLED,
                        "报告在装配完成前被取走：一件制品都没有被装配出来，真实原因见同一轮日志里的退出码与错误码");
            }
            try {
                LoadReport delivered =
                        LoadReportWriter.delivered(mods, ledger, entrypoints.get(), gaps, nestedOrigins);
                if (!deliveredFailures.isEmpty()) {
                    // 绑定阶段失败挂在已经进运行期的那一行上：结论仍是「进了运行期」，只是这一项没生效。
                    // 挂不上的失败照打一行——编一行制品或塞进别人的行都会让报表说出不存在的事实。
                    LoadReportWriter.BindFailures bindFailure =
                            LoadReportWriter.bindingFailures(delivered, deliveredFailures, mods, modJars);
                    for (LoadRefusal unattached : bindFailure.unattached()) {
                        HostJournal.out().println("game-binding-unattached " + unattached);
                    }
                    delivered = bindFailure.report();
                }
                if (partialRefusals.isEmpty()) {
                    return delivered;
                }
                // 组模式：放行的那几件与拒绝的那几行必须出现在**同一份报表**里，否则「部分拒绝」
                // 在文件里只剩半边事实——被拒的制品缺席等于把拒绝藏起来。
                //
                // 但**同一件制品只许一行**：真机 A 组实测过把整批拒绝那一路的结果直接拼上来的后果——
                // 那一路按「每一件都被拒」给所有 jar 各开一行，于是 solmaid 出现两次，
                // LoadReport 的不变式抛 IllegalArgumentException，整份报表退回「每件一行 INTERNAL_DEFECT」。
                // 已放行的制品把逐条拒绝并进同一行、记 GAP；没进运行期的才各占一行 REFUSED。
                return LoadReportWriter.withPartialRefusals(delivered, partialRefusals);
            } catch (RuntimeException broken) {
                // 最后一道：连逐件兜底都失效时，报表仍要出来（每件一行自证），加载不许因此停下。
                // 兜底同样按「外层一行 + 随包依赖折进去」建表：按「一件模组一行」建会在这里再抛一次同名异常，
                // 异常穿过本方法就等于整次启动以退出码 3 结束——那正好是我们要修的那种崩溃。
                return LoadReportWriter.reportDefect(broken, mods, nestedOrigins);
            }
        }
    }

    /** 报告可用时取出来；取不到带码留一行就返回空——这一步在注入钩子里，不许抛。 */
    static java.util.Optional<LoadReport> optionalReport(Consumer<String> out) {
        try {
            return java.util.Optional.of(resolvedReport());
        } catch (LaunchRefused unavailable) {
            refuseReportSkipped(unavailable, out);
            return java.util.Optional.empty();
        }
    }

    /**
     * 「这次没有报表」的唯一出口：码、归属与人工话一起打，不抛。
     *
     * <p>{@code subject=} 取自抛出处给的 {@link LaunchRefused#kind()}，不按码名重算——同一个码在不同
     * 抛出处可以落在不同归属上（这是 {@code LaunchRefused} 携带 kind 的唯一理由）。
     */
    private static void refuseReportSkipped(LaunchRefused unavailable, Consumer<String> out) {
        out.accept("report-write skipped code=" + unavailable.code()
                + " subject=" + LaunchRefused.subjectOf(unavailable.kind())
                + " reason=" + unavailable.getMessage());
    }

    /** 落盘要的那份对象：来源没登记就带码拒绝，绝不在这里另算一份。 */
    private static LoadReport resolvedReport() throws LaunchRefused {
        return LoadReportHandle.current()
                .orElseThrow(() -> new LaunchRefused(
                        INTERNAL_DEFECT, "报告来源没有登记，界面与落盘不能各算一份", null));
    }

    /**
     * 把崩溃导到游戏内崩溃页；接不上就落一条带码的拒绝记录。
     *
     * <p>「哪一种失败形态会走到这里」：主类 {@code main} 抛出、且原版 {@code Minecraft} 实例已经存在
     * （窗口已在玩家屏幕上）——也就是玩家看得见游戏、随后崩掉的那一类。窗口期（实例还没建）不走这条。
     */
    private static void showGameCrashPage(
            ClassLoader loader, Throwable cause, GameCrashReport.Context crashContext, Consumer<String> out) {
        try {
            GameCrashReport.present(loader, cause, HostCodes.GAME_MAIN_THREW, crashContext);
        } catch (GameCrashReport.Unavailable broken) {
            HostFailure refusal = HostFailure.refuseLoaderGap(
                    "game-crash-page",
                    HostCodes.CRASH_PAGE_UNAVAILABLE,
                    "CLS-002",
                    HostCodes.GAME_MAIN_THREW,
                    "游戏窗口已存在，但没能把异常导到原版崩溃页：" + broken.getMessage());
            out.accept(refusal.code() + ": " + refusal.detail() + "；首帧 " + firstFrame(cause));
        }
    }

    /** 崩溃页上的报告路径：只从透传的启动参数取（与写报告同一取法），取不到写 UNKNOWN，不猜一个默认目录。 */
    private static String reportPathOf(List<String> gameArgs) {
        return switch (LoadReportWriter.gameDirChoice(gameArgs)) {
            case LoadReportWriter.GameDirectory.Given given ->
                    given.path().resolve(LoadReportWriter.FILE_NAME).toString();
            case LoadReportWriter.GameDirectory.Absent absent -> "UNKNOWN（启动参数里没有可用的 gameDir）";
            // 「没给」与「读不懂」对读者是两件事：一个去补参数，一个去改那一段。
            case LoadReportWriter.GameDirectory.Unparsable unparsable ->
                    "UNKNOWN（" + LoadReportWriter.GAME_DIR_FLAG + " 的值不是一条合法路径：" + unparsable.rawValue() + "）";
        };
    }

    /**
     * 落一份加载报告到 {@code <gameDir>/unimute-report.json}，拿不到游戏目录则只记一行记录。
     *
     * <p>gameDir 只从透传的启动参数里取（{@link LoadReportWriter#gameDirOf}，与
     * {@code UnimuteEntry} 同一取法）：参数是玩家/启动器给的唯一事实，我们不改、不猜，
     * 拿不到就不写——编一个默认目录等于把报告塞到别的地方去。
     *
     * <p>包内可见是给夹具用的：这条路上「拿不到 gameDir」只打一行记录，起一次真实启动才能碰到它，
     * 而「没写报表要在日志里留痕」必须能在不起游戏的情况下验。
     *
     * <p>不带 phase 的这个重载按「主循环已结束」（{@link LoadReportWriter.Phase#EXITED}）写，与
     * {@link LoadReportWriter#write} 的同名重载同一口径。
     */
    static void writeReport(
            List<String> gameArgs, LoadReport report, Set<String> delivered, Consumer<String> out) {
        writeReport(gameArgs, report, delivered, out, LoadReportWriter.Phase.EXITED, null);
    }

    static void writeReport(
            List<String> gameArgs,
            LoadReport report,
            Set<String> delivered,
            Consumer<String> out,
            LoadReportWriter.Phase phase) {
        writeReport(gameArgs, report, delivered, out, phase, null);
    }

    static void writeReport(
            List<String> gameArgs,
            LoadReport report,
            Set<String> delivered,
            Consumer<String> out,
            LoadReportWriter.Phase phase,
            RegistryBridge.Summary survey) {
        // 三态各自说清，不许把「读不懂」报成「没给」：落盘这条路上一个坏路径此前根本没被接过，
        // 会以 InvalidPathException 逃出去记成「加载器崩了」——同一个参数在别处却是 exit 2「参数错」。
        switch (LoadReportWriter.gameDirChoice(gameArgs)) {
            case LoadReportWriter.GameDirectory.Given given -> LoadReportWriter.write(
                    report, delivered, given.path(), out, phase, survey,
                    ClientDeclarationLedger.snapshot(), MissingDependencyLedger.snapshot());
            case LoadReportWriter.GameDirectory.Absent absent -> refuseReportWithoutGameDir(out);
            case LoadReportWriter.GameDirectory.Unparsable unparsable -> refuseReportBadGameDir(unparsable, out);
        }
    }

    /**
     * 目标目录：从透传的 {@code --gameDir} 取绝对形态；取不到就写相对形态 {@code mods/}。
     *
     * <p>不猜默认目录（与 {@link LoadReportWriter#gameDirOf} 同一口径）：照装条目里写一个猜出来的绝对路径，
     * 玩家照抄就会把 jar 放进别的地方，而报告看起来一切正常。
     */
    private static String modsDirectoryOf(List<String> gameArgs) {
        return LoadReportWriter.gameDirOf(gameArgs)
                .map(directory -> directory.resolve("mods").toString())
                .orElse(dev.unimute.depend.MissingDependencyPlan.DEFAULT_MODS_DIRECTORY);
    }

    /**
     * 打印并装填「缺依赖照装清单」。
     *
     * <p>空清单时**整节不印**，但留一行记录：那一行存在的唯一目的，是让「本次确实没有缺件」与
     * 「这一节根本没跑」在日志里分得开。没有它，两种情形在日志上都表现为「没有这一段」，
     * 而验收脚本会把前者读成后者。
     *
     * <p>印的是「怎么装」，不是「建议你装什么」：前者是制品自己声明的必需依赖，后者才是我们替玩家做决定。
     */
    static void reportMissingDependencies(
            List<dev.unimute.depend.MissingDependencyPlan.Need> needs, Consumer<String> out) {
        MissingDependencyLedger.install(needs);
        String section = dev.unimute.depend.MissingDependencyPlan.render(needs);
        if (section.isEmpty()) {
            out.accept("missing-dependencies none（本次没有缺少必需依赖；这一行与「这一节没跑」是两件事）");
            return;
        }
        for (String line : section.split("\\R")) {
            out.accept(line);
        }
    }

    /**
     * 启动参数里没有 {@code --gameDir}：本次不写盘。
     *
     * <p>码 {@value HostFailure#REPORT_GAME_DIR_ABSENT} 与理由一起进记录表——**没有报告**这件事本身
     * 必须留痕，否则验收脚本会以为「这次加载没有放弃任何东西」。
     */
    private static void refuseReportWithoutGameDir(Consumer<String> out) {
        out.accept("report-write skipped code=" + HostFailure.REPORT_GAME_DIR_ABSENT
                // subject 走归属那张表：缺参数是最没争议的加载器侧一档（证据不足一律归我们，规则 3）。
                + " subject=" + LaunchRefused.subjectOf(FailureKind.LOADER_DEFECT)
                + " reason=启动参数里没有 " + LoadReportWriter.GAME_DIR_FLAG
                + "（原样透传，不替玩家猜目录），本次不写 " + LoadReportWriter.FILE_NAME);
    }

    /**
     * {@code --gameDir} 的值读不懂（非法路径）：本次不写盘，也**不抛**。
     *
     * <p>码用 {@code USAGE}（参数错、exit 2），与 {@link #gameDirFor} 同码同档：同一个坏参数不许
     * 「在这个入口是参数错、在另一个入口是加载器崩了」。原文贴出来，不替玩家改一个字节。
     */
    private static void refuseReportBadGameDir(LoadReportWriter.GameDirectory.Unparsable unparsable,
            Consumer<String> out) {
        out.accept("report-write skipped code=" + dev.unimute.boot.BootCode.USAGE.name()
                + " reason=" + LoadReportWriter.GAME_DIR_FLAG + " 的值不是一条合法路径：" + unparsable.rawValue()
                + "（" + unparsable.cause().getMessage() + "），本次不写 " + LoadReportWriter.FILE_NAME);
    }

    /**
     * 注入摘要：与 {@code LoaderMain.runHost} 逐字一致的三段（类表行、计数行、逐条记录表），外加缺口行。
     *
     * <p>为什么接缝必须自己打这几行：{@code aa52b71a} 那次启动只看到
     * {@code UNIMUTE_ENTRY delegating to … passThroughArguments=24}、一条 {@code injection applied} 都没有，
     * 而真相是注入管线一次都没执行。摘要落在这里，接缝有没有真的跑过注入就成了日志里可读的事实，
     * 不再靠「代码里看起来调过」推断。
     *
     * <p>格式按 {@code LoaderMain} 抄写而不是另写一套：两条启动路径（{@code --run} 与接缝）的报告
     * 要能被同一个解析器读，多一个字就等于多一套口径。
     *
     * @param classTableSize 注入用的类表条数（宿主字节 + 库字节）
     * @param hostClassSize  宿主字节条数
     * @param libraryCount   库 jar 个数
     * @param out            报告落点（生产是 {@code System.out}，夹具收进列表）
     */
    static void reportInjection(
            InjectionWiring.Applied injection, int classTableSize, int hostClassSize, int libraryCount,
            Consumer<String> out) {
        out.accept("injection-class-table " + classTableSize + " (host=" + hostClassSize
                + " libraries=" + libraryCount + ")");
        out.accept(injection.summary());
        for (String line : injection.ledgerLines()) {
            out.accept(line);
        }
        for (HostRunner.Gap gap : injection.gaps()) {
            out.accept(gap.line());
        }
    }

    /**
     * 装载完成后的缺类扫描：把本次真的会进运行期的那份类字节，交给
     * {@link ClassReferenceScan} 抽引用、{@link HostReferenceScan} 判决。
     *
     * <p><b>为什么用装载后的类集，而不是预检那一套</b>：预检看到的是制品声明的类型；装载后才存在的
     * 东西（注入产物、conform 副本、桥接类）全在这一层，拿预检集去判会把「我们自己注入时生成的引用」
     * 整片漏掉——那正好是最容易缺的一批。
     *
     * <p><b>为什么 {@code Unavailable} 不并进未解析</b>：一个是「没带表，看没看全都不知道」，
     * 一个是「表看全了、这个名字确实不在」。并桶会让报表把「我们瞎了」记成「模组缺类」。
     *
     * <p><b>为什么分母来自字节扫描</b>：分母一旦跟着表走，缺表时它会退化成 0，
     * 「一次也没查」与「查了全对」在报表上就同形了。
     */
    private static void reportReferenceScan(
            List<String> gameArgs, Map<String, byte[]> classTable, LoadClassSet modClasses,
            Path mappings, Consumer<String> out) {
        try {
            scanReferences(gameArgs, classTable, modClasses, mappings, out);
        } catch (IOException unreadable) {
            // 读不出来就是没扫。**先记录再印行**：只印不记录时，「我们瞎了」在报表里没有对应条目，
            // 而「扫了 0 个未解析」与「根本没扫」在摘要上是同一个形态——这正是这类降级最贵的地方。
            HostBridge.recordGap(dev.unimute.boot.BootCode.MAPPINGS_UNREADABLE.name(), "引用扫描",
                    "映射表读不出来，本次引用扫描没有结果（" + unreadable.getMessage() + "）",
                    HostBridge.ATTRIBUTION_OURS);
            out.accept("references unavailable code=REFERENCE_SCAN_IO detail=" + unreadable);
        }
    }

    private static void scanReferences(
            List<String> gameArgs, Map<String, byte[]> classTable, LoadClassSet modClasses,
            Path mappings, Consumer<String> out) throws IOException {
        String version = versionArgument(gameArgs);
        if (version == null) {
            out.accept("references skipped reason=no-version 命令行没有 --version，扫描不猜目标版本");
            return;
        }
        Map<String, byte[]> runtime = new LinkedHashMap<>(classTable);
        for (String name : modClasses.internalNames()) {
            byte[] bytes = modClasses.bytesOf(name);
            if (bytes != null) {
                runtime.putIfAbsent(name, bytes);
            }
        }
        List<String> namespaces = dev.unimute.preflight.host.HostNameMappings
                .fromTinyV2AllPairs(mappings).namespaces();
        if (namespaces.size() < 2) {
            out.accept("references skipped reason=namespace-pair-absent mappings=" + mappings
                    + " namespaces=" + namespaces);
            return;
        }
        // 进度三行：没有 started/finished 时，「没跑完」与「没配」在日志里同形（今天那次异步扫描就这么消失的）。
        out.accept("references started classes=" + runtime.size());
        NameQuery query = NameQuery.open(new NameQuery.Scope(version, namespaces), List.of(mappings));
        HostReferenceScan.Report report = HostReferenceScan.run(
                runtime, query, namespaces.get(0), namespaces.get(namespaces.size() - 1));
        for (String line : report.summaryLines(10)) {
            out.accept(line);
        }
        out.accept("references finished classes=" + runtime.size());
    }

    /** 命令行里的 {@code --version} 值；没有就返回 null（扫描不猜目标版本，缺就是缺）。 */
    private static String versionArgument(List<String> gameArgs) {
        for (int index = 0; index + 1 < gameArgs.size(); index++) {
            if ("--version".equals(gameArgs.get(index)) && !gameArgs.get(index + 1).isBlank()) {
                return gameArgs.get(index + 1);
            }
        }
        return null;
    }

    /**
     * 身份作答的自证行：**我们答哪些 id**、版本表从哪来。
     *
     * <p>为什么要印 id 清单而不只印来源：加载器身份查询（{@code Platform.isForge()}/{@code Loader.isModLoaded()}
     * 那一族）由我们作答，而「我们认得哪几个身份」是一个可被模组问出来的面——只印 {@code source=} 时，
     * 读日志的人知道表从哪来，却不知道我们答不答 {@code neoforge}。契约里多一个 id、少一个 id，
     * 在这里必须看得见。这一行也是 {@code dev.unimute.host.LoaderIdentity#identities()} 的唯一读者。
     */
    static String identitySelfEvidence() {
        // 这一行同时是「我们答的是哪一份契约」的自证：来源换了就重读，别让 source= 与 identities= 指向两份表。
        dev.unimute.host.LoaderIdentity.reloadIfSourceChanged();
        return "loader-identity source=" + dev.unimute.host.LoaderIdentity.where()
                + " identities=" + String.join(",", dev.unimute.host.LoaderIdentity.identities());
    }

    /**
     * 启动摘要里「本次加载我们放弃了什么」这一节。
     *
     * <p>数据只有一份：{@link LoadReport#abandonedLines()}——与 {@code unimute-report.json}、Mods 屏
     * 读的是同一个 {@link LoadReport} 对象。在这里另算一遍放弃清单，迟早出现「摘要说 13 条、文件里 11 条」，
     * 而两份不一致的报表比没有报表更贵：读的人不知道该信哪一份。
     *
     * <p>干净件只占**一行**「全部生效」：{@code abandonedLines()} 已经是这个口径（逐条只列没生效的），
     * 所以这里只加一节头与前缀，不二次聚合、不再数一遍。
     *
     * <p>为什么它必须在摘要里而不只在文件里：{@code LoadReport.abandonedLines()} 此前全仓只有测试在调，
     * 于是「本次加载我们放弃了什么」这一屏在真实启动里从没出现过——记录表算出 1887 条缺口也没人看得见。
     *
     * <p><b>测试专用镜像</b>：这个两参数版本只给用例用（{@code FacadeGapReachesAbandonedSummaryTest} 等），
     * 它等价于「没有被拒的制品、因此没有预检计划」那一档，实现上直接转发到三参数版本，
     * {@code StartupGaveUpSectionsTest} 断言两者在同一输入上逐行相同，所以它不是第二条渲染路径。
     */
    /**
     * 给矩阵/发布闸门读的逐外层输入文件证据行：{@code matrix-artifact file=<jar> gaps=<n> verdict=<V>}。
     *
     * <p>与给玩家看的 {@link #reportAbandoned} 分开：后者的 {@code artifact.name()} 是 mod id（撞名才带文件名），
     * 不能当 jar 文件名聚合。这里的文件名只取 {@link LoadReport.Artifact#artifactFile()}；未归属行写固定占位
     * {@code <unattributed>}，由判据拒绝，绝不猜一件文件替它背书。
     */
    static void reportMatrixArtifacts(LoadReport report, Consumer<String> out) {
        // 机器输出按外层文件名固定排序，不跟展示用行名（mod id / 撞名后缀）的排序绑在一起。
        List<LoadReport.Artifact> ordered = new ArrayList<>(report.artifacts());
        ordered.sort((a, b) -> a.artifactFile().compareTo(b.artifactFile()));
        for (LoadReport.Artifact artifact : ordered) {
            long gaps = artifact.details().stream()
                    .filter(detail -> detail.kind() == LoadReport.Kind.GAP)
                    .count();
            String file = artifact.artifactFile().isBlank() ? "<unattributed>" : artifact.artifactFile();
            out.accept("matrix-artifact file=" + file + " gaps=" + gaps + " verdict=" + artifact.verdict());
        }
    }

    static void reportAbandoned(LoadReport report, Consumer<String> out) {
        reportAbandoned(report, java.util.Optional.empty(), out);
    }

    /**
     * 同上，另带这一次加载的预检计划（被拒的那一路没有计划，传 {@link java.util.Optional#empty()}）。
     *
     * <p>三节（修饰符差异 / 按条件适用跳过的注入 / 注册表默认键）的数据与渲染都只有一份：
     * {@link StartupGaveUp}。这里只做转发——在本方法里另算一遍，就会出现「摘要一节三处、说法三套」。
     */
    static void reportAbandoned(
            LoadReport report,
            java.util.Optional<dev.unimute.preflight.MixinPreflight.Plan> plan,
            Consumer<String> out) {
        // 缺表时被放过的那几件：按用户口径记缺口、继续加载、逐条打印；--strict 才中止。
        for (String gap : ModByteProjection.drainHostGaps()) {
            out.accept(gap);
        }
        // 逐件一行，前缀 `artifact-summary`：**这是启动摘要面**（这一次游戏会话对每件的判决），
        // 与 `LoaderMain` 的 `artifact mod=… gaps=… refused=… surface=… file=… attrib=…` 是两件事——
        // 那边是报告面的逐件行，字段集不同、消费方也不同（`docs/acceptance/check-true-pass.py`）。
        // 两者曾共用 `artifact mod=` 前缀：任何按行解析的工具都得先猜「这是哪条路打的」，读错列就是
        // 「把未实现项算成通过」那类错。契约见 `docs/loader-cli-contract.md` §3.1 的两条行形态。
        for (LoadReport.Artifact artifact : report.artifacts()) {
            long gaps = artifact.details().stream()
                    .filter(detail -> detail.kind() == LoadReport.Kind.GAP)
                    .count();
            // `soft_probe=` 与 `gaps=` 并列但互不折算：探测不是债，把它并进 gaps 会把一件只是
            // 探了一下外部模组的制品算成「部分生效」。
            long softProbes = artifact.details().stream()
                    .filter(detail -> detail.status() == LoadReport.StepStatus.SOFT_PROBE)
                    .count();
            out.accept("artifact-summary mod=" + artifact.name() + " gaps=" + gaps
                    + " soft_probe=" + softProbes
                    + " verdict=" + artifact.verdict());
        }
        List<String> lines = report.abandonedLines();
        out.accept("abandoned-section artifacts=" + report.artifacts().size() + " lines=" + lines.size());
        for (String line : lines) {
            out.accept("abandoned " + line);
        }
        // 监听器失败也要进这一屏：故障隔离之后它们是「这一轮谁没生效」的主要来源，
        // 只写在逐行日志里，读摘要的人会以为本次一件都没坏。
        out.accept(EventDispatch.failureSummaryLine());
        // 宿主门面那一栏：AT 成员定位不到、界面/启动画面建不起来、事件永不派发这些带码事实。
        // 它们不属于任何一件制品（是我们自己的装配面），所以不并进上面按制品分行的那一段。
        // 文本只有一个来源：{@link HostBridge.FacadeGap#line()}——即时那一行与这里印的是同一份。
        // 0 条也照打 `none`：静默与「没有缺口」在日志里长得一模一样，而这两件事的下一步完全不同。
        List<HostBridge.FacadeGap> facadeGaps = HostBridge.gaps();
        out.accept("abandoned-host gaps=" + facadeGaps.size());
        if (facadeGaps.isEmpty()) {
            out.accept("abandoned-host none（宿主门面本次没有缺口：AT、界面、事件派发面上没有「加载器未做到」的事）");
        } else {
            for (HostBridge.FacadeGap gap : facadeGaps) {
                // 玩家面先出（原因/定位/动作三段），开发者面那一行照原样跟着——**只追加，不替换**：
                // 既有读者按 `abandoned-host <码>` 检索，删掉那一行等于把他们的检索键拿掉。
                for (String playerLine : gap.playerLines()) {
                    out.accept("abandoned-host-player " + playerLine);
                }
                out.accept("abandoned-host " + gap.line());
            }
        }
        // 三节：修饰符差异 / 按条件适用跳过的注入 / 注册表默认键。数据与渲染都出自 {@link StartupGaveUp}——
        // 这三件此前各自算得出来、各自没人看（例外只在闸门 TSV 里、plugin-gated 只在预检的一个计数里、
        // 默认键被存下来又丢掉），现在一处合成、逐行印出；这里不二次聚合、不再数一遍。
        StartupGaveUp gaveUp = dev.unimute.host.builtin.LoadOutcomeModel.gaveUp(plan);
        out.accept("gaveup-section modifier-exceptions=" + gaveUp.modifierExceptions().size()
                + " plugin-gated=" + gaveUp.pluginGated().size()
                + " registration-defaults=" + gaveUp.registrationDefaults().size());
        for (String line : gaveUp.lines()) {
            out.accept("gaveup " + line);
        }
        // 玩家那一版：一件一行、人话、自带「还能不能玩」。上面那批是记录表（机器可读），
        // 这一批是屏幕与摘要里给人读的同一件事——两批同源（同一份 LoadReport），不各算一遍。
        for (GapNotice.Row row : GapNotice.notices(report)) {
            out.accept("gap-line " + row.line());
        }
        // 「我们改了什么」：摘 access 位是唯一一类**主动改写原版语义**的变换，读日志的人必须能看见。
        // 与缺口分节：缺口是「我们没做到」，这里是「我们做了且不打算藏着」。
        // 0 条也照打 none：静默与「本次没改原版」在日志里长得一模一样。
        List<String> applied = ClassTransforms.appliedLines();
        out.accept("class-transform-section applied=" + applied.size());
        if (applied.isEmpty()) {
            out.accept("class-transform-section none（本次没有摘过任何原版 access 位）");
        } else {
            for (String line : applied) {
                out.accept("class-transform " + line);
            }
        }
        for (String line : ClassTransforms.skippedLines()) {
            out.accept("class-transform " + line);
        }
    }

    /** 接缝里的一步：可能是兜底引导，也可能是调 {@code Main}；两种都能以接缝拒绝收场。 */
    @FunctionalInterface
    interface Step {
        void run() throws LaunchRefused;
    }

    /**
     * 接缝的顺序本体——「解析参数之后、起游戏之前」的一切都在这里，按固定次序：
     *
     * <pre>
     *   登记（记录表 entrypoints deferred pending=N）→ preLaunch（主类之前，记录表 phase=prelaunch）
     *   → ② 未装上时兜底点火并立刻核对
     *   → 调 Main（② 在 Bootstrap.bootStrap() 的 RETURN 上点火，记录表 entrypoints ran=N）→ 核对 pending==ran
     * </pre>
     *
     * <p>包内可见是为了让夹具能不起游戏就验这个顺序：假 Main 是一段记录「轮到我时 ran 是几」的动作，
     * 兜底那一步换成直接点火。顺序一旦被改写（例如先调 Main 再登记），探针与记录表立刻对不上。
     *
     * @param hook            ② 的落地状态；{@code applied=true} 时点火发生在 Main 内部，这里不提前引导
     * @param bootstrapIfAbsent ① 兜底：② 没装上时在 Main 之前补一次引导（本身就是点火，会打 ran=N）
     * @param main            调用游戏主类的那一步
     * @return 本次加载的登记簿：{@code reset()} 只清静态的「当前实例」，实例上的执行记录仍可读，
     *         报表按模组分行用它，不另数一遍
     */
    static PendingEntrypoints seamedRun(
            List<UmIr.Mod> mods,
            Map<String, ModClassLoader> modLoaders,
            EntrypointInvoker invoker,
            InjectionWiring.HookStatus hook,
            Step bootstrapIfAbsent,
            Step main,
            Consumer<String> ledger)
            throws LaunchRefused {
        PendingEntrypoints pending = HostRunner.deferEntrypoints(mods, modLoaders, invoker, ledger);
        try {
            // preLaunch 先跑，位置照上游：fabric-loader 在 `Knot.java:156` 于 {@code Main} 之前调它，
            // 而它要判的东西（GL 属性、线程池参数、错装载器探针）此刻必须还没有被游戏碰过。
            // 放到引导之后等于把这个「最早的钩子」做成最晚的一个——症状是模组拿到了游戏改过的状态。
            pending.runPreLaunch();
            if (!hook.applied()) {
                // Main 之前就点火：兜底引导本身就是那个触发点。点完立刻核对，别等 Main 跑完才发现没跑。
                bootstrapIfAbsent.run();
                requireEntrypointsRan(pending);
            }
            main.run();
            // ② 的主路：Bootstrap.bootStrap() 的 RETURN 在 Main 内部触发。Main 返回时两个数必须相等。
            requireEntrypointsRan(pending);
        } finally {
            // 登记簿只属于这一次加载：无论上面是跑完、拒绝还是 Main 抛出，都不留给下一次加载。
            PendingEntrypoints.reset();
        }
        return pending;
    }

    /**
     * 核对记录表：登记了几个入口点，就必须执行几个。
     *
     * <p>为什么是拒绝而不是日志：两行数字不相等时，玩家看到的是「模组装了却不生效」，而那两行挨着印在日志里、
     * 谁也不看。证据必须写清 pending 与 ran 各是多少、差的是哪几条（登记项自己的类#方法），以及执行期失败
     * 的首条码——让复查者不用回放就知道掉在哪。
     */
    private static void requireEntrypointsRan(PendingEntrypoints pending) throws LaunchRefused {
        int deferred = pending.pendingCount();
        int ran = pending.ranCount();
        if (deferred == ran) {
            return;
        }
        List<LoadRefusal> failures = pending.failures();
        String evidence = "entrypoints pending=" + deferred + " ran=" + ran + " delta=" + (deferred - ran)
                + " 未执行=" + String.join(",", pending.unexecuted())
                + " 执行期失败=" + (failures.isEmpty()
                        ? "无"
                        : failures.size() + " 条，首条 " + failures.get(0).code()
                                + " subject=" + failures.get(0).subject()
                                + " detail=" + failures.get(0).detail());
        throw new LaunchRefused(HostCodes.ENTRYPOINT_PENDING_MISMATCH, evidence, null);
    }

    /**
     * 调游戏主类：抛出按 {@value HostCodes#GAME_MAIN_THREW} 拒绝，带首帧；不可调用则是接缝自身的问题。
     *
     * <p>抛出的那一刻先问一句「窗口在不在」：在，就把异常导到原版崩溃页（玩家认得那一页，正文里有我们的一节）；
     * 不在，就走引导链那一层的老路。**判据是实例存不存在，不是有没有异常**——把窗口期的失败塞进一个
     * 还不存在的窗口，只会多一条伪造的路径。退出码与 stdout 判决行都不变。
     */
    private static void invokeMain(
            Method main, List<String> gameArgs, GameCrashReport.Context crashContext, Consumer<String> out)
            throws LaunchRefused {
        try {
            main.invoke(null, (Object) gameArgs.toArray(new String[0]));
        } catch (InvocationTargetException thrown) {
            Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
            WrittenBytecodeVerification.WrittenBytecodeInvalid invalid = writtenBytecodeFailure(cause);
            if (invalid != null) {
                // 游戏跑到某个类才撞上我们写坏的字节：这是写回校验的拒绝，不折成 HostCodes.GAME_MAIN_THREW——
                // 后者会让人去查主类，而坏字节在别的类里。
                throw new LaunchRefused(invalid.code(), invalid.detail(), invalid);
            }
            // 窗口在，就把这次崩溃导到玩家认得的那一页；窗口不在就不走——那是引导链那一层的事。
            showGameCrashPage(main.getDeclaringClass().getClassLoader(), cause, crashContext, out);
            throw new LaunchRefused(HostCodes.GAME_MAIN_THREW, firstFrame(cause), cause);
        } catch (IllegalAccessException | IllegalArgumentException unusable) {
            throw new LaunchRefused(HostCodes.GAME_MAIN_NOT_INVOCABLE, "主类 main 不可调用: " + unusable, unusable);
        }
    }

    /**
     * 是写回校验抛的吗（可能被 JVM 再包一层 {@code ExceptionInInitializerError} 之类）。
     *
     * @return 写回失败本身，或 {@code null} 表示这次失败与写回校验无关
     */
    private static WrittenBytecodeVerification.WrittenBytecodeInvalid writtenBytecodeFailure(Throwable failure) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < WRITTEN_FAILURE_CHAIN_DEPTH; depth++) {
            if (current instanceof WrittenBytecodeVerification.WrittenBytecodeInvalid invalid) {
                return invalid;
            }
            current = current.getCause();
        }
        return null;
    }

    /** 沿 {@code cause} 链找写回校验失败的最大层数：够穿 JVM 的几层包装，又不会在环上打转。 */
    private static final int WRITTEN_FAILURE_CHAIN_DEPTH = 8;

    /** 首帧证据：异常类名 + 最内层我们或游戏的帧，够人一眼看出崩在哪。 */
    private static String firstFrame(Throwable failure) {
        StackTraceElement[] frames = failure.getStackTrace();
        String frame = frames.length == 0 ? "无帧" : frames[0].toString();
        return failure.getClass().getName() + ": " + failure.getMessage() + " @ " + frame;
    }

    /**
     * ① 兜底：在调 {@code Main} 之前由我们反射调用原版引导，再触发待执行入口点。
     *
     * <p>只有 ② 没装上时才走到这里。引导类或方法解析不到不是「跳过」，而是拒绝：入口点没有触发点，
     * 继续往下就等于静默不跑入口点，而玩家只会看到模组没生效。
     */
    private static void ensureBootstrappedBeforeMain(
            HostClassLoader loader, InjectionWiring.HookStatus hook, Consumer<String> out) throws LaunchRefused {
        Class<?> bootstrap;
        try {
            bootstrap = Class.forName(BootstrapHook.TARGET_CLASS, false, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            throw new LaunchRefused(BOOTSTRAP_FALLBACK_UNRESOLVED,
                    BootstrapHook.TARGET_CLASS + " 在宿主加载器里不存在，入口点没有可用的触发点: " + absent, absent);
        }
        Method bootStrap;
        try {
            bootStrap = bootstrap.getMethod(BootstrapHook.BOOT_STRAP);
        } catch (NoSuchMethodException absent) {
            throw new LaunchRefused(BOOTSTRAP_FALLBACK_UNRESOLVED,
                    BootstrapHook.TARGET_CLASS + " 没有 public " + BootstrapHook.BOOT_STRAP
                            + BootstrapHook.BOOT_STRAP_DESCRIPTOR + ": " + absent, absent);
        }
        try {
            PendingEntrypoints.bootstrapBeforeMain(() -> invokeBootStrap(bootStrap), hook, out);
        } catch (IllegalStateException failed) {
            // 受检异常穿不过 Runnable，invokeBootStrap 已按码包成 IllegalStateException；这里折成接缝拒绝记录。
            throw new LaunchRefused(BOOTSTRAP_FALLBACK_THREW, failed.getMessage(), failed.getCause());
        }
    }

    /** 反射调用原版引导；异常按码包成 IllegalStateException（码在消息首行，接缝据此拒绝）。 */
    private static void invokeBootStrap(Method bootStrap) {
        try {
            bootStrap.invoke(null);
        } catch (InvocationTargetException thrown) {
            Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
            throw new IllegalStateException(BOOTSTRAP_FALLBACK_THREW + ": 原版引导抛出 " + firstFrame(cause), cause);
        } catch (IllegalAccessException unusable) {
            throw new IllegalStateException(BOOTSTRAP_FALLBACK_THREW + ": 引导方法不可调用: " + unusable, unusable);
        }
    }

}
