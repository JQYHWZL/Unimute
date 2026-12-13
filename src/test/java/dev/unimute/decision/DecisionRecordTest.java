package dev.unimute.decision;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.contract.ClauseRegistry;
import dev.unimute.schema.JsonSchemaLite;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code recordType=DECISION} 这一类记录的判据：**它必须能在仓库里解析**。
 *
 * <p>为什么这一类要单独立类型：口径类变更（归因门槛、桶位归属）此前只能散落在 handoff 与链条目理由里，
 * 翻账时对不上「旧口径是什么」。可是记录一旦入链就是永久的，所以「旧口径」与「证据」都必须挂真路径/真条款——
 * 否则它与一句注释没有区别。两条反例分别钉住这两处。
 */
class DecisionRecordTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();
    private static final Path REAL = REPOSITORY_ROOT.resolve("records/round19/decision-1901.json");

    @Test
    void theRealDecisionRecordValidates() throws IOException {
        DecisionRecordValidator.Result result = DecisionRecordValidator.validate(REAL);

        assertTrue(result.isValid(), result::toString);
    }

    @Test
    void supersedingSomethingThatDoesNotExistIsRejected(@TempDir Path directory) throws IOException {
        Path mutated = mutated(directory, node -> node.putArray("supersedes").add(
                "src/test/java/dev/unimute/decision/NoSuchOldRule.java#gone"));

        DecisionRecordValidator.Result result = DecisionRecordValidator.validate(mutated);

        assertFalse(result.isValid(), "被推翻的旧口径必须能在仓库里找到，否则「推翻了什么」无从核对");
        assertTrue(
                result.problems().stream().anyMatch(problem -> problem.contains("supersedes 指向的旧口径在仓库里找不到")),
                result::toString);
    }

    @Test
    void evidenceWithoutAConcreteAnchorIsRejected(@TempDir Path directory) throws IOException {
        Path mutated = mutated(directory, node -> node.putArray("evidence").add("本机实测过，没问题"));

        DecisionRecordValidator.Result result = DecisionRecordValidator.validate(mutated);

        assertFalse(result.isValid(), "证据不许只写「实测过」，必须挂文件:行 / 路径 / 已登记码");
        assertTrue(
                result.problems().stream().anyMatch(problem -> problem.contains("evidence 必须挂具体锚点")),
                result::toString);
    }

    @Test
    void schemaRejectsAMissingRationale(@TempDir Path directory) throws IOException {
        Path mutated = mutated(directory, node -> node.remove("rationale"));

        java.util.List<String> problems = JsonSchemaLite.validate(
                REPOSITORY_ROOT.resolve("schema/decision/decision.schema.json"),
                JsonSchemaLite.readJson(mutated));

        assertFalse(problems.isEmpty(), "缺 rationale 必须被 schema 拒绝，否则这一栏可以永远不写");
    }

    /** 以真实记录为底本复制到临时目录再改一处：schema 与语义检查在副本上跑。 */
    private static Path mutated(Path directory, java.util.function.Consumer<ObjectNode> edit) throws IOException {
        ObjectNode node = (ObjectNode) JsonSchemaLite.readJson(REAL);
        edit.accept(node);
        Path copy = directory.resolve("decision-1901.json");
        Files.writeString(copy, node.toPrettyString(), StandardCharsets.UTF_8);
        return copy;
    }
}
