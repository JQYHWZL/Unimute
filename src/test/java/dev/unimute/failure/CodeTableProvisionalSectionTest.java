package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * {@code provisional} 表态：码按设计今天不可达，但必须写明**为什么**与**什么条件下会变可达**。
 *
 * <p>为什么要有这条而不是直接塞白名单：白名单让条目从闸门里消失，下一个人只会看到「零违规」；
 * 这里条目<b>照旧出现在输出里</b>（单列一节、带两个字段原文），所以「今天不可达」是一个**可被重新审视的声明**，
 * 不是一次永久豁免。两个字段任一为空就变成违规——这条用例钉的就是那个方向。
 */
class CodeTableProvisionalSectionTest {

    @Test
    void declareSchemaUnsupportedIsProvisionalWithBothFieldsFilled() {
        CodeTableReconciliation.Provisional entry = CodeTableReconciliation.PROVISIONAL.stream()
                .filter(candidate -> candidate.code().equals(Refusals.DECLARE_SCHEMA_UNSUPPORTED))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "DECLARE_SCHEMA_UNSUPPORTED 必须在 provisional 里表态：它的对象是自家包格式，"
                                + "在任何真实制品上不可达，按缺口记会污染缺口栏"));

        assertTrue(entry.reason().contains("META-INF/unimute"), "reason 必须点明对象是我们自己的包格式：" + entry.reason());
        assertFalse(entry.reachableWhen().isBlank(), "reachableWhen 必须写清什么时候它会变可达");
        assertEquals(
                List.of(),
                CodeTableReconciliation.provisionalProblems(CodeTableReconciliation.PROVISIONAL, Refusals.declaredCodes()),
                "本仓的 provisional 条目自检必须无问题");
    }

    /**
     * 证伪方向：把两个字段留空、或标一个码表里没有的码，都必须变成**违规**。
     *
     * <p>否则这套「标签」就退化成白名单：标上就消失，谁也说不清它为什么不可达。
     */
    @Test
    void blankFieldsOrAnUnregisteredCodeAreViolations() {
        List<String> blankReason = CodeTableReconciliation.provisionalProblems(
                List.of(new CodeTableReconciliation.Provisional(Refusals.DECLARE_SCHEMA_UNSUPPORTED, " ", "什么时候都行")),
                Refusals.declaredCodes());
        assertTrue(blankReason.stream().anyMatch(problem -> problem.contains("没写 reason")),
                "reason 为空必须报违规：" + blankReason);

        List<String> blankReachable = CodeTableReconciliation.provisionalProblems(
                List.of(new CodeTableReconciliation.Provisional(Refusals.DECLARE_SCHEMA_UNSUPPORTED, "自家包格式", "")),
                Refusals.declaredCodes());
        assertTrue(blankReachable.stream().anyMatch(problem -> problem.contains("没写 reachableWhen")),
                "reachableWhen 为空必须报违规：" + blankReachable);

        List<String> unknown = CodeTableReconciliation.provisionalProblems(
                List.of(new CodeTableReconciliation.Provisional("PROVISIONAL_CODE_THAT_DOES_NOT_EXIST", "理由", "条件")),
                Refusals.declaredCodes());
        assertTrue(unknown.stream().anyMatch(problem -> problem.contains("不在拒绝码表里")),
                "provisional 的码必须先是登记过的码，否则「已知不可达」记的是一个不存在的码：" + unknown);
    }

    /**
     * 夹具树方向：一棵只复制了别的码的小树，不该因为「provisional 的码不在它里面」而红。
     *
     * <p>这条是 CI 上实测踩出来的：`CodeTableReconciliationTest#detectsAllThreeKindsOfDriftOnAFixtureTree`
     * 的小树里没有 `DECLARE_SCHEMA_UNSUPPORTED`，第一版把全局 `PROVISIONAL` 照单全收，于是那棵树平白多出一条违规。
     */
    @Test
    void aTreeWithoutTheProvisionalCodeSeesNoProvisionalEntryAndNoViolation() {
        Set<String> fixtureCodes = Set.of("SOME_FIXTURE_CODE");

        assertEquals(
                List.of(),
                CodeTableReconciliation.applicableProvisional(fixtureCodes),
                "夹具树里没有这个码时不许把它列进来，否则那棵树会平白多一条违规");
        assertEquals(
                List.of(),
                CodeTableReconciliation.provisionalProblems(
                        CodeTableReconciliation.applicableProvisional(fixtureCodes), fixtureCodes),
                "没有适用条目的树不该有 provisional 违规");
    }

    /** 跑一遍真对账：provisional 条目必须出现在报告里，且**不**落在三类里（它是单列的一节）。 */    @Test
    void theRunningReportListsItSeparatelyFromTheThreeFindings() throws IOException {
        CodeTableReconciliation.Report report =
                CodeTableReconciliation.run(Path.of(System.getProperty("unimute.repoRoot", ".")));

        assertTrue(
                report.provisional.stream().anyMatch(entry -> entry.code().equals(Refusals.DECLARE_SCHEMA_UNSUPPORTED)),
                "报告里必须能看到 provisional 这一节：它不能被并进三类里、也不能消失");
        Set<String> threeClassCodes = new java.util.TreeSet<>();
        report.noProductionPoint.forEach(finding -> threeClassCodes.add(finding.code()));
        report.testOnly.forEach(finding -> threeClassCodes.add(finding.code()));
        report.bareLiterals.forEach(finding -> threeClassCodes.add(finding.code()));
        report.unregisteredProduction.forEach(finding -> threeClassCodes.add(finding.code()));
        assertFalse(
                threeClassCodes.contains(Refusals.DECLARE_SCHEMA_UNSUPPORTED),
                "provisional 的码不许同时出现在三类里：那样一节与另一节会互相矛盾");
    }
}
