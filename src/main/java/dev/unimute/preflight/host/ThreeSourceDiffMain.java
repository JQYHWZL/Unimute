package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 三来源差集的命令行入口：**建表、导出、按来源过滤**三个动作各一个开关。
 *
 * <p>它同时是这张表的消费方：{@code --table} 读一份已导出的表，{@code --source} 按来源过滤并逐行印出。
 * 报表里「过滤结果与人工抽查一致」那一句，抽查的就是这个入口印出来的行——不是另一份脚本另算一遍。
 *
 * <h2>为什么第一个动作是「让输入自证」</h2>
 *
 * <p>表的每一行都在说「这一条来自原版 / 补丁加 / 垫片加」，那么三份输入必须能被别人按同一组 sha 复算：
 * 本入口把三份输入的 sha256 与规模一起印出来，别人拿同样三份输入跑同一条命令，应当得到同一份表哈希。
 * 少这一个动作，表里的来源就只是「我记得当时是这么跑的」。
 *
 * <h2>用法</h2>
 *
 * <pre>
 * 建表：--vanilla &lt;客户端索引 jar&gt; --surface &lt;旧差集 tsv&gt; [--shim &lt;jar|classes 目录&gt;] --out &lt;目录&gt;
 * 过滤：--table &lt;导出的 tsv&gt; --source &lt;vanilla|patch|shim&gt; [--limit N]
 * 追责：--table &lt;导出的 tsv&gt; --require &lt;类#成员&gt;
 * </pre>
 *
 * <p>退出码：{@code 0} 正常 / {@code 1} 带码拒绝（来源标不出来、输入自证不符）/ {@code 2} 用法错 /
 * {@code 3} 读不动输入。四档分开，是为了让「拒绝」与「崩溃」不再共用同一个数——本仓记过这次事故。
 */
public final class ThreeSourceDiffMain {

    private static final int EXIT_OK = 0;
    private static final int EXIT_REFUSED = 1;
    private static final int EXIT_USAGE = 2;
    private static final int EXIT_FAILED = 3;

    private ThreeSourceDiffMain() {}

    public static void main(String[] args) {
        System.exit(dispatch(args));
    }

    /**
     * 四档退出码各自一条出路：用法错 / 带码拒绝 / 读不动 / 正常。
     *
     * <p>catch 里一律走 {@link #refuse}（拒绝汇），不是「打一行就算了」：三种结局的退出码不同，
     * 所以「拒绝」与「崩溃」在这里不共用一个数——本仓为这个混用付过一次代价。
     */
    private static int dispatch(String[] args) {
        try {
            return run(args);
        } catch (IllegalArgumentException usage) {
            return refuse(EXIT_USAGE, "usage: " + usage.getMessage());
        } catch (IllegalStateException rejected) {
            return refuse(EXIT_REFUSED, rejected.getMessage());
        } catch (IOException unreadable) {
            return refuse(EXIT_FAILED, "three-source failed: " + unreadable.getClass().getSimpleName() + ": "
                    + unreadable.getMessage());
        }
    }

    /** 拒绝汇：把结局写成一行、带回退出码。调用点只许经这里出去，别处各自打印就是第二个入口。 */
    private static int refuse(int exitCode, String line) {
        System.err.println(line);
        return exitCode;
    }

    static int run(String[] args) throws IOException {
        Map<String, List<String>> options = parseOptions(args);
        if (options.containsKey("table")) {
            return consume(first(options, "table"), options);
        }
        return buildAndMaybeExport(options);
    }

