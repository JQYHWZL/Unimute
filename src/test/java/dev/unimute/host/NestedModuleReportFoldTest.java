package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.LoadReport;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 两件外层各夹带同一份嵌套模块：整批仍出报表，且「这两件都夹带了同一份」这条信息可查。
 *
 * <h2>钉的是哪条真实缺陷</h2>
 *
 * <p>45 件真机整批装配时 {@code fabric} 那一组 20 件一件都没跑起来，退出码 3：
 * {@code IllegalArgumentException: 同一件制品在一份报表里只能出现一次: com_electronwill_night-config_core}。
 * 归因 {@code LOADER_DEFECT}（我方）——两件 jar 各带一份同 id 的嵌套库是玩家常态（Create 与其它 Forge
 * 系模组都这么打包），不是模组冲突。真相是我们把「随包依赖」当成了「制品」：按「一件模组一行」建表，
 * 两行同名制品让 {@link LoadReport} 的不变式掀桌，而逐件兜底也按同一条判据建表，于是异常穿过装配点，
 * 整次启动以「加载器崩了」收场。
 *
 * <h2>判据</h2>
 *
 * <p>行 = **外层制品**（各一行）；嵌套模块是随包依赖，折进夹带它的那一行，来源另有一栏
 * （{@code report.bundled}）写明「哪几件夹带了同一份」。**不许靠「跳过重复」把它抹掉**——
 * 玩家排查「两个模组都带了 night-config」时，缺的正是这条信息。
 */
class NestedModuleReportFoldTest {

    private static final String NESTED_ID = "com_electronwill_night-config_core";

    private static final String CREATE_INNER = "META-INF/jars/core-3.6.6.jar";

    @Test
    void twoArtifactsCarryingTheSameNestedModuleGiveOneRowPerArtifactAndOneSharedSourceFact() throws Exception {
        UmIr.Mod create = mod("create.jar", "create", "0.5.1");
        UmIr.Mod other = mod("other.jar", "other", "1.0.0");
        UmIr.Mod nestedOfCreate = mod("core-3.6.6.jar", NESTED_ID, "3.6.6");
        // 第二份内层载荷：同一个 id、同一个版本，但是另一件容器里的另一份文件（真实语料里两件制品
        // 各自把自己的副本打进 META-INF/jars/，内层文件名不一定相同）。
        UmIr.Mod nestedOfOther = mod("core-3.6.6+other.jar", NESTED_ID, "3.6.6");

        LoadReport report = LoadReportWriter.delivered(
                List.of(create, other, nestedOfCreate, nestedOfOther),
                List.of(),
                List.of(),
                List.of(),
                origins(
                        nestedOfCreate, "create.jar", CREATE_INNER,
                        nestedOfOther, "other.jar", CREATE_INNER));

        assertEquals(
                List.of("create", "other"),
                report.artifacts().stream().map(LoadReport.Artifact::name).toList(),
                "行 = 外层制品：嵌套模块不各自占一行，也不许出现两行同名制品");

        assertEquals(1, report.bundled().size(),
                "id 与版本都相同 = 同一份：来源事实只有一处，载体有两个 —— " + report.bundled());
        LoadReport.Bundled bundled = report.bundled().get(0);
        assertEquals(NESTED_ID, bundled.moduleId());
        assertEquals("3.6.6", bundled.version());
        assertTrue(bundled.shared(), "两件外层夹带同一份时必须标出「被多件夹带」：" + bundled);
        assertEquals(
                List.of("create.jar!/" + CREATE_INNER, "other.jar!/" + CREATE_INNER),
                bundled.carriers().stream().map(LoadReport.Bundled.Carrier::origin).toList(),
                "两处来源都要点名，按 origin 定序：" + bundled);
        assertEquals(
                List.of("create", "other"),
                bundled.carriers().stream().map(LoadReport.Bundled.Carrier::row).toList(),
                "每一处来源都要写明折进了哪一行：" + bundled);

        // 每一行自己也要说得出「我夹带了它」以及「另一件夹带了同一份」——这两个问题玩家是分开问的。
        for (String row : List.of("create", "other")) {
            LoadReport.Artifact artifact = rowOf(report, row);
            assertTrue(
                    artifact.details().stream().anyMatch(detail -> detail.kind() == LoadReport.Kind.BUNDLED
                            && detail.status() == LoadReport.StepStatus.CARRIED
                            && detail.subject().contains(NESTED_ID)),
                    row + " 这一行必须写出它夹带了哪个随包依赖：" + artifact.details());
            String provenance = artifact.details().stream()
                    .filter(detail -> detail.kind() == LoadReport.Kind.BUNDLED)
                    .map(LoadReport.Detail::detail)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError(row + " 没有随包依赖明细"));
            assertTrue(provenance.contains("还由"), row + " 的随包依赖明细必须说出另一件也夹带了同一份：" + provenance);
            assertTrue(
                    provenance.contains("create.jar") || provenance.contains("other.jar"),
                    row + " 的随包依赖明细必须点名另一处来源：" + provenance);
            assertNotEquals(LoadReport.Verdict.REFUSED, artifact.verdict(),
                    row + " 已经交给加载器，结论不可能是否决（REFUSED 严格等于没进运行期）");
        }

