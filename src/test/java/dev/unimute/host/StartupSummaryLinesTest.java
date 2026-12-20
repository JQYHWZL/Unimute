package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.ShimDemand;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 启动摘要里两条「算得出、必须印出来」的行。它们放在一个文件里，是因为判据同形：
 * **缺省形态也要印**——否则「本次没有」与「没人打印」在日志里是同一个形态。
 *
 * <ol>
 *   <li>{@code mixin.skipped.plugin=0 names=[]}（plugin 门控跳过的汇总，逐条留痕不能代替汇总）；</li>
 *   <li>{@code shim.demand …}（垫片面需求的实数，见下）。</li>
 * </ol>
 *
 * <p><b>第二条的口径在 2026-12-19 之后变了一次，两档都要在</b>（{@code 8f153a3d0} 把垫片源收进了
 * 注入索引，启动路径因此有了真实的垫片面）：
 *
 * <ul>
 *   <li>本次收过垫片源 → 摘要印 {@code shim.demand classes=<D> … cov=<r>}，这个 {@code cov} 是
 *       <b>真的读数</b>（分母是本次点名的垫片类数），可以而且应该印；</li>
 *   <li>本次没收到垫片源 → 只许印 {@code shim.demand.pending classes=<D> reason=index.has-no-shim-source}，
 *       <b>不许印 {@code cov}</b>：那时它恒为 0，而 0 会被读成「垫片面一条都没覆盖」——
 *       那是把「我们没问」写成「没有」。这一档由
 *       {@link #thePendingShimDemandLineCarriesItsReasonAndNoCoverage()} 直接对报告侧钉住，
 *       不再靠「本机跑一次启动时恰好没有垫片源」来验。</li>
 * </ul>
 *
 * <p>为什么另起文件而不加进 {@code LoaderMainTest}：那份是冻结文件（{@code contracts/frozen-files.json}
 * 登记），层线程不许改；新增文件只触发重算链记账，不动既有断言。
 */
class StartupSummaryLinesTest {

    private static final String HOST_ENTRY = "net/minecraft/client/MinecraftClient.class";

    @Test
    void startupSummaryAlwaysPrintsTheConditionalSkipSummaryLine(@TempDir Path directory) throws IOException {
        Captured captured = runOnce(directory);

        assertEquals(LoaderMain.EXIT_PLANNED, captured.exitCode(), captured.err());
        assertTrue(
                captured.out().contains("mixin.skipped.plugin=0 names=[]"),
                "本次没有 plugin 门控跳过时也必须印出这一行（并带 reason），否则「没有跳过」与「没打印」"
                        + "在日志里是同一个形态: " + captured.out());
    }

    /**
     * 没收到垫片源那一档：只有 {@code pending} 一行，带原因，且**一个字都不许出现 {@code cov}**。
     *
     * <p>直接对报告侧下断言，而不是等本机某次启动恰好取不到码源：`8f153a3d0` 把垫片源接进启动路径之后，
     * 那条缺席分支在正常装配下走不到，于是「不许印 cov」这条判据会一直绿着而从未被执行过。
     * 启动路径那一侧由 {@link #startupSummaryPrintsTheShimDemandWithItsCoverageOnceTheSourceIsCollected()} 钉住。
     */
    @Test
    void startupSummaryPrintsShimDemandAsPendingInsteadOfAZeroCoverage() {
        ShimDemand demand = ShimDemandReport.collect(
                Set.of("net.minecraftforge.client.ForgeHooksClient", "net.minecraftforge.common.ForgeHooks"));
        List<String> lines = ShimDemandReport.coverageLines(java.util.Optional.empty(), demand);

        assertEquals(List.of("shim.demand.pending classes=" + demand.demandedClasses()
                        + " reason=" + ShimDemandReport.PENDING_REASON),
                lines,
                "没有垫片源时只许有 pending 这一行：多一行读数就是把「我们没问」写成「没有」");
        for (String line : lines) {
            assertFalse(line.contains("cov="), "没有垫片源时不许印覆盖率（它恒为 0）: " + line);
        }
        assertTrue(demand.demandedClasses() > 0, "夹具前提：点名了两个垫片类，pending 行才有内容");
    }

    /**
     * 启动路径那一档：垫片源收到之后，摘要必须印出需求数**和**真实覆盖率。
     *
     * <p>此前这条用例断言的是「只许印 pending、不许印 cov」——那时带 SHIM 源的索引还没搬进启动路径，
     * 算出来的 {@code cov} 恒为 0。`8f153a3d0` 之后这一格有了分母（本次点名的垫片类数），
     * 于是同一个位置的正确行为反过来：{@code cov} 必须印，pending 反而不许出现。
     */
    @Test
    void startupSummaryPrintsTheShimDemandWithItsCoverageOnceTheSourceIsCollected(@TempDir Path directory)
            throws IOException {
        Captured captured = runOnce(directory);

        assertEquals(LoaderMain.EXIT_PLANNED, captured.exitCode(), captured.err());
        assertTrue(
                captured.out().contains("shim.face.classes=") && captured.out().contains("state=present"),
                "收过垫片源时摘要必须自证垫片面在场，否则 cov 没有分母可言: " + captured.out());
        assertTrue(
                captured.out().contains("shim.demand classes="),
                "垫片面需求必须有一行自述（哪怕是 0 个被点名，那也是一个真值）: " + captured.out());
        assertTrue(
                captured.out().contains("cov="),
                "垫片源在场时 cov 是真实读数（分母 = 本次点名的垫片类数），必须印出来: " + captured.out());
        assertFalse(
                captured.out().contains("shim.demand.pending"),
                "收了垫片源却仍印 pending，读的人会以为这一次没问过垫片面: " + captured.out());
    }

    private static Captured runOnce(Path directory) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mod = ModJarBuilder.minimalFabricMod(directory.resolve("mods"));
        return capture(host.toString(), mod.toString());
    }

    private static Captured capture(String... args) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            int exitCode = LoaderMain.run(args, outStream, errStream);
            return new Captured(exitCode, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    private static Path hostJar(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(HOST_ENTRY, ModJarBuilder.classBytes("net.minecraft.client.MinecraftClient"));
        return ModJarBuilder.write(directory, "host.jar", entries);
    }

    private record Captured(int exitCode, String out, String err) {}
}
