package dev.unimute.host;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 模组配置的加载时机与落点：模组在入口点里把 {@code ForgeConfigSpec} 登记进 {@code ConfigTracker}，
 * 入口点全部跑完之后由这里把盘上的 TOML 读进来挂到各自的 spec 上。
 *
 * <p><b>为什么时机必须是「入口点跑完之后」</b>：配置登记发生在模组自己的构造器里
 * （{@code ModLoadingContext.get().registerConfig(...)} 是真实制品入口点的第一行），
 * 在它之前读盘等于对着一本空账读文件。上游 FML 也是这个次序：模组构造 → 读配置 → 派发
 * {@code ModConfigEvent.Loading}。早了读不到任何配置，晚了模组已经拿默认值跑完第一轮逻辑。
 *
 * <p><b>配置目录</b>：{@code <游戏目录>/config}（上游 {@code FMLPaths.CONFIGDIR} 同一位置）。
 * 命令行路径（{@code --run} / 夹具）没有游戏目录，这时打一行
 * {@code mod-config skipped reason=no-game-dir} 而不是假装读过了。
 * {@code -Dunimute.config.dir=...} 可以显式指定，供沙箱与夹具使用（产品路径不设它）。
 *
 * <p><b>三种结局各自一行，码在行首</b>：
 * <ul>
 *   <li>{@link ModConfigCodes#CONFIG_LOADED}：读进来并挂上了（{@code isLoaded()} 为真），点名文件与键数；</li>
 *   <li>{@link ModConfigCodes#CONFIG_FILE_ABSENT}：文件不存在——模组按声明里的默认值跑，
 *       {@code isLoaded()} 保持 {@code false}，玩家改配置这件事对这份配置暂时无从谈起；</li>
 *   <li>{@link ModConfigCodes#MOD_CONFIG_PARSE_BROKEN} / {@link ModConfigCodes#MOD_CONFIG_LOAD_FAILED}：
 *       <b>带码拒绝</b>，点名字段、行号与那一行原文，绝不回落到默认值继续跑。</li>
 * </ul>
 */
public final class ModConfigLoading {

    /** 配置目录的显式覆盖键（沙箱与夹具用；产品路径不设）。 */
    public static final String CONFIG_DIR_PROPERTY = "unimute.config.dir";

    /** 本次加载绑定的游戏目录；命令行路径下为 {@code null}。 */
    private static Path gameDir;

    private ModConfigLoading() {}

    /**
     * 绑定本次加载的游戏目录（{@code HostRunner#bindInGame} 在建绑定时调用）。
     *
     * <p>一次加载只绑一次；下一次加载（同一进程里重开存档、切回标题）会再绑一次，所以这里是覆盖而不是追加。
     */
    public static void bindGameDir(Path directory) {
        gameDir = directory;
    }

    /** 当前生效的配置目录；没有游戏目录也没有覆盖值时为空。 */
    public static java.util.Optional<Path> configDir() {
        String override = System.getProperty(CONFIG_DIR_PROPERTY);
        if (override != null && !override.isBlank()) {
            return java.util.Optional.of(Path.of(override));
        }
        return java.util.Optional.ofNullable(gameDir).map(dir -> dir.resolve("config"));
    }

    /**
     * 入口点全部跑完之后调用：按 COMMON / CLIENT / SERVER 三类读配置，并逐份打一行带码的结局。
     *
     * @param ledger 记录行落点（启动日志）
     * @return 每份配置的结局（顺序：类型枚举序 → 登记序）
     */
    public static List<ConfigTracker.Outcome> afterEntrypoints(Consumer<String> ledger) {
        Objects.requireNonNull(ledger, "ledger");
        java.util.Optional<Path> directory = configDir();
        if (directory.isEmpty()) {
            ledger.accept("mod-config skipped reason=no-game-dir detail=命令行路径没有游戏目录，"
                    + "本轮不读模组配置文件（模组按声明里的默认值运行）");
            return List.of();
        }
        return load(directory.get(), ledger);
    }

    /**
     * 从给定目录读三类配置（{@link #afterEntrypoints} 的实现，也是夹具与用例的入口）。
     *
     * <p>三类都读，不因为一类失败就跳过后面的：一份坏文件属于它自己那个模组，
     * 别的模组的配置没有理由是它的人质。
     */
    public static List<ConfigTracker.Outcome> load(Path directory, Consumer<String> ledger) {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(ledger, "ledger");
        ConfigTracker tracker = ConfigTracker.INSTANCE;
        tracker.resetOutcomes();
        for (ModConfig.Type type : ModConfig.Type.values()) {
            tracker.loadConfigs(type, directory);
        }
        List<ConfigTracker.Outcome> outcomes = new ArrayList<>(tracker.outcomes());
        for (ConfigTracker.Outcome outcome : outcomes) {
            ledger.accept(line(outcome));
        }
        if (outcomes.isEmpty()) {
            ledger.accept("mod-config none dir=" + directory + " detail=这一轮没有模组登记配置文件");
        }
        return List.copyOf(outcomes);
    }

    /**
     * 一条结局的文本形态（唯一一处拼措辞）：码在前，其后是文件、模组、说明。
     *
     * <p>{@code REFUSED} 这个词只出现在真拒绝上：文件不存在是「按默认值跑」，不是拒绝——
     * 把两者写成同一个词会让「这轮有没有拒绝」这件事在日志里消失。
     */
    static String line(ConfigTracker.Outcome outcome) {
        return switch (outcome.kind()) {
            case LOADED -> ModConfigCodes.CONFIG_LOADED + " file=" + outcome.fileName() + " mod=" + outcome.modId()
                    + " " + outcome.detail();
            case FILE_ABSENT -> ModConfigCodes.CONFIG_FILE_ABSENT + " file=" + outcome.fileName() + " mod="
                    + outcome.modId() + " " + outcome.detail();
            case PARSE_BROKEN -> "REFUSED " + ModConfigCodes.MOD_CONFIG_PARSE_BROKEN + " file=" + outcome.fileName()
                    + " mod=" + outcome.modId() + " " + outcome.detail();
            case LOAD_FAILED -> "REFUSED " + ModConfigCodes.MOD_CONFIG_LOAD_FAILED + " file=" + outcome.fileName()
                    + " mod=" + outcome.modId() + " " + outcome.detail();
        };
    }
}
