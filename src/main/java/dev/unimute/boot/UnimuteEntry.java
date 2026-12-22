package dev.unimute.boot;

import dev.unimute.boot.ui.BootFailure;
import dev.unimute.boot.ui.BootFailureWindow;
import dev.unimute.boot.ui.BootProgress;
import dev.unimute.boot.ui.BrandPack;
import dev.unimute.failure.HostCodes;
import dev.unimute.failure.RefusalEvidence;
import dev.unimute.boot.ui.WindowTitle;
import dev.unimute.boot.watchdog.Watchdog;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import dev.unimute.boot.launchchoice.LaunchChoiceWindow;
import dev.unimute.host.HostBridge;
import dev.unimute.host.HostLauncher;
import dev.unimute.host.InputSorting;
import dev.unimute.host.LaunchChoice;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 「把原加载器入口换成我们入口」的骨架：命令行里的 {@code mainClass} 由版本 json 的
 * {@code cpw.mods.bootstraplauncher.BootstrapLauncher} 换成这个类，其余参数一个不改地透传。
 *
 * <p><b>参数透传</b>：JVM 会把 json {@code arguments.game} 那一串（{@code --username ... --launchTarget forgeclient}）
 * 原样交给 {@code main(String[])}，这里把这些实参原封不动再交给 BootstrapLauncher.main。参数不解析、不重排、
 * 不增删——任何「顺手补一个参数」都会让两条启动路径的行为出现分叉。
 *
 * <p><b>为什么不是简单改个字符串就完事</b>：
 * <ol>
 *   <li>BootstrapLauncher 在 {@code -p} 模块路径上，是已解析的命名模块。我们的入口在 classpath 上，
 *       只能通过 {@link BootLayerClasses} 走 {@code Class.forName(Module, name)} 拿到它，而且依赖
 *       {@code --add-modules ALL-MODULE-PATH} 已经把它解析进了启动层；</li>
 *   <li>BootstrapLauncher 读不到 {@code -DlegacyClassPath} 时回落到 {@code java.class.path}，也就是 {@code -cp}
 *       的那一串。我们的 jar 一旦加进 {@code -cp}，它就会被当成 legacy 模块参与模块层构造，除非把文件名
 *       加进 {@code -DignoreList}（模板里这一项是 {@code -DignoreList=...,${version_name}.jar}）；</li>
 *   <li>因此这个类不改 classpath、不改 {@code -DignoreList}：它只做「换入口 + 透传」，classpath 与
 *       ignoreList 的调整由 {@link CommandPlanner.Entrypoint} 在拼命令行时显式追加，两件事分开看得到。</li>
 * </ol>
 *
 * <p>{@value #SELF_CHECK} 是本类的自检开关：带上它时只打印「我是入口、我收到了哪些参数」就退出，
 * 用来证明 JVM 真的以这个类为入口起来了，而不需要把客户端 GUI 跑起来。
 */
public final class UnimuteEntry {

    /** 拒绝时的退出码：与 {@code BootMain} 的 {@code EXIT_REFUSED} 同一个数。 */
    private static final int EXIT_REFUSED = 1;

    /**
     * 加载器自身崩溃时的退出码：仓库那张表里 {@code 3} 就是「加载器崩溃」，与拒绝的 {@code 1} 分开。
     *
     * <p>分开是有代价的：JVM 未捕获异常的默认码也是 {@code 1}，所以「拒绝」与「我们崩了」曾经只能是同一个数，
     * 读密码的人必须再看 stdout 有没有判决行。崩溃走 {@code 3} 之后这两件事在退出码上就分得开，
     * 但**不因此免掉「三项同看」**——{@code 3} 也可能是别的进程给的，判决行与 {@code Exception in thread} 照样要查。
     */
    private static final int EXIT_CRASHED = 3;

    /**
     * 决定好退出码之后再给关闭钩子这么多毫秒。到点还没退就 {@code halt}。
     *
     * <p>实测过不设上限的后果：{@code LoaderMain} 在 {@code OutOfMemoryError} 之后打了异常首行，
     * 进程又挂了近 15 分钟才消失——{@code System.exit} 会跑关闭钩子，而钩子里等在 AWT / 游戏线程上就再也
     * 回不来。加载屏自己还注册了一个关闭钩子（{@code BootProgress}），它也要在这里被兜住。
     * 验收判据是「异常首行到进程退出 ≤ 10 秒」，所以这个窗口必须是常数、不许按环境伸缩。
     */
    static final long EXIT_GRACE_MILLIS = 5_000L;

    /**
     * 缺席哨兵：{@link #valueAfter} 在命令行没有这个开关时返回它。
     *
     * <p>它是一个<b>标记</b>，不是一条路径。造它的地方与判它的地方共用这一个常量——两边各写一份
     * {@code "<absent>"}，改一处就会出现「造出来的是新哨兵、判的还是旧哨兵」，而症状是
     * 哨兵又被当成一条真实路径。
     */
    static final String ABSENT = "<absent>";

    /** 自检开关：只报告接管事实与收到的参数，然后正常退出。 */
    public static final String SELF_CHECK = "--unimute-selfcheck";

    /**
     * 玩家的严格模式开关：缺口逐条打印、继续加载是默认；带这个 flag 才中止。
     *
     * <p><b>它必须由这里解析并一路传下去，不能让宿主自己推。</b>严格与否是玩家的选择，
     * 而「这份配置要求至少几处匹配」是模组的声明——宿主从别的数去推就等于替玩家做了决定，
     * 结局是整件被拒，而日志里只会写「缺口」，写不出「谁开的严格模式」。
     */
    /** 开关原文只有一处（{@code dev.unimute.host.StrictFlag#FLAG}）；这里是它的别名，供旧调用点引用。 */
    public static final String STRICT = dev.unimute.host.StrictFlag.FLAG;

    /**
     * 引导链把「原版 profile 的 mainClass 是谁」用这个系统属性传进来。
     *
     * <p>我们的入口替换掉了命令行上的 {@code mainClass}，被替换掉的那个名字就只能这样传——原版 profile 的类
     * 在 classpath 上，Forge 的 bootstrap 在 {@code -p} 模块层里，两条路都要能走。
     */
    public static final String BOOTSTRAP_MAIN_PROPERTY = "unimute.bootstrap.main";

    /**
     * 品牌串的系统属性名：{@code Unimute <launcherVersion> (<mcVersion>)}。
     *
     * <p>主菜单左下角、窗口标题、崩溃报告都该是这一串。宿主的
     * {@code ClientBrandRetriever} 直接读这个属性即可，不必自己解析命令行——
     * 两处各算一遍就会在两处各错一次。
     */
    public static final String BRAND_PROPERTY = dev.unimute.host.ClientBrand.BRAND_PROPERTY;

    private UnimuteEntry() {}

    /**
     * 进程唯一出口：先按真实结局拿到退出码，再交给 {@link #leave}。
     *
     * <p>三条边界：参数原样透传（不筛不改不补）；不给接缝套 try-with-resources（加载器要活到游戏结束）；
     * 接缝的三个码原样打到 stdout 并给非零退出码，不裹成「加载器自身崩溃」。
     *
     * <p><b>退出码在这里定，不许交给 JVM 的默认处理器</b>：默认处理器给的码是 {@code 1}，
     * 与「按条款拒绝」同一个数；而 {@code main} 正常返回、进程里还剩非守护线程时更是根本不退。
     * 两条都在 {@code boot/**} 这一侧收口——与宿主那一侧（{@code host/**} 保证不留下拖着进程的
     * 非守护线程）分工明确：那边管线程，这边管退出码与「一定退得掉」。
     *
     * <p><b>正文不再委派原版 {@code Main}</b>（见 {@link #run}）：以前那样做的后果是实测过的——
     * 游戏起来了，但注入管线一次都没执行（{@code injection applied} 0 条、零个 {@code UI_BUTTON_*} 码），
     * 起游戏的其实是原版类加载器。接缝把客户端主类放进<b>我们自己的类加载器</b>里解析与定义，
     * TCCL 覆盖整条游戏生命周期。
     */
    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (Throwable broken) {
            // 走到这里说明连 run 自己的三层 catch 都没留住（例如参数解析一半、BootProgress 都还没建起来）。
            // 仍然按崩溃处置：给出码、给首帧，然后照常走唯一出口。
            code = refuseBeforeRun(broken, args);
        }
        leave(code);
    }

    /**
     * {@code main} 的正文：每个结局都<b>返回</b>退出码，不在这里调 {@code System.exit}——出口只有一个。
     *
     * <p><b>它不声明任何受检异常</b>：能抛 {@code IOException} 的三处（列模组目录、接缝打开库 jar、
     * 换皮包写入）各自已被下面的 catch 折成<b>带码的终态</b>，方法体里没有第四条路会抛它。
     * 声明一个没有产出点的 {@code throws} 等于把「IO 失败只有一种出口」写成假的契约——
     * 读代码的人会以为还有一条 IOException 通道，而真实出口是三条各带各的码。
     */
    private static int run(String[] rawArgs) {
        // `--headless` 是**我们自己的**开关，先摘掉再往下传：游戏那边不认识它，留在参数里迟早有一天会撞上。
        String[] args = HeadlessMode.parse(rawArgs);
        // 只解析这一次：自证行与接缝拿到的是同一个对象，两处各解析一遍就会有两个判据。
        StrictMode strict = StrictMode.of(Arrays.asList(args));
        if (Arrays.asList(args).contains(SELF_CHECK)) {
            report(args, strict);
            return 0;
        }
        // 游戏目录的判据只有一处（`gameDirectoryOf`）：这里不再自己把 `valueAfter` 的结果交给 `Path.of`。
        // 旧写法把缺席哨兵当路径解析——Windows 上抛 `InvalidPathException` 漏到兜底记成崩溃 3，
        // POSIX 上 `<absent>` 是合法文件名，游戏目录变成一个真实相对目录。
        Path gameDirectory;
        try {
            switch (gameDirectoryOf(args)) {
                case GameDirectory.Given given -> gameDirectory = given.path();
                case GameDirectory.Absent absent -> {
                    // 没有游戏目录 = 拒绝（1）：我们不许替它建一个，也不许拿当前目录冒充。
                    // 证据里写读到的原文：没写这个参数（缺席哨兵）与写了却留空，是两件不同的事。
                    return refuse(Optional.empty(), BootFailure.Kind.REFUSED,
                            BootCode.GAME_DIRECTORY_MISSING.text(),
                            "命令行没有给出可用的 --gameDir（读到的值=<" + absent.value() + ">）：游戏目录不许由加载器代建",
                            null, Optional.empty());
                }
            }
        } catch (BootRefusal illegalPath) {
            // 给了但不是路径 = 参数错（2），不是判决：码与退出码仍交给 refuse 里那张唯一的分档表。
            return refuse(Optional.empty(), kindOf(illegalPath.code().text()), illegalPath.code().text(),
                    illegalPath.detail(), illegalPath, Optional.empty());
        }
        // 游戏目录已确定。从这里起漏出去的异常由 refuseAfterRun 收口，而「在哪一段抛的」这条事实
        // 由这一处调用点给出（STAGE_AFTER_GAME_DIRECTORY）——兜底 refuseBeforeRun 只可能看见
        // 确定之前的异常，它不再替这一路猜（同一份日志里同一句话曾经描述两件相反的事）。
        try {
            return runWithGameDirectory(args, strict, gameDirectory);
        } catch (Throwable broken) {
            return refuseAfterRun(broken, args, gameDirectory);
        }
    }

    /**
     * 游戏目录确定之后的全部启动步骤。
     *
     * <p>抽成一条方法只为一件事：给「确定 gameDir 之后」这一段一条<b>明确的出口</b>。此前
     * {@code BootProgress.open} 这类资源获取与收尾、{@code brandTheClient} 里的运行期异常都绕过本类
     * 全部 catch 漏到 {@code main}，而 {@code main} 的兜底只有一句「在确定 gameDir 之前抛出」——
     * 异常明明是确定之后抛的，证据却写着之前。
     */
    private static int runWithGameDirectory(String[] args, StrictMode strict, Path gameDirectory) {
        // 看门狗第一件事就起来：卡死发生在任何一步，而这一行之前我们已经没有别的线程能留证据了。
        Watchdog.start(gameDirectory);
        Watchdog.stage(Watchdog.STAGE_ARGUMENTS, "gameDir=" + gameDirectory, 0);
        LaunchRequest request;
        List<String> inputSortLines = List.of();
        try {
            assertVanillaTargetDeclared();
            request = LaunchRequest.resolve(gameDirectory);
            // 防呆分拣：mods/ 里明显不是模组的东西（资源包/数据包/光影包/复合包）搬到它该去的目录，
            // 认不出的原样留着；两种都不装载、也不声称加载了，各记一行事实。分拣只在这一处发生一次。
            InputSorting.Sorted sorted = InputSorting.sort(gameDirectory, request.modJars());
            request = new LaunchRequest(request.hostJar(), request.mappings(), request.libraries(), sorted.modJars());
            inputSortLines = InputSorting.summaryLines(sorted);
        } catch (BootRefusal refusal) {
            return refuse(Optional.of(gameDirectory), kindOf(refusal.code().text()), refusal.code().text(),
                    refusal.detail(), refusal, Optional.empty());
        } catch (IOException unreadable) {
            return refuse(Optional.of(gameDirectory), BootFailure.Kind.REFUSED,
                    BootCode.MODS_DIRECTORY_UNREADABLE.text(), String.valueOf(unreadable), unreadable,
                    Optional.empty());
        } catch (Throwable broken) {
            return refuse(Optional.of(gameDirectory), BootFailure.Kind.CRASHED, BootFailure.codeOf(broken),
                    BootFailure.detailOf(broken, "gameDir=" + gameDirectory), broken, Optional.empty());
        }
        // 首屏第一行就答「这是哪一版」：标题里的构建戳与这一行同源，二者对不上就是有人改了其一。
        System.out.println(BuildStamp.line());
        Watchdog.stage(Watchdog.STAGE_ARGUMENTS, request.describe(), 0);
        Watchdog.note("mods", request.modJars().size() + " 个");
        Watchdog.note("hostJar", String.valueOf(request.hostJar()));
        Watchdog.note("mappings", String.valueOf(request.mappings()));
        Watchdog.note("libraries", request.libraries().size() + " 个");
        int exit;
        try (BootProgress progress = BootProgress.open(versionString(args), gameDirectory)) {
            progress.begin(gameDirectory, request.modJars());
            // 第一格（读取启动参数）的证据行：`SplashStep.ARGUMENTS` 只认它。
            // 此前那一格在窗口建好时就被无条件记成已确认，于是界面上「1/7」是白送的一格，
            // 与被卡在第一步长得一模一样。这一行把「参数真的读完了」变成可核对的事实。
            System.out.println("UNIMUTE_ARGS gameArgs=" + args.length
                    + " version=" + versionString(args)
                    + " gameDir=" + gameDirectory
                    + " mods=" + request.modJars().size());
            System.out.println(request.describe());
            for (String line : inputSortLines) {
                System.out.println(line);
            }
            // 真启动这一行才每次都打（`report(...)` 只在 `--unimute-selfcheck` 那条路上跑），
            // 所以玩家的 `--strict` 必须在这里出现一次，否则「加了没生效」在日志上仍是空的。
            System.out.println("UNIMUTE_LAUNCH asm version=" + asmVersion()
                    + " strict=" + strict.enabled() + " source=" + strict.source());
            String versionSource = BuildStamp.versionSource();
            System.out.println("UNIMUTE_VERSION version=" + BuildStamp.version()
                    + " source=" + versionSource
                    + ("absent".equals(versionSource) ? " code=" + dev.unimute.failure.EventCodes.UNVERSIONED_SOURCE : "")
                    + " jar=" + BuildStamp.origin()
                    + " property=" + System.getProperty("minecraft.launcher.version", "absent"));
            // 窗口标题由游戏自己按 `minecraft.launcher.version` 拼（我们改名那条路只在门闩开了之后覆盖它）。
            // 那一格是父进程渲染 `launcher_version` 占位符时写进来的；父进程跑 classes 目录就没有 manifest，
            // 于是传下来的是回退值 `0.0.0-unversioned`——第二十轮实测正是这样：`UNIMUTE_VERSION` 读到
            // manifest 的 `0.1.0-beta1`，标题却是回退值。这里用本进程的产物自证把它纠正过来。
            if (BuildStamp.UNVERSIONED.equals(System.getProperty("minecraft.launcher.version", BuildStamp.UNVERSIONED))) {
                System.setProperty("minecraft.launcher.version", BuildStamp.version());
            }
            brandTheClient(versionString(args), gameDirectory);
            exit = launch(request, args, progress, gameDirectory, strict);
        }
        return exit;
    }

    /**
     * 决定好退出码之后的唯一动作：给关闭钩子一个有上限的窗口，然后退出。
     *
     * <p>那条守护线程是**保险**而不是主路：正常情形下 {@code System.exit} 立刻收工；它只在关闭钩子
     * 或某个非守护线程把进程拖住时兜底，用同一个退出码 {@code halt}。同一时刻只有一条退出路径，
     * 不出现「两个出口各说一个码」。
     */
    private static void leave(int code) {
        System.out.flush();
        System.err.flush();
        Thread guard = new Thread(() -> {
            try {
                Thread.sleep(EXIT_GRACE_MILLIS);
            } catch (InterruptedException interrupted) {
                // 恢复中断位，然后**照常往下走 halt**。这条线程的职责是「到点必退」：被中断就 return，
                // 等于把「退出码已定却挂在关闭钩子上」重新变回无上限——那正是它存在的原因。
                // 也不给任何默认值：这里没有「默认继续」这种结局，只有「退」这一种。
                // 但中断是一次外部动作，只恢复中断位等于把它吞掉，所以照例记一条带码的证据再退。
                Thread.currentThread().interrupt();
                refuseExitGuardInterrupted(code, interrupted);
            }
            Runtime.getRuntime().halt(code);
        }, "unimute-exit-guard");
        guard.setDaemon(true);
        guard.start();
        System.exit(code);
    }

    /**
     * 退出兜底线被打断：记一条带码的证据，退出码一个字节都不改。
     *
     * <p>为什么不按中断退出：这条线程存在的前提是「退出码已定就必须退」，谁打断它都不改变那个事实；
     * 但「谁打断的」是一次可数的事件，只在心里恢复一下中断位，等于让「退出被谁提前了」在日志里不存在。
     *
     * <p>证据走**另一条守护线程**，不在这条线程上直接打印：兜底线存在的理由是「进程被挂住时也要退」，
     * 而挂住的地方往往正是 stdout（管道没人读、管道满）。在这里同步 {@code println} 等于让证据去堵它
     * 本来要救的那条路。写不出来就随 {@code halt} 一起消失——宁可少一条证据，不可少一次退出。
     */
    private static void refuseExitGuardInterrupted(int code, InterruptedException interrupted) {
        String line = "UNIMUTE_EXIT_GUARD_INTERRUPTED code=" + BootCode.EXIT_GUARD_INTERRUPTED.text()
                + " exit=" + code + " reason=" + interrupted;
        Thread evidence = new Thread(() -> System.out.println(line), "unimute-exit-guard-evidence");
        evidence.setDaemon(true);
        evidence.start();
    }

    /** 兜底被调用时「游戏目录确定到哪一步」只有两种事实，分别由两处调用点给出，不在这两种之外猜。 */
    static final String STAGE_BEFORE_GAME_DIRECTORY = "在确定 gameDir 之前抛出";

    /** 见 {@link #STAGE_BEFORE_GAME_DIRECTORY}：{@code run} 自己在确定之后收口，事实由那一处给出。 */
    static final String STAGE_AFTER_GAME_DIRECTORY = "gameDir 已确定之后抛出";

    /**
     * 兜底证据句：**「在哪一段抛的」是调用点给的事实**，不是这里猜出来的。
     *
     * <p>旧写法把 {@code "在确定 gameDir 之前抛出"} 写死在这一层，而这条路同时接住两条
     * <b>确定之后</b>的异常（进度窗口的获取与收尾、换皮），于是同一句证据在同一份日志里
     * 描述两件相反的事。现在事实从调用点传进来，拼法只此一份。
     */
    static String fallbackDetail(Throwable broken, String stage, String[] args, String gameDirectoryNote) {
        return BootFailure.detailOf(broken, stage + "；args=" + Arrays.toString(args) + " gameDir=" + gameDirectoryNote);
    }

    /**
     * {@code run} 之外的兜底：连 gameDir 都可能还没解析出来。
     *
     * <p><b>只有「确定 gameDir 之前」才会走到这里</b>：确定之后的漏网异常由 {@link #refuseAfterRun}
     * 在知道事实的那一层收口。这条边界写在结构里（{@code run} 只把解析那一段留在 {@code try} 外），
     * 而不是靠这里再判一次「解析到哪一步了」。
     *
     * <p><b>硬约束（代码级，不是风格）：这条兜底里不许出现任何可能抛的调用。</b>
     * 具体就是 {@code Path.of} / {@code Paths.get}（坏路径就抛 {@code InvalidPathException}）、
     * {@code List.of(...)} 与 {@code Map.of(...)}（元素为 null 就抛 NPE）、{@code URL#toURI()} 与
     * {@code Path#toRealPath}（受检异常）、任何 {@code Files.*} 写操作（目录不在、没权限）。
     * 要拼证据就只用字符串。理由：兜底之所以被调用，就是因为已经有东西抛过一次；
     * <b>兜底自己抛出一次，整个退出语义就归零</b>——异常从 {@code main} 漏出去、JVM 默认处理器接管、
     * 非守护线程把进程拖住，而且是「越接近崩溃越不灵」的那种失效。
     *
     * <p>实测两次：第一次在兜底里拿 {@code Path.of} 去解析那个坏掉的 {@code --gameDir}，同一个
     * {@code InvalidPathException} 又抛了一次，进程 40 秒没退；这正是本类要消灭的形态。
     *
     * <p>所以顺序是死的：**退出码在进入 {@code try} 之前就定了**（这一点写成了下面最后那一行
     * {@code return EXIT_CRASHED}，而不是一个形如 {@code int code = EXIT_CRASHED} 之后就再也不读的局部变量），
     * 证据能落就落，落不下去也只打印、不改码。
     *
     * <p>拿不到游戏目录时（{@code --gameDir} 缺席或非法）**不换一个目录冒充**：旧写法在这里
     * {@code Path.of("")}，于是「连目录都不知道在哪」被写成「证据在当前目录」，而那个目录是
     * 进程的工作目录，不是玩家的游戏目录。现在这一档交 {@link Optional#empty()} 上去，
     * 收尾处明说「没有落点」。
     */
    private static int refuseBeforeRun(Throwable broken, String[] args) {
        try {
            GameDirectory resolved;
            try {
                resolved = gameDirectoryOf(args);
            } catch (BootRefusal illegalPath) {
                // 参数本身非法：连「游戏目录是哪一档」的值都拿不到，证据里贴判据点给出的原文。
                refuse(Optional.empty(), BootFailure.Kind.CRASHED, BootFailure.codeOf(broken),
                        fallbackDetail(broken, STAGE_BEFORE_GAME_DIRECTORY, args,
                                "非法（" + illegalPath.detail() + "）"),
                        broken, Optional.empty());
                return EXIT_CRASHED;
            }
            Optional<Path> directory = resolved instanceof GameDirectory.Given given
                    ? Optional.of(given.path())
                    : Optional.empty();
            refuse(directory, BootFailure.Kind.CRASHED, BootFailure.codeOf(broken),
                    fallbackDetail(broken, STAGE_BEFORE_GAME_DIRECTORY, args, gameDirectoryNote(resolved)),
                    broken, Optional.empty());
        } catch (Throwable meanwhile) {
            refuseEmergency(broken, meanwhile);
        }
        return EXIT_CRASHED;
    }

    /**
     * 「游戏目录已确定之后」漏出去的异常：事实由调用点给，收口在本类，退出码按崩溃。
     *
     * <p>与 {@link #refuseBeforeRun} 共用 {@link #fallbackDetail} 与 {@link #refuse}，<b>只换那一句事实</b>。
     * 之所以还要经过 {@code try}：{@code refuse} 自己也会写盘、开窗（失败页），它要是再抛，
     * 这里必须还有一站（{@link #refuseEmergency}），否则异常就漏出 {@code main}、退出语义归零。
     */
    private static int refuseAfterRun(Throwable broken, String[] args, Path gameDirectory) {
        try {
            refuse(Optional.of(gameDirectory), BootFailure.Kind.CRASHED, BootFailure.codeOf(broken),
                    fallbackDetail(broken, STAGE_AFTER_GAME_DIRECTORY, args, gameDirectory.toString()),
                    broken, Optional.empty());
        } catch (Throwable meanwhile) {
            refuseEmergency(broken, meanwhile);
        }
        return EXIT_CRASHED;
    }

    /**
     * 「游戏目录是哪一种结局」那一小段证据：三种结局各有各的说法，一句话就能分辨。
     *
     * <p>旧写法在这里只有一句「连 --gameDir 都没解析出来」，而 {@code --gameDir} <b>给了、只是非法</b>
     * 的时候也这么写——同一句证据在同一份日志里同时描述两件相反的事。
     */
    private static String gameDirectoryNote(GameDirectory resolved) {
        return switch (resolved) {
            case GameDirectory.Given given -> String.valueOf(given.path());
            case GameDirectory.Absent absent -> "缺席（读到的值=<" + absent.value() + ">）";
        };
    }

    /**
     * 兜底路径自己也失败时的最后一站：码已经定了（崩溃），能打几条证据就打几条。
     *
     * <p>这里**不再尝试任何可能失败的动作**——不建目录、不写文件、不解析路径：只剩 {@code println}。
     * 打不出来也不影响退出码，因为退出码在进来之前就定了。
     */
    private static int refuseEmergency(Throwable broken, Throwable meanwhile) {
        System.out.println("UNIMUTE_CRASH source=emergency code=" + BootFailure.codeOf(broken)
                + " first-frame=" + BootFailure.deepestLine(broken, "")
                + " fallback-failed=" + meanwhile);
        System.out.flush();
        return EXIT_CRASHED;
    }

    /**
     * {@code --gameDir} 判据的**两种「有值」结局**：合法路径，或者没有可用的目录。
     *
     * <p>第三档（给了、但不是一条合法路径）是一条<b>拒绝</b>而不是一个值，所以它不在这里：
     * 判据点直接以 {@link BootRefusal}（码 {@code USAGE}）抛出，由唯一出口 {@code refuse} 定档。
     * 两档的码与退出码本来就不同（没有游戏目录 = 拒绝 1；路径写法非法 = 参数错 2，
     * 见 {@code docs/loader-cli-contract.md} §2），把它们折进 {@code Optional.empty()} 会让调用方
     * 再猜一次——而「同一个判断在两处各写一遍」正是这一栏缺陷的共同成因。
     */
    sealed interface GameDirectory {

        /** 命令行给了一条合法路径。 */
        record Given(Path path) implements GameDirectory {}

        /**
         * 没有可用的目录：命令行没给 {@code --gameDir}，或者给了空值。
         *
         * <p>{@code value} 是读到的原文——缺席哨兵 {@value #ABSENT} 与空串是两件不同的事
         * （前者是没写这个参数，后者是写了却留空），证据行必须能把它们分开。
         */
        record Absent(String value) implements GameDirectory {}

    }

    /**
     * 命令行里的 {@code --gameDir}：**唯一判据点**，不打印、不落盘、不返回哨兵。
     *
     * <p>此前这里的两件事分处两地：{@link #valueAfter} 在缺席时<b>造</b>一个哨兵 {@value #ABSENT}，
     * 而真正的入口（{@code run}）拿到什么就 {@code Path.of} 什么——于是哨兵被当成一条路径：
     * Windows 上 {@code InvalidPathException} 一路漏到兜底记成「加载器崩溃 3」，
     * POSIX 上 {@code <absent>} 是合法文件名，游戏目录变成一个真实相对目录，证据全写进那里。
     * 判据只在这一处算，{@code run} 与兜底都读同一个结果。
     *
     * <p>非法路径这一档**抛**（{@link BootRefusal#refuse}，码 {@code USAGE}）：它是「拒绝」，
     * 不是一个可以让调用方拿在手里的值。旧写法在捕获块里构造一条 {@code Unparsable} 记录、
     * 却给那个构造函数起名 {@code refuseUnparsable}——名字说有拒绝、行为只有一个 {@code new}，
     * 读代码的人会以为判决已经发生过。现在名字与行为一致：判据点要么给出值，要么抛拒绝。
     */
    static GameDirectory gameDirectoryOf(String[] args) {
        String value = valueAfter(args, "--gameDir");
        if (value.isBlank() || value.equals(ABSENT)) {
            return new GameDirectory.Absent(value);
        }
        try {
            return new GameDirectory.Given(Path.of(value));
        } catch (InvalidPathException unparsable) {
            // 定码（USAGE）在这一行，定退出码（2）仍在 refuse 那张唯一的分档表里。
            throw BootRefusal.refuse(BootCode.USAGE,
                    "--gameDir 不是一条合法路径: 原文=<" + value + "> · " + unparsable.getReason());
        }
    }

    /**
     * 门面是我们的：窗口标题 + 加载屏那张图。
     *
     * <p>两件事都必须在游戏起来<b>之前</b>挂上：标题那一件是等窗口出现（守护线程，找到就改，找不到就留一行证据），
     * 换皮包那一件是往游戏目录里落文件并在 {@code options.txt} 里启用——晚一步原版已经把那张红屏画完了。
     *
     * <p>无头环境没有 AWT 字体可用，换皮包写不出来；这时明说一行，不静默跳过。
     */
    private static void brandTheClient(String brand, Path gameDirectory) {
        WindowTitle.watch(brand, System.out);
        if (!BrandPack.drawable()) {
            // 「不画」是谁要求的要写出来：没有屏幕（isHeadless）与玩家要了 `--headless` 是两件事，
            // 而两种都会走到这一行——只写「headless」时，读日志的人分不出换皮包是被环境挡住还是被参数挡住。
            System.out.println("UNIMUTE_UI skipped reason=not-interactive source=" + HeadlessMode.source()
                    + " 没有图形界面，画不出加载屏纹理");
            return;
        }
        installBrandPack(gameDirectory, brand, System.out);
    }

    /**
     * 装换皮包：<b>写不进去只喊一行，不掐死整次启动</b>。
     *
     * <p>此前这一步 {@code throws IOException} 一路抛到 {@code main}，于是「游戏目录只读」或
     * 「{@code options.txt} 被占用」这类与游戏本身无关的环境问题，被记成<b>加载器崩溃 {@value #EXIT_CRASHED}</b>，
     * 玩家一件模组都没跑起来，日志上写的是我们自己崩了。换皮是门面，门面换不上该说「这次没有换皮」，
     * 不该说「加载器崩了」——后者会让人去查一个不存在的缺陷。
     *
     * <p>「不静默」这一半照旧：失败要留一行，带上落点、包名与原始异常。只吞 {@link IOException}：
     * 那是「写不进去」这一档；{@code RuntimeException}（例如早期文案不是 ASCII 的
     * {@code UI_EARLY_TEXT_NOT_ASCII}）是我们自己的判据炸了，仍然按崩溃处置，不许在这里抹平。
     *
     * <p>除了标准输出那一行，这次放弃还要作为<b>带码的门面缺口</b>登记
     * （{@link HostCodes#UI_BRAND_PACK_UNWRITABLE}）：启动摘要「本次加载我们放弃了什么」读的是那份登记，
     * 只打印的话，这一条事实在报告里就没有位置。
     *
     * @return 写出的纹理字节数；没写成是 {@code 0}
     */
    static int installBrandPack(Path gameDirectory, String brand, PrintStream out) {
        try {
            return BrandPack.install(gameDirectory, brand, out);
        } catch (IOException unwritable) {
            HostBridge.recordGap(HostCodes.UI_BRAND_PACK_UNWRITABLE, "brand-pack",
                    "换皮包 resourcepacks/" + BrandPack.PACK_ID + " 没写进 " + gameDirectory + "：" + unwritable,
                    HostBridge.ATTRIBUTION_UNATTRIBUTED);
            out.println("UNIMUTE_UI skipped reason=unwritable code=" + HostCodes.UI_BRAND_PACK_UNWRITABLE
                    + " dir=" + gameDirectory
                    + " pack=resourcepacks/" + BrandPack.PACK_ID
                    + " · 这次用原版加载屏（" + unwritable + "）");
            out.flush();
            return 0;
        }
    }

    /** 入口 jar 里冻结的依赖版本，见 {@link #packagedVersion}。 */
    private static final String PACKAGED_LIBS_RESOURCE = "/unimute-boot-libs.properties";

    /** 打包时就没有这个构件：写「缺失」而不是省略。 */
    private static final String COMPONENT_MISSING = "缺失";

    /**
     * 启动侧 classpath 上的 ASM 到底是哪一版。
     *
     * <p>这条必须打出来：注入引擎用它读宿主字节，读不了时的崩溃位置会落在与模组毫无关系的地方
     * （实测在 {@code FrameHierarchy.parse} 报 {@code Unsupported class file major version 69}），
     * 而真正的原因是启动侧拿了旧 ASM。有这一行，下一次谁都不用猜。
     */
    static String asmVersion() {
        java.util.Optional<java.util.Properties> packaged = packagedVersions();
        if (packaged.isPresent()) {
            java.util.Properties properties = packaged.orElseThrow();
            String core = properties.getProperty("asm.core", "");
            if (!core.isEmpty()) {
                return core
                        + component("tree", properties.getProperty("asm.tree", ""))
                        + component("analysis", properties.getProperty("asm.analysis", ""));
            }
        }
        String declared = org.objectweb.asm.ClassReader.class.getPackage().getImplementationVersion();
        if (declared != null) {
            return declared;
        }
        return jarNameOf(org.objectweb.asm.ClassReader.class)
                .map(jar -> "unknown(来源 " + jar + "，包内清单与 manifest 都没有版本)")
                .orElse("unknown(拿不到 CodeSource，连来源 jar 名都没有)");
    }

    /**
     * 子构件（tree / analysis）的版本。打包时就缺的写 {@code 缺失}，不省略——
     * 省略之后这行看起来只是「没列出来」，而真实后果是注入那一步 {@code NoClassDefFoundError}，
     * 那个错看起来像「注入坏了」，不是「少一个 jar」。
     */
    private static String component(String name, String version) {
        return " " + name + "=" + (version.isEmpty() ? COMPONENT_MISSING : version);
    }

    /**
     * 入口 jar 打包时写下的依赖版本。
     *
     * <p>启动器只给一个 jar 的形态下，asm 的字节合进了我们的 jar，它的 manifest 随之消失，
     * {@code getImplementationVersion()} 对它就永远是 null——日志里只剩 unknown。所以版本在打包时
     * 落成 {@value #PACKAGED_LIBS_RESOURCE}。没有这份资源说明这次不是入口 jar（Gradle 直跑），
     * 那种形态下 manifest 还在，走上一条路。
     */
    private static java.util.Optional<java.util.Properties> packagedVersions() {
        return java.util.Optional.ofNullable(UnimuteEntry.class.getResourceAsStream(PACKAGED_LIBS_RESOURCE))
                .map(UnimuteEntry::readProperties);
    }

    private static java.util.Properties readProperties(java.io.InputStream in) {
        try (java.io.InputStream closing = in) {
            java.util.Properties properties = new java.util.Properties();
            properties.load(closing);
            return properties;
        } catch (java.io.IOException unreadable) {
            throw new java.io.UncheckedIOException("入口 jar 的依赖清单读不出来: " + PACKAGED_LIBS_RESOURCE, unreadable);
        }
    }

    /**
     * 这个类是从哪个 jar 加载的，只要文件名。
     *
     * <p>走 URL 的 path 字符串取最后一段，不经 {@code toURI()}/{@code Path.of}：Windows 上
     * {@code file:/C:/...} 转成路径要处理盘符与非法字符，那两处都是受检异常或运行期异常，
     * 而这里要的东西（jar 文件名）在字符串上就够，不引入失败形态。
     */
    private static java.util.Optional<String> jarNameOf(Class<?> type) {
        return java.util.Optional.ofNullable(type.getProtectionDomain())
                .map(java.security.ProtectionDomain::getCodeSource)
                .map(java.security.CodeSource::getLocation)
                .map(java.net.URL::getPath)
                .map(path -> {
                    int lastSeparator = path.lastIndexOf('/');
                    return lastSeparator >= 0 ? path.substring(lastSeparator + 1) : path;
                })
                .filter(name -> !name.isEmpty());
    }

    /**
     * 把选择窗装进宿主那一侧的接缝（{@link LaunchChoice#install}）。
     *
     * <p>装的是<b>能力</b>，不是「弹一次窗」：宿主真的要裁决时才问，不需要就一次都不问。
     * 无头环境**不装**——宿主那边 `installed()` 为空会带码拒绝装载、理由写「没有可用的选择界面」；
     * 装一个只会抛的实现，拒绝理由会变成「玩家没选」，归因正好错一格。
     *
     * <p>窗建不出来（有显示器但 AWT 建不了）**不在这里兜**：那种情形原样抛到 {@link #launch} 的
     * `catch (Throwable)`，由崩溃页带码说明「是加载器自身的问题」。折成「玩家没选」等于把我们的缺陷
     * 记到玩家头上——那正是这套三分法要防的事。
     */
    static void installChoiceWindow() {
        if (!LaunchChoiceWindow.showable()) {
            // 与 `UNIMUTE_UI` 同一形态：不装窗口也要说清是谁要求的（环境没有屏幕 / 玩家要了 --headless）。
            System.out.println("UNIMUTE_LAUNCH_CHOICE installed=false reason=not-interactive source="
                    + HeadlessMode.source());
            return;
        }
        LaunchChoice.install((title, lines, optionCount) -> LaunchChoiceWindow.ask(title, lines, optionCount));
        System.out.println("UNIMUTE_LAUNCH_CHOICE installed=true window=boot/launchchoice");
    }

    /**
     * 接缝的唯一调用点：把三个码原样打到 stdout，交给进程退出码。
     *
     * <p>每条终局都同时告诉界面怎么收场（成功交棒 / 带码拒绝 / 崩溃）——窗口留在桌面上不消失是缺陷，
     * 报一个不存在的成功状态更是缺陷。
     */
    private static int launch(LaunchRequest request, String[] args, BootProgress progress, Path gameDirectory,
            StrictMode strict) {
        try {
            // 接缝之后的阶段由宿主自己推进（建加载器 / 打开客户端 jar / 装载模组 / AT / 注入 / 入口点），
            // 它们各自调用 Watchdog.stage(...)；这里只标「已交给接缝」这一格。
            // 选择界面在交给宿主之前装好：宿主仲裁时问它，问不到就按「不挑边」拒绝装载。
            installChoiceWindow();
            Watchdog.stage(Watchdog.STAGE_HOST_LOADER, "HostLauncher.launch hostJar=" + request.hostJar(), 0);
            // 界面在 begin 时就读过那一格了，而文件是宿主装配阶段才落的：写完之后再读一次。
            HostLauncher.onArbitrationWritten(progress::arbitrationWritten);
            HostLauncher.launch(LaunchRequest.passThrough(args), request.hostJar(), request.mappings(),
                    request.libraries(), request.modJars(), strict.enabled());
            progress.succeeded();
            return 0;
        } catch (HostLauncher.LaunchRefused refused) {
            // 归属从异常对象上读：这是抛出处拿着证据给的，不按码名重算。
            return refuse(Optional.of(gameDirectory), kindOf(refused.code()), refused.code(),
                    Optional.of(HostLauncher.LaunchRefused.subjectOf(refused.kind())),
                    String.valueOf(refused.getMessage()),
                    Optional.ofNullable(refused.getCause()).orElse(refused), Optional.of(progress));
        } catch (IOException unreadable) {
            return refuse(Optional.of(gameDirectory), BootFailure.Kind.REFUSED, BootCode.LIBRARY_JAR_UNUSABLE.text(),
                    String.valueOf(unreadable), unreadable, Optional.of(progress));
        } catch (Throwable broken) {
            return refuse(Optional.of(gameDirectory), BootFailure.Kind.CRASHED, BootFailure.codeOf(broken),
                    BootFailure.detailOf(broken, request.describe()), broken, Optional.of(progress));
        }
    }

    /**
     * 「加载器层面无法继续」的那一档码：界面说「崩了」，退出码按致命走，**不折成「按条款拒绝」**。
     *
     * <p><b>由表派生，不再另抄一份</b>：这张集合此前是手写的八枚 {@code Set.of(...)}，与
     * {@code failure/HostCodes} 的处置栏、与「抛点在 {@code main} 之前还是之后」三者各说一句，
     * 漂移过一次（{@code ENTRYPOINT_PENDING_MISMATCH} 该是崩溃却不在表里）。现在它直接取
     * {@link dev.unimute.failure.FailureDisposition#crashedCodes()}——「算不算崩溃」只有一个产出点。
     *
     * <p>**只有「加载器层面不可继续」能进去**：能力缺口（我们没实现的注解/声明）与制品缺陷永远不进：
     * 那两类折进来，玩家会把「模组被拒」看成「加载器崩了」，两种剧情的处置完全相反。
     */
    private static final java.util.Set<String> FATAL_CODES = dev.unimute.failure.FailureDisposition.crashedCodes();

    /** 这一码是不是「加载器层面无法继续」：是则按崩溃处置，否则按条款拒绝。 */
    private static boolean isFatal(String code) {
        return FATAL_CODES.contains(code);
    }

    static BootFailure.Kind kindOf(String code) {
        return isFatal(code) ? BootFailure.Kind.CRASHED : BootFailure.Kind.REFUSED;
    }

    /**
     * 这一次失败的退出码：**一张表，两档来源**——崩溃归本类（{@value #EXIT_CRASHED}），
     * 其余交给 {@link BootJudgement#exitCodeOf(String)}（参数错 2、拒绝 1）。
     *
     * <p>此前这里把整档折成一个三目：{@code 崩溃 ? 3 : 1}，于是<b>参数错被压成 1</b>——与契约 §2
     * 和 {@code BootJudgement} 自己的表直接冲突。契约里 {@code 2} 的判据是「哪条参数不成立」，
     * 它与「带码拒绝」是两种剧情：混成 1 之后，外部脚本再也分不出「启动器拼错了命令行」与
     * 「这份模组被拒了」。
     */
    static int verdictExit(BootFailure.Kind kind, String code) {
        return kind == BootFailure.Kind.CRASHED ? EXIT_CRASHED : BootJudgement.exitCodeOf(code);
    }

    /** 参数错那一档：契约 §2 说它不是判决，所以只在 stderr 留一句人读的原文。 */
    static boolean isUsage(String code) {
        return verdictExit(BootFailure.Kind.REFUSED, code) == BootMain.EXIT_USAGE;
    }

    /**
     * 机器面：**一次失败只打这几行**，且只在这里打。
     *
     * <p>判决行交给 {@link BootJudgement#print}（全仓唯一拼法）：首行 {@code REFUSED}，其下一行
     * {@code refusal BOOT/<码> clause=- subject=… reason=… detail=…}。此前入口自己拼了一句
     * {@code UNIMUTE_LAUNCH_REFUSED}，契约要求的判决行<i>一条都没有</i>——按契约 §2 写的脚本看到
     * 「exit=1 且 stdout 没有判决行」，把一条带码拒绝记成「没跑起来」，结论整个反过来。
     *
     * <p>{@code UNIMUTE_LAUNCH_REFUSED code=…} 那句留着：{@code BootMain}、{@code scripts/lib/verdict.sh}
     * 与 {@code scripts/mod-matrix-judge.py} 都按它取码，它不是判决面，而是「我们这一侧认的码」。
     * 两句同源（同一个 {@code code}/{@code detail}），不会各说一件事。
     *
     * <p>崩溃不打 {@code REFUSED}：崩溃不是拒绝，契约 §2 给崩溃的是 {@code UNIMUTE_CRASH} 与栈。
     */
    static void printVerdict(PrintStream out, BootFailure.Kind kind, String code, String detail) {
        printVerdict(out, kind, code, Optional.empty(), detail);
    }

    /**
     * 判决行：{@code subject=} 那一格**优先用抛出处给的归属**。
     *
     * <p>接缝抛 {@code LaunchRefused} 时，归属（加载器装配 / 单件制品 / 两件撞车 / 安装环境）是
     * <b>抛出点拿着证据给的</b>（例如 AT 冲突记 {@code MOD_CONFLICT}、模组 id 重名记 {@code MOD_DEFECT}）。
     * 入口此前只拿码串去问 {@code BootJudgement.subjectOf}，那张表只认 {@code GAME_MAIN_THREW} 与崩溃码、
     * 其余一律 {@code host-loader}——于是「两件模组撞车」在判决行上被描述成「加载器坏了」，
     * 玩家看不到是哪两件。有归属就给归属，没有才按码名算。
     */
    static void printVerdict(PrintStream out, BootFailure.Kind kind, String code, Optional<String> subject,
                             String detail) {
        String evidence = detail == null || detail.isBlank() ? "(这一条没有携带明细，需要复查产出点)" : detail;
        if (kind == BootFailure.Kind.CRASHED) {
            // **崩溃档不印 `UNIMUTE_LAUNCH_REFUSED`**（审计 D-03）。父进程（`BootMain.DecisionWatch` 的
            // `judgementLine()`）与外部脚本（`scripts/lib/verdict.sh`、`mod-matrix-judge.py`）都优先认
            // 这一行，于是子 JVM 的 `exit=3` 被报成 `exit=1` 的「按条款拒绝」——2026-11 那次真实事故
            // 就是这个形状：外部报表把「加载器崩了」记成「模组被拒」，结论完全相反。
            // 崩溃的证据由 `refuse` 那一侧给：stdout 的 `UNIMUTE_CRASH …` 与 stderr 的
            // `ERROR 加载器自身崩溃 …`，两种都不是拒绝的词汇。
            return;
        }
        // 有归属用归属；没有才回落到码名。拒绝只产出一行，不出现「两处各算一次」。
        String line = subject.orElseGet(() -> BootJudgement.subjectOf(code));
        BootJudgement.print(out, BootJudgement.OWNER, code, line, evidence);
        out.println("UNIMUTE_LAUNCH_REFUSED code=" + code + " detail=" + evidence);
        out.flush();
    }

    /**
     * 启动前失败的唯一收尾（XKX-18）：<b>先落盘，再把结论摆到用户面前，最后交回原来的退出码</b>。
     *
     * <p>顺序就是这条的全部内容。实测那一轮 {@code GAME_MAIN_THREW}：退出码 1、{@code latest.log} 0 字节、
     * 界面上什么都没有——用户只知道点了启动没用。所以这里先写崩溃记录与最小报告，再开窗；
     * 窗口上给一行结论、首帧、两个路径和一个关闭按钮。无头模式没有屏幕可看，退回启动窗口那一行提示。
     *
     * <p><b>参数错不进这条收尾</b>：契约 §2 说 {@code 2} 是「哪条参数不成立」，不是判决——它既不该有
     * {@code REFUSED} 判决行，也不该留下「本次装载 REFUSED」的报告（那会把「命令行拼错」写成
     * 「这份模组被拒」）。所以这里只往 stderr 留一句原文，然后就按 {@code 2} 返回。
     *
     * <p>{@code gameDirectory} 是 {@link Optional}：兜底线可能在<b>连游戏目录都拿不到</b>的时候调用它
     * （{@code --gameDir} 缺席或非法）。那一档不写任何文件——没有目录就没有落点，写进当前目录是另一种
     * 假装（旧写法就是拿 {@code Path.of("")} 把证据写进了工作目录）。
     */
    private static int refuse(Optional<Path> gameDirectory, BootFailure.Kind kind, String code, String detail,
                            Throwable original, Optional<BootProgress> progress) {
        return refuse(gameDirectory, kind, code, Optional.empty(), detail, original, progress);
    }

    /**
     * 同一收尾，但带着**抛出处给的归属**（{@link #printVerdict(PrintStream, BootFailure.Kind, String, Optional, String)}）。
     *
     * <p>只有「异常对象就在手里」的那一路会用它——接缝的 {@code LaunchRefused}。其余码没有归属可给，
     * 走六参那一版、按码名算。
     */
    private static int refuse(Optional<Path> gameDirectory, BootFailure.Kind kind, String code,
                              Optional<String> subject, String detail,
                              Throwable original, Optional<BootProgress> progress) {
        int exit = verdictExit(kind, code);
        if (exit == BootMain.EXIT_USAGE) {
            System.err.println(code + ": " + detail);
            System.err.flush();
            return exit;
        }
        printVerdict(System.out, kind, code, subject, detail);
        // 结论已定：先把看门狗收了，再去做「等人读完」这件事。
        // 收了之后剩下的等待是给人看的（失败页上屏、玩家点关闭），不是启动卡住——两者在日志里长得一样，
        // 所以必须在这里把那条线划出来，而不是让它自己 20 秒后再落一行 stage-timeout。
        Watchdog.decided(kind.name() + " code=" + code);
        if (kind == BootFailure.Kind.CRASHED) {
            // 崩溃档的证据**两种形态都要有**，而且都不许用「拒绝」的词汇（契约 §2：3 = 加载器崩溃，
            // stderr 首行 `ERROR 加载器自身崩溃` + 码 + 首帧）。
            // first-frame 取**最内层**那一层：外层的「某某初始化失败」两种失败共用，拿它归因等于没归因。
            String firstFrame = BootFailure.deepestLine(original, detail);
            String layer = crashSource(code, original);
            System.err.println("ERROR 加载器自身崩溃 code=" + code + " [" + code + "] subject=" + layer
                    + " first-frame=" + firstFrame);
            System.err.flush();
            if (original != null) {
                // 没有原始异常就不打栈：`printStackTrace` 对 null 会抛 NPE，而这里正是「已经有一次失败」的
                // 路径——在收尾里再抛一次，退出码与判决就都没了。
                original.printStackTrace(System.out);
            }
            // 这条同时是**父进程的判据**（`BootMain.DecisionWatch#crashLine`）：子 JVM 崩了，
            // 父进程据此报 `EXIT_CHILD_FAILED`，而不是「按条款拒绝」。Sodium 那次之所以被读成「没崩」，
            // 就是因为崩溃只体现在被打进 stdout 的栈里、没有一条行首标记。
            System.out.println("UNIMUTE_CRASH source=" + layer + " code=" + code + " first-frame=" + firstFrame);
        }
        System.out.flush();
        Optional<BootFailure.Page> written = gameDirectory
                .map(directory -> BootFailure.page(kind, code, detail, original, directory));
        if (written.isEmpty()) {
            // 拿不到游戏目录：三份证据一个都落不下去。**明说落不下去**，不换个目录冒充
            // （旧写法把 `Path.of("")` 当目录，证据就写进了进程的当前目录）。
            System.out.println("UNIMUTE_FAILURE page=skipped reason=no-game-directory code=" + code);
            System.out.flush();
            return exit;
        }
        BootFailure.Page page = written.orElseThrow();
        System.out.println(page.statusLine());
        System.out.flush();
        if (BootFailureWindow.showable()) {
            // 有窗口就**等玩家读完再退**：这是设计，不是挂死——退出码已经定了，等着不影响它。
            // 判据只有一处（`BootFailureWindow.showable()` → `HeadlessMode.active()`）：它同时回答
            // 「画不画得出来」与「这次要不要等人」。此前这里再补一个 `!HeadlessMode.requested()`，
            // 同一个问题两处各判一半；而「有桌面的机器上跑自动化」走错这一档的代价实测过：
            // BOOT_EXIT=4，等满 120 秒硬上限。
            System.out.println("UNIMUTE_FAILURE page=shown wait=user code=" + code);
            System.out.flush();
            progress.ifPresent(screen -> screen.handOver(code));
            BootFailureWindow.show(page);
        } else {
            // 无头：**同一份数据**逐行打到 stdout，然后立刻按原退出码收工。
            // 这里不画、不等：无头这一档本来就没有启动窗口（`BootProgress.open` 见到无头只打日志），
            // 而窗口那一档走的是 `handOver`——先在启动屏上停一行再让位给失败页，玩家看到的是
            // 「转圈 → 闪一下 → 又一个窗口」。所以「在启动屏上停一行」没有合法落点，那条私有方法已删。
            printHeadlessRecord(page);
        }
        return exit;
    }

    /**
     * 无头路径上的失败记录：与失败页<b>同一份数据</b>的逐行呈现。
     *
     * <p>页面上有、这里也必须有：码、完整结论（含整条理由，不截）、首帧、三份证据落在哪。
     * 少一样，无头那条路就变成了「另一套逻辑」——而验收脚本读的正是这几行。
     */
    private static void printHeadlessRecord(BootFailure.Page page) {
        System.out.println("UNIMUTE_FAILURE page=skipped reason=headless source=" + HeadlessMode.source()
                + " code=" + page.code());
        System.out.println("UNIMUTE_FAILURE conclusion=" + page.conclusion());
        System.out.println("UNIMUTE_FAILURE first-frame=" + page.firstFrame());
        System.out.flush();
    }

    /**
     * {@code UNIMUTE_CRASH} 那行的来源标签：崩在谁的代码里。
     *
     * <p>三档的排查入口完全不同：{@code game-main} 看模组/注入；{@code host-loader} 看宿主的装配
     * （类加载器、垫片安装、绑定）；{@code boot} 看我们自己的引导链（入口、参数、退出路径）。
     * 所以行里必须写清是哪一档，不许只写「崩了」。
     *
     * <p>此前只有两档，{@code INTERNAL_DEFECT} 被记成 {@code host-loader}——实测过一次误标：
     * 首帧落在 {@code UnimuteEntry.gameDirectoryOf}，那是引导链里的代码，标签却说宿主装配。
     * 归因错一格，看的人就会去翻错的那一层。
     */
    private static String crashSource(String code, Throwable original) {
        // 三档只在 `BootJudgement#layerOf` 里算：判决行的 subject 与这里的 source 问的是同一个问题。
        // 把原始异常一起交进去，是因为有一档码（`INTERNAL_DEFECT`）**答不出**层——它由异常类型决定，
        // 不由崩在哪决定。那一档必须按首帧判：崩在 `dev.unimute.host.*` 的 NPE 记 `source=boot`
        // 会把读日志的人指去引导链，而首帧明明写着宿主装配。
        return BootJudgement.layerOf(code, original);
    }

    /**
     * 命令行的 {@code mainClass} 换成我们之后，被换掉的那个名字由系统属性带进来。
     *
     * <p>它现在只当<b>闸门</b>用：名字是第三方加载器的 bootstrap 就拒绝——那种 profile 会把加载这一步交给别人，
     * 我们的接缝也就没有意义。
     */
    private static void assertVanillaTargetDeclared() {
        String declared = System.getProperty(BOOTSTRAP_MAIN_PROPERTY, "net.minecraft.client.main.Main");
        if (LoaderBootstraps.isLoaderBootstrap(declared)) {
            throw BootRefusal.refuse(BootCode.BOOT_LOADER_PROFILE_REFUSED,
                    "被换掉的 mainClass 是第三方加载器启动器: " + declared);
        }
    }

    /**
     * 命令行里的 {@code --version}：与 {@code --gameDir} 同一套三态，判据同样只有一处。
     *
     * <p>两种「没有值」要分得开：开关缺席（读到的就是哨兵 {@value #ABSENT}）与开关在、值却留空——
     * 那是两件事。但它们对外的呈现都<b>不许是哨兵</b>：{@code <absent>} 曾经顺着
     * {@link #versionString(String[])} 落进窗口标题与品牌串
     * （{@code Unimute 0.1.0-beta1 (<absent>) - 55a81f89}），把一条内部标记当成了版本号给玩家看。
     */
    sealed interface McVersion {

        /** 命令行给了版本号。 */
        record Given(String value) implements McVersion {}

        /** 命令行没有这个开关：哨兵只在这里当<b>标记</b>，不出本类。 */
        record Absent(String value) implements McVersion {}

        /** 开关在，值却是空的：与缺席是两件事，证据行里要分得开。 */
        record Blank(String value) implements McVersion {}

        /** 给人看的取值：三种结局各说各的，**哨兵不进人看的字符串**。 */
        default String human() {
            return switch (this) {
                case Given given -> given.value();
                case Absent absent -> "absent";
                case Blank blank -> "blank";
            };
        }
    }

    /** {@code --version} 的唯一判据点：不打印、不抛、不把人看的串交给哨兵。 */
    static McVersion mcVersionOf(String[] args) {
        String value = valueAfter(args, "--version");
        if (ABSENT.equals(value)) {
            return new McVersion.Absent(value);
        }
        if (value.isBlank()) {
            return new McVersion.Blank(value);
        }
        return new McVersion.Given(value);
    }

    /**
     * 主菜单左下角要显示的版本串：前缀是我们自己的名字，括注原版版本。
     *
     * <p>原版版本只在命令行真的给了时才进这一串；没给（或缺空）时括注里写 {@link BuildStamp#UNKNOWN}——
     * 一个玩家读得懂的词，而不是 {@code <absent>} 这种内部哨兵。
     */
    static String versionString(String[] args) {
        return switch (mcVersionOf(args)) {
            case McVersion.Given given -> versionString(given.value());
            case McVersion.Absent absent -> versionString(BuildStamp.UNKNOWN);
            case McVersion.Blank blank -> versionString(BuildStamp.UNKNOWN);
        };
    }

    /**
     * 只要原版版本号的形态：{@code Unimute <launcherVersion> (<mcVersion>) · <短 sha>}。
     *
     * <p>末尾那段构建戳（{@link BuildStamp}）是这一串里唯一回答「你看到的是哪一版」的东西。
     * 没有它，两个相隔几十个提交的 jar 在屏幕上一模一样——用户说「东西根本没变」时，
     * 我们既不能证实也不能证伪。窗口标题、主菜单左下角读的都是这一串，所以一处拼好就全都带上了。
     */
    static String versionString(String mcVersion) {
        return title(launcherVersion(), mcVersion, BuildStamp.titleSuffix(), BuildStamp.current().source());
    }

    /**
     * 本进程这份产物自报的版本；产物自己没带版本时，回落到父进程渲染的属性。
     *
     * <p>先看**本进程这份产物自己的** manifest：发行件里它一定有（两个打包器都写并从成品 jar 回读核对）。
     * 系统属性 {@code minecraft.launcher.version} 是启动计划在**父进程**里渲染好传下来的，
     * 而父进程可能跑的是 classes 目录（没有 manifest），那一格会是回退值——
     * 第十六轮实测就是这么印出来的：jar manifest 写着 0.1.0-beta1，标题却是 {@code 0.0.0-unversioned}。
     * 所以「本进程的产物自证」优先，属性只在没有戳时兜底。
     */
    static String launcherVersion() {
        String fromArtifact = BuildStamp.version();
        return BuildStamp.UNVERSIONED.equals(fromArtifact)
                ? System.getProperty("minecraft.launcher.version", fromArtifact)
                : fromArtifact;
    }

    /**
     * 标题的拼法：**四个输入决定唯一一串**，与这四样各自从哪里来无关。
     *
     * <p>抽成纯函数是因为它有两个调用面——窗口标题与主菜单左下角——而「两处各拼一遍就会在两处各错一次」。
     * 环境解析（产物自报版本、构建戳来源）留在 {@link #versionString(String)} 里，
     * 于是「无版本那一态长什么样」可以被用例直接构造出来，不必依赖测试 JVM 恰好没有包内清单。
     *
     * @param launcherVersion 要显示的版本；{@link BuildStamp#UNVERSIONED} 表示这份产物没有版本
     * @param mcVersion 原版版本号
     * @param buildSuffix 构建戳后缀，形如 {@code " - 55a81f89"}
     * @param stampSource 构建戳来源（{@link BuildStamp#current()}{@code .source()}），决定 note 说的是哪一种缺
     */
    static String title(String launcherVersion, String mcVersion, String buildSuffix, String stampSource) {
        String text = "Unimute " + launcherVersion + " (" + mcVersion + ")" + buildSuffix;
        // 落到回退值说明**这份产物自己没带版本**（没有包内清单）：{@code 0.0.0-unversioned} 不是版本号，
        // 所以标题上要把来源说出来，否则玩家会把它当成一个正常版本（截图里那句
        // `Unimute 0.0.0-unversioned (1.20.1) - unknown` 就是这样：两个 unknown 谁也没说自己是什么）。
        // 有包内清单（发行件）时一个字都不加——那一串是产物自己的声明。
        boolean unversioned = BuildStamp.UNVERSIONED.equals(launcherVersion);
        String note = versionNote(unversioned, stampSource);
        // 没有版本时，戳后缀那一段也是 `unknown`；再拼上 note 就成了「unknown (1.20.1) - unknown / no packaged …」，
        // 两个 unknown 叠着读起来像两件缺失。只在 note 会说原因时才折掉后缀那一个——原因才是玩家能行动的信息。
        if (unversioned && !note.isEmpty()) {
            text = text.replaceFirst(" - unknown$", "");
        }
        // 分隔符必须是 ASCII：这一串会**烤进启动屏的 PNG**（{@code BrandPack} → {@code SplashText.requireAscii}），
        // 而早期界面只许 ASCII。此前这里用 U+00B7（中点），于是「没有版本」这条诊断被它自己的分隔符
        // 判成 `UI_EARLY_TEXT_NOT_ASCII` 并拒绝启动——只有无版本产物会红（发行件不触发），所以更该钉死。
        return note.isEmpty() ? text : text + " / " + note;
    }

    /**
     * 版本来源那一截（纯函数，用例钉住两档与「不用加」）。
     *
     * <p>两种「没有版本」要分开说：{@code source=absent} 是整份清单都没有（直接跑 classes 目录），
     * 那时构建戳同样没有；戳从别处读到了（{@code property} / {@code entry-jar}）则只缺版本本身。
     * 把两者说成同一句，读的人会去查一个并不缺的东西。
     */
    static String versionNote(boolean unversioned, String stampSource) {
        if (!unversioned) {
            return "";
        }
        return "absent".equals(stampSource) ? "no packaged version or build stamp" : "version not packaged";
    }

    /**
     * 玩家 {@code --strict} 的取值，以及它是从命令行来的还是缺省值。
     *
     * <p>两格一起印：只印 {@code strict=false} 时，「玩家没加」与「玩家加了但没传下去」在日志上长得一模一样——
     * 后者正是这次要修的形态。
     */
    record StrictMode(boolean enabled, String source) {

        static StrictMode of(List<String> arguments) {
            // 判断只有一处（`StrictFlag.present`）：宿主那边的参数循环问的是同一条判据，
            // 两处各写一份的话，任何一侧宽起来的写法另一侧都会静默不认。
            return dev.unimute.host.StrictFlag.present(arguments)
                    ? new StrictMode(true, "command-line")
                    : new StrictMode(false, "default");
        }
    }

    private static void report(String[] args, StrictMode strict) {
        List<String> passThrough = Arrays.asList(args);
        System.out.println("UNIMUTE_ENTRY class=" + UnimuteEntry.class.getName());
        System.out.println("UNIMUTE_ENTRY java=" + System.getProperty("java.version")
                + " vm=" + System.getProperty("java.vm.name"));
        System.out.println("UNIMUTE_ENTRY classpathEntries="
                + System.getProperty("java.class.path").split(java.io.File.pathSeparator, -1).length);
        System.out.println("UNIMUTE_ENTRY natives=" + System.getProperty("java.library.path"));
        System.out.println("UNIMUTE_ENTRY bootModules=" + ModuleLayer.boot().modules().size());
        System.out.println("UNIMUTE_ENTRY passThroughArguments=" + passThrough.size());
        System.out.println("UNIMUTE_ENTRY launchTarget=" + humanValue(valueAfter(passThrough, "--launchTarget"))
                + " version=" + mcVersionOf(args).human()
                + " gameDir=" + humanValue(valueAfter(passThrough, "--gameDir"))
                + " username=" + humanValue(valueAfter(passThrough, "--username"))
                + " strict=" + strict.enabled() + " source=" + strict.source());
    }

    /** 人看的值：哨兵换成 {@code absent} 这个词，其余原样——同一形态不只出现在版本那一格。 */
    static String humanValue(String value) {
        return ABSENT.equals(value) ? "absent" : value;
    }

    /** 实参数组版本：入口拿到的是 {@code String[]}，这一层只是把它转成列表视图。 */
    static String valueAfter(String[] arguments, String flag) {
        return valueAfter(Arrays.asList(arguments), flag);
    }

    private static String valueAfter(List<String> arguments, String flag) {
        int index = arguments.indexOf(flag);
        return index >= 0 && index + 1 < arguments.size() ? arguments.get(index + 1) : ABSENT;
    }
}