        // 回读：文件格式里能查到「哪几件夹带了同一份」，且这一栏不是靠一行文字承载的。
        LoadReport reread = LoadReport.fromJson(report.toJson().toString());
        assertEquals(1, reread.bundled().size(), "JSON 回读后夹带事实仍是一处、两个载体");
        assertEquals(
                bundled.carriers().stream().map(LoadReport.Bundled.Carrier::origin).toList(),
                reread.bundled().get(0).carriers().stream()
                        .map(LoadReport.Bundled.Carrier::origin)
                        .toList(),
                "来源顺序在回读前后必须一致（确定的输出才可比）");
    }

    /**
     * 一条点名**嵌套模块 id** 的逐条拒绝，要挂到夹带它的那一行上（两件都夹带就两行都挂）。
     *
     * <p>不挂的话它会被记成「未归属」：事实还在日志里，但玩家在报表里看不到——那正是「把随包依赖
     * 折进外层行」这种改法最容易引入的信息丢失。
     */
    @Test
    void aRefusalNamingTheNestedModuleLandsOnEveryCarryingRow() {
        UmIr.Mod create = mod("create.jar", "create", "0.5.1");
        UmIr.Mod other = mod("other.jar", "other", "1.0.0");
        UmIr.Mod nestedOfCreate = mod("core-3.6.6.jar", NESTED_ID, "3.6.6");
        UmIr.Mod nestedOfOther = mod("core-3.6.6+other.jar", NESTED_ID, "3.6.6");
        LoadReport delivered = LoadReportWriter.delivered(
                List.of(create, other, nestedOfCreate, nestedOfOther),
                List.of(),
                List.of(),
                List.of(),
                origins(
                        nestedOfCreate, "create.jar", CREATE_INNER,
                        nestedOfOther, "other.jar", CREATE_INNER));

        LoadReport merged = LoadReportWriter.withPartialRefusals(
                delivered, List.of(refusalNaming(NESTED_ID)));

        assertEquals(2, merged.artifacts().size(),
                "不许因此多出第三行（「未归属」那行只在真挂不上时才出现）："
                        + merged.artifacts().stream().map(LoadReport.Artifact::name).toList());
        for (String row : List.of("create", "other")) {
            assertTrue(
                    rowOf(merged, row).details().stream()
                            .anyMatch(detail -> detail.code() != null
                                    && detail.code().equals(Refusals.UNMAPPED_DECLARATIONS)
                                    && detail.status() == LoadReport.StepStatus.GAP),
                    row + " 这一行必须收到这条针对随包依赖的拒绝：" + rowOf(merged, row).details());
        }
        assertEquals(1, merged.bundled().size(), "并进拒绝明细不许把夹带来源丢掉");
        assertFalse(merged.bundled().get(0).carriers().isEmpty());
    }

    /**
     * 走产品那条装配路（{@link LoaderPipeline#load}）：两件外层各带一份同 id 的嵌套库时，
     * 计划里两件都在，而**来源表**能说清每一份由哪件外层夹带。
     *
     * <p>这条补的是「折表本身对、来源表却是空的」那种假绿：报表折得再好，只要装配层没把来源交上来，
     * 真机上就还是两行同名制品。来源的唯一产地是 {@code LoaderPipeline#nestedOrigins()}，
     * 所以这里验的是它——不是验报表。
     */
    @Test
    void thePipelineReportsWhichOuterCarriesEachNestedCopy(@TempDir Path directory) throws Exception {
        byte[] sharedPayload = nestedFabricJar("shared-lib", "1.0.0", "com/example/Shared");
        Path outerA = outerFabricJar(directory, "outer-a.jar", "outer-a", "com/example/OuterA", sharedPayload);
        Path outerB = outerFabricJar(directory, "outer-b.jar", "outer-b", "com/example/OuterB", sharedPayload);
        Path host = hostJar(directory);

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = pipeline.load(
                List.of(outerA, outerB),
                dev.unimute.preflight.host.JarInjectionTargetRegistry.fromHostJar(host));
        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(LoaderPipeline.Verdict.Planned.class, verdict);
        assertTrue(planned.modIds().contains("shared-lib"),
                "嵌套模块进了装载集（运行期真的会被定义）：" + planned.modIds());

        Map<String, LoaderPipeline.NestedOrigin> origins = pipeline.nestedOrigins();
        assertEquals(2, origins.size(),
                "两件外层各夹带一份：来源表必须有两处，否则报表说不出「这两件都带了它」：" + origins.values());
        assertEquals(
                List.of("outer-a.jar", "outer-b.jar"),
                origins.values().stream()
                        .map(LoaderPipeline.NestedOrigin::outerArtifact)
                        .sorted()
                        .toList(),
                "每一处来源都要写明是哪个外层夹带的：" + origins.values());
    }

    private static Path outerFabricJar(
            Path directory, String fileName, String modId, String className, byte[] nested) throws Exception {
        Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor(modId, "1.0.0", className).getBytes(StandardCharsets.UTF_8));
        entries.put(className + ".class", implementing(className));
        entries.put("META-INF/jars/shared.jar", nested);
        return dev.unimute.testsupport.ModJarBuilder.write(
                java.nio.file.Files.createDirectories(directory.resolve("mods")), fileName, entries);
    }

    private static byte[] nestedFabricJar(String modId, String version, String className) throws Exception {
        Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor(modId, version, className).getBytes(StandardCharsets.UTF_8));
        entries.put(className + ".class", implementing(className));
        Path written = dev.unimute.testsupport.ModJarBuilder.write(
                java.nio.file.Files.createTempDirectory("nested-fold"), "shared.jar", entries);
        return java.nio.file.Files.readAllBytes(written);
    }

    private static String descriptor(String modId, String version, String className) {
        return """
                {"schemaVersion":1,"id":"%s","version":"%s","name":"%s","entrypoints":{"main":["%s"]}}
                """.formatted(modId, version, modId, className.replace('/', '.'));
    }

    private static byte[] implementing(String internalName) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(
                org.objectweb.asm.Opcodes.V17,
                org.objectweb.asm.Opcodes.ACC_PUBLIC,
                internalName,
                null,
                "java/lang/Object",
                new String[] {"net/fabricmc/api/ModInitializer"});
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path hostJar(Path directory) throws Exception {
        Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
        entries.put(
                "net/minecraft/client/MinecraftClient.class",
                dev.unimute.testsupport.ModJarBuilder.classBytes("net.minecraft.client.MinecraftClient"));
        return dev.unimute.testsupport.ModJarBuilder.write(
                java.nio.file.Files.createDirectories(directory.resolve("host")), "host.jar", entries);
    }

    private static LoadRefusal refusalNaming(String modId) {
        return new LoadRefusal(
                Refusals.UNMAPPED_DECLARATIONS,
                "com.electronwill.nightconfig.core.Config",
                "CLS-006",
                "随包依赖里有一条声明没有映射到中间表示，这条声明没有落地，其余照常加载",
                new Attribution.SingleModArtifact(modId, "META-INF/jars/core-3.6.6.jar", List.of(modId)),
                false);
    }

    private static LoadReport.Artifact rowOf(LoadReport report, String name) {
        return report.artifacts().stream()
                .filter(artifact -> artifact.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("报表里没有 " + name + " 这一行: "
                        + report.artifacts().stream().map(LoadReport.Artifact::name).toList()));
    }

    private static Map<String, LoaderPipeline.NestedOrigin> origins(
            UmIr.Mod first, String firstArtifact, String firstPath,
            UmIr.Mod second, String secondArtifact, String secondPath) {
        Map<String, LoaderPipeline.NestedOrigin> origins = new LinkedHashMap<>();
        origins.put(
                LoaderPipeline.unitKey(first), new LoaderPipeline.NestedOrigin(firstArtifact, firstPath));
        origins.put(
                LoaderPipeline.unitKey(second), new LoaderPipeline.NestedOrigin(secondArtifact, secondPath));
        return origins;
    }

    private static UmIr.Mod mod(String fileName, String modId, String version) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, "0".repeat(63) + "1", 512L),
                new UmIr.Identity(modId, version, modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
