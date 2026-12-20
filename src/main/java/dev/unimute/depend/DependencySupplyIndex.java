package dev.unimute.depend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * 离线供应清单：某个 modid 的「在哪拿、拿哪一版、拿到的字节该是什么」。
 *
 * <p>它回答的<b>只是</b>一个静态问题，<b>不做任何网络访问</b>。这一点是设计约束而不是实现现状：
 * 缺依赖报告与预取计划都必须在断网的机器上算得出来，否则「先说清缺什么」就被「能不能连上」绑架了。
 * 真正取字节的那一步（{@code supply/Prefetch}，尚未实现）读同一份清单，见 {@code docs/dependency-supply.md}。
 *
 * <p>为什么清单必须带 {@code sha256}：这份清单同时是预取与核验的唯一来源。允许一条「没有哈希」的条目，
 * 就等于允许一条「只能报告、不能安全下载」的条目，而读者从清单里看不出这条差别——下载路径会在拿到
 * 未核验的字节之后才发现自己不知道该比什么。所以缺哈希的条目在校验阶段就拒绝，而不是在下载阶段。
 *
 * <p>为什么 {@code page} 是可选的、且只取清单里写下的值：Modrinth 的
 * {@code /mod/<project>/version/<version>} 与 CurseForge 的落地页形状不同，也都会改版。我们不推导 URL——
 * 推导出来的地址一旦错了，玩家点进去看到的是别的模组，而我们不会收到任何反馈。
 *
 * <p>空清单是合法状态：发行件不预置任何条目时，报告仍要逐条给出 modid / 范围 / 谁在依赖它 / 目标目录，
 * 「来源」一栏写「本地供应清单未收录」并给出字段名——这比编一个项目号有用，也比「缺依赖」一句有用。
 */
public final class DependencySupplyIndex {

    /** 清单格式版本。读到的不是这一版就拒绝：静默按旧版读会把新增字段当成不存在。 */
    public static final int FORMAT_VERSION = 1;

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private final Map<String, List<Entry>> byModId;

    private DependencySupplyIndex(Map<String, List<Entry>> byModId) {
        this.byModId = byModId;
    }

    /** 没有任何条目的清单：报告仍然完整，只是「来源」一栏如实写未收录。 */
    public static DependencySupplyIndex empty() {
        return new DependencySupplyIndex(Map.of());
    }

    /** 由已校验的条目建索引；同一 modid 的多条按版本从新到旧排。 */
    public static DependencySupplyIndex of(Collection<Entry> entries) {
        Objects.requireNonNull(entries, "entries");
        Map<String, List<Entry>> grouped = new TreeMap<>();
        for (Entry entry : entries) {
            grouped.computeIfAbsent(entry.modId(), ignored -> new ArrayList<>()).add(entry);
        }
        Map<String, List<Entry>> sorted = new LinkedHashMap<>();
        grouped.forEach((modId, list) -> {
            List<Entry> copy = new ArrayList<>(list);
            copy.sort((left, right) -> compareVersions(right.version(), left.version()));
            sorted.put(modId, List.copyOf(copy));
        });
        return new DependencySupplyIndex(java.util.Collections.unmodifiableMap(sorted));
    }

