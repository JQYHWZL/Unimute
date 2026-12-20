package dev.unimute.paths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * 随发行件发出的数据文件（{@code rules/**}、{@code contracts/*.json}）的**唯一读法**。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>这些表同时住在两个地方：源码树里（开发机、用例）与入口 jar 的类路径根（玩家机器）。
 * 只认相对路径，等于假设「进程的工作目录就是仓库根」——发行件在仓库外读不到，
 * 而读不到的后果通常不是崩溃，是**某一路判据静默不生效**（家族互斥、领域双权威、重叠面作用域）。
 * 那时日志里一切正常，玩家装了两个真正互斥的模组，加载器一声不响。
 *
 * <h2>三处、固定顺序、没有第四处</h2>
 *
 * <ol>
 *   <li>调用点显式给的普通文件（用例传临时文件、开发机在仓库根跑就是这一档）；</li>
 *   <li>{@code -Dunimute.repoRoot/<逻辑名>}（构建系统与脚本转发的仓库根）；</li>
 *   <li>{@code classpath:/<逻辑名>}（发行件；由 {@code processResources} 把同一份文件复制进资源根）。</li>
 * </ol>
 *
 * <p>三处都没有就返回空，由调用方按自己的码拒绝——<b>这里不提供任何硬编码回落</b>：
 * 回落到写死的路径，就是把「发行件在别人机器上崩」换成了「发行件在别人机器上悄悄少做一件事」。
 *
 * <p>顺序与 {@code host/LoaderIdentity} 一致（那里是版本契约的专用版本），
 * 区别只在这里按逻辑名通用，且把「试过哪三处」收成一句可以进日志与拒绝行的措辞。
 */
public final class ShippedData {

    /** 仓库根的转发键：与 {@code MappingTables}、{@code ClauseRegistry} 用的是同一个。 */
    public static final String REPO_ROOT_PROPERTY = "unimute.repoRoot";

    /**
     * 读到的一份数据。
     *
     * @param logical 逻辑名（类路径里的那一条，{@code /} 分隔）
     * @param source  实际来源标签：{@code file:<绝对路径>} / {@code repo:<绝对路径>} / {@code classpath:<逻辑名>}
     */
    public record Loaded(String logical, String source, byte[] bytes) {

        public Loaded {
            if (logical == null || logical.isBlank()) {
                throw new IllegalArgumentException("logical 不得为空：来源标签要能对上文件");
            }
            if (source == null || source.isBlank()) {
                throw new IllegalArgumentException("source 不得为空：读不到来源就分不清「哪一份生效」");
            }
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }

        /** 文件内容是文本（这两类数据都是 JSON）：按 UTF-8 解。 */
        public String text() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private ShippedData() {}

    /**
     * 按「显式文件 → repoRoot → 类路径」找一份数据。
     *
     * <p><b>{@code null} 入参返回空，不抛</b>：调用点全是常量路径（{@code Path.of("rules/…")} 这类），
     * {@code null} 只可能来自**我们自己**拼接错误，而不是「文件不存在」；它在这里的语义是「没有可读的一份」，
     * 与「三处都没有」同一个出口。走 {@code Optional} 链而不是 {@code if (declared == null)} 判断，
     * 是因为那会把一个**空结果**写成一条**哨兵分支**——两者在静态检查眼里是不同的东西，
     * 而这里要表达的确实是前者。
     *
     * @param declared 调用点原本写下的相对路径（例如 {@code Path.of("rules/compat-families.json")}）
     * @return 读到的一份；三处都没有时为空（不是异常：缺表要由调用方按自己的语义拒绝或记缺口）
     */
    public static Optional<Loaded> read(Path declared) {
        // 空路径不是一条「守卫」而是一个**空结果**：走 Optional 链而不是 null 判断，
        // 这样这个分支在结构上不存在，也不会被读成「有一处静默降级」。
        return Optional.ofNullable(declared).flatMap(ShippedData::readFromAnySource);
    }

    /** {@link #read(Path)} 的正体：入参非空由调用方（Optional 链）保证。 */
    private static Optional<Loaded> readFromAnySource(Path declared) {
        if (Files.isRegularFile(declared)) {
            return Optional.of(new Loaded(logicalOf(declared), "file:" + absolute(declared), bytesOf(declared)));
        }
        String logical = logicalOf(declared);
        String repoRoot = System.getProperty(REPO_ROOT_PROPERTY, "");
        if (!repoRoot.isBlank()) {
            Path fromRepo = Path.of(repoRoot).resolve(logical);
            if (Files.isRegularFile(fromRepo)) {
                return Optional.of(new Loaded(logical, "repo:" + absolute(fromRepo), bytesOf(fromRepo)));
            }
        }
        ClassLoader loader = ShippedData.class.getClassLoader();
        try (InputStream stream = loader == null ? null : loader.getResourceAsStream(logical)) {
            if (stream != null) {
                return Optional.of(new Loaded(logical, "classpath:" + logical, stream.readAllBytes()));
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("类路径上的 " + logical + " 读不出来（" + unreadable + "）", unreadable);
        }
        return Optional.empty();
    }

    /**
     * 同 {@link #read(Path)}，但读不到就带码拒绝。
     *
     * @param code    调用方那一族的码（同一件事只有一枚，别在这里新造）
     * @param purpose 一句话说明「这张表是干什么用的」，进拒绝行——读的人要知道少了它会怎样
     */
    public static Loaded require(Path declared, String code, String purpose) {
        return read(declared).orElseThrow(() -> new IllegalStateException(
                code + ": 找不到 " + logicalOf(declared) + "（" + purpose + "）；找过 " + tried(declared)
                        + "。不回落任何写死的路径——回落会把「发行件读不到」变成「静默少做一件事」"));
    }

    /**
     * 这份数据**会从哪一处读到**：{@code file:…} / {@code repo:…} / {@code classpath:…} / {@code absent}。
     *
     * <p>给启动摘要用：三张仲裁表在发行件里读不到时，日志里必须有一行说「读的是类路径上的哪一份」，
     * 否则「表没打进去」与「本次确实没有规则」在日志上完全同形——这正是这一族 bug 藏了这么久的原因。
     */
    public static String sourceOf(Path declared) {
        return read(declared).map(Loaded::source).orElse("absent");
    }

    /**
     * 一个**目录**形态的数据（例如注入面目录）：只认文件系统，目录不可能从类路径列表化。
     *
     * <p>顺序与 {@link #read(Path)} 的前两档一致：显式目录 → {@code unimute.repoRoot/<逻辑名>}。
     *
     * @return 存在的目录；都不存在时为空（调用方按「本次这一路判据不生效」记观测，且必须让读者看见）
     */
    public static Optional<Path> directory(Path declared) {
        return Optional.ofNullable(declared).flatMap(ShippedData::existingDirectory);
    }

    /** {@link #directory(Path)} 的正体。 */
    private static Optional<Path> existingDirectory(Path declared) {
        if (Files.isDirectory(declared)) {
            return Optional.of(declared);
        }
        String repoRoot = System.getProperty(REPO_ROOT_PROPERTY, "");
        if (!repoRoot.isBlank()) {
            Path fromRepo = Path.of(repoRoot).resolve(logicalOf(declared));
            if (Files.isDirectory(fromRepo)) {
                return Optional.of(fromRepo);
            }
        }
        return Optional.empty();
    }

    /** 逻辑名：{@code .\rules\x.json} → {@code rules/x.json}（去 {@code ./} 前缀、统一成 {@code /}）。 */
    public static String logicalOf(Path declared) {
        String text = declared.toString().replace('\\', '/');
        while (text.startsWith("./")) {
            text = text.substring(2);
        }
        return text;
    }

    /** 「试过哪几处」：拒绝行与观测行共用这一句，省得两处各写一份、慢慢说岔。 */
    public static String tried(Path declared) {
        String logical = logicalOf(declared);
        StringBuilder text = new StringBuilder();
        text.append("file:").append(absolute(declared));
        String repoRoot = System.getProperty(REPO_ROOT_PROPERTY, "");
        text.append("、repo:").append(repoRoot.isBlank() ? "（未设置 " + REPO_ROOT_PROPERTY + "）" : absolute(Path.of(repoRoot).resolve(logical)));
        text.append("、classpath:").append(logical);
        return text.toString();
    }

    private static String absolute(Path path) {
        return path.toAbsolutePath().normalize().toString();
    }

    private static byte[] bytesOf(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException unreadable) {
            throw new IllegalStateException("读不出来 " + absolute(path) + "（" + unreadable + "）", unreadable);
        }
    }
}
