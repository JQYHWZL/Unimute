package dev.unimute.versions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.unimute.preflight.host.MappingProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
 * <h2>读不到就抛</h2>
 *
 * <p>契约文件在（它在冻结清单里），解析失败或缺键是**我们自己的数据问题**：抛 {@link IllegalStateException}，
 * 不回落任何默认串——回落会让「身份答错一个号」变成一条静默通过的路径。
 */
public final class Versions {

    /** 身份（我们答「用哪个版本」）的唯一来源。 */
    public static final String IDENTITIES_SOURCE = "contracts/version-identity.json";

    /** 版本线对照表（loader 编号段 → MC 版本）的唯一来源：**数据在 profile 里**，加版本 = 加数据。 */
    public static final String LINES_SOURCE = "resources/dev/unimute/version/profiles/";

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
                    + identities.keySet() + "（来源 " + SOURCES + "）");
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
                            + "（来源 " + SOURCES + "）：缺桶时不许拿别的版本的身份放行");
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

    /** 契约里读出来的全部内容；只建一次，之后只读。 */
    private record Snapshot(Map<String, String> identities, Map<String, Map<String, String>> buckets) {}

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
        Path file = repositoryRoot().resolve(SOURCES.get(0));
        JsonNode root;
        try {
            root = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new IllegalStateException("契约版本表读不出来（" + file + "）：" + unreadable
                    + "；这是加载器的数据问题，不许回落默认号", unreadable);
        }
        Map<String, String> identities = new LinkedHashMap<>();
        for (JsonNode identity : root.path("identities")) {
            String id = identity.path("id").asText("");
            String version = identity.path("version").asText("");
            if (id.isBlank() || version.isBlank()) {
                throw new IllegalStateException("契约版本表里有一条身份缺 id 或 version："
                        + identity + "（" + file + "）");
            }
            identities.put(id, version);
        }
        if (identities.isEmpty()) {
            throw new IllegalStateException("契约版本表里一条身份都没有（" + file + "）：空表等于没有来源");
        }
        return new Snapshot(Map.copyOf(identities), buckets(root, file));
    }

    /** 契约里的 {@code buckets}（桶名 → 该桶的身份）；没声明就是空表，声明了但不合形状就抛。 */
    private static Map<String, Map<String, String>> buckets(JsonNode root, Path file) {
        JsonNode declared = root.path("buckets");
        if (declared.isMissingNode() || declared.isNull()) {
            return Map.of();
        }
        if (!declared.isObject()) {
            throw new IllegalStateException("契约版本表的 buckets 必须是对象（桶名 → 身份表），实际是 "
                    + declared.getNodeType() + "（" + file + "）");
        }
        Map<String, Map<String, String>> buckets = new LinkedHashMap<>();
        java.util.Iterator<Map.Entry<String, JsonNode>> names = declared.fields();
        while (names.hasNext()) {
            Map.Entry<String, JsonNode> bucket = names.next();
            if (!bucket.getValue().isObject()) {
                throw new IllegalStateException("桶「" + bucket.getKey() + "」必须是对象（id → 版本），实际是 "
                        + bucket.getValue().getNodeType() + "（" + file + "）");
            }
            Map<String, String> identities = new LinkedHashMap<>();
            java.util.Iterator<Map.Entry<String, JsonNode>> rows = bucket.getValue().fields();
            while (rows.hasNext()) {
                Map.Entry<String, JsonNode> row = rows.next();
                String version = row.getValue().asText("");
                if (version.isBlank()) {
                    throw new IllegalStateException("桶「" + bucket.getKey() + "」的身份「" + row.getKey()
                            + "」没有版本串（" + file + "）");
                }
                identities.put(row.getKey(), version);
            }
            if (identities.isEmpty()) {
                throw new IllegalStateException("桶「" + bucket.getKey() + "」是空的（" + file
                        + "）：空桶会让这一版的每次身份查询都「查不到」");
            }
            buckets.put(bucket.getKey(), Map.copyOf(identities));
        }
        return Map.copyOf(buckets);
    }

    /**
     * 仓库根：构建系统转发的 {@code unimute.repoRoot} 优先，其次从代码来源往上找。
     *
     * <p>与 {@code ClauseRegistry.resolveRepositoryRoot} 同一口径，但本类**不依赖契约包**
     * （版本号在这里被读取，读它的类不应该同时依赖读它的测试）。
     */
    private static Path repositoryRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("contracts"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("找不到仓库根（向上找不到 contracts/）：版本表的唯一来源 "
                + SOURCES + " 无从读起");
    }

    /** 给用例与诊断用：这个 id 在不在契约里（不做判定，只回答存在性）。 */
    public static Optional<String> peek(String id) {
        return Optional.ofNullable(snapshot().identities.get(id));
    }
}
