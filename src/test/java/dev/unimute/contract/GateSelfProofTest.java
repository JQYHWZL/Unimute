package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.decision.AmendmentChecks;
import dev.unimute.decision.DecisionRecordValidator;
import dev.unimute.host.LoadTrace;
import dev.unimute.host.TraceDiffer;
import dev.unimute.schema.JsonSchemaLite;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 第九轮：门禁对**自己**的自证。每条用例都在临时仓库里跑真实的 {@link ContractFreezer#freeze}，
 * 不经过任何替身；伪造链条目、删文件、用勘误豁免解析这三种攻击各自被拒。
 */
class GateSelfProofTest {

    @Test
    void forgedChainEntryIsRejectedBecauseItsCommitIsNotInHistory(@TempDir Path repository) throws Exception {
        TempRepo repo = TempRepo.create(repository);
        repo.commit("baseline");
        repo.freeze(4, 0, 0);

        ObjectNode chain = (ObjectNode) JsonSchemaLite.readJson(repo.root.resolve(ContractFreezer.CHAIN_PATH));
        ObjectNode forged = chain.withArray("entries").addObject();
        forged.put("seq", 2);
        forged.put("version", "9.9.9");
        forged.put("manifestSha256", "0".repeat(64));
        forged.put("anchorSha256", "0".repeat(64));
        forged.put("previousEntrySha256", "0".repeat(64));
        forged.put("commit", "0000000000000000000000000000000000000000");
        forged.put("parentCommit", "");
        forged.putArray("changed").add("records/round2/monitoring-2001.json");
        forged.put("reason", "伪造链条目");
        repo.write(ContractFreezer.CHAIN_PATH, chain.toString());

        List<String> problems = ContractFreezer.chainGitProblems(repo.root);
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("祖先链")),
                "锚点不在 HEAD 历史里必须直接失败: " + problems);
    }

    @Test
    void chainEntryMayNotSmuggleUndeclaredChanges(@TempDir Path repository) throws Exception {
        TempRepo repo = TempRepo.create(repository);
        repo.commit("baseline");
        repo.freeze(4, 0, 0);
        repo.commit("freeze");
        repo.write("records/round2/notes.txt", "改了一个没有被任何链条目声明的文件\n");
        repo.commit("undeclared");

        List<String> problems = ContractFreezer.chainGitProblems(repo.root);
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("没有被任何链条目声明")),
                "锚点之后出现的未声明改动必须被拒: " + problems);
    }

    /**
     * 删除一个**逐字节冻结**的测试面文件必须有删除声明。
     *
     * <p>旧断言：删除 {@code src/test/java/dev/unimute/SampleTest.java}（整目录冻结时代它是清单项）。
     * 新断言：删除 {@code src/test/resources/sample-evidence.json}——测试面里仍逐字节冻结的那一侧
     * （证据夹具），删除它同样必须配删除记录。**强度没降**：仍然是「没有删除声明就拒绝重算」，
     * 变的只是被删的那个文件从「整个 src/test」收窄到「测试面的冻结侧」；棘轮侧由下一条用例负责。
     */
    @Test
    void deletingAProtectedFileNeedsARemovalRecord(@TempDir Path repository) throws Exception {
        TempRepo repo = TempRepo.create(repository);
        repo.commit("baseline");
        repo.freeze(5, 0, 0);
        String registered = hashOfManifestEntry(repo.root, "src/test/resources/sample-evidence.json");
        repo.commit("freeze");

        Files.delete(repo.root.resolve("src/test/resources/sample-evidence.json"));
        IllegalArgumentException refused = assertThrows(
                IllegalArgumentException.class, () -> repo.freeze(0, 0, 1));
        assertTrue(refused.getMessage().contains("删除声明"), refused.getMessage());

        repo.write("records/round9/removal-9001.json", """
                {
                  "recordType": "REMOVAL",
                  "recordId": "REM-9001",
                  "removed": [
                    {"path": "src/test/resources/sample-evidence.json", "sha256": "%s", "reason": "样本仓库里的删除声明"}
                  ]
                }
                """.formatted(registered));
        ContractFreezer.Outcome outcome = repo.freeze(1, 0, 1);
        assertEquals(List.of("src/test/resources/sample-evidence.json"), outcome.removed());
    }

    /**
     * 测试面棘轮侧的两个分支，一次验完：<b>冻结侧进清单、棘轮侧不进清单</b>；而棘轮侧的前提是
     * 「它的包确实登记在册」——把登记抹掉，重算必须当场拒绝，不许静默把它当成不存在。
     *
     * <p>后一半是这一条的存在理由：收窄之后，一个包里既没冻、也没登记的用例文件在门禁眼里等于不存在，
     * 而它偏偏能改判据。所以「不进清单」必须与「登记在册」同时成立，"跳过"才是合法的。
     */
    @Test
    void onlyTheByteFrozenSideOfTheTestSurfaceEntersTheManifest(@TempDir Path repository) throws Exception {
        TempRepo repo = TempRepo.create(repository);
        repo.commit("baseline");
        repo.freeze(5, 0, 0);

        JsonNode manifest = JsonSchemaLite.readJson(repo.root.resolve(ContractFreezer.MANIFEST_PATH));
        List<String> covered = new java.util.ArrayList<>();
        manifest.path("files").forEach(entry -> covered.add(entry.path("path").asText()));
        assertTrue(covered.contains("src/test/resources/sample-evidence.json"),
                "测试面的冻结侧必须在清单里: " + covered);
        assertTrue(!covered.contains("src/test/java/dev/unimute/SampleTest.java"),
                "棘轮侧不进清单（它由 contracts/test-ratchet.json 守卫）: " + covered);

        repo.write(TestFreezeSurface.RATCHET_PATH, """
                {
                  "version": 1,
                  "generation": {"files": 1, "packages": 1, "testMethods": 1},
                  "packages": {"com/example/other": {"files": 1, "tests": ["otherCase"]}}
                }
                """);
        repo.commit("ratchet 里没有 dev/unimute 了");
        IllegalArgumentException refused = assertThrows(
                IllegalArgumentException.class, () -> ContractFreezer.freeze(repo.root,
                        "CLS-012 样本：棘轮里去掉 dev/unimute 的登记，新增 0 项、变更 1 项、移除 0 项——涉及 contracts/test-ratchet.json"));
        assertTrue(refused.getMessage().contains("第四种状态"), refused.getMessage());
        assertTrue(refused.getMessage().contains("SampleTest.java"), refused.getMessage());
    }

    @Test
    void amendmentCannotExemptEvidenceParsing(@TempDir Path repository) throws Exception {
        TempRepo repo = TempRepo.create(repository);
        repo.write("records/round2/rejection-2002.json", """
                {
                  "recordType": "REJECTION",
                  "recordId": "REJ-2002",
                  "round": 2,
                  "phase": "样本",
                  "producer": {"role": "MAIN_AI", "ref": "test"},
                  "artifact": {"kind": "RECORD", "ref": "records/round2/monitoring-2001.json",
                               "paths": ["records/round2/monitoring-2001.json"]},
                  "clauses": ["CLS-012"],
                  "defectSummary": "样本：证据指向一个不存在的符号 dev.unimute.Ghost#nothing",
                  "evidence": [{"kind": "TEST_FAILURE", "ref": "dev.unimute.Ghost#nothing", "observation": "样本证据：该类已删除，原引用无法复核"}],
                  "corrections": [{"action": "FIX_CODE", "commandId": "gradle.test",
                                   "target": "src/test/java/dev/unimute/SampleTest.java", "expectation": "样本修正指令必须足够长以通过校验"}],
                  "disposition": "REJECTED"
                }
                """);
        repo.commit("sample rejection");
        repo.freeze(5, 0, 0);
        repo.commit("freeze");

        String registeredSha = hashOfManifestEntry(repo.root, "records/round2/rejection-2002.json");
        String valueSha = AmendmentChecks.valueDigest(
                new ObjectMapper().getNodeFactory().textNode("dev.unimute.Ghost#nothing"));

        repo.write("records/round6/amendment-9001.json", amendment(registeredSha, valueSha, ""));
        List<String> withoutReplacement = AmendmentChecks.check(
                repo.root.resolve("records/round6/amendment-9001.json"), repo.root);
        assertTrue(withoutReplacement.stream().anyMatch(problem -> problem.contains("replacementRef")),
                "证据勘误必须给出替代引用: " + withoutReplacement);

        repo.write("records/round6/amendment-9001.json",
                amendment(registeredSha, valueSha, "src/test/java/dev/unimute/Ghost.java"));
        List<String> problems = DecisionRecordValidator.validateIn(
                        repo.root, repo.root.resolve("records/round2/rejection-2002.json"))
                .problems();
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("替代引用也无法解析")),
                "替代引用解析不过就必须失败，勘误不能豁免解析: " + problems);

        repo.write("records/round6/amendment-9001.json",
                amendment(registeredSha, valueSha, "src/test/java/dev/unimute/SampleTest.java"));
        List<String> fixed = DecisionRecordValidator.validateIn(
                        repo.root, repo.root.resolve("records/round2/rejection-2002.json"))
                .problems();
        assertTrue(fixed.stream().noneMatch(problem -> problem.contains("evidence 第 1 项")),
                "替代引用可解析时原证据不再算失败: " + fixed);
    }

    @Test
    void gateImplementationItselfIsFrozen() throws IOException {
        Path repository = ClauseRegistry.resolveRepositoryRoot();
        JsonNode manifest = JsonSchemaLite.readJson(repository.resolve(ContractFreezer.MANIFEST_PATH));
        List<String> covered = new java.util.ArrayList<>();
        manifest.path("files").forEach(entry -> covered.add(entry.path("path").asText()));

        for (String required : List.of(
                "build.gradle",
                "src/main/java/dev/unimute/contract/ContractFreezer.java",
                "src/main/java/dev/unimute/contract/ContractFreezerMain.java",
                "src/test/java/dev/unimute/contract/ContractIntegrityTest.java",
                "src/main/java/dev/unimute/decision/AmendmentChecks.java",
                "src/main/java/dev/unimute/decision/EffectiveRecords.java")) {
            assertTrue(covered.contains(required), "门禁实现必须在冻结清单里: " + required);
        }
        assertTrue(Files.isRegularFile(repository.resolve(ContractFreezer.CHAIN_PATH)),
                "重算链文件必须存在（它无法登记自己的哈希，完整性由串联与 git 锚定负责）");
        assertEquals(List.of(), ContractFreezer.chainProblems(repository));
    }

    @Test
    void traceVersionDifferenceIsReportedFirst() {
        LoadTrace left = new LoadTrace("1", List.of(), List.of("DISCOVER"), List.of(), List.of(), List.of(), List.of());
        LoadTrace right = new LoadTrace("2", List.of(), List.of("DISCOVER"), List.of(), List.of(), List.of(), List.of());

        TraceDiffer.Divergence divergence = TraceDiffer.firstDivergence(left, right).orElseThrow();

        assertEquals("traceVersion", divergence.section());
        assertEquals("1", divergence.expected());
        assertEquals("2", divergence.actual());
    }

    private static String amendment(String fileSha, String valueSha, String replacementRef) {
        ObjectNode node = new ObjectMapper().createObjectNode();
        node.put("recordType", "AMENDMENT");
        node.put("recordId", "AMD-9001");
        node.put("round", 9);
        node.putObject("producer").put("role", "MAIN_AI").put("ref", "test");
        node.put("targetRecord", "REJ-2002");
        node.put("targetPath", "/evidence/0/ref");
        node.put("targetFileSha256", fileSha);
        node.put("originalValueSha256", valueSha);
        node.put("statement", "证据引用的类已不存在，改为可解析的用例");
        node.put("reason", "临时探针不入库，引用无法复核");
        node.put("decisionFieldsTouched", false);
        if (!replacementRef.isEmpty()) {
            node.put("replacementRef", replacementRef);
        }
        return node.toString();
    }

    private static String hashOfManifestEntry(Path repository, String path) throws IOException {
        JsonNode manifest = JsonSchemaLite.readJson(repository.resolve(ContractFreezer.MANIFEST_PATH));
        for (JsonNode entry : manifest.path("files")) {
            if (path.equals(entry.path("path").asText())) {
                return entry.path("sha256").asText();
            }
        }
        throw new IllegalStateException("清单里没有登记: " + path);
    }

    /** 最小但真实的仓库骨架 + git 历史：重算链必须能锚定。 */
    private static final class TempRepo {

        private final Path root;

        private TempRepo(Path root) {
            this.root = root;
        }

        static TempRepo create(Path root) throws IOException {
            TempRepo repo = new TempRepo(root);
            Files.createDirectories(root);
            git(root, "init", "-q");
            repo.write("contracts/clauses.json", """
                    {
                      "registryVersion": "1",
                      "clauses": [
                        {
                          "id": "CLS-012",
                          "title": "记录必须可追溯",
                          "statement": "记录里的每个结论都要能被复核。",
                          "enforcedBy": [{"kind": "TEST", "ref": "dev.unimute.SampleTest#sampleCase"}]
                        }
                      ]
                    }
                    """);
            repo.write("contracts/verification-commands.json", "{\"commands\": []}\n");
            repo.write("src/test/java/dev/unimute/SampleTest.java", """
                    package dev.unimute;

                    class SampleTest {
                        void sampleCase() {}
                    }
                    """);
            // 测试面划分（第十轮）：src/test 只有判据本体与证据夹具逐字节冻，其余靠包级棘轮守。
            // 样本仓库也必须登记，否则 SampleTest 会落进「第四种状态」而被 hashTree 拒绝——那正是判据要的，
            // 但会让这一批自证用例变成在验夹具的事。
            repo.write(TestFreezeSurface.RATCHET_PATH, """
                    {
                      "version": 1,
                      "generation": {"files": 1, "packages": 1, "testMethods": 1},
                      "packages": {"dev/unimute": {"files": 1, "tests": ["sampleCase"]}}
                    }
                    """);
            repo.write("src/test/resources/sample-evidence.json", "{\"sample\": \"evidence\"}\n");
            repo.write("contracts/verification-commands.json",
                    Files.readString(ClauseRegistry.resolveRepositoryRoot()
                            .resolve("contracts/verification-commands.json")));
            for (String schema : List.of("amendment", "rejection", "monitoring", "regeneration")) {
                repo.write("schema/decision/" + schema + ".schema.json",
                        Files.readString(ClauseRegistry.resolveRepositoryRoot()
                                .resolve("schema/decision/" + schema + ".schema.json")));
            }
            repo.write("records/round2/monitoring-2001.json", """
                    {
                      "recordType": "MONITORING",
                      "recordId": "MON-2001",
                      "round": 2,
                      "outcome": "FAIL",
                      "violations": [{"artifactRef": "src/test/java/dev/unimute/SampleTest.java",
                                      "clause": "CLS-012", "detail": "样本违规"}]
                    }
                    """);
            return repo;
        }

        void write(String relative, String content) throws IOException {
            Path target = root.resolve(relative);
            Files.createDirectories(target.getParent());
            Files.writeString(target, content, StandardCharsets.UTF_8);
        }

        void commit(String message) {
            git(root, "add", "-A");
            git(root, "commit", "-m", message);
        }

        /** 夹具里的 git 调用：失败要说清是哪条命令、在哪个临时仓库，而不是抛一个没有上下文的异常。 */
        private static void git(Path root, String... arguments) {
            try {
                ContractFreezer.gitOutput(root, arguments);
            } catch (IllegalStateException failed) {
                throw new IllegalStateException("临时仓库夹具的 git 命令失败：git "
                        + String.join(" ", arguments) + "（" + root + "）", failed);
            }
        }

        /**
         * 真实重算。数量先按调用方的估计，门禁报出实际值后按实际值重来一次——
         * 样本仓库里「清单自己引用的链文件也会变」这类细节不该由用例手算。
         */
        ContractFreezer.Outcome freeze(int added, int changed, int removed) throws IOException {
            int[] counts = {added, changed, removed};
            IllegalArgumentException last = null;
            for (int attempt = 0; attempt < 4; attempt++) {
                try {
                    return ContractFreezer.freeze(root, reason(counts[0], counts[1], counts[2]));
                } catch (IllegalArgumentException refused) {
                    last = refused;
                    // 措辞要与门禁现在的输出一致：它报的是「实测 N」并附实测构成。
                    // 这条正则此前写的是「实际 N」，门禁改成「实测 N（逐个列名）」之后它就再也不匹配了，
                    // 于是 4 条用例全部以「原始异常」而不是「按实测重试」失败——看起来像门禁坏了，其实是取样没跟上。
                    java.util.regex.Matcher matcher = java.util.regex.Pattern
                            .compile("理由里的(新增|变更|移除)数量与本次 diff 不符：理由写 [0-9]+，实测 ([0-9]+)")
                            .matcher(refused.getMessage());
                    if (!matcher.find()) {
                        throw refused;
                    }
                    switch (matcher.group(1)) {
                        case "新增" -> counts[0] = Integer.parseInt(matcher.group(2));
                        case "变更" -> counts[1] = Integer.parseInt(matcher.group(2));
                        default -> counts[2] = Integer.parseInt(matcher.group(2));
                    }
                }
            }
            throw last == null ? new IllegalStateException("重算未产生结果") : last;
        }

        private static String reason(int added, int changed, int removed) {
            return "CLS-012 归档：新增 %d 项、变更 %d 项、移除 %d 项——样本仓库里的重算，涉及 records/round2/monitoring-2001.json、src/test/resources/sample-evidence.json、src/test/java/dev/unimute/SampleTest.java 与 contracts/frozen-chain.json"
                    .formatted(added, changed, removed);
        }
    }
}
