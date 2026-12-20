package dev.unimute.versions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.unimute.failure.Refusals;
import dev.unimute.preflight.host.MappingProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * 版本号的**唯一来源**：`contracts/version-identity.json#identities`。
 *
 * <h2>为什么要有它</h2>
 *
 * <p>同一个号此前至少六处副本（档案、加载器版本线、转换层默认目标、CLI 默认值、启动器默认值、垫片身份作答）。
 * 「两处各写一份」的必然结局是「身份答 47.4.28、区间按 1.20.1 比」这种谁都想不到的错配——所以号只许有一份，
 * 本类是唯一读它的地方（{@link #SOURCES} 点名那份文件）。
 *
 * <h2>四类用途，四个入口，一个值</h2>
 *
 * <ul>
 *   <li>{@link #minecraft()}：身份作答 / 默认目标版本（转换层、CLI、启动器都取它）；</li>
 *   <li>{@link #loader(String)}：`Platform#getVersion()` / `Loader#getVersion()` 这类垫片按 id 取；</li>
 *   <li>{@link #loaderLines(String)}：编号 → MC 版本的对照（区间求值取它）；</li>
 *   <li>{@link #defaultTarget()}：CLI/启动器未显式给值时的默认（**就是** {@link #minecraft()}，不另存一份）。</li>
 * </ul>
 *
 * <h2>两处来源，四类结局</h2>
 *
 * <p>版本表有两份副本，读法与结局都写死在这里：
 *
 * <ol>
 *   <li><b>仓库那份</b>（{@code -Dunimute.repoRoot}，或从工作目录往上找到 {@code contracts/}）：开发形态；</li>
 *   <li><b>类路径那份</b>（{@code classpath:contracts/version-identity.json}，由 {@code processResources} 随 jar 发布）：
 *       发行形态，玩家机器上只有这一份；</li>
 *   <li><b>两处都读不到</b>：抛 {@link Refusals#VERSION_IDENTITY_ABSENT}，不回落任何默认串——
 *       回落会让「身份答错一个号」变成一条静默通过的路径；</li>
 *   <li><b>两处都在但内容不一致</b>：拒绝，点名两处来源与每一个不一致的字段。
 *       <b>不许「仓库优先」了事</b>：那正是发行件在开发机上永远绿、在玩家机器上起不来的成因——
 *       开发机的表会悄悄盖掉随包发出去的那份，而没人会发现两份早就分叉了。</li>
 * </ol>
 *
 * <p>比较的是**解析后的身份与桶**（不是字节）：JSON 排版、键序不同不算不一致，值不同才算。
 * 解析失败或缺键同样是**我们自己的数据问题**：抛 {@link IllegalStateException}，不回落默认号。
 */
public final class Versions {

    /** 身份（我们答「用哪个版本」）的唯一来源。 */
    public static final String IDENTITIES_SOURCE = "contracts/version-identity.json";

    /**
     * 版本线对照表（loader 编号段 → MC 版本）的唯一来源：**数据在 profile 里**，加版本 = 加数据。
     *
     * <p>写的是**类路径上的那条路径**（与 {@code src/main/resources} 下的一一对应）：档案只从类路径读
     * （{@code preflight.version.ProfileSpecs}，随 jar 发布），所以来源标签必须是玩家机器上真有的那个形态，
     * 写成 {@code resources/…} 那种仓库相对路径会让人以为「仓库里另有一份」。
     */
    public static final String LINES_SOURCE = "dev/unimute/version/profiles/";

    /** 本类的全部输入：机判用例按它断言「别处没有第二份完整副本」。 */
    public static final List<String> SOURCES = List.of(IDENTITIES_SOURCE, LINES_SOURCE);

    private static final String SCHEMA_KEY = "schema";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static volatile Snapshot snapshot;

    private Versions() {}

    /** 目标 Minecraft 版本（身份作答 / 默认目标版本都取它）。 */
    public static String minecraft() {
        return snapshot().identities.getOrDefault("minecraft", "");
    }

    /** 某个加载器/身份的版本串；契约里没有这个 id 就抛（不返回空让调用方猜）。 */
    public static String loader(String id) {
        Map<String, String> identities = identitiesFor(minecraft());
        String value = identities.get(id);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("契约版本表里没有身份「" + id + "」，只有 "
                    + identities.keySet() + "（读自 " + snapshot().source() + "）");
        }
        return value;
    }

    /**
     * 目标版本该看哪一组身份：契约声明了 {@code buckets[目标]} 就用它，否则只有
     * 「顶层 {@code identities.minecraft} 恰好等于目标」时用默认桶，其余一律缺桶。
     *
     * <p>为什么不在别处另写一份选桶：同一个版本键两处各解释一次，迟早出现
     * 「身份答 47.4.28、区间按 1.20.1 比」这种错配——选桶判据只有 {@link BucketSelection} 一处。
     */
    private static Map<String, String> identitiesFor(String target) {
        Snapshot current = snapshot();
        return switch (BucketSelection.select(target, current.identities, current.buckets)) {
            case BucketSelection.Answer.Selected selected -> selected.identities();
            case BucketSelection.Answer.Missing missing ->
                    throw new IllegalArgumentException(BucketSelection.refusalMessage(missing)
                            + "（读自 " + current.source() + "）：缺桶时不许拿别的版本的身份放行");
        };
    }

    /** CLI/启动器未显式给目标时的默认值：与 {@link #minecraft()} 同一个值，不另存一份。 */
    public static String defaultTarget() {
        return minecraft();
    }

    /**
     * 「加载器编号 → MC 版本」的对照行（例如 Forge {@code 47.1} → {@code 1.20.1}）。
     *
     * <p>表本身来自契约里的 {@code loaderLines}（每个身份一串），这里只做**读取与形状校验**；
     * 消费方（{@code depend.LoaderVersionLine} / {@code preflight.host.MappingProfile}）向这里要，
     * 不再各存一份。
     */
    public static List<Line> loaderLines(String loader) {
        // 线表是**数据**（profile 的 loaderVersionLines）：身份表只有一个值，推不出整张表。
        List<MappingProfile.VersionLine> lines =
                dev.unimute.preflight.version.ProfileSpecs.loaderLines(loader);
        if (lines.isEmpty()) {
            // 「档案没声明这个加载器」与「声明了但编号行是空的」是两件事：后者是数据坏了，
            // 前者只是我们不认识这个加载器。hasLoader 是这两档的唯一判据。
            boolean declared = dev.unimute.preflight.version.ProfileSpecs.supportedVersions().stream()
                    .anyMatch(version -> dev.unimute.preflight.version.ProfileSpecs.hasLoader(loader, version));
            throw new IllegalArgumentException(declared
                    ? "已加载的档案声明了加载器「" + loader + "」，但它没有任何编号行（来源 "
                            + LINES_SOURCE + "）：声明了就要有编号，空线是数据坏了，不许当成「没有这条线」"
                    : "已加载的档案里没有加载器「" + loader + "」的版本线（来源 " + LINES_SOURCE + "）");
        }
        List<Line> out = new ArrayList<>(lines.size());
        for (MappingProfile.VersionLine line : lines) {
            out.add(new Line(loader, line.line(), line.minecraftVersion()));
        }
        return List.copyOf(out);
    }

    /** 一条编号→MC 版本的对照；{@code line} 是 {@code 47.1} 这种写法，与 profile 数据同一形态。 */
    public record Line(String loader, String line, String minecraft) {

        public Line {
            if (loader == null || loader.isBlank() || line == null || line.isBlank()
                    || minecraft == null || minecraft.isBlank()) {
                throw new IllegalArgumentException("版本线的一行不完整：loader=" + loader + " line=" + line
                        + " minecraft=" + minecraft);
            }
        }
    }

    /**
     * 契约里读出来的全部内容；只建一次，之后只读。
     *
     * @param source 这一次实际读的是哪一份（{@code classpath:…} 或仓库里的绝对路径）——
     *               「这一发用的是哪份表」要能在一行消息里说出来，否则两份副本分叉了也没人看得见
     */
    record Snapshot(Map<String, String> identities, Map<String, Map<String, String>> buckets, String source) {}

    private static Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current != null) {
            return current;
        }
        synchronized (Versions.class) {
            if (snapshot != null) {
                return snapshot;
            }
            snapshot = load();
            return snapshot;
        }
    }

    private static Snapshot load() {
        return resolve(repositoryRoot(), Versions.class.getClassLoader());
    }

    /**
     * 两处来源 → 四类结局（见类注释）。**产品与用例走的是同一个函数**：发行形态那条路只有被真的调用过，
     * 「玩家机器上起不来」才不会在开发机上重新变成看不见的事。
     *
     * @param repoRoot  仓库根；空表示这份安装里没有仓库（发行形态的正常态）
     * @param classpath 读 {@code classpath:contracts/version-identity.json} 用的加载器（正常是入口 jar 那个）
     */
    static Snapshot resolve(Optional<Path> repoRoot, ClassLoader classpath) {
        Sourced repository = repoRoot
                .map(root -> root.resolve(IDENTITIES_SOURCE))
                .flatMap(Versions::readFile)
                .orElse(null);
        Sourced shipped = readClasspath(classpath).orElse(null);
        if (repository != null && shipped != null) {
            List<String> drift = drift(repository, shipped);
            if (!drift.isEmpty()) {
                throw new IllegalStateException("版本声明表的两份副本不一致，拒绝启动：仓库 " + repository.label()
                        + " 与类路径 " + shipped.label() + " 有 " + drift.size() + " 处不同——"
                        + String.join("；", drift)
                        + "。两份都在时**不许按「仓库优先」挑一份**：那会让开发机的表悄悄覆盖随包发出去的那份，"
                        + "而玩家机器上只有后者");
            }
            return repository.snapshot();
        }
        if (repository != null) {
            return repository.snapshot();
        }
        if (shipped != null) {
            return shipped.snapshot();
        }
        throw new IllegalStateException(Refusals.VERSION_IDENTITY_ABSENT + ": 找不到版本声明表 " + IDENTITIES_SOURCE
                + "；找过 仓库 " + repoRoot.map(root -> root.toAbsolutePath().normalize().toString())
                        .orElse("（未设 -Dunimute.repoRoot，且从工作目录 "
                                + Path.of("").toAbsolutePath().normalize() + " 往上找不到 contracts/）")
                + " 与 " + "classpath:" + IDENTITIES_SOURCE
                + "。不返回默认版本号——编出来的版本会让模组按错误版本分支");
    }

    /** 一份读到的版本表：来源标签（拒绝理由里点名用，也让人一眼看出这次用的是哪一份）+ 解析结果。 */
    private record Sourced(String label, Snapshot snapshot) {}

    /** 仓库里那份：文件不在是「这一处没有」，读不出来才是我们自己的数据坏了。 */
    private static Optional<Sourced> readFile(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        String label = file.toAbsolutePath().normalize().toString();
        try {
            return Optional.of(new Sourced(label,
                    parse(JSON.readTree(Files.readString(file, StandardCharsets.UTF_8)), label)));
        } catch (IOException unreadable) {
            throw new IllegalStateException("契约版本表读不出来（" + label + "）：" + unreadable
                    + "；这是加载器的数据问题，不许回落默认号", unreadable);
        }
    }

    /**
     * 类路径那份（随 jar 发布）：资源不在是「这一处没有」，读不出来是这份发行件坏了。
     *
     * <p>写成 {@code ofNullable(...).map(...)} 而不是「取到流之前先判空、空了直接返回」：后者在静态检查里
     * 就是「null 守卫分支直接退出」（SC003）——两种「没有」的结局由调用方 {@link #resolve} 统一判，
     * 这个方法只负责「有就把字节读成对象」。
     */
    private static Optional<Sourced> readClasspath(ClassLoader classpath) {
        String label = "classpath:" + IDENTITIES_SOURCE;
        return Optional.ofNullable(classpath.getResourceAsStream(IDENTITIES_SOURCE))
                .map(stream -> readSourced(stream, label));
    }

    private static Sourced readSourced(InputStream stream, String label) {
        try (InputStream opened = stream) {
            return new Sourced(label,
                    parse(JSON.readTree(new String(opened.readAllBytes(), StandardCharsets.UTF_8)), label));
        } catch (IOException unreadable) {
            throw new IllegalStateException("类路径上的 " + IDENTITIES_SOURCE + " 读不出来（" + unreadable
                    + "）：这份发行件是坏的，不回落默认号", unreadable);
        }
    }

    private static Snapshot parse(JsonNode root, String where) {
        Map<String, String> identities = new LinkedHashMap<>();
        for (JsonNode identity : root.path("identities")) {
            String id = identity.path("id").asText("");
            String version = identity.path("version").asText("");
            if (id.isBlank() || version.isBlank()) {
                throw new IllegalStateException("契约版本表里有一条身份缺 id 或 version："
                        + identity + "（" + where + "）");
            }
            identities.put(id, version);
        }
        if (identities.isEmpty()) {
            throw new IllegalStateException("契约版本表里一条身份都没有（" + where + "）：空表等于没有来源");
        }
        return new Snapshot(Map.copyOf(identities), buckets(root, where), where);
    }

    /**
     * 两份表的**语义**差异（解析后的身份与桶），一处一条人话。
     *
     * <p>比语义不比字节：同一份契约换个排版、换个键序仍是同一份，报「不一致」会把人引向格式而不是数据。
     */
    private static List<String> drift(Sourced repository, Sourced shipped) {
        List<String> out = new ArrayList<>();
        diffIdentities("身份", repository.snapshot().identities(), shipped.snapshot().identities(),
                repository.label(), shipped.label(), out);
        Map<String, Map<String, String>> left = repository.snapshot().buckets();
        Map<String, Map<String, String>> right = shipped.snapshot().buckets();
        TreeSet<String> names = new TreeSet<>(left.keySet());
        names.addAll(right.keySet());
        for (String bucket : names) {
            diffIdentities("桶「" + bucket + "」的身份",
                    left.getOrDefault(bucket, Map.of()), right.getOrDefault(bucket, Map.of()),
                    repository.label(), shipped.label(), out);
        }
        return out;
    }

    private static void diffIdentities(String what, Map<String, String> left, Map<String, String> right,
            String leftLabel, String rightLabel, List<String> out) {
        for (String id : new TreeSet<>(left.keySet())) {
            if (!right.containsKey(id)) {
                out.add(what + " " + id + " 只在 " + leftLabel + "（=" + left.get(id) + "）");
            }
        }
        for (String id : new TreeSet<>(right.keySet())) {
            if (!left.containsKey(id)) {
                out.add(what + " " + id + " 只在 " + rightLabel + "（=" + right.get(id) + "）");
            }
        }
        for (String id : new TreeSet<>(left.keySet())) {
            String fromLeft = left.get(id);
            String fromRight = right.get(id);
            if (fromRight != null && !fromLeft.equals(fromRight)) {
                out.add(what + " " + id + "：" + leftLabel + "=" + fromLeft + "、" + rightLabel + "=" + fromRight);
            }
        }
    }

    /** 契约里的 {@code buckets}（桶名 → 该桶的身份）；没声明就是空表，声明了但不合形状就抛。 */
    private static Map<String, Map<String, String>> buckets(JsonNode root, String where) {
        JsonNode declared = root.path("buckets");
        if (declared.isMissingNode() || declared.isNull()) {
            return Map.of();
        }
        if (!declared.isObject()) {
            throw new IllegalStateException("契约版本表的 buckets 必须是对象（桶名 → 身份表），实际是 "
                    + declared.getNodeType() + "（" + where + "）");
        }
        Map<String, Map<String, String>> buckets = new LinkedHashMap<>();
        java.util.Iterator<Map.Entry<String, JsonNode>> names = declared.fields();
        while (names.hasNext()) {
            Map.Entry<String, JsonNode> bucket = names.next();
            if (!bucket.getValue().isObject()) {
                throw new IllegalStateException("桶「" + bucket.getKey() + "」必须是对象（id → 版本），实际是 "
                        + bucket.getValue().getNodeType() + "（" + where + "）");
            }
            Map<String, String> identities = new LinkedHashMap<>();
            java.util.Iterator<Map.Entry<String, JsonNode>> rows = bucket.getValue().fields();
            while (rows.hasNext()) {
                Map.Entry<String, JsonNode> row = rows.next();
                String version = row.getValue().asText("");
                if (version.isBlank()) {
                    throw new IllegalStateException("桶「" + bucket.getKey() + "」的身份「" + row.getKey()
                            + "」没有版本串（" + where + "）");
                }
                identities.put(row.getKey(), version);
            }
            if (identities.isEmpty()) {
                throw new IllegalStateException("桶「" + bucket.getKey() + "」是空的（" + where
                        + "）：空桶会让这一版的每次身份查询都「查不到」");
            }
            buckets.put(bucket.getKey(), Map.copyOf(identities));
        }
        return Map.copyOf(buckets);
    }

    /**
     * 仓库根：构建系统转发的 {@code unimute.repoRoot} 优先，其次从工作目录往上找含 {@code contracts/} 的目录。
     *
     * <p>**找不到是正常结局，不是错误**：玩家机器上没有仓库，工作目录是沙箱（{@code --gameDir}），
     * 那时候该读的是随 jar 发布的那份。此前这里直接抛，于是发行件在仓库外一次都起不来——
     * 而开发机永远带着 {@code -Dunimute.repoRoot}，这条路径在开发形态下从来不显形。
     *
     * <p>与 {@code ClauseRegistry.resolveRepositoryRoot} 同一口径，但本类**不依赖契约包**
     * （版本号在这里被读取，读它的类不应该同时依赖读它的测试）。
     */
    private static Optional<Path> repositoryRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        if (configured != null && !configured.isBlank()) {
            Path root = Path.of(configured);
            return Files.isDirectory(root.resolve("contracts")) ? Optional.of(root) : Optional.empty();
        }
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("contracts"))) {
                return Optional.of(current);
            }
            current = current.getParent();
        }
        return Optional.empty();
    }

    /** 给用例与诊断用：这个 id 在不在契约里（不做判定，只回答存在性）。 */
    public static Optional<String> peek(String id) {
        return Optional.ofNullable(snapshot().identities.get(id));
    }
}