    /** 建表 + 导出：三份输入都要能自证（sha256 与规模一起印出来）。 */
    private static int buildAndMaybeExport(Map<String, List<String>> options) throws IOException {
        Path vanillaJar = Path.of(first(options, "vanilla"));
        Path surfaceTable = Path.of(first(options, "surface"));

        MemberSnapshot vanilla = MemberSnapshot.of("vanilla-client-jar", HostClassIndex.ofSources(
                List.of(HostClassIndex.IndexSource.host(vanillaJar))));
        PatchSurfaceTable.Table surface = PatchSurfaceTable.read(surfaceTable);

        Optional<Path> shimPath = Optional.ofNullable(firstOrNull(options, "shim")).map(Path::of);
        // 垫片源缺席时把它记成「缺席」而不是记成 0 行：两者在报表里必须长得不一样，
        // 「这次没给垫片」与「给了但一条都没有」是两种事实。
        MemberSnapshot shim = shimPath
                .map(path -> {
                    try {
                        return MemberSnapshot.of("unimute-shim-face", shimIndex(path), HostIndexJarBuilder::isShimPackage);
                    } catch (IOException unreadable) {
                        throw new IllegalStateException("垫片源读不动: " + path + "（" + unreadable.getMessage() + "）",
                                unreadable);
                    }
                })
                .orElseGet(() -> new MemberSnapshot("unimute-shim-face(absent)", Map.of()));

        ThreeSourceDiff diff = ThreeSourceDiff.build(vanilla, shim, surface);

        StringBuilder out = new StringBuilder();
        out.append("three-source.input.vanilla=").append(vanillaJar.toAbsolutePath())
                .append(" sha256=").append(sha256Of(vanillaJar))
                .append(" classes=").append(vanilla.classCount())
                .append(" members=").append(vanilla.memberCount()).append('\n');
        out.append("three-source.input.surface=").append(surfaceTable.toAbsolutePath())
                .append(" sha256=").append(surface.sha256())
                .append(" rows=").append(surface.rows().size()).append('\n');
        for (Map.Entry<PatchSurfaceTable.Kind, Integer> kind : surface.byKind().entrySet()) {
            out.append("three-source.input.surface.kind.").append(kind.getKey().name())
                    .append('=').append(kind.getValue()).append('\n');
        }
        String shimInput = shimPath.isPresent()
                ? shimPath.get().toAbsolutePath() + " sha256=" + sha256Of(shimPath.get())
                : "absent（没给 --shim：垫片那一栏这一轮是缺席，不是 0 行）";
        out.append("three-source.input.shim=")
                .append(shimInput)
                .append(" classes=").append(shim.classCount())
                .append(" members=").append(shim.memberCount()).append('\n');
        out.append(diff.provenanceLines());
        out.append(diff.summary()).append('\n');
        // 零作用也要留非零事实：三个来源与「没有结论」各印一行，命中 0 也印 0。
        for (MemberSource source : MemberSource.values()) {
            out.append("three-source.source.").append(source.id()).append(" label=").append(source.label())
                    .append(" rows=").append(diff.rows(source).size()).append('\n');
        }
        out.append("three-source.unlabeled=").append(diff.unlabeled().size())
                .append(" reason=").append(diff.unlabeledReason()).append('\n');
        out.append("three-source.excluded=").append(diff.unlabeled().size())
                .append(" reason=unlabeled rows are kept in the table with their code, never dropped\n");
        out.append("three-source.threshold=none（事实表，不设通过率门槛）\n");
        System.out.print(out);

        if (options.containsKey("out")) {
            Path directory = Path.of(first(options, "out"));
            Path written = diff.write(directory, ThreeSourceDiffMain.class.getName());
            System.out.println("three-source.table=" + written.toAbsolutePath());
            System.out.println("three-source.table.sha256=" + sha256Of(written));
        }
        return EXIT_OK;
    }

