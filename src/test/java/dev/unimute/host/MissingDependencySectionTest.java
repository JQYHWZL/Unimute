package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.depend.DependencyGraph;
import dev.unimute.depend.DependencySources;
import dev.unimute.depend.DependencySupplyIndex;
import dev.unimute.depend.MissingDependencyPlan;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 缺依赖的照装清单必须进 {@code unimute-report.json}，且一栏不缺。
 *
 * <p>钉两件事：①文件里那一段真的存在、逐条给出「谁在依赖它 / 建议版本 / 来源 / 校验和 / 目标目录」，
 * 与 stdout 那一段同源（同一份 {@link MissingDependencyPlan.Need}，不是各自拼一遍）；
 * ②空清单时这一栏**照样写**（空数组）——「我们算过、确实没有缺件」与「这一节没跑」在文件里必须能分开，
 * 否则读者会把缺席读成结论。
 */
class MissingDependencySectionTest {

    private static final UmIr.Origin ORIGIN = new UmIr.Origin("FABRIC", "fabric.mod.json", "/depends/cloth-config");

    @Test
    void reportFileCarriesEveryInstallableField(@TempDir Path directory) throws IOException {
        UmIr.Mod mod = needy(required("cloth-config", ">=11.0.0"), required("nowhere", ""));
        List<LoadRefusal> refusals = refusalsOf(mod);
        List<MissingDependencyPlan.Need> needs =
                MissingDependencyPlan.of(refusals, List.of(mod), DependencySupplyIndex.empty(), "mods/");

        Path written = writeOf(directory, needs);
        JsonNode rows = new ObjectMapper().readTree(Files.readString(written, StandardCharsets.UTF_8))
                .get("missingDependencies");

        assertNotNull(rows, "这一栏必须存在：缺席等于「这一节没跑」");
        assertEquals(2, rows.size(), "两件缺失各占一行: " + rows);
        for (JsonNode row : rows) {
            for (String field : List.of(
                    "modId", "requiredBy", "suggestedVersion", "versionBasis", "sourceNote",
                    "targetDirectory", "installLine")) {
                assertTrue(row.hasNonNull(field), "缺字段 " + field + "：" + row);
            }
            assertTrue(row.has("source"), "来源没收录时写 null，不许把这一格整栏省掉：" + row);
            JsonNode requirer = row.get("requiredBy").get(0);
            assertEquals("needy.jar", requirer.get("artifact").asText());
            assertEquals(UmIr.DependencyKind.REQUIRED.name(), requirer.get("kind").asText());
            assertTrue(requirer.get("pointer").asText().startsWith("fabric.mod.json#"), requirer.get("pointer").asText());
            assertTrue(row.get("installLine").asText().contains("放进 mods/"), row.get("installLine").asText());
        }
        assertEquals("cloth-config", rows.get(0).get("modId").asText(), "条目按 modId 排序");
    }

    @Test
    void emptyListStillWritesTheSection(@TempDir Path directory) throws IOException {
        Path written = writeOf(directory, List.of());
        JsonNode rows = new ObjectMapper().readTree(Files.readString(written, StandardCharsets.UTF_8))
                .get("missingDependencies");

        assertNotNull(rows, "没有缺件时也要写这一栏：空数组是「我们算过」，缺席是「没算」");
        assertEquals(0, rows.size());
    }

    /** 摘要那一行的判据独立于文件：空清单时它必须说得出口「本次无缺失」，而不是什么都不说。 */
    @Test
    void emptyPlanHasNothingToRenderButIsNotSilent() {
        List<String> ledger = new ArrayList<>();
        HostLauncher.reportMissingDependencies(List.of(), ledger::add);

        assertEquals(1, ledger.size(), "空清单只留一行台账，不印空标题: " + ledger);
        assertTrue(ledger.get(0).contains("missing-dependencies none"), ledger.get(0));
        assertTrue(MissingDependencyLedger.snapshot().isEmpty());
    }

    /** 有缺件时台账里逐行出现六栏，且快照被装填（后续每一次写报告读的是同一份）。 */
    @Test
    void nonEmptyPlanPrintsEveryNeedAndFillsTheSnapshot() {
        UmIr.Mod mod = needy(required("cloth-config", ">=11.0.0"));
        List<MissingDependencyPlan.Need> needs =
                MissingDependencyPlan.of(refusalsOf(mod), List.of(mod), DependencySupplyIndex.empty(), "mods/");
        List<String> ledger = new ArrayList<>();
        HostLauncher.reportMissingDependencies(needs, ledger::add);

        String printed = String.join("\n", ledger);
        assertTrue(printed.contains("缺少 1 件必需依赖"), printed);
        assertTrue(printed.contains("谁在依赖它:"), printed);
        assertTrue(printed.contains("目标目录: mods/"), printed);
        assertFalse(printed.contains("missing-dependencies none"), printed);
        assertEquals(1, MissingDependencyLedger.snapshot().size());
    }

    private static Path writeOf(Path directory, List<MissingDependencyPlan.Need> needs) {
        return LoadReportWriter.write(
                        new dev.unimute.failure.LoadReport(List.of()),
                        Set.of(),
                        directory,
                        line -> {},
                        LoadReportWriter.Phase.EXITED,
                        null,
                        ClientDeclarationsReport.empty(),
                        needs)
                .orElseThrow(() -> new AssertionError("报告没写出来"));
    }

    private static List<LoadRefusal> refusalsOf(UmIr.Mod mod) {
        List<UmIr.Mod> loaded = List.of(mod);
        DependencyGraph.Verdict.Refused refused = (DependencyGraph.Verdict.Refused) DependencyGraph.resolve(
                        loaded,
                        new DependencySources(DependencySources.loadedOnly(loaded).candidates(), Map.of(), true))
                .verdict();
        return refused.refusals();
    }

    private static UmIr.Mod needy(UmIr.Dependency... dependencies) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact("needy.jar", "0".repeat(56) + String.format("%08x", "needy".hashCode()), 128L),
                new UmIr.Identity("needy", "1.0.0", null),
                List.of(),
                List.of(),
                List.of(dependencies),
                List.of());
    }

    private static UmIr.Dependency required(String modId, String range) {
        return new UmIr.Dependency(
                modId, UmIr.DependencyKind.REQUIRED, range.isEmpty() ? null : range, ORIGIN);
    }
}
