package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * B3：**归不到制品的欠账不许让那一件判「完全生效」**，而且不许从三处出口里整个消失。
 *
 * <h2>这条用例此前必红，红在哪</h2>
 *
 * <p>{@code AbandonedFacts} 只有三个桶，其中 {@code absent}（归不到任何一件）只留一行打印、不进报表。
 * 于是两类事实同时出问题：
 *
 * <ol>
 *   <li>欠账写了模组 id，但 {@code LoaderPipeline} 归件那一步没算出制品文件名（{@code debt.artifact()}
 *       是空串）——旧判据先要求「制品文件名能落到一件进运行期的制品上」，落不到就整条作废。那一件的行
 *       照旧 {@code gaps=0}、照旧判 {@code FULLY_EFFECTIVE}，而它明明背着一整条债；</li>
 *   <li>缺口写的模组标识不在本次进运行期的制品里（{@code HostLauncher} 的「能力数据不落盘」就是
 *       {@code scope=host} 的宿主级记账）——报表按 modId 找行找不到，这条事实在启动摘要、
 *       {@code unimute-report.json}、Mods 屏三处一个字都没有。</li>
 * </ol>
 *
 * <p>后果不是「少一行日志」，而是**主指标的分母被污染**：带债的件与干净的件在通过率里是同一档。
 *
 * <h2>判据</h2>
 *
 * <ul>
 *   <li>能证明涉及哪几件的，就钉到那几件的那一行上，行的结论由明细推出 → 不再是 {@code FULLY_EFFECTIVE}，
 *       明细里必须写明「归不到唯一一件」的原因；</li>
 *   <li>一条件都证明不出来的，进组级行（{@code abandoned-unattributed 归不到哪个制品：…}），
 *       不再无声消失；</li>
 *   <li>**不许「全部降级」**：与这条事实无关的那一件必须仍然是 {@code FULLY_EFFECTIVE}，
 *       否则这条用例会退化成「什么都降级就绿了」。</li>
 * </ul>
 *
 * <p>用例走的是产品那条链：{@code AbandonedFacts}（{@code of} 把管线事实交给这里同一个
 * {@code classify}）→ {@code LoadReportWriter.delivered} → {@code LoadReport}，与
 * {@code HostLauncher.assemble} 装配报告时调用的是同一批函数。
 */
class GapAttributionNeverVanishesTest {

    private static final String WITH_MIXIN = "create";
    private static final String WITHOUT_MIXIN = "sodium";
    private static final String WITH_MIXIN_JAR = "create-1.20.1.jar";
    private static final String WITHOUT_MIXIN_JAR = "sodium-1.20.1.jar";

    /**
     * 欠账只写了模组 id、没写得出制品文件名：那一件必须因此不再是「完全生效」。
     *
     * <p>这就是 {@code LoaderPipeline} 归件失败那一步的真实产物（{@code recordDebt} 的
     * {@code artifact} 是 {@code Optional.empty()}，{@code modId} 是有的）。改前它落进 {@code absent}，
     * 制品行 {@code gaps=0} 且判 {@code FULLY_EFFECTIVE}。
     */
    @Test
    void aDebtWithAModerIdButNoArtifactStillDegradesThatArtifact() {
        LoaderPipeline.Debt debt = new LoaderPipeline.Debt(
                "",
                WITH_MIXIN,
                "MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT",
                "net/minecraft/class_1921#method_1()V",
                "索引不完整时我们证明不了目标不存在，这条注入声明被摘掉",
                "放弃：MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT 模组=create 声明=net/minecraft/class_1921#method_1()V");

        AbandonedFacts.Classification classification = AbandonedFacts.classify(
                List.of(debt), delivered(), Set.of(), List.of());

        assertEquals(1, classification.carried(), "这条欠账真的归到了那一件，不许落进「归不到」那一档");
        assertEquals(List.of(WITH_MIXIN), classification.pinned().stream()
                .map(HostRunner.Gap::modId)
                .toList(), "钉住的必须是它自己那一行");
        assertFalse(
                classification.pinned().get(0).declaration().contains("归不到"),
                "钉行成功时不需要「归不到」的解释: " + classification.pinned().get(0));

        LoadReport report = reportOf(classification);
        LoadReport.Artifact degraded = artifactOf(report, WITH_MIXIN);
        assertEquals(
                LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                degraded.verdict(),
                () -> "背着一整条债的件不许判「完全生效」: " + degraded.details());
        assertTrue(
                degraded.details().stream().anyMatch(detail -> detail.kind() == LoadReport.Kind.GAP
                        && "MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT".equals(detail.code())),
                () -> "债要作为缺口明细挂在同一行上（码原样保留）: " + degraded.details());
        assertEquals(
                LoadReport.Verdict.FULLY_EFFECTIVE,
                artifactOf(report, WITHOUT_MIXIN).verdict(),
                "与这条债无关的那一件必须照旧完全生效——全部降级是敷衍，不是修法");
    }

