package dev.unimute.failure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 上游对照记录的集合，按<b>制品内容哈希</b>索引。
 *
 * <p>索引键是 sha256 而不是文件名：文件名不是身份。同一个名字可以是两个不同的制品
 * （不同下载、不同分支构建），拿文件名对齐会把「上游跑的是另一件东西」当成同一件东西的对照。
 *
 * <p>同一制品有多条记录时取<b>最新那一条</b>（按 {@link UpstreamOracle#when()} 降序）。
 * 这是唯一确定的取法：记录集合本身的顺序不可信（文件是追加写的），而「最新一次上游运行」
 * 是唯一一个有语义的候选。
 *
 * <p>新记录不会覆盖旧记录：{@code RUNS} 与 {@code FAILS} 并存时，判决看最新那条，
 * 但两条都留在集合里，报告能说清「上次上游跑通、这次上游失败」这种形态。
 */
public final class UpstreamLedger {

    /** 记录文件的 schema 标识，写在 JSON 顶层；不认识的一律读不动而不是猜。 */
    public static final String SCHEMA = "unimute-upstream-oracle/1";

    private static final Comparator<UpstreamOracle> NEWEST_FIRST = Comparator.comparing(
                    UpstreamOracle::when, Comparator.reverseOrder())
            .thenComparing(UpstreamOracle::artifactFileName)
            .thenComparing(UpstreamOracle::evidence);

    private final Map<String, List<UpstreamOracle>> bySha256;

    private UpstreamLedger(Map<String, List<UpstreamOracle>> bySha256) {
        this.bySha256 = bySha256;
    }

    /** 没有任何上游对照：判决一律按「指不出来」处理，也就是记加载器缺陷。 */
    public static UpstreamLedger empty() {
        return new UpstreamLedger(Map.of());
    }

    /** 从一组记录建索引；空集合等于 {@link #empty()}。 */
    public static UpstreamLedger of(List<UpstreamOracle> records) {
        Map<String, List<UpstreamOracle>> index = new TreeMap<>();
        for (UpstreamOracle record : records) {
            index.computeIfAbsent(record.artifactSha256(), key -> new ArrayList<>()).add(record);
        }
        for (List<UpstreamOracle> each : index.values()) {
            each.sort(NEWEST_FIRST);
        }
        return new UpstreamLedger(index);
    }

    /**
     * 读一份对照记录文件。
     *
     * <p>读不动的形态一律抛出：缺 {@code schema}、schema 不认识、{@code records} 不是数组。
     * 「读不出来」与「上游没跑过」是两件事——前者说明我们的环境配置坏了，静默当成空集合
     * 会让一次本该有对照的判决悄悄降级成加载器缺陷，而日志里什么都没有。
     */
    public static UpstreamLedger load(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        JsonNode root = new ObjectMapper().readTree(text);
        JsonNode schema = root.get("schema");
        if (schema == null || !SCHEMA.equals(schema.asText())) {
            throw new IOException("上游对照文件的 schema 不是 " + SCHEMA + ": " + file);
        }
        JsonNode records = root.get("records");
        if (records == null || !records.isArray()) {
            throw new IOException("上游对照文件缺少 records 数组: " + file);
        }
        List<UpstreamOracle> parsed = new ArrayList<>();
        for (JsonNode node : records) {
            parsed.add(parse(node));
        }
        return of(parsed);
    }

    private static UpstreamOracle parse(JsonNode node) throws IOException {
        String outcome = node.path("outcome").asText("");
        UpstreamOracle.Outcome parsedOutcome;
        try {
            parsedOutcome = UpstreamOracle.Outcome.valueOf(outcome);
        } catch (IllegalArgumentException bad) {
            throw new IOException("上游对照记录的 outcome 不认识: '" + outcome + "'（只接受 RUNS / FAILS）");
        }
        return new UpstreamOracle(
                node.path("artifactFileName").asText(""),
                node.path("artifactSha256").asText(""),
                node.path("loaderName").asText(""),
                node.path("loaderVersion").asText(""),
                node.path("minecraftVersion").asText(""),
                node.path("jdkVersion").asText(""),
                node.path("oracleVersion").asText(""),
                parsedOutcome,
                node.path("evidence").asText(""),
                node.path("when").asText(""));
    }

    /**
     * 取该制品最新的一条上游对照。
     *
     * <p>调用方要自己再判 {@link UpstreamOracle#provenanceComplete()}：缺 provenance 的记录
     * 仍然从这里取得出来，由 {@link UpstreamGate} 在理由里写清缺哪几项——
     * 直接过滤掉它的话，报告只会说「没有对照」，读的人无法区分「没跑过」与「跑过但记录不全」。
     */
    public Optional<UpstreamOracle> forArtifact(String artifactSha256) {
        return Optional.ofNullable(artifactSha256)
                .map(sha -> sha.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(sha -> !sha.isEmpty())
                .map(bySha256::get)
                .map(records -> records.get(0));
    }

    /** 记录条数（不是制品数）。 */
    public int size() {
        int total = 0;
        for (List<UpstreamOracle> each : bySha256.values()) {
            total += each.size();
        }
        return total;
    }

    /** 有对照记录的制品数。 */
    public int artifacts() {
        return bySha256.size();
    }
}
