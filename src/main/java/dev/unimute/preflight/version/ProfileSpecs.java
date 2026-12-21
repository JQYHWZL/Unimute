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
import java.util.Comparator;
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

    /**
     * 本构建读得懂的档案信封版本（{@code index.json} 的 {@code formatVersion}）。
     *
     * <p>这个键从第一份索引起就写着，但直到 {@code 2026-12-20} 没有一处代码读它——于是「用旧构建的 classes
     * 配新构建的档案」这种跨代输入不会被拦在任何地方，而是落到 {@code MappingProfile.load} 的某条键检查上，
     * 抛出一句只提键名的 {@link IllegalArgumentException}，最后由 {@code LoaderMain} 印成
     * {@code [INTERNAL_DEFECT]}：**一个纯粹的输入错配，长得像加载器自己崩了**。
     *
     * <p>所以信封版本必须自己回答「这份数据是给哪一代的解析器写的」。加版本 = 动这个常量 + 让新解析器
     * 同时读旧版本；**不许靠「键不认识就抛」来充当版本判定**——那句话看不出是哪一侧旧。
     */
    static final int SUPPORTED_FORMAT_VERSION = 1;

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

    /**
     * 已加载的档案集合，键是版本键。`loaderLines(loader)` 与 `Versions` 都从这里读，
     * **这是版本线的唯一数据来源**。返回的是不可变快照：调用方改不动档案。
     */
    public static Map<String, MappingProfile> profiles() {
        return Map.copyOf(all());
    }

    /**
     * 某个加载器在**所有**已加载档案里的版本线（编号 → MC 版本），**按对应的 MC 版本排序**。
     *
     * <p>这是 `Versions.loaderLines(loader)` 该读的那一份：加一版只加数据，代码不动。
     *
     * <p>排序键是 MC 版本而不是编号字面：NeoForge 的 {@code 47.1} 排在 {@code 20.2} 后面（1.20.1 早于 1.20.2），
     * 而按字符串排会把它排到最后——给人读的那一行、拒绝理由里的「已知编号只到哪一代」都会跟着错。
     *
     * <p>**同一编号在两份档案里指向不同 MC 版本时直接抛**——那时不管选哪一条都是编的，
     * 而静默取先到者会让「1.20.1 答 47.1、1.20.2 答 47.4」这种错配挂着看不出来。
     */
    public static List<MappingProfile.VersionLine> loaderLines(String loader) {
        Map<String, String> byLine = new LinkedHashMap<>();
        for (MappingProfile profile : all().values()) {
            if (!profile.loaders().contains(loader)) {
                continue;
            }
            for (MappingProfile.VersionLine known : profile.knownLines(loader)) {
                String previous = byLine.putIfAbsent(known.line(), known.minecraftVersion());
                if (previous != null && !previous.equals(known.minecraftVersion())) {
                    throw new IllegalStateException("版本线自相矛盾：加载器 " + loader + " 的编号 "
                            + known.line() + " 在不同档案里分别指向 " + previous + " 与 "
                            + known.minecraftVersion() + "；选哪一条都是编的，先改档案");
                }
            }
        }
        List<MappingProfile.VersionLine> ordered = new ArrayList<>(byLine.size());
        byLine.forEach((line, minecraft) -> ordered.add(new MappingProfile.VersionLine(line, minecraft)));
        ordered.sort(Comparator.comparing(
                        (MappingProfile.VersionLine line) -> segments(line.minecraftVersion()),
                        ProfileSpecs::compareSegments)
                .thenComparing(line -> segments(line.line()), ProfileSpecs::compareSegments));
        return List.copyOf(ordered);
    }

    /** 点分数字段（{@code 1.21.1} → [1, 21, 1]）：排序用，非数字一律停。 */
    private static List<Integer> segments(String text) {
        List<Integer> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (Character.isDigit(character)) {
                current.append(character);
                continue;
            }
            if (character == '.') {
                if (current.length() > 0) {
                    segments.add(Integer.valueOf(current.toString()));
                    current.setLength(0);
                }
                continue;
            }
            break;
        }
        if (current.length() > 0) {
            segments.add(Integer.valueOf(current.toString()));
        }
        return segments;
    }

    private static int compareSegments(List<Integer> left, List<Integer> right) {
        int length = Math.max(left.size(), right.size());
        for (int index = 0; index < length; index++) {
            int l = index < left.size() ? left.get(index) : 0;
            int r = index < right.size() ? right.get(index) : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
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

    /**
     * 某个加载器的「编号 → MC 版本」版本线，来自**已加载的档案**（`profiles/*.json` 的
     * `loaderVersionLines`）。这是版本线的唯一数据来源：代码里不许再有第二份数字。
     *
     * <p>两种「空」不是一回事，调用方必须能分开：
     *
     * <ul>
     *   <li>档案里**没有声明**这个加载器 → 空列表加 {@link #hasLoader(String)} 为假：这一版确实没有它的已知编号；</li>
     *   <li>档案里声明了但 `knownLines` 写坏了（空串、缺字段）→ {@link MappingProfile#load} 在读取时就抛
     *       {@link IllegalArgumentException}，**不会**变成「空就当没有」。</li>
     * </ul>
     */
    public static List<MappingProfile.VersionLine> loaderLines(String loader, String minecraftVersion) {
        Optional<MappingProfile> profile = find(minecraftVersion);
        if (profile.isEmpty()) {
            throw new MappingProfile.MissingProfile(minecraftVersion, new TreeSet<>(all().keySet()));
        }
        if (!profile.get().loaders().contains(loader)) {
            return List.of();
        }
        return List.copyOf(profile.get().knownLines(loader));
    }

    /** 本档案有没有声明这个加载器。**「没声明」与「声明了但为空」是两件事**，调用方要能分开。 */
    public static boolean hasLoader(String loader, String minecraftVersion) {
        return find(minecraftVersion).map(profile -> profile.loaders().contains(loader)).orElse(false);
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
            checkFormatVersion(index, "classpath:" + RESOURCE_ROOT + INDEX);
            for (JsonNode entry : entries(index)) {
                String version = text(entry, "version", RESOURCE_ROOT + INDEX);
                String resource = text(entry, "resource", RESOURCE_ROOT + INDEX);
                put(profiles, version, readClasspath(version, RESOURCE_ROOT + resource));
            }
            return profiles;
        }
        Path index = directory.resolve(INDEX);
        // 目录里没有索引同样是**抛**：给了目录却没有索引，是配置错，不是「这一版我们没做」。
        if (!Files.isRegularFile(index)) {
            throw new MissingIndex(index + " 不存在：档案目录里必须有索引");
        }
        JsonNode indexNode = MAPPER.readTree(index.toFile());
        checkFormatVersion(indexNode, index.toString());
        for (JsonNode entry : entries(indexNode)) {
            String version = text(entry, "version", index.toString());
            String resource = text(entry, "resource", index.toString());
            Path file = directory.resolve(resource);
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException(
                        index + " 登记了 " + version + " 的档案 " + resource + "，但文件不存在");
            }
            try {
                put(profiles, version, MappingProfile.load(file));
            } catch (IllegalArgumentException rejected) {
                throw new ProfileRejected(version, file.toString(), rejected.getMessage(), rejected);
            }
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
     * 「档案丢了」分不开的地方。调用方显式接住这个异常，把原因写进记录表再返回空。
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

    /**
     * 一份档案读不成 {@link MappingProfile}。
     *
     * <p>抛出的原始 {@link IllegalArgumentException} 只说「哪个键不认识」，一句都看不出这份档案是**给另一代
     * 解析器写的**。同一个字节流在三处会给出三种说法（拒绝码、崩溃行、日志），而这一档真正的处置只有一个：
     * 换一份配套的 dist。所以这里把它改写成「版本键 + 资源 + 原始原因」，并保留 cause 供 {@code stack()} 取。
     *
     * <p>类型沿用 {@link IllegalStateException}：档案自相矛盾本来就该抛，既有用例断言的也是这个类型；
     * 换类型等于顺手改了别人写的判据。
     */
    static final class ProfileRejected extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        ProfileRejected(String version, String where, String reason, Throwable cause) {
            super("档案「" + version + "」（" + where + "）读不成： " + reason
                    + " ——本轮构建读得懂的档案信封是 formatVersion=" + SUPPORTED_FORMAT_VERSION
                    + "；出现「不认识的键」时先怀疑 classes 与档案不是同一次产出，而不是去改这份档案",
                    cause);
        }
    }

    private static MappingProfile readClasspath(String version, String resource) throws IOException {
        ClassLoader loader = ProfileSpecs.class.getClassLoader();
        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("classpath 上读不到档案 " + resource);
            }
            Path temporary = Files.createTempFile("profile-", ".json");
            try {
                Files.write(temporary, stream.readAllBytes());
                return MappingProfile.load(temporary);
            } catch (IllegalArgumentException rejected) {
                throw new ProfileRejected(version, resource, rejected.getMessage(), rejected);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (UncheckedIOException error) {
            throw new IllegalStateException("档案 " + resource + " 读不出来：" + error.getMessage());
        }
    }

    /**
     * 信封版本必须是本构建读得懂的那一个。
     *
     * <p>**为什么不在 {@link #entries} 里顺带判**：这一档回答的是「这份数据是哪一代写的」，不是「字段对不对」。
     * 两者的处置不同——前者要么换 dist、要么升构建；后者只改一份档案。混成一句话，运维会去改档案，
     * 而真正错位的是那两个二进制。
     */
    private static void checkFormatVersion(JsonNode index, String where) {
        JsonNode declared = index.get("formatVersion");
        if (declared == null || !declared.isInt()) {
            throw new IllegalStateException(where + ": 缺少整数键「formatVersion」——档案信封必须有版本，"
                    + "没有版本就只能靠「哪个键不认识」猜数据是哪一代写的");
        }
        if (declared.asInt() != SUPPORTED_FORMAT_VERSION) {
            throw new IllegalStateException(where + ": 档案信封 formatVersion=" + declared.asInt()
                    + "，本构建只读得懂 " + SUPPORTED_FORMAT_VERSION
                    + "：这是**数据与二进制不是同一次产出的**（跨代 dist），换一份配套的 dist 或升级构建，"
                    + "改档案里的数字不解决任何问题");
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
