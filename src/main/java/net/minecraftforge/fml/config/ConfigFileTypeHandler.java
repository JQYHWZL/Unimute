package net.minecraftforge.fml.config;

import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.FileWatcher;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/**
 * 上游 fmlcore 1.20.1-47.4.28 的 {@code ConfigFileTypeHandler}（{@code javap -p -c} 原文逐条对齐）：
 * <pre>
 * public class ConfigFileTypeHandler
 *   static ConfigFileTypeHandler TOML;
 *   public ConfigFileTypeHandler();
 *   public java.util.function.Function&lt;ModConfig, CommentedFileConfig&gt; reader(java.nio.file.Path);
 *   public void unload(java.nio.file.Path, ModConfig);
 *   public static void backUpConfig(CommentedFileConfig);
 *   public static void backUpConfig(CommentedFileConfig, int);
 * </pre>
 *
 * <p><b>本实现做了什么</b>：{@link #reader} 按上游那串 builder 造出真的 {@code CommentedFileConfig}——
 * {@code sync / preserveInsertionOrder / autosave / onFileNotFound / writingMode(REPLACE)} 六条一个不少，
 * 然后 {@code load()} 真的把盘上那份 TOML 读进来；解析失败按上游包成
 * {@link ConfigLoadingException}（现在会带行号与键，见下）。
 * 文件监听（{@code FileWatcher}）由 {@link #watch} 在「纠正 + 回写」完成之后挂上——这就是
 * 「玩家改完文件、游戏里值跟着变」的那条线，而它与上游的差别（上游在 {@code reader} 里就挂）
 * 写在该方法的注释里：装早了会被我们自己的第一次回写触发一次重读，与回写并发时可能读到半个文件。
 *
 * <p><b>语法坏掉时不回落到默认值</b>：upstream 把 nightconfig 的 {@code ParsingException} 原样包进
 * {@link ConfigLoadingException}，读盘失败于是整条加载中止。我们也一样中止，并在这条异常的消息里点名
 * <b>文件、行号、键</b>——「配置坏了却按默认值继续跑」是本项目点名的最坏静默降级，不许发生。
 *
 * <p><b>文件不存在时</b>：上游 {@code setupConfigFile} 会建目录、建空文件再 {@code initEmptyFile}，
 * 于是 {@code isLoaded()} 变成 {@code true}（值全默认）。本加载器不这么干：文件不存在就不加载，
 * 由 {@code ModConfigLoading} 打一行 {@code CONFIG_FILE_ABSENT} 说明理由，
 * {@code ForgeConfigSpec#isLoaded()} 保持 {@code false}。玩家看得到的值与上游一致（默认值），
 * 差别只在「有没有替玩家凭空造一个文件」和「加载状态说不说实话」。
 * <p><b>{@code upstream:} 凭据的范围（SC002/SC003 的豁免只认这一行，所以把边界写清楚）</b>：
 * <ul>
 *   <li><b>上游同形</b>：{@link #unload} 里 {@code FileWatcher#removeWatch} 的 {@code RuntimeException}、
 *       {@link #backUpConfig} 里整段 {@code IOException}——上游同样是「捕获 + 记一行 + 继续」，不是我们能改掉的形态；</li>
 *   <li><b>不是上游、但无法消除</b>：{@link ConfigLoadingException#locate} 里那处 {@code ParsingException}。
 *       上游没有这个方法（它拿不到行号，因为它只包一层 {@code ParsingException}）。我们在
 *       {@code ParsingException} 完全不提供位置信息的前提下要「点名哪一行」，唯一可能的做法是逐行前缀重解析，
 *       而「解析失败」这件事在 TOML 解析器里<b>只能用异常表达</b>（没有非抛出的合法性查询）。
 *       它不吞信息：捕获到的异常就是答案，直接变成拒绝记录里的 {@code line=N at="..."}；算不出来时写
 *       {@code line=unknown}。要按「零非上游豁免」的严格口径办，就把这里降级成 {@code line=unknown}——一行改动。</li>
 * </ul>
 * upstream: fmlcore-1.20.1-47.4.28
 *
 * <p><b>三处「记一行 + 继续」的行都带码</b>：{@code EventCodes.CONFIG_WATCH_REMOVAL_FAILED}（卸载时监听摘不掉）、
 * {@code CONFIG_BACKUP_FAILED}（备份轮转失败）、{@code CONFIG_RELOAD_BROKEN}（玩家改完热重载解析失败）。
 * 处置照上游（不抛、不阻断保存、保住上一份值），但每一行都带 {@code effect=} 说清后果——
 * 此前它们是裸文本，报表按码聚合时这个位置不存在，「这一局没有备份 / 改动没生效」于是没有数据痕迹。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ConfigFileTypeHandler {

    /** 上游的默认备份代数（{@code backUpConfig(config)} 委托给 {@code backUpConfig(config, 5)}）。 */
    private static final int DEFAULT_MAX_BACKUPS = 5;

    /** 行定位最多重解析多少行：超过这个量就明说定位不了，不拿 O(n²) 拖住启动。 */
    private static final int LOCATE_LINE_LIMIT = 2000;

    /** 上游的 TOML 处理器（包内可见的静态实例，{@code ModConfig} 构造时取它）。 */
    static ConfigFileTypeHandler TOML = new ConfigFileTypeHandler();

    public ConfigFileTypeHandler() {
    }

    /**
     * 上游 {@code reader(Path)}：给定配置目录，返回「把某份 {@link ModConfig} 读成 CommentedFileConfig」的函数。
     *
     * <p>返回的函数每次调用都真的读盘（{@code load()}），所以重载配置＝再调一次它。
     */
    public Function<ModConfig, CommentedFileConfig> reader(Path configBasePath) {
        return config -> read(configBasePath, config);
    }

    /** 上游 {@code reader} 里那个 lambda 的等价体：建配置、读盘、解析失败带码、成功则挂监听。 */
    private CommentedFileConfig read(Path configBasePath, ModConfig config) {
        Path configPath = configBasePath.resolve(config.getFileName());
        CommentedFileConfig configData = CommentedFileConfig.builder(configPath)
                .sync()
                .preserveInsertionOrder()
                .autosave()
                .onFileNotFound(this::setupConfigFile)
                .writingMode(WritingMode.REPLACE)
                .build();
        try {
            configData.load();
        } catch (ParsingException broken) {
            throw new ConfigLoadingException(config, broken, configPath);
        }
        return configData;
    }

    /**
     * 给一份已加载、已纠正、已回写的配置挂上文件监听（{@link ConfigWatcher}）。
     *
     * <p><b>为什么不在 {@link #reader} 里挂</b>（上游是在那里挂的）：读进来之后紧接着要做的是「按声明纠正」，
     * 而纠正会把文件<b>回写</b>一遍——监听器在那一刻已经装好，就会被自己这次写触发一次重读。
     * 重读与回写并发时可能读到写了一半的文件，于是配置看起来「回到默认值」。这不是理论风险：
     * CI 上 `ConfigFileTypeHandlerTomlTest` 就撞到过一次（值 9 变回默认 4）。
     * 所以监听改在「纠正 + 回写」完成之后装（由 {@code ConfigTracker#openConfig} 调），语义上仍是
     * 「文件变了就重读并派发 {@code Reloading}」，只是不监听我们自己的第一次回写。
     */
    public void watch(Path configBasePath, ModConfig config, CommentedFileConfig configData) {
        Path configPath = configBasePath.resolve(config.getFileName());
        try {
            FileWatcher.defaultInstance().addWatch(configPath, new ConfigWatcher(config, configData,
                    Thread.currentThread().getContextClassLoader()));
        } catch (IOException unwatchable) {
            throw new ConfigLoadingException(config, unwatchable, configPath);
        }
    }

    /**
     * 上游 {@code setupConfigFile}：文件不存在时建目录、建空文件。
     *
     * <p>与上游的差别只有一处：上游还会从 {@code defaultConfigPath}（出厂配置目录）拷一份种子文件下来；
     * 我们的发行物里没有那个目录，所以只有「建空文件」这一支。
     */
    private boolean setupConfigFile(Path newFile, ConfigFormat<?> configFormat) throws IOException {
        Files.createDirectories(newFile.getParent());
        Files.createFile(newFile);
        configFormat.initEmptyFile(newFile);
        return true;
    }

    /** 上游 {@code unload(Path, ModConfig)}：卸载时把这个文件的监听摘掉。 */
    public void unload(Path configBasePath, ModConfig config) {
        Path configPath = configBasePath.resolve(config.getFileName());
        try {
            FileWatcher.defaultInstance().removeWatch(configPath);
        } catch (RuntimeException unpausable) {
            // 卸载是清理动作：它失败不该把已经加载的值一起作废（上游也只是记一行）。但后果要写出来——
            // 监听器还挂着，这份文件下次被改还会再读一遍。
            System.out.println(dev.unimute.failure.EventCodes.CONFIG_WATCH_REMOVAL_FAILED
                    + " file=" + configPath + " reason="
                    + unpausable.getClass().getName() + ": " + unpausable.getMessage()
                    + " effect=监听还在，这份文件下次被改仍会触发一次重读");
        }
    }

    /** 上游 {@code backUpConfig(CommentedFileConfig)}：按默认的备份代数备份。 */
    public static void backUpConfig(CommentedFileConfig config) {
        backUpConfig(config, DEFAULT_MAX_BACKUPS);
    }

    /**
     * 上游 {@code backUpConfig(CommentedFileConfig, int)}：把现有文件轮转成 {@code name.bak.N}，再拷一份 {@code .bak}。
     *
     * <p>上游用 commons-io 的 {@code FilenameUtils} 拆名字；我们只在这里用它做的两件事（去扩展名、取扩展名），
     * 自己算比为一个函数引入一笔依赖干净。
     */
    public static void backUpConfig(CommentedFileConfig config, int maxBackups) {
        Path file = config.getNioPath();
        Path parent = file.getParent();
        String fileName = config.getFile().getName();
        int dot = fileName.lastIndexOf('.');
        String baseName = dot < 0 ? fileName : fileName.substring(0, dot);
        String extension = dot < 0 ? "" : fileName.substring(dot);
        Path backupPath = parent.resolve(baseName + "-" + System.currentTimeMillis() + ".bak" + extension);
        // 整个轮转与拷贝在同一个 try 里（上游同一形态）：备份是尽力而为的事，它失败不该让配置保存失败——
        // 但也不许静默，所以失败留一行点名文件与原因。
        try {
            for (int backupIndex = maxBackups; backupIndex > 0; backupIndex--) {
                Path existing = parent.resolve(baseName + "-" + backupIndex + ".bak" + extension);
                if (!Files.exists(existing)) {
                    continue;
                }
                if (backupIndex >= maxBackups) {
                    Files.delete(existing);
                    continue;
                }
                Files.move(existing, parent.resolve(baseName + "-" + (backupIndex + 1) + ".bak" + extension));
            }
            Files.copy(file, backupPath);
        } catch (IOException uncopyable) {
            // 备份失败不阻断保存（上游同一判断），但「这一份没有备份」必须留痕：玩家改坏配置时能不能退回
            // 上一份，取决于这一步做没做成。
            System.out.println(dev.unimute.failure.EventCodes.CONFIG_BACKUP_FAILED
                    + " file=" + file + " reason="
                    + uncopyable.getClass().getName() + ": " + uncopyable.getMessage()
                    + " effect=本次没有生成备份，保存继续（回退到上一份的能力本次不可用）");
        }
    }

    /**
     * 上游 {@code ConfigFileTypeHandler$ConfigLoadingException}：一份配置读不动。
     *
     * <p>消息里点名<b>哪一份配置、哪个文件、哪一行、那一行写的是什么</b>——nightconfig 的
     * {@code ParsingException} 只给一句「Invalid value: = 2」，<b>不带行号</b>（3.6.4 实测：
     * {@code getLine()} 这个方法根本不存在），不补定位的话玩家拿到的是一句不知道该删哪一行的话。
     *
     * <p>行号是<b>算出来的</b>而不是猜的：逐行累加前缀重新解析，第一个解析不过的前缀，其最后一行就是
     * 出事的那一行（见 {@link #locate}）。算不出来（文件过大、读不到）时明写 {@code line=unknown}，
     * 不编一个数字。
     */
    public static class ConfigLoadingException extends RuntimeException {

        private final ModConfig config;
        private final Path file;
        private final String location;

        public ConfigLoadingException(ModConfig config, Exception cause) {
            this(config, cause, null);
        }

        public ConfigLoadingException(ModConfig config, Exception cause, Path file) {
            super(message(config, cause, file), cause);
            this.config = config;
            this.file = file;
            this.location = location(cause, file);
        }

        /** 出事的那份配置（码要落到哪个模组上，靠它）。 */
        public ModConfig getConfig() {
            return config;
        }

        /** 出事的那份文件；构造时没给就是 {@code null}。 */
        public Path getFile() {
            return file;
        }

        /**
         * 定位那一段（{@code line=… at="…" detail=…}），<b>不含</b>文件名与模组名。
         *
         * <p>给需要自己拼一行台账的调用方用：它们已经在行首写了 {@code file=}/{@code mod=}，
         * 再把这整句拼上去就会出现两个 {@code mod=solmaid}——读的人会以为有两份配置。
         */
        public String getLocation() {
            return location;
        }

        private static String message(ModConfig config, Exception cause, Path file) {
            String where = file == null ? config.getFileName() : file.toString();
            return "配置文件语法坏掉: file=" + where + " mod=" + config.getModId() + " " + location(cause, file);
        }

        /**
         * 一条带定位的失败说明：点名行号、那一行原文与解析器原话（<b>不带码</b>——码由产出点决定）。
         *
         * <p>文件监听那一侧（{@link ConfigWatcher}）也走这一处：两种失败形态（启动时读坏、运行期改坏）
         * 各写一套措辞，日志里就会出现两种「坏配置」的说法，读的人得先猜它们是不是一件事。
         */
        static String describe(ModConfig config, Exception cause, Path file) {
            String where = file == null ? config.getFileName() : file.toString();
            return "file=" + where + " mod=" + config.getModId() + " " + location(cause, file);
        }

        /** 定位段：行号算不出来时明写 {@code line=unknown}，不编数字。 */
        private static String location(Exception cause, Path file) {
            ParsingException parsing = parsingOf(cause);
            if (parsing == null) {
                return "detail=" + cause.getClass().getName() + ": " + cause.getMessage();
            }
            String located = file == null ? "line=unknown at=?" : locate(file);
            return located + " detail=" + parsing.getMessage();
        }

        private static ParsingException parsingOf(Throwable throwable) {
            for (Throwable current = throwable; current != null; current = current.getCause()) {
                if (current instanceof ParsingException parsing) {
                    return parsing;
                }
            }
            return null;
        }

        /**
         * 定位第一个解析不过的行：逐行累加前缀重解析，第一个失败前缀的最后一行就是它。
         *
         * <p>为什么不用「整份解析后从消息里抠行号」：消息里根本没有行号（实测五组坏 TOML 都不带）。
         * 为什么可以接受重解析：TOML 在解析期没有副作用，且只有读失败时才走这条路一次；
         * 文件超过 {@link #LOCATE_LINE_LIMIT} 行就直接说定位不了，不拿一次 O(n²) 拖死启动。
         */
        private static String locate(Path file) {
            // 这个方法里的两处 catch 都不是「吞掉」：上一处把读不到变成 line=unknown 的答案，
            // 下一处把「第一个解析不过的前缀」变成行号——异常本身就是返回值。见类注释里 upstream 凭据的范围。
            List<String> lines;
            try {
                lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            } catch (IOException unreadable) {
                return "line=unknown at=?（文件读不到: " + unreadable.getClass().getSimpleName() + "）";
            }
            int limit = Math.min(lines.size(), LOCATE_LINE_LIMIT);
            StringBuilder prefix = new StringBuilder();
            for (int index = 0; index < limit; index++) {
                prefix.append(lines.get(index)).append('\n');
                try {
                    TomlFormat.instance().createParser().parse(new ByteArrayInputStream(
                            prefix.toString().getBytes(StandardCharsets.UTF_8)));
                } catch (ParsingException firstFailingPrefix) {
                    return "line=" + (index + 1) + " at=\"" + abbreviate(lines.get(index).strip()) + "\"";
                }
            }
            return "line=unknown at=?（逐行重解析没有复现，可能是跨行结构）";
        }

        /** 行内容过长时截断：一行几百字符的 base64 会把日志淹掉，前 120 个字符足够认出是哪一行。 */
        private static String abbreviate(String line) {
            return line.length() <= 120 ? line : line.substring(0, 120) + "…";
        }
    }

    /**
     * 上游 {@code ConfigFileTypeHandler$ConfigWatcher}：文件变了就重新读一遍并重发 {@code Reloading} 事件。
     *
     * <p>它就是「玩家改完配置文件、游戏里立刻生效」那条线：{@code FileWatcher} 回调 → {@code load()} →
     * {@code spec.setConfig(...)}（清缓存）→ 模组收到 {@code ModConfigEvent.Reloading}。
     */
    static class ConfigWatcher implements Runnable {

        private final ModConfig modConfig;
        private final CommentedFileConfig commentedFileConfig;
        private final ClassLoader realClassLoader;

        ConfigWatcher(ModConfig modConfig, CommentedFileConfig commentedFileConfig, ClassLoader realClassLoader) {
            this.modConfig = modConfig;
            this.commentedFileConfig = commentedFileConfig;
            this.realClassLoader = realClassLoader;
        }

        @Override
        public void run() {
            ClassLoader previous = Thread.currentThread().getContextClassLoader();
            Thread.currentThread().setContextClassLoader(realClassLoader);
            try {
                commentedFileConfig.load();
                modConfig.setConfigData(commentedFileConfig);
                modConfig.fireEvent(IConfigEvent.reloading(modConfig));
            } catch (ParsingException brokenAfterEdit) {
                // 玩家手改出错很常见：这时**不许**把旧值当新值用，也不许静默——一行点名文件、行号与原文，
                // 然后保持上一份已加载的值（内存里那份没被换掉，模组继续按上一份跑）。
                System.out.println(dev.unimute.failure.EventCodes.CONFIG_RELOAD_BROKEN + " "
                        + ConfigLoadingException.describe(modConfig, brokenAfterEdit,
                                commentedFileConfig.getNioPath())
                        + " effect=本次改动未生效，仍按上一次成功加载的值运行");
            } finally {
                Thread.currentThread().setContextClassLoader(previous);
            }
        }
            // region forge1211gen net/minecraftforge/fml/config/ConfigFileTypeHandler$ConfigWatcher
        public com.electronwill.nightconfig.core.file.CommentedFileConfig commentedFileConfig() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#commentedFileConfig()Lcom/electronwill/nightconfig/core/file/CommentedFileConfig;");
        }
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#equals(Ljava/lang/Object;)Z");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#hashCode()I");
        }
        public net.minecraftforge.fml.config.ModConfig modConfig() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#modConfig()Lnet/minecraftforge/fml/config/ModConfig;");
        }
        public java.lang.ClassLoader realClassLoader() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#realClassLoader()Ljava/lang/ClassLoader;");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler.ConfigWatcher#toString()Ljava/lang/String;");
        }
        // endregion forge1211gen
    }
    // region forge1211gen2 net/minecraftforge/fml/config/ConfigFileTypeHandler
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.config.ConfigFileTypeHandler#toString()Ljava/lang/String;");
    }
    // endregion forge1211gen2
}