    /** 读清单文件。文件不存在不是错误（多数发行件不带清单），读不出来是。 */
    public static DependencySupplyIndex load(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        if (!Files.isRegularFile(file)) {
            return empty();
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8), file.toString());
    }

    /** 解析清单正文；{@code origin} 只用于错误信息，让读者知道是哪一份文件写坏了。 */
    public static DependencySupplyIndex parse(String json, String origin) {
        Objects.requireNonNull(json, "json");
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(json);
        } catch (IOException broken) {
            throw new IllegalArgumentException("供应清单 " + origin + " 不是合法 JSON：" + broken.getMessage(), broken);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("供应清单 " + origin + " 顶层必须是对象");
        }
        JsonNode version = root.get("indexVersion");
        if (version == null || !version.isInt() || version.asInt() != FORMAT_VERSION) {
            throw new IllegalArgumentException("供应清单 " + origin + " 的 indexVersion 必须是 " + FORMAT_VERSION
                    + "（读到 " + version + "）：按未知版本读会把新字段静默当成不存在");
        }
        JsonNode entries = root.get("entries");
        if (entries == null || !entries.isArray()) {
            throw new IllegalArgumentException("供应清单 " + origin + " 必须有 entries 数组");
        }
        List<Entry> parsed = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            parsed.add(entryOf(entries.get(index), origin + "#/entries/" + index));
        }
        return of(parsed);
    }

    private static Entry entryOf(JsonNode node, String where) {
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException(where + " 必须是对象");
        }
        String sourceText = textOf(node, "source", where);
        Source source;
        try {
            source = Source.valueOf(sourceText.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(where + " 的 source \"" + sourceText
                    + "\" 不在册（只认 " + List.of(Source.values()) + "）：猜站点会把玩家引到错的来源", unknown);
        }
        Optional<String> page = node.hasNonNull("page") ? Optional.of(node.get("page").asText()) : Optional.empty();
        page.ifPresent(url -> {
            if (!url.startsWith("https://")) {
                throw new IllegalArgumentException(where + " 的 page 必须是 https 地址（读到 \"" + url + "\"）");
            }
        });
        return new Entry(
                textOf(node, "modId", where),
                source,
                textOf(node, "projectId", where),
                textOf(node, "versionId", where),
                textOf(node, "version", where),
                textOf(node, "sha256", where),
                longOf(node, "sizeBytes", where),
                textOf(node, "fileName", where),
                page);
    }

    private static String textOf(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException(where + " 缺必填字段 " + field
                    + "：缺一项就装不成，而报告会假装它全");
        }
        return value.asText();
    }

    private static long longOf(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || !value.canConvertToLong()) {
            throw new IllegalArgumentException(where + " 缺必填字段 " + field + "（字节数）");
        }
        return value.asLong();
    }

    /** 某个 modid 的全部条目，从新到旧；没有就是空表（空不等于错误）。 */
    public List<Entry> find(String modId) {
        return byModId.getOrDefault(modId, List.of());
    }

    /** 条目总数，报表与用例据此断言清单真的被读到了。 */
    public int size() {
        return byModId.values().stream().mapToInt(List::size).sum();
    }

    /** 涉及到的 modid（确定性排序）。 */
    public List<String> modIds() {
        return List.copyOf(byModId.keySet());
    }

    /** 一个制品的来源站点。只认这两家：公开元数据里有项目 id 与版本 id，其余来源无法固定内容。 */
    public enum Source {
        MODRINTH,
        CURSEFORGE;

        /** 报告里写的取值。 */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * 清单里的一条：某个 modid 的某个具体版本，来自哪里、多大、字节的 sha256。
     *
     * @param modId      依赖声明里那个 id（不是文件名、不是显示名）
     * @param source     来源站点
     * @param projectId  站点上的项目 id（Modrinth 的 project、CurseForge 的 mod id）
     * @param versionId  站点上的版本 id（Modrinth 的 version、CurseForge 的 file id）
     * @param version    制品自己声明的版本串，用来与依赖范围比较
     * @param sha256     文件字节的 sha256（64 位小写十六进制）
     * @param sizeBytes  文件字节数，下载前告诉玩家「多大」
     * @param fileName   落地后的文件名（放进 mods 目录时用的名字）
     * @param page       人可点的落地页；清单没写就没有——我们不推导 URL 形状
     */
    public record Entry(
            String modId,
            Source source,
            String projectId,
            String versionId,
            String version,
            String sha256,
            long sizeBytes,
            String fileName,
            Optional<String> page) {

        public Entry {
            requireText(modId, "entry.modId");
            Objects.requireNonNull(source, "entry.source");
            requireText(projectId, "entry.projectId");
            requireText(versionId, "entry.versionId");
            requireText(version, "entry.version");
            requireText(sha256, "entry.sha256");
            requireText(fileName, "entry.fileName");
            if (!SHA256.matcher(sha256).matches()) {
                throw new IllegalArgumentException("entry.sha256 必须是 64 位小写十六进制（读到 \"" + sha256
                        + "\"）：没有哈希的条目可以报告、不能下载，两种条目混在一张表里读者分不出来");
            }
            if (sizeBytes <= 0) {
                throw new IllegalArgumentException("entry.sizeBytes 必须为正数（读到 " + sizeBytes + "）");
            }
            Objects.requireNonNull(page, "entry.page");
        }

        /** 不带落地页的构造：清单里没写 {@code page} 就是这一形态。 */
        public Entry(
                String modId,
                Source source,
                String projectId,
                String versionId,
                String version,
                String sha256,
                long sizeBytes,
                String fileName) {
            this(modId, source, projectId, versionId, version, sha256, sizeBytes, fileName, Optional.empty());
        }

        /** 报告里那一行的「来源」段：站点 + 项目 id + 版本 id，一个都不省。 */
        public String describe() {
            return source.label() + " project=" + projectId + " version=" + versionId;
        }

        private static void requireText(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("供应清单条目缺字段: " + field);
            }
        }
    }

    /**
     * 版本比较：只用于「清单里哪一版更新」的排序，判「落不落在声明范围里」仍归 {@link VersionRange}。
     *
     * <p>刻意不做完整语义：排序错了只影响候选先后，不影响是否可装——真正的裁决在范围求值那一处，
     * 两份判据都在就会分叉（AGENTS.md 的「同一判据两份实现」）。
     */
    private static int compareVersions(String left, String right) {
        List<Integer> leftSegments = numericSegments(left);
        List<Integer> rightSegments = numericSegments(right);
        for (int index = 0; index < Math.max(leftSegments.size(), rightSegments.size()); index++) {
            int a = index < leftSegments.size() ? leftSegments.get(index) : 0;
            int b = index < rightSegments.size() ? rightSegments.get(index) : 0;
            if (a != b) {
                return Integer.compare(a, b);
            }
        }
        return left.compareTo(right);
    }

    private static List<Integer> numericSegments(String version) {
        List<Integer> segments = new ArrayList<>();
        for (String part : version.split("[.+-]")) {
            int end = 0;
            while (end < part.length() && Character.isDigit(part.charAt(end))) {
                end++;
            }
            if (end == 0) {
                break;
            }
            segments.add(segmentOf(part.substring(0, end)));
        }
        return segments;
    }

    /**
     * 一个数字段的值：超过九位的一律折成 {@code int} 上限。
     *
     * <p>只用于排序，不用于判「落不落在范围里」——后者归 {@link VersionRange}。折成上限而不是抛
     * {@code NumberFormatException}，是因为排序里没有「这段太长了所以坏了」这件事：十几位的日期式
     * 版本号在真实模组里存在，把它当坏值会让候选顺序乱掉，而顺序只影响先建议哪一版。
     */
    private static int segmentOf(String digits) {
        String trimmed = digits.replaceFirst("^0+(?=.)", "");
        return trimmed.length() > 9 ? Integer.MAX_VALUE : Integer.parseInt(trimmed);
    }
}
