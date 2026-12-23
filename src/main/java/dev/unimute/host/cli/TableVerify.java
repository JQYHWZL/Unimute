package dev.unimute.host.cli;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.host.patch.ForgePatchMembers;
import dev.unimute.preflight.host.HostIndexJarBuilder;
import dev.unimute.preflight.host.HostIndexProvenance;
import dev.unimute.preflight.host.HostIndexProvenanceMismatch;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.preflight.host.MappingLibrary;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * {@code --verify-tables <目录>}：**一次列出每一张派生表、每一项指纹、期望值是什么**。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>索引、映射表、补丁面这三类派生表都带生成器指纹与来源指纹，但核对散在三个消费点、报错各说一句。
 * 出过一次真实事故：拿 1.21.1 的索引喂 1.20.1 的判据，未解析构造器从 4 条涨到 24 条，而结论集体指向模组。
 * 当时能查到的东西分别躺在三个地方，谁也没把它们并排看过。这个入口就是把它们并排摆出来：
 * <b>哪张表、哪一维、期望什么、记的是什么</b>，一行一项。
 *
 * <h2>判据不在这里另写一份</h2>
 *
 * <p>索引表走的是产品那条路（{@link JarInjectionTargetRegistry#fromHostJar}）——它拒了才算不符，
 * 这里只把 {@link HostIndexJarBuilder#provenanceChecks} 的三条轴逐条印出来解释「为什么」。
 * 映射表走 {@link MappingLibrary#classify}，四档各自是一个值。两处的判定都只有一份实现，
 * 自检入口不造第二份——那正是「拿过期索引当基准」这类事故复发的入口。
 *
 * <h2>三种结局，不许折成两种</h2>
 *
 * <ul>
 *   <li>{@code ok}：产品会收下它，三条轴都对得上；</li>
 *   <li>{@code unproven}：产品会收下它，但至少一维**没写**（加这一格之前的老产物）——证明不了不等于对得上；</li>
 *   <li>{@code mismatch}：产品会拒。此时按那一类表的码出一条拒绝行，退出码 {@code 1}。</li>
 * </ul>
 *
 * <p>补丁面（{@code unimute-patch-donors.properties}）同一条理由也要核「生成器 + 来源」，只是两维的
 * 期望值来源不同：格式与生成器指纹由产物的清单自己对撞（{@code ForgePatchMembers.validateProvenance}），
 * 而 {@code source.forge.jar.sha256} 指的是生成 donor 时那只 Forge jar——加载期手上没有它，所以只有
 * {@code --forge-jar <path>} 给了才核，没给就印 {@code unproven}。把它印成 {@code ok} 会是替一份没核过的表背书。
 */
public final class TableVerify {

    /** 扫描深度：{@code libs/version-tables/<分区>/maps/<表>} 这类布局最深三层。 */
    private static final int MAX_DEPTH = 3;

    private static final String PATCH_PROVENANCE = ForgePatchMembers.DONOR_PROVENANCE;

    /** 一张表的一行结论。 */
    private record TableRow(String kind, Path path, String verdict) {}

    private TableVerify() {}

    /**
     * 扫目录并逐表核对。
     *
     * @return {@code 0} 全部 ok/unproven；{@code 1} 有 mismatch（已出带码拒绝行）；{@code 2} 参数错
     * @throws IOException 读不动某一个文件（环境故障，不是判决）——不吞：吞掉会让「没读到」印成「没问题」
     */
    public static int run(Path root, PrintStream out, PrintStream err) throws IOException {
        return run(root, java.util.Optional.empty(), out, err);
    }

    /**
     * 带来源期望的版本：{@code --forge-jar <path>} 给了，补丁面的 {@code source.forge.jar.sha256} 才有
     * 「期望值」可比——不给时那一维只能是 {@code unproven}（加载期手上没有那只 jar）。
     */
    public static int run(Path root, java.util.Optional<Path> forgeJar, PrintStream out, PrintStream err)
            throws IOException {
        if (!Files.exists(root)) {
            err.println("usage: " + CliSurface.VERIFY_TABLES_FLAG + " <目录或文件>（路径不存在）");
            return 2;
        }
        java.util.Optional<String> forgeJarSha256 =
                forgeJar.isPresent() ? java.util.Optional.of(HostIndexJarBuilder.sha256(forgeJar.get()))
                        : java.util.Optional.empty();
        List<Path> files = candidates(root);
        List<TableRow> rows = new ArrayList<>();
        Map<Path, List<String>> axes = new LinkedHashMap<>();
        List<LoadRefusal> refusals = new ArrayList<>();
        for (Path file : files) {
            List<String> lines = new ArrayList<>();
            switch (kindOf(file)) {
                case INDEX -> rows.add(indexTable(file, lines, refusals));
                case PATCH -> rows.add(patchTable(file, lines, forgeJarSha256, refusals));
                case MAPPING -> rows.add(mappingTable(file, lines, refusals));
                case NONE -> {
                    // 不是派生表（原版 jar、库 jar、清单本身）：这是「选项不适用」，不是核过。
                }
            }
            if (!lines.isEmpty()) {
                axes.put(file, List.copyOf(lines));
            }
        }
        // 判决行在第一行（本仓口径：stdout 首行 PASS / REFUSED），明细在后。
        // 先扫完再印，是因为「有没有不符」只有扫完才数得出来——边扫边印会让首行只能是最后一张表的结论。
        boolean refused = !refusals.isEmpty();
        out.println(refused ? "REFUSED" : "PASS");
        for (TableRow row : rows) {
            out.println("table kind=" + row.kind() + " path=" + row.path() + " verdict=" + row.verdict());
            for (String line : axes.getOrDefault(row.path(), List.of())) {
                out.println(line);
            }
        }
        for (LoadRefusal refusal : refusals) {
            out.println("refusal " + refusal);
        }
        out.println("verify-tables tables=" + rows.size() + " ok=" + count(rows, "ok")
                + " unproven=" + count(rows, "unproven")
                + " mismatch=" + refusals.size());
        return refused ? 1 : 0;
    }

    private static int count(List<TableRow> rows, String verdict) {
        return (int) rows.stream().filter(row -> row.verdict().equals(verdict)).count();
    }

    /** 扫到的文件，按规范路径排序：同一份输入在两次运行里必须逐行相同。 */
    private static List<Path> candidates(Path root) throws IOException {
        if (Files.isRegularFile(root)) {
            return List.of(root);
        }
        try (Stream<Path> walk = Files.walk(root, MAX_DEPTH)) {
            List<Path> files = new ArrayList<>(walk.filter(Files::isRegularFile).toList());
            files.sort(java.util.Comparator.comparing(path -> path.toAbsolutePath().normalize().toString()));
            return files;
        }
    }

    private enum Kind {
        INDEX,
        PATCH,
        MAPPING,
        NONE
    }

    /** 判「这是哪一类表」：按内容判定，不按文件名猜（文件名会带 sha，格式会变）。 */
    private static Kind kindOf(Path file) throws IOException {
        String name = file.getFileName().toString();
        if (name.endsWith(".tiny")) {
            return Kind.MAPPING;
        }
        if (!name.endsWith(".jar")) {
            return Kind.NONE;
        }
        if (HostIndexProvenance.provenanceIfPresent(file).isPresent()) {
            return Kind.INDEX;
        }
        return containsEntry(file, PATCH_PROVENANCE) ? Kind.PATCH : Kind.NONE;
    }

    private static boolean containsEntry(Path jar, String entryName) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry(entryName) != null;
        } catch (IOException unreadable) {
            // 读不开的 jar 不是「没有这张表」：交给上层当环境故障抛，才能与「核过、没问题」分开。
            throw new IllegalStateException("读不开的表产物：" + jar, unreadable);
        }
    }

    /**
     * 索引表：三条轴逐条印 + 产品的判决。
     *
     * <p>刻意调产品那个入口而不是自己比一遍：自检与产品给出两个答案时，读的人只会更困惑。
     */
    private static TableRow indexTable(Path jar, List<String> axes, List<LoadRefusal> refusals) throws IOException {
        Map<String, String> properties = HostIndexProvenance.provenanceIfPresent(jar).orElseThrow();
        List<String> missing = HostIndexProvenance.missingProvenanceKeys(properties);
        for (HostIndexJarBuilder.ProvenanceCheck check : HostIndexProvenance.provenanceChecks(properties)) {
            axes.add("fingerprint table=" + jar + " " + check.describe());
        }
        if (!missing.isEmpty()) {
            axes.add("fingerprint table=" + jar + " dimension=provenance.keys state=mismatch expected=齐全 actual=缺 "
                    + String.join(",", missing));
        }
        try {
            JarInjectionTargetRegistry.fromHostJar(jar);
            boolean unproven = !missing.isEmpty()
                    || HostIndexProvenance.provenanceChecks(properties).stream().anyMatch(check -> !check.ok());
            return new TableRow("index", jar, unproven ? "unproven" : "ok");
        } catch (HostIndexProvenanceMismatch refused) {
            recordGap(refusals, refused.refusal());
            return new TableRow("index", jar, "mismatch");
        }
    }

    /**
     * 补丁面：**调用产品那条判据**（{@link ForgePatchMembers#validateProvenance}），再把每一维印出来。
     *
     * <p>来源那一维（{@code source.forge.jar.sha256}）只在 {@code --forge-jar} 给了期望值时才能核：
     * 加载期手上没有那只 jar，所以运行期只核「格式 + 生成器」。没给期望时印 {@code unproven}——
     * <b>不许印 ok</b>，那等于替一份没核过的表背书。
     */
    private static TableRow patchTable(
            Path jar,
            List<String> axes,
            java.util.Optional<String> forgeJarSha256,
            List<LoadRefusal> refusals)
            throws IOException {
        Map<String, String> recorded = readPropertiesEntry(jar, PATCH_PROVENANCE);
        List<String> missing = new ArrayList<>();
        for (String key : ForgePatchMembers.REQUIRED_PROVENANCE_KEYS) {
            if (!recorded.containsKey(key)) {
                missing.add(key);
            }
        }
        String sourceForgeSha = recorded.getOrDefault("source.forge.jar.sha256", "absent");
        for (Map.Entry<String, String> entry : recorded.entrySet()) {
            axes.add("fingerprint table=" + jar + " dimension=" + entry.getKey()
                    + (entry.getKey().startsWith("source.")
                            ? sourceAxis(entry.getKey(), entry.getValue(), forgeJarSha256)
                            : " recorded=" + entry.getValue()));
        }
        axes.add("fingerprint table=" + jar + " dimension=provenance.keys "
                + (missing.isEmpty()
                        ? "state=present expected=齐全 actual=齐全"
                        : "state=mismatch expected=齐全 actual=缺 " + String.join(",", missing)));
        boolean sourceMismatch = forgeJarSha256.isPresent()
                && !forgeJarSha256.get().equals(recorded.get("source.forge.jar.sha256"));
        if (!missing.isEmpty() || sourceMismatch) {
            recordGap(refusals, patchRefusal(jar,
                    missing.isEmpty()
                            ? "source.forge.jar.sha256 期望 " + forgeJarSha256.orElse("?")
                                    + "，产物里记的是 " + sourceForgeSha
                            : "provenance 缺项 " + String.join(", ", missing),
                    sourceForgeSha));
            return new TableRow("patch", jar, "mismatch");
        }
        try {
            ForgePatchMembers.validateProvenance(asProperties(recorded));
        } catch (IllegalStateException refused) {
            axes.add("fingerprint table=" + jar + " dimension=provenance.values state=mismatch expected="
                    + "本版 format 与生成器指纹 actual=" + refused.getMessage());
            recordGap(refusals, patchRefusal(jar, refused.getMessage(), sourceForgeSha));
            return new TableRow("patch", jar, "mismatch");
        }
        return new TableRow("patch", jar, forgeJarSha256.isPresent() ? "ok" : "unproven");
    }

    /** 来源那一维的读数：只有 {@code source.forge.jar.sha256} 有期望可给（要 {@code --forge-jar}）。 */
    private static String sourceAxis(String key, String value, java.util.Optional<String> forgeJarSha256) {
        if (!"source.forge.jar.sha256".equals(key)) {
            return " recorded=" + value + "（这一维由映射表清单自己核，见 mapping 表）";
        }
        return forgeJarSha256
                .map(expected -> " state=" + (expected.equals(value) ? "match" : "mismatch")
                        + " expected=" + expected + " actual=" + value)
                .orElse(" state=absent expected=需要 " + CliSurface.FORGE_JAR_FLAG + " actual=" + value);
    }

    /** 补丁面不符：码与条款取登记表那一侧，这里只拼证据。 */
    private static LoadRefusal patchRefusal(Path jar, String evidence, String sourceForgeJarSha256) {
        String code = dev.unimute.failure.CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code();
        return dev.unimute.failure.Refusals.refuse(new dev.unimute.failure.FailureClassifier.Draft(
                code,
                jar.getFileName().toString(),
                CliSurface.clauseOf(code),
                "donor provenance 自检不符：" + evidence + "；产物 " + jar.toAbsolutePath()
                        + "；它的 source.forge.jar.sha256=" + sourceForgeJarSha256
                        + "。同一版生成器产出的、来源不同的 donor 形态与正确的那份一模一样，"
                        + "拿它落补丁会让模组在运行期撞 NoSuchMethodError",
                new dev.unimute.failure.Attribution.LoaderInternal(
                        "host/cli/TableVerify", "补丁面的格式、生成器指纹与来源指纹必须与本次判据一致", true)));
    }

    /** 清单回填成 {@link java.util.Properties}：判据只有 {@link ForgePatchMembers#validateProvenance} 一处。 */
    private static java.util.Properties asProperties(Map<String, String> recorded) {
        java.util.Properties properties = new java.util.Properties();
        recorded.forEach(properties::setProperty);
        return properties;
    }

    /** 映射表：四档各自是一个值；清单声明的 sha 与实际字节是这一处唯一的判据。 */
    private static TableRow mappingTable(Path table, List<String> axes, List<LoadRefusal> refusals) throws IOException {
        MappingLibrary.Supplied supplied = MappingLibrary.classify(table);
        return switch (supplied) {
            case MappingLibrary.Supplied.Declared declared -> {
                axes.add("fingerprint table=" + table + " dimension=content.sha256 state=match expected="
                        + declared.sha256() + " actual=" + declared.sha256()
                        + " namespaces=" + declared.namespaces());
                yield new TableRow("mapping", table, "ok");
            }
            case MappingLibrary.Supplied.Replaced replaced -> {
                axes.add("fingerprint table=" + table + " dimension=content.sha256 state=mismatch expected="
                        + replaced.declaredSha256() + " actual=" + replaced.actualSha256());
                recordGap(refusals, mappingMismatch(table, replaced));
                yield new TableRow("mapping", table, "mismatch");
            }
            case MappingLibrary.Supplied.External external -> {
                axes.add("fingerprint table=" + table + " dimension=content.sha256 state=absent expected=清单里的一条 actual="
                        + external.sha256() + "（清单没有登记这份字节，无从判它是不是加载器声明的那一份）");
                yield new TableRow("mapping", table, "unproven");
            }
            case MappingLibrary.Supplied.Missing ignored -> {
                axes.add("fingerprint table=" + table + " dimension=content.sha256 state=absent expected=可读的文件 actual=absent");
                yield new TableRow("mapping", table, "unproven");
            }
        };
    }

    /**
     * 一条不符的汇：名字在静态检查的失败汇名单里（{@code recordGap}），所以从 catch 里调它是合法出路。
     *
     * <p>为什么不直接 {@code refusals.add(...)}：在 catch 块里「只把东西塞进一个列表」与「静默吞掉」
     * 在语法上长得一模一样，而闸门分不出来的地方正是真实事故（拒绝被吞、报表全绿）发生的地方。
     */
    private static void recordGap(List<LoadRefusal> refusals, LoadRefusal refusal) {
        refusals.add(refusal);
    }

    /** 映射表字节与清单不符：码与条款都取那一侧登记的常量，这里只拼证据。 */
    private static LoadRefusal mappingMismatch(Path table, MappingLibrary.Supplied.Replaced replaced) {
        return dev.unimute.failure.Refusals.refuse(new dev.unimute.failure.FailureClassifier.Draft(
                dev.unimute.preflight.host.MappingTables.SHA_MISMATCH_CODE,
                table.getFileName().toString(),
                CliSurface.clauseOf(dev.unimute.preflight.host.MappingTables.SHA_MISMATCH_CODE),
                "映射表的字节与清单声明的不符：清单声明 sha256=" + replaced.declaredSha256()
                        + "（" + replaced.file() + "），实际 sha256=" + replaced.actualSha256()
                        + "，表 " + table.toAbsolutePath()
                        + "；表被人换过或写坏了，拿它投影名字会把「加载器查错了表」读成「模组声明不存在」",
                new dev.unimute.failure.Attribution.LoaderInternal(
                        "host/cli/TableVerify", "派生表的字节必须与清单声明的 sha256 一致", true)));
    }

    /**
     * 读 jar 里的 properties 条目。
     *
     * <p>条目不在就抛：调用方（{@link #kindOf}）刚用 {@code containsEntry} 判过它在——两次读同一份字节之间
     * 它不见了，说明文件正在被别人改写，那是环境故障，不是「这张表没有清单」。
     */
    private static Map<String, String> readPropertiesEntry(Path jar, String entryName) throws IOException {
        Map<String, String> properties = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) {
                throw new IllegalStateException("产物里没有 " + entryName
                        + "：判「这是哪一类表」与读它的清单必须看同一份字节（文件在两次读之间被改过）: " + jar);
            }
            try (InputStream raw = zip.getInputStream(entry)) {
                for (String line : new String(raw.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                    String text = line.trim();
                    if (text.isEmpty() || text.startsWith("#") || !text.contains("=")) {
                        continue;
                    }
                    int eq = text.indexOf('=');
                    properties.put(text.substring(0, eq), text.substring(eq + 1));
                }
            }
        }
        return properties;
    }
}
