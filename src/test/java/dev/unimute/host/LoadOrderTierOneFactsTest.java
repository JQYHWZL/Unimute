package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.SourceJar;
import dev.unimute.depend.DependencyGraph;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 第 1 档（机制修改）的两条证据必须由**真字节与真条目名**回答，且「没取到」必须能被数出来。
 *
 * <p>这一档以前恒为 {@code Signal.UNKNOWN}：装配层手上只有类集合，注册扫描与 {@code data/minecraft/**} 都没接。
 * 于是每个制品都退到第 3 档，报表上看着像「这批模组都不是机制修改类」。三条用例各钉一面：
 *
 * <ol>
 *   <li>字节里有一条 {@code Registry.register} 调用 → 第 1 档，且摘要的 {@code yes} 涨上去；</li>
 *   <li>条目里有 {@code data/minecraft/…} → 同样进第 1 档（两条证据是并列的，缺一条都不算接上）；</li>
 *   <li>两条都没有 → 第 3 档，且摘要把 {@code no}/{@code unknown} 分开数——「判过、没有」与「我们没取到」
 *       不许折成一个数。</li>
 * </ol>
 *
 * <p>走的是产品路径：{@link LoaderPipeline#convert} 取计划期事实 → {@link LoaderPipeline#loadOrderEvidence}
 * 建端口 → {@link LoaderPipeline#ordered} 排序。测试不自造证据、也不另开一条排序入口。
 */
class LoadOrderTierOneFactsTest {

    private static final String METADATA = """
            {
              "schemaVersion": 1,
              "id": "%s",
              "version": "1.0.0",
              "entrypoints": { "main": ["%s"] }
            }
            """;

    @Test
    void aVanillaRegistryRegistrationLandsInTheFirstTier(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.write(directory, "registers.jar", Map.of(
                "fabric.mod.json", metadata("registers", "registers/Init"),
                "registers/Init.class", calling("registers/Init",
                        "net/minecraft/class_2378", "method_10230",
                        "(Lnet/minecraft/class_2378;Lnet/minecraft/class_2960;Ljava/lang/Object;)"
                                + "Ljava/lang/Object;")));

        Plan plan = planOf(jar);
        assertEquals(LoadOrder.Tier.MECHANISM_MODIFICATION, plan.tierOf("registers.jar"),
                () -> "字节里有一条注册调用，第 1 档必须判出来: " + plan.report());
        assertTrue(plan.summary().contains("yes=1") && plan.summary().contains("unknown=0"),
                () -> "摘要必须给出判过的件数，而不是把第 1 档藏进逐件行: " + plan.summary());
        assertTrue(plan.summary().contains("registry-sites=1"), plan.summary());
    }

    @Test
    void dataPackOverrideAlsoLandsInTheFirstTier(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.write(directory, "datapack.jar", Map.of(
                "fabric.mod.json", metadata("datapack", "datapack/Init"),
                "datapack/Init.class", plainClass("datapack/Init"),
                LoadOrderFacts.DATA_OVERRIDE_PREFIX + "recipes/datapack.json", "{}".getBytes(StandardCharsets.UTF_8)));

        Plan plan = planOf(jar);
        assertEquals(LoadOrder.Tier.MECHANISM_MODIFICATION, plan.tierOf("datapack.jar"),
                () -> "带 data/minecraft/** 覆盖同样是第 1 档的证据: " + plan.report());
        assertTrue(plan.summary().contains("yes=1"), plan.summary());
    }

    @Test
    void anArtifactWithoutEitherEvidenceIsOrdinaryAndTheSummaryCountsItAsNo(@TempDir Path directory)
            throws IOException {
        Path jar = ModJarBuilder.write(directory, "plain.jar", Map.of(
                "fabric.mod.json", metadata("plain", "plain/Init"),
                "plain/Init.class", plainClass("plain/Init")));

        Plan plan = planOf(jar);
        assertEquals(LoadOrder.Tier.ORDINARY, plan.tierOf("plain.jar"));
        assertTrue(plan.summary().contains("no=1") && plan.summary().contains("unknown=0"),
                () -> "扫过、且一条都没有，是「判过、没有」: " + plan.summary());
    }

    /**
     * 没有计划期事实的制品（例如从没走过转换的件）不许被当成「没有注册」：它必须是 {@code UNKNOWN}，
     * 而且这个 UNKNOWN 要出现在摘要里可数——否则一次证据源断流又会静默消失。
     */
    @Test
    void anArtifactWithoutPlanFactsAnswersUnknownAndTheSummaryCountsIt(@TempDir Path directory) throws IOException {
        Path jar = ModJarBuilder.write(directory, "unjudged.jar", Map.of(
                "fabric.mod.json", metadata("unjudged", "unjudged/Init"),
                "unjudged/Init.class", plainClass("unjudged/Init")));
        SourceJar.Outcome outcome = SourceJar.read(jar);
        LoadClassSet classes = LoadClassSet.ofJar(jar);

        LoadOrderFacts facts = LoadOrderFacts.of(classes, Map.of());
        assertEquals(LoadOrder.Signal.UNKNOWN, facts.registersIntoVanillaRegistry("unjudged.jar"));
        assertEquals(LoadOrder.Signal.UNKNOWN, facts.overridesVanillaData("unjudged.jar"));
        assertTrue(facts.summary().contains("unknown=1") && facts.summary().contains("artifacts=1"),
                () -> "取不到就是 UNKNOWN，并且必须与件数一起印出来: " + facts.summary());
        assertTrue(facts.gapLines().stream().anyMatch(line -> line.contains("计划期没有这件制品的事实")),
                () -> "取不到要给人一句能读的话: " + facts.gapLines());
        assertInstanceOf(SourceJar.Outcome.Opened.class, outcome, "夹具必须是一份真能打开的制品");
    }

    // ---- 夹具 ----

    private record Plan(LoadOrder.Plan plan, String summary) {
        LoadOrder.Tier tierOf(String artifact) {
            return plan.tierOf(artifact);
        }

        List<String> report() {
            return plan.report();
        }
    }

    private static Plan planOf(Path jar) throws IOException {
        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Stage stage = pipeline.convert(List.of(jar));
        LoaderPipeline.Stage.Converted converted = assertInstanceOf(LoaderPipeline.Stage.Converted.class, stage);
        LoadOrderFacts facts = pipeline.loadOrderEvidence(converted.classSet());
        LoadOrder.Plan plan = LoaderPipeline.ordered(
                converted.mods(), DependencyGraph.evaluate(converted.mods()), facts);
        return new Plan(plan, facts.summary());
    }

    private static byte[] metadata(String id, String entrypointClass) {
        return METADATA.formatted(id, entrypointClass).getBytes(StandardCharsets.UTF_8);
    }

    /** 一条真实的注册调用形态（与 {@link RegistrySiteScanner} 规则表里那条一致），只用于扫描。 */
    private static byte[] calling(String name, String owner, String method, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_STATIC, "run", "()V", null, null);
        body.visitCode();
        body.visitInsn(Opcodes.ACONST_NULL);
        body.visitInsn(Opcodes.ACONST_NULL);
        body.visitInsn(Opcodes.ACONST_NULL);
        body.visitMethodInsn(Opcodes.INVOKESTATIC, owner, method, descriptor, false);
        body.visitInsn(Opcodes.POP);
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(3, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] plainClass(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_STATIC, "run", "()V", null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