    /**
     * 同一个制品文件里有两件模组：归不到唯一一件时两行都要降级，并写明为什么归不到唯一。
     *
     * <p>这是 jarjar 制品的真实形态（外层制品里再声明一件模组），也是「先到者胜」最容易混进来的地方。
     */
    @Test
    void oneFileWithTwoModsPinsTheDebtToBothRowsAndSaysWhy() {
        UmIr.Mod outer = mod("outerjm", WITH_MIXIN_JAR);
        UmIr.Mod inner = mod("innerjm", WITH_MIXIN_JAR);
        LoaderPipeline.Debt debt = new LoaderPipeline.Debt(
                WITH_MIXIN_JAR,
                "",
                "UNMAPPED_DECLARATIONS",
                "resource_pack.zip/pack.mcmeta",
                "这份声明我们没承载",
                "放弃：UNMAPPED_DECLARATIONS 声明=resource_pack.zip/pack.mcmeta");

        AbandonedFacts.Classification classification =
                AbandonedFacts.classify(List.of(debt), List.of(outer, inner), Set.of(), List.of());

        assertEquals(2, classification.rowsWritten(), "两件模组各占一行，同一条债两行都要记上");
        assertEquals(1, classification.carried(), "一条债散成两行，事实数仍然是 1");
        for (HostRunner.Gap each : classification.pinned()) {
            assertTrue(
                    each.declaration().contains("归不到唯一一件"),
                    () -> "归不到唯一一件时明细必须自己说出原因: " + each.declaration());
        }

        LoadReport report = reportOf(classification, List.of(outer, inner));
        for (String name : List.of("outerjm", "innerjm")) {
            assertEquals(
                    LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                    artifactOf(report, name).verdict(),
                    () -> "这个文件里的每一件都背同一条债，谁都不许判「完全生效」: " + name);
        }
    }

    /**
     * 一条件都证不出来的事实：不许消失，必须进组级行，并且带上「归不到哪个制品、为什么」。
     *
     * <p>{@code HostLauncher.capabilityPersistenceGap(Set.of())} 就是这一种：能力容器确实注入了
     * （有对象挂着能力可丢），但「哪个模组用了能力」还没有数据，于是它按 {@code scope=host} 记账，
     * 模组标识写的是 {@code host}——报表按 modId 找行一定找不到。改前它在三处出口里一个字都没有。
     */
    @Test
    void aHostScopedFactReachesTheLedgerInsteadOfVanishing() {
        HostRunner.Gap capability = new HostRunner.Gap(
                HostLauncher.CAPABILITY_PERSISTENCE_GAP,
                "host",
                "scope=host 能力数据不落盘：世界保存并重载后，挂在物品/方块实体上的能力全部消失"
                        + "（加载器没有 serializeCaps/deserializeCaps 的调用点，也没有写出点）");

        // 产品装配那一个入口：`HostLauncher.assemble` 就是这么调的（宿主级缺口走同一个 hostGaps 参数）。
        AbandonedFacts facts = AbandonedFacts.of(
                new LoaderPipeline(), delivered(), List.of(capability), Optional.empty(), List.of());

        assertEquals(0, facts.accounting().carried(), "`scope=host` 的缺口没有任何一行能接住它，不许记成已归件");
        assertEquals(1, facts.accounting().absent(), "它必须落在「归不到」那一档，而不是从账上消失");
        assertTrue(
                facts.groupLevel().stream().anyMatch(line -> line.startsWith("归不到哪个制品：")
                        && line.contains(HostLauncher.CAPABILITY_PERSISTENCE_GAP)
                        && line.contains("scope=host")),
                () -> "组级行必须写明「归不到哪个制品」与原因，并带上原来那条事实的原文: " + facts.groupLevel());
        assertTrue(
                facts.reportable().isEmpty(),
                () -> "证明不出受影响件的，不许钉到随便哪一行上（那就是「全部降级」）: " + facts.reportable());
    }

