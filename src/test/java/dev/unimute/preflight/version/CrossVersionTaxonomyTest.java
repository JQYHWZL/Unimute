package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 跨版本差异的**决策表**是判据的输入，所以它自己也要有判据：`libs/version-tables/crossversion/taxonomy.json`。
 *
 * <p>这张表回答的是「换个版本会遇到哪几种变化、按用途分类之后我们各自怎么处理」。它替掉的是一句口头设计：
 * 此前跨版本处理没有「变化模式」这个概念，只有 1.20.1 上积累的经验——那种经验一旦被当成默认值，
 * 26.x 上每一处差异都会被读成「和 1.20.1 不一样就是模组的问题」。
 *
 * <p>因此这条用例守五件事，每一件都对应一种真实的退化：
 *
 * <ol>
 *   <li><b>指纹</b>：决策表的 sha256 必须与清单登记的一致——改了表不重算清单，读的人就拿着两份说法；</li>
 *   <li><b>默认结局必须是拒绝</b>：没登记过的一对 (用途, 模式) 不许因为「没写就等于允许」而放行；</li>
 *   <li><b>每一个声明的变化模式都要有结局</b>：模式写进表里却没有任何一行说怎么办，说明这件事没人想过；</li>
 *   <li><b>用途判得出来，或者说清为什么判不出来</b>：没有信号的用途必须写 {@code why.no-signal}，
 *       否则「这个用途」在数据上就只是一个装饰性的名字；</li>
 *   <li><b>决策行与版本无关</b>：键只有 purpose / mode / outcome / reason 四个，
 *       任何一行都不许以 Minecraft 版本为键——版本属于映射行的适用区间，不属于「怎么处理」。</li>
 * </ol>
 */
class CrossVersionTaxonomyTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));
    private static final Path DATA = ROOT.resolve("libs/version-tables/crossversion");
    private static final Path MANIFEST = DATA.resolve("manifest.json");
    private static final Path TAXONOMY = DATA.resolve("taxonomy.json");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** 用途与模式的 id 形态：小写字母与连字符。版本号形态（{@code 1.20.1}、{@code 26.1}）因此进不了 id。 */
    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]*$");

    private static final Set<String> POLICY_KEYS = Set.of("purpose", "mode", "outcome", "reason");
    private static final Set<String> SIGNAL_KINDS = Set.of("package-prefix", "simple-name");

    private JsonNode taxonomy() throws IOException {
        return JSON.readTree(read(TAXONOMY));
    }

    private static String read(Path path) throws IOException {
        assertTrue(Files.isRegularFile(path), () -> "取不到: " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(path)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }

    @Test
    void theManifestPinsTheTaxonomyBytes() throws IOException {
        JsonNode manifest = JSON.readTree(read(MANIFEST));
        assertEquals(1, manifest.path("formatVersion").asInt(), "清单格式版本必须是 1");
        JsonNode documents = manifest.path("documents");
        assertTrue(documents.isArray(), "清单必须有 documents 一栏（手写的数据文件）");
        boolean pinned = false;
        for (JsonNode document : documents) {
            if (!document.path("file").asText().equals("taxonomy.json")) {
                continue;
            }
            pinned = true;
            assertEquals(sha256(TAXONOMY), document.path("sha256").asText(),
                    "决策表的字节与清单登记的不一致：改完数据要重跑 "
                            + "python tools/version-table/crossversion-manifest.py，"
                            + "否则读的人拿着两份说法");
            assertFalse(document.path("what").asText().isBlank(), "清单要给每个文件一句「这是什么」");
        }
        assertTrue(pinned, "清单里没有登记 taxonomy.json：读的一方会按 XV_TABLE_REJECTED 拒，"
                + "而症状看起来像「这张表不存在」");
    }

    @Test
    void anUnregisteredPairIsRefusedNotAllowed() throws IOException {
        JsonNode resolution = taxonomy().path("resolution");
        assertFalse(resolution.path("order").asText().isBlank(),
                "resolution.order 必须写清查表顺序（先具体后通配）");
        assertEquals("refuse", resolution.path("default").path("outcome").asText(),
                "没登记过的一对 (用途类别, 变化模式) 必须默认拒绝：默认放行等于「没写就是允许」，"
                        + "而这张表存在的意义正是「没想过的事不许发生」");
        assertFalse(resolution.path("default").path("reason").asText().isBlank(),
                "默认结局要带一句理由，否则读的人不知道该怎么补");
        assertFalse(taxonomy().path("versionScope").isEmpty(),
                "versionScope 必须写清「决策行与版本无关」这条边界，否则下一个人会往行里加版本号");
    }

    @Test
    void everyDeclaredModeHasADecision() throws IOException {
        JsonNode root = taxonomy();
        Set<String> modes = ids(root.path("modes"), "modes");
        Set<String> purposes = ids(root.path("purposes"), "purposes");
        Set<String> outcomes = ids(root.path("outcomes"), "outcomes");

        Set<String> decided = new TreeSet<>();
        List<String> problems = new ArrayList<>();
        Set<String> pairs = new TreeSet<>();
        for (JsonNode row : root.path("policy")) {
            Set<String> keys = new TreeSet<>();
            row.fieldNames().forEachRemaining(keys::add);
            if (!POLICY_KEYS.containsAll(keys)) {
                problems.add("决策行的键超出 " + POLICY_KEYS + "：实际 " + keys
                        + "（版本号一类的东西不许当键，它属于映射行的适用区间）");
            }
            String purpose = row.path("purpose").asText();
            String mode = row.path("mode").asText();
            String outcome = row.path("outcome").asText();
            String reason = row.path("reason").asText();
            if (!modes.contains(mode)) {
                problems.add("决策行引用了不存在的模式: " + mode);
            }
            if (!purpose.equals("*") && !purposes.contains(purpose)) {
                problems.add("决策行引用了不存在的用途: " + purpose);
            }
            if (!outcomes.contains(outcome)) {
                problems.add("决策行用了未声明的结局: " + outcome);
            }
            if (reason.isBlank()) {
                problems.add("决策行 " + purpose + "/" + mode + " 没有理由：理由才是这张表的价值");
            }
            if (!pairs.add(purpose + "/" + mode)) {
                problems.add("同一个 (用途, 模式) 出现两次: " + purpose + "/" + mode
                        + "——两行都算数时，谁准没有来源");
            }
            decided.add(mode);
        }
        for (String mode : modes) {
            if (!decided.contains(mode)) {
                problems.add("模式 " + mode + " 没有任何决策行：写进来了却没人说怎么办，说明这件事没想过");
            }
        }
        assertTrue(problems.isEmpty(), () -> "决策表不成立： " + problems);
    }

    @Test
    void everyPurposeEitherHasSignalsOrSaysWhyItCannot() throws IOException {
        JsonNode root = taxonomy();
        List<String> problems = new ArrayList<>();
        Set<String> unclassified = new TreeSet<>();
        for (JsonNode purpose : root.path("purposes")) {
            String id = purpose.path("id").asText();
            if (!ID.matcher(id).matches()) {
                problems.add("用途 id 只能是 " + ID.pattern() + "：实际 " + id);
            }
            for (String field : List.of("zh", "definition", "provenance")) {
                if (purpose.path(field).asText().isBlank()) {
                    problems.add("用途 " + id + " 缺 " + field + "：数据要能自证它凭什么在这儿");
                }
            }
            JsonNode signals = purpose.path("signals");
            if (!signals.isArray()) {
                problems.add("用途 " + id + " 的 signals 必须是数组（没有就写空数组，不许省）");
                continue;
            }
            if (signals.isEmpty()) {
                if (purpose.path("why.no-signal").asText().isBlank()) {
                    problems.add("用途 " + id + " 没有信号却没写 why.no-signal："
                            + "这样一个装饰性的名字会被读成「这一类判得出来」");
                }
                unclassified.add(id);
            }
            for (JsonNode signal : signals) {
                String kind = signal.path("kind").asText();
                if (!SIGNAL_KINDS.contains(kind)) {
                    problems.add("用途 " + id + " 的信号种类不认识: " + kind);
                }
                if (signal.path("value").asText().isBlank()) {
                    problems.add("用途 " + id + " 有一条信号没有值");
                }
            }
        }
        assertTrue(unclassified.contains("unclassified"),
                "unclassified 这一桶必须存在且没有信号：它是「信号没命中」的显式落点，"
                        + "否则没被分类的符号会被读成「普通符号，随便映射」");
        assertTrue(problems.isEmpty(), () -> "用途定义不成立： " + problems);
    }

    @Test
    void outcomesAreDeclaredWithTheirMeaning() throws IOException {
        JsonNode root = taxonomy();
        assertEquals(Set.of("carry", "evidence", "signed", "refuse"), ids(root.path("outcomes"), "outcomes"),
                "结局的取值集合是固定的四条：新的结局要先说清它和已有四条的差别，而不是再加一个名字");
        for (JsonNode outcome : root.path("outcomes")) {
            assertFalse(outcome.path("means").asText().isBlank(),
                    "结局 " + outcome.path("id").asText() + " 必须写清它做什么");
        }
    }

    @Test
    void modeAndPurposeIdsAreVersionFree() throws IOException {
        JsonNode root = taxonomy();
        List<String> problems = new ArrayList<>();
        for (JsonNode mode : root.path("modes")) {
            String id = mode.path("id").asText();
            if (!ID.matcher(id).matches()) {
                problems.add("模式 id 含非法字符（版本号形态因此进不了 id）: " + id);
            }
            for (String field : List.of("zh", "means", "detect", "provenance")) {
                if (mode.path(field).asText().isBlank()) {
                    problems.add("模式 " + id + " 缺 " + field);
                }
            }
        }
        for (JsonNode purpose : root.path("purposes")) {
            String id = purpose.path("id").asText();
            if (!ID.matcher(id).matches()) {
                problems.add("用途 id 含非法字符（版本号形态因此进不了 id）: " + id);
            }
        }
        assertTrue(problems.isEmpty(), () -> "用途与模式的 id 必须与版本无关（版本只在映射行的适用区间里）： " + problems);
    }

    private static Set<String> ids(JsonNode array, String what) {
        assertTrue(array.isArray() && !array.isEmpty(), what + " 必须是非空数组");
        Set<String> ids = new TreeSet<>();
        for (JsonNode entry : array) {
            String id = entry.path("id").asText();
            assertFalse(id.isBlank(), what + " 里有条目没有 id");
            assertTrue(ids.add(id), what + " 里 id 重复: " + id);
        }
        return ids;
    }
}
