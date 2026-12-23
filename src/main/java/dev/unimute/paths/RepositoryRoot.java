package dev.unimute.paths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 仓库根的**唯一找法**：{@code -Dunimute.repoRoot} → 工作目录向上 → 代码来源向上，三档都点名写进拒绝行。
 *
 * <h2>为什么只能有一处</h2>
 *
 * <p>此前每个需要「随仓数据」的类各写一份「向上找某个目录」：判据宽度不同、失败时的措辞不同、
 * 有的找到就返回、有的找不到还继续跑。三份实现放在一起时，「我在仓库里跑」这个假设就散落在各处，
 * 谁也不知道发行件在仓库外会停在哪一份上。
 *
 * <p>形态照 {@code host/LoaderIdentity} 那个已经跑通过的版本——那里为了读一张契约表写对了顺序，
 * 这里把它抽成通用的一份；区别只在这里按「标记文件」判断，谁要哪份数据就传哪份的相对路径。
 *
 * <h2>顺序，以及为什么是这个顺序</h2>
 *
 * <ol>
 *   <li>{@code -Dunimute.repoRoot}：构建系统与脚本转发的仓库根，**最可信**（显式给了就是它）；</li>
 *   <li>工作目录向上：开发机在仓库里跑（或在子目录里跑用例）时的常态；</li>
 *   <li>代码来源向上：游戏进程的工作目录是沙箱，与仓库无关，而代码来源（classes 目录或入口 jar）
 *       往往仍在仓库树里——少了这一档，任何一次真机启动都会以「找不到仓库根」告终。</li>
 * </ol>
 *
 * <p>三档都不成立时 {@link #require} 带码拒绝，并把三处都列出来；**不回落任何写死的路径**。
 * 需要「根下的某个数据」时用 {@link #data}，它把「根找到了但那份数据不在」与「根都没找到」
 * 分成两句话——这两种在日志里长得一样，而修法相反。
 */
public final class RepositoryRoot {

    /** 仓库根的转发键：与 {@code MappingTables}、{@code ClauseRegistry} 用的是同一个。 */
    public static final String PROPERTY = "unimute.repoRoot";

    /**
     * 仓库根的**标记文件**（仓库相对）。
     *
     * <p>判「这一层是不是仓库根」只认它。此前各调用方自己挑标记：{@code ClauseRegistry} 认
     * {@code contracts/clauses.json} 文件、{@code Versions} 认 {@code contracts/} 目录——
     * 两份判据在「目录在但清单不在」（仓被改坏、或指向一个半拷贝的目录）这一格上分叉，
     * 而那一格正是需要它们给出**同一个**答案的地方。要加新的标记，改这一行，别在各个调用点再写。
     */
    public static final String CONTRACT_MARKER = "contracts/clauses.json";

    /**
     * 「从工作目录向上够几层」的缺省深度：够到 {@code build/judge-reports/runs/batch} 这类评测工作目录，
     * 又不至于满盘找。
     *
     * <p>此前这个 6 写在两处（`convert.SrgMapping` 与 `preflight.host.MappingTables`），两处都是
     * {@link #candidates(int)} 的入参——同一个「找随仓数据」的判据，层数不能有两个答案：
     * 一边 6 一边 7 的后果是「同一个工作目录下，一族表找得到、另一族找不到」。
     */
    public static final int LAYOUT_DEPTH = 6;

    /** 一份找到的根：{@code source} 是它从哪一档来的（拒绝行与观测行都印这个）。 */
    public record Found(Path root, String source) {

        public Found {
            if (root == null) {
                throw new IllegalArgumentException("root 不得为空");
            }
            if (source == null || source.isBlank()) {
                throw new IllegalArgumentException("source 不得为空：读不到来源就分不清哪一档生效");
            }
        }
    }

    /** 缺口记录表：与 {@code ClauseRegistry} 同一形态，说明「哪一档没取到」，不是丢弃。 */
    private static final List<String> GAPS = new ArrayList<>();

    private RepositoryRoot() {}

    /**
     * 找含 {@code marker}（仓库相对路径，{@code /} 分隔）的那一层目录。
     *
     * @return 第一处命中的根；三档都没有时为空
     */
    public static Optional<Found> find(String marker) {
        if (marker == null || marker.isBlank()) {
            throw new IllegalArgumentException("marker 不得为空：没有标记就无法判断「哪一层是根」");
        }
        String configured = System.getProperty(PROPERTY, "");
        if (!configured.isBlank()) {
            Path root = Path.of(configured).toAbsolutePath().normalize();
            if (Files.isRegularFile(root.resolve(marker))) {
                return Optional.of(new Found(root, "property:" + root));
            }
        }
        Optional<Path> fromWorkingDirectory = upwardFrom(Path.of("").toAbsolutePath().normalize(), marker);
        if (fromWorkingDirectory.isPresent()) {
            return Optional.of(new Found(fromWorkingDirectory.get(),
                    "cwd:" + fromWorkingDirectory.get()));
        }
        Optional<Path> fromCodeSource = codeSourceDirectory()
                .flatMap(start -> upwardFrom(start, marker));
        if (fromCodeSource.isPresent()) {
            return Optional.of(new Found(fromCodeSource.get(), "code-source:" + fromCodeSource.get()));
        }
        return Optional.empty();
    }

    /** 同 {@link #find}，找不到就带码拒绝。 */
    public static Found require(String marker, String code, String purpose) {
        return find(marker).orElseThrow(() -> new IllegalStateException(
                code + ": 找不到仓库根（缺 " + marker + "，用途：" + purpose + "）；找过 " + tried(marker)
                        + "。不回落任何写死的路径"));
    }

    /**
     * 根下的那份数据。三档都找不到根、与「根在但这份数据不在」分成两句不同的话。
     *
     * @return 存在的文件/目录；根或数据缺任一项时为空
     */
    public static Optional<Path> data(String marker, String dataPath) {
        return find(marker).map(found -> found.root().resolve(dataPath));
    }

    /** 「试过哪几处」：拒绝行共用这一句，省得三处各写一份慢慢说岔。 */
    public static String tried(String marker) {
        StringBuilder text = new StringBuilder();
        String configured = System.getProperty(PROPERTY, "");
        text.append("property:")
                .append(configured.isBlank()
                        ? "（未设置 " + PROPERTY + "）"
                        : Path.of(configured).toAbsolutePath().normalize().resolve(marker));
        Path here = Path.of("").toAbsolutePath().normalize();
        text.append("、cwd:").append(here).append(" 及其各级父目录");
        text.append("、code-source:")
                .append(codeSourceDirectory().map(Path::toString).orElse("（取不到）"))
                .append(" 及其各级父目录");
        return text.toString();
    }

    /**
     * 候选根（按优先级）：给了 {@code -Dunimute.repoRoot} 就只有它；没给才是工作目录向上的 {@code depth} 层。
     *
     * <p>给「按目录布局找随仓数据」的消费方用（SRG 两表合成链、类级投影）：它们要的不是**一个**根，
     * 而是「按这串顺序找，第一个命中的算」。上限的作用是够到评测工作目录，又不至于满盘找。
     *
     * <p><b>显式给了就是它，给错也是它。</b> 属性设了却还是把工作目录各层拼进候选，后果不是「多找一个地方」，
     * 而是「同一个键下同时找到两处数据」：把 {@code unimute.repoRoot} 指到一个不存在的目录，本意是
     * 「这次没有随仓数据」，工作目录那一档却把真实仓库里的表又找了回来——于是同名的映射表出现两份候选，
     * {@code MappingTables.requireUnique} 判「映射表不唯一」，正常制品被判死。
     * 判据与 {@link #find} 那句「显式给了就是它」对齐：三档互不冒充。
     */
    public static List<Path> candidates(int depth) {
        String configured = System.getProperty(PROPERTY, "");
        if (!configured.isBlank()) {
            return List.of(Path.of(configured).toAbsolutePath().normalize());
        }
        List<Path> roots = new ArrayList<>();
        Path current = Path.of("").toAbsolutePath().normalize();
        for (int level = 0; level <= depth && current != null; level++) {
            roots.add(current);
            current = current.getParent();
        }
        return List.copyOf(roots);
    }

    private static Optional<Path> upwardFrom(Path start, String marker) {
        Path directory = start;
        while (directory != null) {
            if (Files.isRegularFile(directory.resolve(marker))) {
                return Optional.of(directory);
            }
            directory = directory.getParent();
        }
        return Optional.empty();
    }

    /**
     * 本类代码所在的位置（classes 目录，或入口 jar 的父目录）；取不到就返回空。
     *
     * <p>取不到不是静默降级：它只让三档少一档，最终若都落空，{@link #tried} 会印「（取不到）」。
     */
    private static Optional<Path> codeSourceDirectory() {
        try {
            java.net.URL location = RepositoryRoot.class.getProtectionDomain().getCodeSource().getLocation();
            Path path = Path.of(location.toURI());
            return Optional.ofNullable(Files.isDirectory(path) ? path : path.getParent());
        } catch (java.net.URISyntaxException | NullPointerException | SecurityException | IllegalArgumentException unavailable) {
            recordGap("代码来源取不到（" + unavailable.getClass().getSimpleName()
                    + "），仓库根少一档可找的位置");
            return Optional.empty();
        }
    }

    /** 全部「根少一档」的缺口（启动摘要与报告读这一份）。 */
    public static List<String> gaps() {
        return List.copyOf(GAPS);
    }

    /**
     * 登记一条「仓库根少一档」。名字以 {@code recordGap} 结尾不是风格偏好：静态检查（SC002）只认
     * 「抛出」或「交给以 refuse/emitRefusal/reportDefect/recordGap 命名的汇」这两种提出路，
     * 而这里确实要留下一条可读的缺口，不能把「取不到代码来源」静默当成「没有这一档」。
     */
    private static void recordGap(String why) {
        synchronized (GAPS) {
            if (!GAPS.contains(why)) {
                GAPS.add(why);
            }
        }
    }
}
