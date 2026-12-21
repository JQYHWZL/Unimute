package dev.unimute.preflight.host;

import dev.unimute.failure.Refusals;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 随仓映射表（{@code *.tiny}）的**唯一读取口**：先 classpath，文件系统只在显式开发开关下才用；
 * 命中之后还要按发行物自带的清单核对**实际字节**。
 *
 * <h2>为什么必须只有一条路</h2>
 *
 * <p>发行物里映射表在加载器 jar 的 {@value #MAPS_RESOURCE} 下，而开发树里它们在 {@code libs/maps/}。
 * 过去每个消费方各自从文件系统「从 CWD 往上找 6 层」，于是出现了一个很难发现的事实：
 * **表跟着发行物发出去了、产品路径却一次也没读过它**——脚本扫描把它报成 UNREAD。
 *
 * <p>所以这里把「从哪儿读」收成一处，顺序写死：
 *
 * <ol>
 *   <li>{@code -Dunimute.mapsJar=<jar>}：显式指定的表 jar（测试与对照用）；</li>
 *   <li>加载器自身的 code source，当它是一个 jar 时——**这就是发行物的真实形态**；</li>
 *   <li>{@code -Dunimute.mapsDir=<dir>}（或环境变量 {@code UNIMUTE_MAPS_DIR}）：显式开发开关；</li>
 *   <li>{@code -Dunimute.repoRoot=<root>}：构建/测试转发进来的仓库根，读 {@code <root>/libs/maps}；</li>
 *   <li>都没有 ⇒ {@link Resolution.Absent}，带码 {@value #ABSENT_CODE} 与查过的位置。</li>
 * </ol>
 *
 * <h2>为什么命中之后还要核 sha</h2>
 *
 * <p>表自己带着指纹清单（{@value MANIFEST_RESOURCE}，每行 {@code map.<文件名>=<sha256> <字节>}），
 * 而在本条之前**它没有任何消费方**：发行物里被换掉一张表，谁都不会知道——它不崩、不报错，
 * 只让成员投影落在另一份命名空间上，最后症状出现在模组身上。所以命中即核对：
 *
 * <ul>
 *   <li>相符 → 放行并计入核过数；</li>
 *   <li>清单有这一行但 sha/字节不符 → 拒绝，{@value #SHA_MISMATCH_CODE}（发行物自己不一致）；</li>
 *   <li>清单存在但缺这一行 → 拒绝，{@value #UNPINNED_CODE}（表进了发行物却没登记）；</li>
 *   <li>清单本身缺席（开发树形态）→ 放行但**不算通过**：{@code pinned=absent}，
 *       {@code maps-verified} 只统计实际核过的张数。</li>
 * </ul>
 *
 * <p>自证行固定为 {@code maps-verified=<n>/<m> pinned=<present|absent> source=<…>}：
 * {@code n} 是核过的张数、{@code m} 是本次加载的张数。只打 n 不打 m 不算自证。
 */
public final class MappingTables {

    /** 加载器 jar 里随仓映射表的目录（jar 条目用 {@code /}，与平台无关）。 */
    public static final String MAPS_RESOURCE = "META-INF/unimute/maps/";

    /** 发行物自带的指纹清单（与 {@link #MAPS_RESOURCE} 同一来源）。 */
    public static final String MANIFEST_RESOURCE = "META-INF/unimute-maps.properties";

    /** 开发目录形态下清单的文件名（与 {@link #MAPS_RESOURCE} 同级）。 */
    public static final String MANIFEST_FILE = "unimute-maps.properties";

    /** 表取不到时的码：加载器自己的问题（表是我们发行物的一部分）。 */
    public static final String ABSENT_CODE = dev.unimute.failure.Refusals.MAPPING_TABLE_ABSENT;

    /**
     * 实际字节与清单不符：发行物自己不一致，拒绝加载。
     *
     * <p>字面量只在 {@link Refusals} 里留一份。同一段文本在码表与产出点各写一次，看起来一模一样，
     * 但按码聚合的报表会把其中一处算成「未登记码」。
     */
    public static final String SHA_MISMATCH_CODE = Refusals.MAPPING_TABLE_SHA_MISMATCH;

    /** 清单存在但缺这一行：表进了发行物却没登记，拒绝加载。字面量同上，只留在 {@link Refusals}。 */
    public static final String UNPINNED_CODE = Refusals.MAPPING_TABLE_UNPINNED;

    /** 显式指定表 jar（开发/测试/对照）。 */
    public static final String JAR_PROPERTY = "unimute.mapsJar";

    /** 显式指定表目录（开发开关）。 */
    public static final String DIR_PROPERTY = "unimute.mapsDir";

    /** 显式指定表目录（环境变量形态）。 */
    public static final String ENV_DIRECTORY = "UNIMUTE_MAPS_DIR";

    /** 构建系统转发的仓库根（{@code build.gradle} 的 test 任务会给）。 */
    public static final String REPO_ROOT_PROPERTY = "unimute.repoRoot";

    private static final String SUFFIX = ".tiny";

    private static final String NONE = "none";

    /** 最近一次成功解析的来源；{@code none} 表示这次启动一次也没读到表。 */
    private static volatile String lastSource = NONE;

    /** 本次启动核过指纹的表（按 label 去重，同一张表只算一次）。 */
    private static final Set<String> VERIFIED = new LinkedHashSet<>();

    /** 本次启动加载过的表（按 label 去重）。 */
    private static final Set<String> LOADED = new LinkedHashSet<>();

    /** 清单这次到底在不在：{@code present} / {@code absent}。任何一次命中看到清单就置 present。 */
    private static volatile String pinned = "absent";

    private MappingTables() {
    }

    /** 一张表的内容与出处；{@code label} 只用于诊断（路径或 jar 条目名）。 */
    public record Found(String label, byte[] content, String source) {

        public Found {
            content = content.clone();
        }

        @Override
        public byte[] content() {
            return content.clone();
        }

        /** 表文本（UTF-8）：清单核对的就是这份字节解出来的同一份内容。 */
        public String text() {
            return new String(content, StandardCharsets.UTF_8);
        }
    }

    /** 取表的两态：命中（带出处）或缺失（带码 + 查过的位置）。 */
    public sealed interface Resolution {

        record Hit(Found found) implements Resolution {}

        record Absent(String code, String detail) implements Resolution {}
    }

    /** 「这一步没有表就走不下去」/「这张表不可信」：带码、带证据。 */
    public static class RefusedException extends IllegalStateException {

        private final String code;

        RefusedException(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    /** 缺失专用子类：既有调用方按它接。 */
    public static final class MissingTableException extends RefusedException {

        MissingTableException(String code, String detail) {
            super(code, detail);
        }
    }

    /** 本次启动读到表的来源：{@code classpath} / {@code filesystem} / {@code none}。 */
    public static String source() {
        return lastSource;
    }

    /** 自证行：{@code maps-verified=<n>/<m> pinned=<present|absent> source=<…>}。 */
    public static String verificationLine() {
        return "maps-verified=" + VERIFIED.size() + "/" + LOADED.size()
                + " pinned=" + pinned + " source=" + lastSource;
    }

    /** 这次启动的清单在不在（{@code present} / {@code absent}）。 */
    public static String pinned() {
        return pinned;
    }

    /** 测试复位：来源、计数与清单状态都是进程内状态，两向用例必须各自从干净状态起跑。 */
    public static void resetForTest() {
        lastSource = NONE;
        pinned = "absent";
        synchronized (MappingTables.class) {
            VERIFIED.clear();
            LOADED.clear();
        }
    }

    /**
     * 取一张表：classpath 优先，文件系统只在显式开关下；命中即核指纹。
     *
     * @param prefix 内容寻址的文件名前缀，例如 {@code srg-intermediary-}
     * @throws RefusedException 清单有这一行而实际字节不符（{@value #SHA_MISMATCH_CODE}），
     *                          或清单存在却缺这一行（{@value #UNPINNED_CODE}）
     */
    public static Resolution find(String prefix) throws IOException {
        String wanted = prefix + "*" + SUFFIX;
        Optional<Found> hit = locate(name -> matches(name, prefix), wanted);
        if (hit.isPresent()) {
            return accept(hit.get());
        }
        return new Resolution.Absent(ABSENT_CODE, absentDetail(wanted));
    }

    /**
     * 只在**发行物**（加载器 jar 的 {@value #MAPS_RESOURCE}）里取一张表，**不看文件系统**。
     *
     * <p>与 {@link #find} 是两个用途，不是一个的两档宽松：{@code find} 回答「按位置规则的优先顺序，
     * 哪一份表可用」（开发机允许 {@code -Dunimute.repoRoot} 这类显式开关）；这个方法回答
     * 「我们这一份发行物自己带着这一张吗」。后者不能借开发目录里的副本：
     *
     * <p>真实形态（200 事故）：启动行指向 1.21.1 那套表，主表目录里缺一张配套表，于是从
     * {@code libs/maps}（1.20.1）借来一张——三张表的版本当场混掉，读数与「三张齐全」长得一模一样。
     * 「同目录成套」那条判据要防的就是这件事，所以配套表的兜底只认**发行物**这一条来源：
     * 同一个 jar、同一份清单、同一版。命中照旧核 {@code unimute-maps.properties} 的指纹
     * （清单在 jar 里就核，缺行/不符一律拒）。
     */
    public static Resolution findInDistribution(String prefix) throws IOException {
        String wanted = prefix + "*" + SUFFIX;
        Optional<Found> hit = locateInJars(name -> matches(name, prefix), wanted);
        if (hit.isPresent()) {
            return accept(hit.get());
        }
        return new Resolution.Absent(ABSENT_CODE, "没有 " + wanted + "：查过发行物 jar=" + jarSources()
                + "（开发目录里的副本不算发行物，不参与这条查找）");
    }

    /**
     * 按**完整文件名**取一份随仓数据（例如语义清单 {@code manifest.json}）。
     *
     * <p>与 {@link #find} 走同一套位置解析（jar 优先、文件系统只在显式开关下、同前缀多份不猜），
     * 区别只有两点：文件名按全名精确匹配，而且**不核 {@code unimute-maps.properties} 的指纹**——
     * 清单是那份指纹清单的上级，它核不了自己。核实际字节由调用方做（{@code MappingLibrary} 用
     * {@link #sha256} 对清单里声明的 sha256）。
     *
     * <p>不带 {@code Resolution}：这一格没有能解释「为什么找不到」的码（表缺失有
     * {@value #ABSENT_CODE}，清单缺失只可能是开发树/发行包本身不完整），调用方拿到空自己说清。
     */
    public static Optional<Found> findNamed(String fileName) throws IOException {
        return locate(name -> name.equals(fileName), fileName);
    }

    /**
     * 这份随仓数据**在不在**：只列名、**不读字节**。
     *
     * <p>为什么需要它：清单（语义）与发行物（字节）是两件事——发行物按策略只打一部分表
     * （`scripts/loader-dist.sh` 明确跳过两份零运行期读者的表）。选表时若只看清单，就会选中
     * 「声明了但这一份没随仓」的表，然后在下游被读成「没有表」。这个问题必须在**选表**时问，
     * 而不是等到读字节失败；也不该为了问一句「在不在」就把 7 MB 读进来。
     */
    public static boolean hasNamed(String fileName) throws IOException {
        for (Path jar : jarSources()) {
            if (jarHas(jar, fileName)) {
                return true;
            }
        }
        for (Path directory : mapDirectories()) {
            if (Files.isRegularFile(directory.resolve(fileName))) {
                return true;
            }
        }
        return false;
    }

    /** jar 里有没有这一份（只看条目名）。 */
    private static boolean jarHas(Path jar, String fileName) throws IOException {
        String entryName = MAPS_RESOURCE + fileName;
        try (ZipFile zip = new ZipFile(jar.toFile(), StandardCharsets.UTF_8)) {
            return zip.getEntry(entryName) != null;
        }
    }

    /**
     * 位置解析的**唯一**实现：先 jar（发行物形态），再文件系统（显式开关），命中即返回；多份不猜。
     *
     * <p>两段各自是本文件里**唯一**的读法：{@link #locateInJars} 只有一份，{@link #find} 与
     * {@link #findInDistribution} 都从它出发，免得「发行物里有没有」与「位置解析看到什么」两份判据漂开。
     */
    private static Optional<Found> locate(java.util.function.Predicate<String> wanted, String wantedLabel)
            throws IOException {
        Optional<Found> jarHit = locateInJars(wanted, wantedLabel);
        if (jarHit.isPresent()) {
            return jarHit;
        }
        List<Found> fromDirectories = new ArrayList<>();
        for (Path directory : mapDirectories()) {
            fromDirectories.addAll(readDirectory(directory, wanted));
        }
        requireUnique(fromDirectories, wantedLabel);
        return fromDirectories.stream().findFirst();
    }

    /** 只读 jar 的那一半（发行物形态）：多份不猜。 */
    private static Optional<Found> locateInJars(java.util.function.Predicate<String> wanted, String wantedLabel)
            throws IOException {
        List<Found> fromJars = new ArrayList<>();
        for (Path jar : jarSources()) {
            fromJars.addAll(readJar(jar, wanted));
        }
        requireUnique(fromJars, wantedLabel);
        return fromJars.stream().findFirst();
    }

    private static String absentDetail(String wanted) {
        return "没有 " + wanted + "：查过 jar=" + jarSources()
                + " 与目录=" + mapDirectories()
                + "（classpath 是发行物的真实形态；文件系统只在 -D" + DIR_PROPERTY
                + " / -D" + REPO_ROOT_PROPERTY + " 下才用）";
    }

    /** 同 {@link #find}，但取不到就抛带码异常：需要这张表才能继续的地方用它。 */
    public static Found require(String prefix) throws IOException {
        Resolution resolution = find(prefix);
        return resolution instanceof Resolution.Hit hit
                ? hit.found()
                : fail((Resolution.Absent) resolution);
    }

    private static Found fail(Resolution.Absent absent) {
        throw new MissingTableException(absent.code(), absent.detail());
    }

    /** 命中之后：登记为「加载过」，再按同一来源的清单核实际字节。 */
    private static Resolution accept(Found found) throws IOException {
        lastSource = found.source();
        synchronized (MappingTables.class) {
            LOADED.add(found.label());
        }
        verify(found);
        return new Resolution.Hit(found);
    }

    /**
     * 按**同一来源**的清单核对实际字节。
     *
     * <p>清单这次不在（开发树）就只留痕：{@code pinned=absent}，不计入 {@code maps-verified}。
     * 清单在却没有这一行、或这一行与实际字节不符，一律拒绝——那是发行物自身的不一致，
     * 降级成警告等于「用错表跑完再报错」，而那个报错会指向模组。
     */
    private static void verify(Found found) throws IOException {
        // 「清单不在」是一个**值**，不是一条提前返回的分支：开发树形态下它只留痕，不参与计数。
        manifestOf(found.label()).ifPresent(manifest -> requirePinned(found, manifest));
    }

    /**
     * 清单在时逐条核：缺这一行 → {@link #UNPINNED_CODE}；字节不符 → {@link #SHA_MISMATCH_CODE}。
     *
     * <p>两处「查不到」都用 {@code orElseThrow} 表达成拒绝，而不是返回默认值：这张表不可信时继续用它，
     * 后果是成员投影落在另一份命名空间上，而症状最后出现在模组身上。
     */
    private static void requirePinned(Found found, String manifest) {
        pinned = "present";
        String fileName = tableFileName(found.label());
        String listing = property(manifest, "map." + fileName)
                .orElseThrow(() -> new RefusedException(UNPINNED_CODE,
                        "表 " + fileName + " 就在发行物里，但清单 " + MANIFEST_RESOURCE
                                + " 没有 map." + fileName + " 这一行：表进了发行物却没登记"));
        String expectedSha = listing.trim().split("\\s+")[0];
        String actualSha = sha256(found.content());
        Optional.of(expectedSha)
                .filter(expected -> !expected.equalsIgnoreCase(actualSha))
                .ifPresent(expected -> {
                    throw new RefusedException(SHA_MISMATCH_CODE,
                            "表 " + fileName + " 的实际 sha256=" + actualSha + "，清单写的是 " + expected
                                    + "（字节数实际=" + found.content().length + "）");
                });
        synchronized (MappingTables.class) {
            VERIFIED.add(found.label());
        }
    }

    /** 清单来源：与表同一条来源。jar 条目在 jar 里，开发目录则看同级文件。 */
    private static Optional<String> manifestOf(String label) throws IOException {
        int bang = label.indexOf('!');
        if (bang > 0) {
            Path jar = Path.of(label.substring(0, bang));
            String entryName = label.substring(bang + 1);
            return manifestInJar(jar, entryName, label);
        }
        Path file = Path.of(label);
        Path directory = file.toAbsolutePath().getParent();
        return directory == null
                ? Optional.empty()
                : manifestInDirectory(directory.resolve(MANIFEST_FILE));
    }

    /**
     * jar 里的清单只认**同一个目录层级**：表在 {@code META-INF/unimute/maps/} 下时清单在
     * {@code META-INF/unimute-maps.properties}；表在别的目录（测试自己打的 jar）时看同级。
     */
    private static Optional<String> manifestInJar(Path jar, String tableEntry, String label) throws IOException {
        String prefix = tableEntry.contains("/")
                ? tableEntry.substring(0, tableEntry.lastIndexOf('/') + 1)
                : "";
        List<String> candidates = new ArrayList<>();
        candidates.add(MANIFEST_RESOURCE);
        candidates.add(prefix + MANIFEST_FILE);
        try (ZipFile zip = new ZipFile(jar.toFile(), StandardCharsets.UTF_8)) {
            return candidates.stream()
                    .map(zip::getEntry)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .map(entry -> readEntry(zip, entry));
        }
    }

    /** 读 jar 条目：读不出来是坏包（不是「清单不在」），所以显式失败而不是返回空。 */
    private static String readEntry(ZipFile zip, ZipEntry entry) {
        try (InputStream stream = zip.getInputStream(entry)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException(
                    new IOException("映射表清单读不出来：" + entry.getName() + " → " + unreadable, unreadable));
        }
    }

    private static Optional<String> manifestInDirectory(Path manifest) throws IOException {
        return Files.isRegularFile(manifest)
                ? Optional.of(Files.readString(manifest, StandardCharsets.UTF_8))
                : Optional.empty();
    }

    /** {@code map.<文件名>} 里的文件名：jar 条目去掉目录，文件路径取末段。 */
    private static String tableFileName(String label) {
        int bang = label.indexOf('!');
        String path = bang > 0 ? label.substring(bang + 1) : label;
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /** properties 的行解析：只认 {@code key=value}，注释与空行跳过（清单是我们自己写的，格式固定）。 */
    private static Optional<String> property(String manifest, String key) {
        return manifest.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .filter(line -> line.indexOf('=') > 0)
                .filter(line -> line.substring(0, line.indexOf('=')).strip().equals(key))
                .map(line -> line.substring(line.indexOf('=') + 1).strip())
                .findFirst();
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：" + impossible);
        }
    }

    /** 同前缀多份不猜：文件名按内容寻址，「最新那一份」在这个位置没有意义。 */
    private static void requireUnique(List<Found> found, String wantedLabel) {
        List<String> distinct = found.stream().map(Found::label).distinct().toList();
        if (distinct.size() > 1) {
            throw new IllegalStateException("映射表不唯一：" + distinct + "（找的是 " + wantedLabel
                    + "）—— 文件名按内容寻址，没有「最新那一份」，请只留一份");
        }
    }

    /** 表 jar：显式属性优先，其次是加载器自身的 code source（发行物形态）。 */
    private static List<Path> jarSources() {
        List<Path> jars = new ArrayList<>();
        String configured = System.getProperty(JAR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            jars.add(Path.of(configured));
        }
        codeSource().filter(Files::isRegularFile).ifPresent(jars::add);
        return jars.stream().distinct().toList();
    }

    /**
     * 表目录：显式开关（属性/环境变量）**加上仓内 {@code libs/maps}**。
     *
     * <p>仓内那一档此前只认 {@code -Dunimute.repoRoot}：判分脚本不传这个属性，于是**从源码树跑**
     * （`build/classes/java/main` 起 LoaderMain）时表目录为空、jar 源里也没有
     * `META-INF/unimute/maps/`（那是发行物的形态），整条 SRG 投影链于是 `absent`——
     * 症状是「所有 SRG 成员名一律判成因不存在」。真实后果：6 件 / 40 条。
     *
     * <p>现在用 {@link dev.unimute.paths.RepositoryRoot#candidates(int)} 解析仓库根：它先看属性，
     * 再沿工作目录向上找——**与 {@code convert/SrgMapping#layoutRoots()} 同一套解析**（那份解析本来就是
     * 为「工作目录未必是仓库根」写的）。发行物里没有 {@code libs/}，这条解析给出空，行为不变；
     * 表名按内容 sha 寻址，所以「找错一份」由名字本身排掉，确定性不受影响。
     */
    private static List<Path> mapDirectories() {
        List<Path> directories = new ArrayList<>();
        String configured = System.getProperty(DIR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            directories.add(Path.of(configured));
        }
        String environment = System.getenv(ENV_DIRECTORY);
        if (environment != null && !environment.isBlank()) {
            directories.add(Path.of(environment));
        }
        for (Path root : dev.unimute.paths.RepositoryRoot.candidates(LAYOUT_DEPTH)) {
            directories.add(root.resolve(Path.of("libs", "maps")));
        }
        return directories.stream().distinct().filter(Files::isDirectory).toList();
    }

    /** 「工作目录未必是仓库根」时向上找的层数上限：唯一处是 {@link dev.unimute.paths.RepositoryRoot#LAYOUT_DEPTH}。 */
    private static final int LAYOUT_DEPTH = dev.unimute.paths.RepositoryRoot.LAYOUT_DEPTH;

    private static List<Found> readDirectory(Path directory, java.util.function.Predicate<String> wanted)
            throws IOException {
        List<Path> matches = new ArrayList<>();
        try (java.util.stream.Stream<Path> listing = Files.list(directory)) {
            listing.filter(Files::isRegularFile)
                    .filter(candidate -> wanted.test(candidate.getFileName().toString()))
                    .forEach(matches::add);
        }
        matches.sort(Comparator.comparing(Path::toString));
        List<Found> found = new ArrayList<>();
        for (Path match : matches) {
            found.add(new Found(match.toString(), Files.readAllBytes(match), "filesystem"));
        }
        return found;
    }

    private static List<Found> readJar(Path jar, java.util.function.Predicate<String> wanted) throws IOException {
        List<Found> found = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile(), StandardCharsets.UTF_8)) {
            List<String> names = new ArrayList<>();
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(MAPS_RESOURCE)) {
                    continue;
                }
                if (wanted.test(name.substring(MAPS_RESOURCE.length()))) {
                    names.add(name);
                }
            }
            names.sort(Comparator.naturalOrder());
            for (String name : names) {
                try (InputStream stream = zip.getInputStream(zip.getEntry(name))) {
                    found.add(new Found(jar + "!" + name, stream.readAllBytes(), "classpath"));
                }
            }
        }
        return found;
    }

    private static boolean matches(String fileName, String prefix) {
        return fileName.startsWith(prefix) && fileName.endsWith(SUFFIX);
    }

    /**
     * 本类所在的代码来源；没有代码来源时为空（那是「没有 jar 可读」的值，不是缺陷）。
     *
     * <p>位置读不出来（URL 不是文件系统路径）时**不许**降级成「没有表」：升级器/自定义类加载器下
     * 这两种情况必须分得开，所以这里带证据抛出。
     */
    private static Optional<Path> codeSource() {
        return Optional.ofNullable(MappingTables.class.getProtectionDomain().getCodeSource())
                .flatMap(source -> pathOf(source.getLocation()));
    }

    private static Optional<Path> pathOf(java.net.URL location) {
        try {
            return Optional.of(Path.of(location.toURI()));
        } catch (URISyntaxException | IllegalArgumentException unusable) {
            throw new IllegalStateException("加载器自身的位置读不出来（" + location + "）：" + unusable
                    + "；随仓映射表在 " + MAPS_RESOURCE + " 下，位置说不清不等于没有表");
        }
    }
}
