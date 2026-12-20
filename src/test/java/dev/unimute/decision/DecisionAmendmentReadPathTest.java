package dev.unimute.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.schema.JsonSchemaLite;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 决策记录也能被**结构化勘误**，而且勘误只活在读侧：原文件一个字节都不动。
 *
 * <p>来由：`records/**` 只增不改，冻结清单比的是「文件内容与登记哈希是否一致」，于是记录本体一旦错了一个锚点，
 * 两条路都堵着——改写本体 → 冻结门红；不改 → 记录校验器红。可走的路只剩一条：{@code AMENDMENT} 记录把
 * 「哪一处错、正确的是什么」写成结构化数据，读侧（{@link DecisionRecordValidator} 与
 * {@link EffectiveRecords}）把替代值叠上去。
 *
 * <p>本类钉住四件事，缺一条这条通路就会变成「自由文本豁免」：
 *
 * <ol>
 *   <li><b>叠加生效</b>：同一条坏记录，没有勘误时红、加上勘误后绿（唯一变量是勘误，不是判据放宽）；</li>
 *   <li><b>本体不动</b>：校验前后文件字节完全相同——勘误不是「先改文件再解释」；</li>
 *   <li><b>三条硬锁还在</b>：{@code targetFileSha256} 必须是清单登记值、{@code originalValueSha256} 必须是原值、
 *       替代引用本身必须能解析（写成不存在的路径照样红）；</li>
 *   <li><b>判定字段碰不到</b>：{@code /outcome} 之类的指针仍然拒绝。</li>
 * </ol>
 */
class DecisionAmendmentReadPathTest {

    private static final String RECORD_ID = "DEC-9001";

    @Test
    void theSameBrokenAnchorFailsWithoutTheAmendmentAndPassesWithIt(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        Path record = root.resolve("records/round9/decision-9001.json");
        List<String> without = DecisionRecordValidator.validateIn(root, record).problems();
        assertTrue(without.stream().anyMatch(problem -> problem.contains("找不到")),
                "没有勘误时这条记录必须红在「锚点解析不到」，否则这条用例证明不了勘误的作用：" + without);

        writeAmendment(root, "AMD-9001", "/supersedes/0",
                "src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java#theSameBrokenAnchorFailsWithoutTheAmendmentAndPassesWithIt",
                "把用空格分隔的路径补成 `#` 形式");

        List<String> with = DecisionRecordValidator.validateIn(root, record).problems();
        assertEquals(List.of(), with, "加上勘误之后同一条记录必须绿，唯一变量是勘误：" + with);
    }

    @Test
    void validationNeverRewritesTheOriginalBytes(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        Path record = root.resolve("records/round9/decision-9001.json");
        byte[] before = Files.readAllBytes(record);
        writeAmendment(root, "AMD-9001", "/supersedes/0",
                "src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java#validationNeverRewritesTheOriginalBytes",
                "补锚点");
        DecisionRecordValidator.validateIn(root, record);
        EffectiveRecords.of(root);
        assertEquals(new String(before, StandardCharsets.UTF_8),
                new String(Files.readAllBytes(record), StandardCharsets.UTF_8),
                "勘误不是「先改文件再解释」：校验与叠加读取都不许动原文件");
    }

    @Test
    void theEffectiveViewShowsBothTheOriginalValueAndTheAmendment(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        Path record = root.resolve("records/round9/decision-9001.json");
        writeAmendment(root, "AMD-9001", "/supersedes/0",
                "src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java#theEffectiveViewShowsBothTheOriginalValueAndTheAmendment",
                "补锚点");

        EffectiveRecords.Entry entry = EffectiveRecords.of(root).find(RECORD_ID).orElseThrow();
        String effective = entry.effectiveField("/supersedes/0");
        assertTrue(effective.contains("空格分隔"), "有效值必须仍带着原文那一处：" + effective);
        assertTrue(effective.contains("勘误："), "有效值还要能看见勘误陈述，读的人才知道被改过：" + effective);
    }

