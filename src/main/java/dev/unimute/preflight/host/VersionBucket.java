package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import dev.unimute.preflight.version.ProfileSpecs;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import dev.unimute.paths.RepositoryRoot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * 版本桶：**一个版本键只解释一次**。
 *
 * <p>为什么要有这个类：1.21.1 的制品在 1.21.1 沙箱里报 `TARGET_VERSION_MISMATCH`，根因不是判定错，
 * 而是身份表（{@code contracts/version-identity.json}）只有全局一个 {@code minecraft=1.20.1}——没有桶。
 * 而「桶」这件事一旦让三处各写一遍（身份表、映射表选择、沙箱版本），同一个键就会有两种解释。
 *
 * <p>所以桶键只有这一个实现：**能服务的版本 = 有版本档案的版本 ∪ 有映射表目录（{@code maps-&lt;v&gt;/}）的版本**，
 * 别名按 {@code libs/version-tables/manifest.json#aliases} 归一。{@code #943} 里「按 {@code version} + {@code from/to}
 * 取成套表」用的就是这里的键——两处不许各解释一次。
 *
 * <p>缺桶时的结局只有一个：**带码拒绝，并列出「现有桶=[…]」**。绝不拿 1.20.1 的身份去放行 1.21.1 的制品——
 * 那是本仓记过最多次的「假绿」形态（放行之后在运行期崩，且账记到模组头上）。
 */
public final class VersionBucket {

    /** 缺桶的码：与 {@link dev.unimute.failure.Refusals#MAPPING_PROFILE_ABSENT} 分开——那条是「档案没做」，这条是「身份没有桶」。 */
    public static final String MISSING_BUCKET = "VERSION_IDENTITY_BUCKET_ABSENT";

    /** 版本分区表的根：三档找法只由 {@code RepositoryRoot} 回答，这里不另写一份。 */
    private static Path tables() {
        return RepositoryRoot.find("contracts/clauses.json")
                .map(RepositoryRoot.Found::root)
                .orElseGet(() -> Path.of(""))
                .resolve("libs/version-tables");
    }
    private static final String ALIASES_NOTE = "aliases";

    /** 一个桶：规范化后的版本键 + 它来自哪条谱系（谱系只用于读，不参与相等判定）。 */
    public record Bucket(String key) {
        public Bucket {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("桶键不能为空：空键会让所有版本查询落到同一个桶上");
            }
        }
    }

    /** 缺桶：消息里必须列出「现有桶=[…]」，否则读者看不出该加哪个桶。 */
    public static final class MissingBucket extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final String versionKey;
        private final List<String> buckets;

        MissingBucket(String versionKey, List<String> buckets) {
            super(MISSING_BUCKET + ": 没有 " + versionKey + " 的桶，现有桶=" + buckets
                    + "——拿别的版本的桶放行会在运行期崩，而账会记到模组头上；缺桶就该带码拒绝");
            this.versionKey = versionKey;
            this.buckets = List.copyOf(buckets);
        }

        public String versionKey() {
            return versionKey;
        }

        public List<String> buckets() {
            return buckets;
        }
    }

    private VersionBucket() {}

    /**
     * 现有桶（升序）：有版本档案的版本 ∪ 有映射表目录的版本。
     *
     * <p>只列**真能服务**的那一组：拿「我们发过表的版本」冒充桶，会让人以为那一版能跑。
     */
    public static List<String> buckets() {
        TreeSet<String> keys = new TreeSet<>(ProfileSpecs.supportedVersions());
        Path tables = tables();
        if (Files.isDirectory(tables)) {
            try (Stream<Path> listing = Files.list(tables)) {
                // 分区布局：桶 = 有 `<分区>/maps/` 的那一档；旧布局 `maps-<版本>/` 一并认（1.20.1 的表还在 libs/maps，
                // 而历史版本目录在冻结批之前不搬），两种写法都从同一个事实出发：这一版有没有自己的映射表目录。
                listing.filter(Files::isDirectory).forEach(directory -> {
                    String name = directory.getFileName().toString();
                    if (Files.isDirectory(directory.resolve("maps"))) {
                        keys.add(name);
                    } else if (name.startsWith("maps-")) {
                        keys.add(name.substring("maps-".length()));
                    }
                });
            } catch (IOException unreadable) {
                // 读不出来不是「没有桶」：那是我们自己的数据问题，不许降级成空表。
                throw new IllegalStateException("映射表目录读不出来：" + tables, unreadable);
            }
        }
        return List.copyOf(keys);
    }

    /** 别名 → 规范键（{@code manifest.json#aliases} 里 {@code 26.1: ["1.22"]} 这类反过来查）。 */
    public static String canonical(String versionKey) {
        if (versionKey == null || versionKey.isBlank()) {
            throw new IllegalArgumentException("版本键不能为空");
        }
        String wanted = versionKey.strip().toLowerCase(Locale.ROOT);
        for (String bucket : buckets()) {
            if (bucket.toLowerCase(Locale.ROOT).equals(wanted)) {
                return bucket;
            }
        }
        for (String bucket : aliases().keySet()) {
            if (bucket.toLowerCase(Locale.ROOT).equals(wanted)) {
                return bucket;
            }
        }
        return versionKey.strip();
    }

    /** 取桶；没有就抛 {@link MissingBucket}（带码 + 现有桶清单），**绝不回落到别的版本**。 */
    public static Bucket require(String versionKey) {
        String canonical = canonical(versionKey);
        List<String> known = buckets();
        for (String bucket : known) {
            if (bucket.equals(canonical)) {
                return new Bucket(bucket);
            }
        }
        throw new MissingBucket(versionKey, known);
    }

    /** 两个版本键是否同一个桶（沙箱版本 vs 制品声明）：**只有相等才放行**，别名先归一。 */
    public static Optional<Bucket> shared(String sandboxVersion, String declaredVersion) throws IOException {
        if (sandboxVersion == null || sandboxVersion.isBlank()) {
            throw new IllegalArgumentException("沙箱版本不能为空：空版本会让任何制品都「同桶」");
        }
        String sandbox = canonical(sandboxVersion);
        if (declaredVersion == null || declaredVersion.isBlank()) {
            // 「没声明」不是「不同桶」：无约束的制品在任何桶里都合法放行（既有口径）。
            return Optional.of(require(sandboxVersion));
        }
        String declared = canonical(declaredVersion);
        return sandbox.equals(declared) ? Optional.of(new Bucket(sandbox)) : Optional.empty();
    }

    /** 谱系里的别名表：规范键 → 别名列表。读不出来就是坏数据，显式失败，不吞。 */
    static java.util.SortedMap<String, List<String>> aliases() {
        Path manifest = tables().resolve("manifest.json");
        java.util.SortedMap<String, List<String>> out = new java.util.TreeMap<>();
        if (!Files.isRegularFile(manifest)) {
            return out;
        }
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(Files.readString(manifest, StandardCharsets.UTF_8));
        } catch (IOException broken) {
            throw new IllegalStateException("映射表清单读不出来：" + manifest, broken);
        }
        JsonNode aliases = root.path(ALIASES_NOTE);
        if (!aliases.isObject()) {
            return out;
        }
        List<String> names = new ArrayList<>();
        aliases.fieldNames().forEachRemaining(names::add);
        for (String canonical : names) {
            List<String> values = new ArrayList<>();
            for (JsonNode alias : aliases.path(canonical)) {
                values.add(alias.asText());
            }
            out.put(canonical, List.copyOf(values));
        }
        return out;
    }
}