    /** 读一份已导出的表，按来源过滤或单点追责——这是消费方真正走的那条路。 */
    private static int consume(String tablePath, Map<String, List<String>> options) throws IOException {
        Path table = Path.of(tablePath);
        ThreeSourceDiff diff = ThreeSourceDiff.read(table);
        System.out.println("three-source.table=" + table.toAbsolutePath() + " sha256=" + sha256Of(table));
        System.out.println(diff.summary());

        Optional<String> required = Optional.ofNullable(firstOrNull(options, "require"));
        if (required.isPresent()) {
            return reportRequired(diff, required.get());
        }

        String sourceId = first(options, "source");
        Optional<MemberSource> source = MemberSource.byId(sourceId);
        if (source.isEmpty()) {
            throw new IllegalArgumentException("--source 只认 " + sourceIds() + "，收到 " + sourceId
                    + "（来源标不出来时没有「默认值」可给：那一档要显式问 --require）");
        }
        List<ThreeSourceDiff.Row> selected = diff.rows(source.get());
        int limit = Optional.ofNullable(firstOrNull(options, "limit")).map(Integer::parseInt).orElse(Integer.MAX_VALUE);
        System.out.println(diff.filterLine(source.get(), selected));
        int printed = 0;
        for (ThreeSourceDiff.Row row : selected) {
            if (printed >= limit) {
                break;
            }
            printed++;
            System.out.println("  " + row.className() + "\t" + row.memberText() + "\t" + row.descriptor());
        }
        System.out.println("three-source.filter.printed=" + printed + " of " + selected.size());
        if (selected.isEmpty()) {
            // 过滤到 0 行也要说清是哪一种 0：来源不存在，还是表里真的没有这一栏。
            System.out.println("three-source.filter.empty source=" + source.get().id()
                    + " reason=table has 0 rows labeled " + source.get().label());
        }
        return EXIT_OK;
    }

    /** 单点追责：这个坐标来自哪儿；标不出来就带码拒绝（退出码 1），绝不默认成原版。 */
    private static int reportRequired(ThreeSourceDiff diff, String coordinate) {
        int separator = coordinate.indexOf('#');
        if (separator <= 0) {
            throw new IllegalArgumentException("--require 要写成 <类#成员>，收到 " + coordinate);
        }
        String className = coordinate.substring(0, separator);
        String member = coordinate.substring(separator + 1);
        try {
            Set<MemberSource> sources = diff.requireSources(className, member);
            if (sources.isEmpty()) {
                System.out.println("three-source.require " + coordinate
                        + " source=none（三份快照都没有它：原版没有、补丁面没加、垫片也没声明）");
                return EXIT_OK;
            }
            List<String> labels = new ArrayList<>();
            for (MemberSource source : sources) {
                labels.add(source.id() + "(" + source.label() + ")");
            }
            System.out.println("three-source.require " + coordinate + " source=" + String.join(",", labels));
            return EXIT_OK;
        } catch (ThreeSourceDiff.UnlabeledSourceException unlabeled) {
            return refuse(EXIT_REFUSED, "three-source.require " + coordinate + " code=" + unlabeled.code()
                    + " detail=" + unlabeled.getMessage());
        }
    }

    private static HostClassIndex shimIndex(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            return HostClassIndex.ofClassesDirectory(path);
        }
        return HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.shim(path)));
    }

    private static String sourceIds() {
        List<String> ids = new ArrayList<>();
        for (MemberSource source : MemberSource.values()) {
            ids.add(source.id());
        }
        return String.join("|", ids);
    }

    /** 输入文件的 sha256：与产物同一种拼写，别人按它取同一份输入。 */
    static String sha256Of(Path path) throws IOException {
        if (Files.isRegularFile(path)) {
            return sha256(Files.readAllBytes(path));
        }
        // 目录（classes 目录）：按「相对路径 + 该文件 sha256」排序后整体再哈希，与遍历顺序无关。
        MessageDigest digest = digest();
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                digest.update(path.relativize(file).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(sha256(Files.readAllBytes(file)).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String sha256(byte[] bytes) {
        return HexFormat.of().formatHex(digest().digest(bytes));
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256，输入与产物都无法按内容寻址", missing);
        }
    }

    private static Map<String, List<String>> parseOptions(String[] args) {
        Map<String, List<String>> options = new LinkedHashMap<>();
        String key = null;
        for (String argument : args) {
            if (argument.startsWith("--")) {
                key = argument.substring(2);
                options.computeIfAbsent(key, ignored -> new ArrayList<>());
            } else {
                if (key == null) {
                    throw new IllegalArgumentException("参数 " + argument + " 前面没有 --键");
                }
                options.get(key).add(argument);
            }
        }
        return options;
    }

    private static String first(Map<String, List<String>> options, String key) {
        String value = firstOrNull(options, key);
        if (value == null) {
            throw new IllegalArgumentException("--" + key + " 必须给");
        }
        return value;
    }

    private static String firstOrNull(Map<String, List<String>> options, String key) {
        List<String> values = options.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

}