    /**
     * 一件制品里有一件在被摘注入之后仍然进运行期：正文那条「来源不明的能力缺口」必须钉到它身上。
     *
     * <p>这一档的证据不来自欠账记录（注入面的拒绝挂的是 {@code LoaderInternal}，不带模组 id 也不带制品名），
     * 而来自**我们自己的动作**：整批摘掉注入声明时动过哪些制品，{@code LoaderPipeline} 记得住。
     */
    @Test
    void aFactWithoutAnyOwnerPinsToTheArtifactsWhoseMixinsWereStripped() {
        LoaderPipeline.Debt debt = new LoaderPipeline.Debt(
                "",
                "",
                "MIXIN_TARGET_CLASS_UNRESOLVED",
                "net/minecraft/class_1921",
                "这个注入目标我们解析不到",
                "放弃：MIXIN_TARGET_CLASS_UNRESOLVED 声明=net/minecraft/class_1921");

        AbandonedFacts.Classification classification = AbandonedFacts.classify(
                List.of(debt), delivered(), Set.of(), List.of(WITH_MIXIN_JAR));

        assertEquals(1, classification.carried(), "摘过注入的那几件是这次处置的受影响者，事实必须归上去");
        assertEquals(List.of(WITH_MIXIN), classification.pinned().stream()
                .map(HostRunner.Gap::modId)
                .toList(), "只钉到被摘过注入的那一件，没被动过的 sodium 不许跟着降级");
        assertTrue(
                classification.pinned().get(0).declaration().contains("来源不明")
                        && classification.pinned().get(0).declaration().contains(WITH_MIXIN_JAR),
                () -> "明细要写明「归不到」的由来，并把证据（被摘的制品）写出来: "
                        + classification.pinned().get(0).declaration());

        LoadReport report = reportOf(classification);
        assertEquals(
                LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                artifactOf(report, WITH_MIXIN).verdict(),
                "被摘掉注入的那一件不许判「完全生效」");
        assertEquals(
                LoadReport.Verdict.FULLY_EFFECTIVE,
                artifactOf(report, WITHOUT_MIXIN).verdict(),
                "没被摘过注入的那一件照旧完全生效——「只影响真正相关的件」就是这一条");
    }

    /** 把分类结果按产品那条路装成报表（{@code HostLauncher.ReportSource#facts} 与它同一批函数）。 */
    private static LoadReport reportOf(AbandonedFacts.Classification classification) {
        return reportOf(classification, delivered());
    }

    /** 同一装配路，但制品集合由用例给（两件模组共用一个文件的那一档要自己给）。 */
    private static LoadReport reportOf(AbandonedFacts.Classification classification, List<UmIr.Mod> mods) {
        List<java.nio.file.Path> jars = mods.stream()
                .map(mod -> java.nio.file.Path.of(mod.artifact().fileName()))
                .distinct()
                .toList();
        HostLauncher.ReportSource source = new HostLauncher.ReportSource(jars);
        source.facts(
                mods,
                List.of(),
                () -> mods.stream()
                        .map(mod -> new PendingEntrypoints.EntrypointOutcome(
                                mod.mod().id(),
                                "INIT",
                                "com.example." + mod.mod().id() + ".Entry#onInitialize()V",
                                PendingEntrypoints.EntrypointOutcome.State.RAN,
                                null))
                        .toList(),
                classification.pinned());
        return source.get();
    }

    private static LoadReport.Artifact artifactOf(LoadReport report, String name) {
        return report.artifacts().stream()
                .filter(artifact -> artifact.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("报表里没有这一行: " + name + " / " + report.artifacts()));
    }

    /**
     * 两件已交付的制品：一件带 mixin、一件不带。
     *
     * <p>入口点都跑过，所以「没有债」的那一件在本用例里必须是 {@code FULLY_EFFECTIVE}——
     * 否则「无关的件不许跟着降级」这条判据就没有对照物。
     */
    private static List<UmIr.Mod> delivered() {
        return List.of(mod(WITH_MIXIN, WITH_MIXIN_JAR), mod(WITHOUT_MIXIN, WITHOUT_MIXIN_JAR));
    }

    private static UmIr.Mod mod(String modId, String fileName) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, "0".repeat(63) + "1", 512L),
                new UmIr.Identity(modId, "1.0.0", modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
