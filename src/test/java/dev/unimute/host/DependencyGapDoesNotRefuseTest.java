package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 依赖层的**能力缺口**不是拒绝：默认继续加载、逐条记进「本次放弃了什么」，{@code --strict} 才中止。
 *
 * <p><b>为什么这条用例存在</b>：{@code DEPENDENCY_RANGE_UNPARSEABLE} 是缺口码（我们的版本范围求值器
 * 还差一类语义），可它在 {@code LoaderPipeline} 里和真拒绝走同一条路——整件制品被摘掉。而那段处理在
 * 「缺口不许中止」的兜底循环**之前**，兜底根本轮不到它。玩家看到的是「模组装了但没生效」，日志里只有
 * 一行我们的缺口，归因却写着我们没做到——两件事都对，只有结果错：一件正常制品被我们拒了。
 *
 * <p>判据两半：制品仍然进运行期（{@code Planned} 且 modIds 含它），并且缺口逐条出现在
 * {@code unmappedDebts()} 里（不是静默放过）。少了后半条，「不拒绝」就变成「不记账」。
 */
class DependencyGapDoesNotRefuseTest {

    private static final String MOD_ID = "gappymod";

    @Test
    void anUnparseableDependencyRangeKeepsTheModAndRecordsTheDebt(@TempDir Path directory) throws IOException {
        Path mods = directory.resolve("mods");
        Path mod = modWithQualifierDependency(mods);
        Path provider = providerWithQualifierVersion(mods);

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = pipeline.load(List.of(mod, provider),
                dev.unimute.preflight.host.JarInjectionTargetRegistry
                        .fromHostJar(repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar")));

        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                LoaderPipeline.Verdict.Planned.class, verdict,
                () -> "版本范围语义是我们的缺口，不是模组的错：制品必须继续加载，不许整件拒绝: " + verdict);
        assertTrue(planned.modIds().contains(MOD_ID),
                () -> "被拒的若是它，这条用例的前提就反了: " + planned.modIds());

        List<String> debts = pipeline.unmappedDebts();
        assertTrue(debts.stream().anyMatch(line -> line.contains("DEPENDENCY_RANGE_UNPARSEABLE")),
                () -> "缺口必须逐条进「本次放弃了什么」，否则「不拒绝」就成了「不记账」: " + debts);
    }

    /** 版本号带认不出的限定符：既不能判满足、也不能判不满足，只能报缺口。 */
    private static Path modWithQualifierDependency(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", """
                {
                  "schemaVersion": 1,
                  "id": "%s",
                  "version": "1.0.0",
                  "name": "Gappy Mod",
                  "depends": { "qualifiermod": ">=1.0.0" }
                }
                """.formatted(MOD_ID).getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, MOD_ID + "-1.0.0.jar", entries);
    }

    /**
     * 提供方：id 就是上面那条依赖指向的模组，版本串带我们认不出的限定符（{@code 1.0.0-vegas}）。
     *
     * <p>为什么要有第二件：依赖**缺失**（集合里没有谁提供它）是模组缺陷、本来就该拒；
     * 这条用例要验的是「提供方在，但它的版本语义我们判不了」——那是我们的缺口。
     */
    private static Path providerWithQualifierVersion(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", """
                {
                  "schemaVersion": 1,
                  "id": "qualifiermod",
                  "version": "1.0.0-vegas",
                  "name": "Qualifier Mod"
                }
                """.getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, "qualifiermod-1.0.0-vegas.jar", entries);
    }

    private static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }
}
