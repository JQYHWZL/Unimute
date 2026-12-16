package dev.unimute.preflight.version;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 版本档案的加载器：{@code profiles/index.json} → 每版本一份 spec → {@link MappingProfile}。
 *
 * <p>存在理由只有一条：**版本是数据，不是分叉的代码**。此前 N 个版本就是 N 段手写的
 * {@code minecraft1201()}，加一版要改 Java；现在加一版是往索引里加一行、放一份 JSON。
 * 亚音的十条不变式（{@link MappingProfile} 的构造期检查）一条都没放宽——这个类只负责把文件读成对象。
 *
 * <p>三条拒绝，都是「档案是判据的输入」这条规矩的直接推论：
 *
 * <ol>
 *   <li>索引里同一个版本出现两次：两份基准，谁准没有来源；</li>
 *   <li>索引的版本键与档案自己的 {@code minecraftVersion} 不一致：查 A 得到 B，是配错而不是找不到；</li>
 *   <li>档案文件在索引里登记了却读不到：缺就是缺，不许退化成「这版没有档案」之外的解释。</li>
 * </ol>
 *
 * <p>加载位置：默认走 classpath（{@code dev/unimute/version/profiles/}，随 jar 发布）；
 * 系统属性 {@code unimute.profiles.dir} 指一个目录时改读该目录（用例与工具用这条路）。
 * 两条路都读不到时**不抛在类初始化里**——返回空表，由 {@link #require(String)} 带码点名，
 * 否则一个坏目录会让整个类加载链在初始化阶段崩掉，症状与「我们没实现这个版本」分不开。
 */
public final class ProfileSpecs {

    /** 覆盖用的系统属性：指向一个含 {@code index.json} 的目录。 */
    public static final String PROFILES_DIR_PROPERTY = "unimute.profiles.dir";

    /** classpath 上的资源目录，与 {@code src/main/resources} 下的路径一一对应。 */
    private static final String RESOURCE_ROOT = "dev/unimute/version/profiles/";

    private static final String INDEX = "index.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ProfileSpecs() {}

    /**
     * 全部档案，键是版本键。
     *
     * <p>**「没有索引」返回空表，「索引自相矛盾」直接抛**——两者结局不同：前者是这一版我们没做，
     * 后者是档案本身写错了（同一版本两份、索引把 A 指向 B），把它吞成空表会让症状变成「我们没实现这一版」。
     */
    public static Map<String, MappingProfile> all() {
        try {
            return load(profilesDir().orElse(null));
        } catch (IOException error) {
            throw new UncheckedIOException("档案读不出来：" + error.getMessage(), error);
        }
    }

    /** 按版本取一份；没有就是空，**绝不兜底成别的版本**。 */
    public static Optional<MappingProfile> find(String minecraftVersion) {
        return Optional.ofNullable(all().get(minecraftVersion));
    }

    /** 按版本取一份；没有就抛带码的拒绝，消息里点名版本与「我们有哪些」。 */
    public static MappingProfile require(String minecraftVersion) {
        MappingProfile profile = all().get(minecraftVersion);
        if (profile == null) {
            throw new MappingProfile.MissingProfile(minecraftVersion, new TreeSet<>(all().keySet()));
        }
        return profile;
    }

    /** 当前能回答的版本键。 */
    public static Set<String> supportedVersions() {
        return Set.copyOf(new TreeSet<>(all().keySet()));
    }

    /** 目录覆盖优先；没有覆盖就用 classpath。 */
    private static Optional<Path> profilesDir() {
        String configured = System.getProperty(PROFILES_DIR_PROPERTY, "");
        if (configured.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(Path.of(configured));
    }

    private static Map<String, MappingProfile> load(Path directory) throws IOException {
        Map<String, MappingProfile> profiles = new LinkedHashMap<>();
        if (directory == null) {
            // 索引读不到就让它抛：这是「档案目录不在」，不是「这一版我们没做」。
            // 吞成空表会让缺档的两种原因（没做 / 档案丢了）在报文里长得一模一样。
            JsonNode index = classpathIndex();
            for (JsonNode entry : entries(index)) {
                String version = text(entry, "version", RESOURCE_ROOT + INDEX);
                String resource = text(entry, "resource", RESOURCE_ROOT + INDEX);
                put(profiles, version, readClasspath(RESOURCE_ROOT + resource));
            }
            return profiles;
        }
        Path index = directory.resolve(INDEX);
        // 目录里没有索引同样是**抛**：给了目录却没有索引，是配置错，不是「这一版我们没做」。
        if (!Files.isRegularFile(index)) {
            throw new MissingIndex(index + " 不存在：档案目录里必须有索引");
        }
        for (JsonNode entry : entries(MAPPER.readTree(index.toFile()))) {
            String version = text(entry, "version", index.toString());
            String resource = text(entry, "resource", index.toString());
            Path file = directory.resolve(resource);
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException(
                        index + " 登记了 " + version + " 的档案 " + resource + "，但文件不存在");
            }
            put(profiles, version, MappingProfile.load(file));
        }
        return profiles;
    }

    private static void put(Map<String, MappingProfile> profiles, String version, MappingProfile profile) {
        if (profiles.containsKey(version)) {
            throw new IllegalStateException("索引里同一个版本出现两次：" + version + "（两份基准，谁准没有来源）");
        }
        if (!profile.minecraftVersion().equals(version)) {
            throw new IllegalStateException(
                    "索引把版本「" + version + "」指向了声明 " + profile.minecraftVersion()
                            + " 的档案：查 A 得到 B 是配错，不是找不到");
        }
        profiles.put(version, profile);
    }

    /**
     * classpath 上的索引。
     *
     * <p>读不到时**抛**（{@link MissingIndex}），不返回 null：返回 null 会把「档案目录不存在」变成
     * 一个「没数据」的普通分支，调用方很容易顺手兜成空表——那正是「我们没实现这一版」与
     * 「档案丢了」分不开的地方。调用方显式接住这个异常，把原因写进台账再返回空。
     */
    private static JsonNode classpathIndex() throws IOException {
        ClassLoader loader = ProfileSpecs.class.getClassLoader();
        InputStream stream = loader.getResourceAsStream(RESOURCE_ROOT + INDEX);
        if (stream == null) {
            throw new MissingIndex("classpath 上没有 " + RESOURCE_ROOT + INDEX
                    + "（也没有 -D" + PROFILES_DIR_PROPERTY + " 指向目录）");
        }
        try (stream) {
            return MAPPER.readTree(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** 「索引本身找不到」。不是拒绝码：拒绝码回答「哪个产物因为哪条条款被拒」，这条回答「我们没有档案目录」。 */
    static final class MissingIndex extends IOException {
        private static final long serialVersionUID = 1L;

        MissingIndex(String message) {
            super(message);
        }
    }

    private static MappingProfile readClasspath(String resource) throws IOException {
        ClassLoader loader = ProfileSpecs.class.getClassLoader();
        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("classpath 上读不到档案 " + resource);
            }
            Path temporary = Files.createTempFile("profile-", ".json");
            try {
                Files.write(temporary, stream.readAllBytes());
                return MappingProfile.load(temporary);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (UncheckedIOException error) {
            throw new IllegalStateException("档案 " + resource + " 读不出来：" + error.getMessage());
        }
    }

    private static List<JsonNode> entries(JsonNode index) {
        JsonNode list = index.get("profiles");
        if (list == null || !list.isArray() || list.isEmpty()) {
            throw new IllegalStateException(INDEX + " 里必须有非空的 profiles 数组");
        }
        List<JsonNode> out = new ArrayList<>();
        list.forEach(out::add);
        return out;
    }

    private static String text(JsonNode node, String key, String where) {
        JsonNode value = node.get(key);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalStateException(where + ": 缺少字符串键「" + key + "」");
        }
        return value.asText();
    }

    /** 出问题时给报表用的一行：搜过哪些位置、读到了什么。 */
    public static String describe() {
        Map<String, MappingProfile> profiles = all();
        String where = profilesDir().map(Path::toString).orElse("classpath:" + RESOURCE_ROOT);
        return "profiles=" + new TreeMap<>(profiles).keySet() + " source=" + where;
    }
}