    @Test
    void aReplacementThatItselfDoesNotResolveIsStillRed(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        Path record = root.resolve("records/round9/decision-9001.json");
        writeAmendment(root, "AMD-9001", "/supersedes/0",
                "src/test/java/dev/unimute/decision/NoSuchFileAtAll.java#不存在的方法",
                "替代引用指向一个不存在的文件");

        List<String> problems = DecisionRecordValidator.validateIn(root, record).problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("找不到")),
                "勘误不豁免解析：替代引用解析不到时要照样红：" + problems);
    }

    @Test
    void aReplacementMustEqualTheFrozenOriginalValue(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        ObjectNode amendment = amendment(root, "AMD-9001", "/supersedes/0",
                "src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java#x", "补锚点");
        amendment.put("originalValueSha256", "0".repeat(64));
        write(root, "records/round9/decision-9001-amendment.json", amendment);

        List<String> problems = DecisionRecordValidator.validateIn(
                root, root.resolve("records/round9/decision-9001-amendment.json")).problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("originalValueSha256")),
                "原值哈希必须对得上，否则勘误针对的不是原文：" + problems);
    }

    @Test
    void aDecisionFieldCannotBeAmended(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        ObjectNode amendment = decisionAmendment(root, "AMD-9001", "/items/0/verdict",
                "src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java#x", "想把结论改掉");
        write(root, "records/round9/decision-9001-amendment.json", amendment);

        List<String> problems = DecisionRecordValidator.validateIn(
                root, root.resolve("records/round9/decision-9001-amendment.json")).problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("判定字段")),
                "勘误碰不到判定字段（outcome / items[].verdict / violations）：" + problems);
        assertFalse(problems.isEmpty());
    }

    @Test
    void amendingAnAnchorWithoutAReplacementIsRefused(@TempDir Path directory) throws IOException {
        Path root = scaffold(directory);
        ObjectNode amendment = amendment(root, "AMD-9001", "/supersedes/0", "", "只说改了，没给替代引用");
        amendment.remove("replacementRef");
        write(root, "records/round9/decision-9001-amendment.json", amendment);

        List<String> problems = DecisionRecordValidator.validateIn(
                root, root.resolve("records/round9/decision-9001-amendment.json")).problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("replacementRef")),
                "更正被取代口径必须给出可解析的替代引用：" + problems);
    }

    /** 一条最小仓库：清单（登记哈希）、条款表、以及一条 supersedes 用空格分隔的坏决策记录。 */
    private static Path scaffold(Path directory) throws IOException {
        Path root = directory.resolve("repo");
        Files.createDirectories(root.resolve("records/round9"));
        Files.createDirectories(root.resolve("src/test/java/dev/unimute/decision"));
        Files.createDirectories(root.resolve("contracts"));
        Files.writeString(root.resolve("src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java"),
                "package dev.unimute.decision;\nclass DecisionAmendmentReadPathTest {}\n", StandardCharsets.UTF_8);
        Files.copy(Path.of("contracts/clauses.json"), root.resolve("contracts/clauses.json"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        // 校验器按仓库根读 schema：夹具要把 schema 一起带上，否则测的是「schema 缺失」而不是勘误通路。
        copyTree(Path.of("schema"), root.resolve("schema"));

        ObjectNode record = new ObjectMapper().createObjectNode();
        record.put("recordType", "DECISION");
        record.put("recordId", RECORD_ID);
        record.put("round", 9);
        record.putObject("producer").put("role", "MAIN_AI").put("ref", "fixture");
        record.put("decision", "夹具：一条 supersedes 用空格分隔路径的决策记录，用来验证勘误通路");
        record.put("rationale", "夹具：只为验证「原记录不动 + 勘误叠加」这条通路，不构成任何口径决策，也不进任何账");
        // 空格分隔：校验器按 `#` 切路径，切不开就整串当路径 → 找不到文件
        record.putArray("supersedes")
                .add("src/test/java/dev/unimute/decision/DecisionAmendmentReadPathTest.java 空格分隔的那一处");
        record.putArray("affectedContracts").add("CLS-001");
        record.putArray("evidence").add("contracts/clauses.json:1（夹具证据：锚点本身合法，验的是别的栏）");
        Path file = root.resolve("records/round9/decision-9001.json");
        write(root, "records/round9/decision-9001.json", record);

        String sha = sha256(Files.readAllBytes(file));
        ObjectNode frozen = new ObjectMapper().createObjectNode();
        frozen.putArray("files").addObject().put("path", "records/round9/decision-9001.json").put("sha256", sha);
        write(root, "contracts/frozen-files.json", frozen);
        return root;
    }

    private static void writeAmendment(
            Path root, String recordId, String pointer, String replacement, String statement) throws IOException {
        write(root, "records/round9/decision-9001-amendment.json",
                amendment(root, recordId, pointer, replacement, statement));
    }

    /** 一条按「已冻结原文」写成的勘误：两个哈希都从脚手架里那条记录现算，不在夹具里手写。 */
    private static ObjectNode amendment(
            Path root, String recordId, String pointer, String replacement, String statement) throws IOException {
        Path recordFile = root.resolve("records/round9/decision-9001.json");
        JsonNode record = JsonSchemaLite.readJson(recordFile);
        ObjectNode amendment = new ObjectMapper().createObjectNode();
        amendment.put("recordType", "AMENDMENT");
        amendment.put("recordId", recordId);
        amendment.put("round", 9);
        amendment.putObject("producer").put("role", "MAIN_AI").put("ref", "fixture");
        amendment.put("targetRecord", RECORD_ID);
        amendment.put("targetPath", pointer);
        amendment.put("targetFileSha256", sha256(Files.readAllBytes(recordFile)));
        amendment.put("originalValueSha256", digest(AmendmentChecks.resolve(record, pointer)
                .orElseThrow(() -> new AssertionError("夹具里没有这个指针: " + pointer))));
        if (replacement != null && !replacement.isBlank()) {
            amendment.put("replacementRef", replacement);
        }
        amendment.put("statement", statement);
        amendment.put("reason", "夹具：把要点名的那一处补成可解析形式");
        amendment.put("decisionFieldsTouched", false);
        return amendment;
    }

    /** 给判定字段用的勘误：指针不要求在原文里解析——拒绝发生在解析之前。 */
    private static ObjectNode decisionAmendment(
            Path root, String recordId, String pointer, String replacement, String statement) throws IOException {
        ObjectNode amendment = new ObjectMapper().createObjectNode();
        amendment.put("recordType", "AMENDMENT");
        amendment.put("recordId", recordId);
        amendment.put("round", 9);
        amendment.putObject("producer").put("role", "MAIN_AI").put("ref", "fixture");
        amendment.put("targetRecord", RECORD_ID);
        amendment.put("targetPath", pointer);
        amendment.put("targetFileSha256", sha256(Files.readAllBytes(root.resolve("records/round9/decision-9001.json"))));
        amendment.put("originalValueSha256", "0".repeat(64));
        if (replacement != null && !replacement.isBlank()) {
            amendment.put("replacementRef", replacement);
        }
        amendment.put("statement", statement);
        amendment.put("reason", "夹具：想把判定字段改掉");
        amendment.put("decisionFieldsTouched", false);
        return amendment;
    }

    private static String digest(JsonNode value) throws IOException {
        return sha256(value.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void copyTree(Path from, Path to) throws IOException {
        try (java.util.stream.Stream<Path> walk = Files.walk(from)) {
            for (Path source : walk.toList()) {
                Path target = to.resolve(from.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void write(Path root, String relative, JsonNode node) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, node.toPrettyString() + "\n", StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException("JDK 必须提供 SHA-256", error);
        }
    }
}
