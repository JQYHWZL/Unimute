package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 运行期重名**必须进报表**，而且按 {@code MOD_CONFLICT} 记，不是只打印一行。
 *
 * <p><b>为什么这条用例存在</b>：{@code RegistryBridge} 把运行期重名的记录交出来了，但报表侧没有通道——
 * 于是「同一个 id 两件模组都注册」只在 stdout 上出现一行，落盘报告里读不到。缺口有台账、冲突没有台账，
 * 等于下次读报告的人看到的是一份「什么都没发生」的文件。
 *
 * <p>判据两半，缺一条都不算接上：{@code codeCounts} 里 {@code REGISTRY_DUPLICATE} 计 1（按码聚合读得到），
 * 且那一行的正文点名**两个来源**（读的人要知道是谁和谁）。
 */
class RuntimeConflictReachesTheReportTest {

    @Test
    void aRuntimeDuplicateIsCountedAndNamesBothSources(@TempDir Path directory) throws IOException {
        // 制品内容只用于报表挂行（artifact fileName ↔ mod 对得上），不需要可解析的类字节。
        Path jar = ModJarBuilder.write(directory.resolve("mods"), "modb-1.0.0.jar", Map.of(
                "fabric.mod.json", "{\"schemaVersion\":1,\"id\":\"modb\",\"version\":\"1.0.0\"}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        UmIr.Mod blamed = mod("modb", jar.getFileName().toString());

        HostLauncher.ReportSource source = new HostLauncher.ReportSource(List.of(jar));
        source.facts(List.of(blamed), List.of(), List::of, List.of());
        source.moreConflicts(List.of(new RegistryBridge.Conflict(
                Refusals.REGISTRY_DUPLICATE,
                "minecraft:foo",
                "moda",
                "modb",
                "两件都注册了 minecraft:foo",
                RegistryBridge.Origin.MOD_VS_MOD)));

        LoadReport report = source.get();

        assertEquals(1, report.codeCounts().getOrDefault(Refusals.REGISTRY_DUPLICATE, 0),
                () -> "冲突必须按码进报表，否则按码聚合时它落进「其它」: " + report.codeCounts());
        assertTrue(report.abandonedLines().stream()
                        .anyMatch(line -> line.contains(Refusals.REGISTRY_DUPLICATE)
                                && line.contains("moda") && line.contains("modb")),
                () -> "拒绝行必须点名两个来源与完整 id: " + report.abandonedLines());
        // 制品已经进了运行期（入口点跑完了）：结论仍是「已交付」，不许为了好看被折成 REFUSED。
        assertEquals(1, report.verdictCounts().get(LoadReport.Verdict.PARTIALLY_EFFECTIVE),
                () -> "已交付的制品带着一条冲突失败，结论是 PARTIALLY_EFFECTIVE: " + report.verdictCounts());
        assertEquals(0, report.verdictCounts().get(LoadReport.Verdict.REFUSED),
                () -> "它进过运行期，REFUSED 严格等于没进运行期: " + report.verdictCounts());
    }

    private static UmIr.Mod mod(String id, String artifactFile) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(artifactFile, "0".repeat(64), 1L),
                new UmIr.Identity(id, "1.0.0", id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
