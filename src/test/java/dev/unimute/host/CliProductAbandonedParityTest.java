package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A1 阻断的钉子：**CLI 入口与产品入口读同一份放弃清单，且逐字相同**。
 *
 * <h2>这条用例此前必红，红在哪</h2>
 *
 * <p>{@code LoaderPipeline} 把「本次加载放弃了什么」只交给 {@code unmappedDebts()}/{@code debtEntries()}
 * 两个取值器，而它们唯一的读者是 {@code LoaderMain}（CLI）。产品入口 {@code HostLauncher.assemble}
 * 拼报告时压根没读这两条，于是同一个输入在两个入口下给出两套结论：
 * CLI 说「有一条 {@code ENTRYPOINT_ARGUMENT_UNSUPPORTED}」，产品摘要 / {@code unimute-report.json} /
 * Mods 屏三处都说「全部生效，没有放弃任何东西」。
 *
 * <h2>断言为什么是「逐字」而不是「同一批码」</h2>
 *
 * <p>两条路渲染的是同一批事实：{@link LoaderPipeline.Debt#line()} 就是 CLI 印的那一行，产品侧把它原样
 * 当作缺口明细的 {@code subject}。所以「产品摘要里含有 CLI 那一行原文」是能成立的最强断言——
 * 一旦有人在中间改写措辞、丢掉主语，这条就红。
 */
class CliProductAbandonedParityTest {

    private static final String PROBE_ID = "a1forge";

    @Test
    void productSummaryCarriesEveryDebtTheCliPrints(@TempDir Path directory) throws IOException {
        Path host = repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar");
        Path jar = forgeProbeWithUnsupportedCtorArgument(directory.resolve("mods"));

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict =
                pipeline.load(List.of(jar), JarInjectionTargetRegistry.fromHostJar(host));
        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                LoaderPipeline.Verdict.Planned.class,
                verdict,
                () -> "入口点实参缺口是我方债：制品必须继续加载，不许整件拒绝: " + verdict);

        // CLI 的正文行：「放弃的注入」那一节是同一批欠账的**并集视图**（它逐条来自同一批拒绝记录），
        // 所以逐字比对只认 unmappedDebts（它的节头「本次加载放弃的注入：无」是标题不是事实）。
        List<String> cliLines = new ArrayList<>(pipeline.unmappedDebts());
        for (LoaderPipeline.AbandonedInjection injected : pipeline.abandonedInjections()) {
            cliLines.add("  - " + injected.target() + " 能力=" + injected.capability() + " 结局=" + injected.code());
        }
        assertFalse(pipeline.unmappedDebts().isEmpty(), "这份输入必须真的产出一条放弃记录，否则本用例什么都没验");

        List<UmIr.Mod> delivered = planned.mods();
        AbandonedFacts facts = AbandonedFacts.of(
                pipeline, delivered, List.of(), java.util.Optional.empty(), List.of());
        HostLauncher.ReportSource source = new HostLauncher.ReportSource(List.of(jar));
        source.facts(delivered, List.of(), List::of, facts.reportable());
        LoadReport report = source.get();
        List<String> productLines = report.abandonedLines();

        for (String debt : pipeline.unmappedDebts()) {
            assertTrue(
                    productLines.stream().anyMatch(line -> line.contains(debt)),
                    () -> "CLI 印了这条放弃记录，产品摘要里却读不到——这正是「少东西却说他没少」:\n"
                            + "  CLI: " + debt + "\n  产品: " + productLines);
        }
        for (LoaderPipeline.AbandonedInjection injected : pipeline.abandonedInjections()) {
            assertTrue(
                    productLines.stream().anyMatch(line -> line.contains(injected.code())
                            && line.contains(injected.target())),
                    () -> "被摘掉的注入没进产品摘要: " + injected + "\n  产品: " + productLines);
        }
        // 逐字：CLI 那一行的原文必须出现在产品摘要里（不是同一个码就算数）。
        for (String cli : cliLines) {
            assertTrue(
                    productLines.stream().anyMatch(line -> line.contains(cli)),
                    () -> "两类入口的行不是逐字相同:\n  CLI: " + cli + "\n  产品: " + productLines);
        }

        // verdict 一侧也要对上：制品进了运行期（PARTIALLY_EFFECTIVE）+ 零 REFUSED，两条路同一个数。
        assertEquals(
                1,
                report.verdictCounts().get(LoadReport.Verdict.PARTIALLY_EFFECTIVE),
                () -> "带缺口但已交付的制品在产品报表里必须是 PARTIALLY_EFFECTIVE: " + report.verdictCounts());
        assertEquals(
                0,
                report.verdictCounts().get(LoadReport.Verdict.REFUSED),
                () -> "它已经进了运行期，不许记 REFUSED: " + report.verdictCounts());
        assertTrue(
                pipeline.artifactOutcomes().stream().noneMatch(LoaderPipeline.ArtifactOutcome::refused),
                "管线一侧也不许有拒绝：两侧的 verdict 必须是同一件事实");

        // 码要能被报表按码聚合读到：否则它只活在摘要的一句话里。
        assertEquals(
                1,
                report.codeCounts().getOrDefault("ENTRYPOINT_ARGUMENT_UNSUPPORTED", 0),
                () -> "缺口码没进 codeCounts，报表按码聚合时就对不上: " + report.codeCounts());
    }

    /** 写入方断言：{@code declared == carried + refused + absent}，对不上必须抛。 */
    @Test
    void writerThrowsWhenTheBucketsDoNotAddUp() {
        IllegalStateException broken = assertThrows(
                IllegalStateException.class,
                () -> new AbandonedFacts.Accounting(3, 1, 1, 0),
                "三条事实只落进两档时必须抛：抛比加一个给人看的布尔可靠");
        assertTrue(broken.getMessage().contains("declared=3"), () -> "报错要带四个数: " + broken.getMessage());
        // 对得上时不许抛。
        assertEquals(3, new AbandonedFacts.Accounting(3, 1, 1, 1).declared());
    }

    private static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Forge 制品：入口点构造器要的实参是 {@code Dist}，宿主提供不了。
     *
     * <p>选这个形态的理由：它是**我方债**（{@code ENTRYPOINT_ARGUMENT_UNSUPPORTED}）而不是模组缺陷，
     * 所以制品照常进运行期——正是「玩家少一块功能、摘要却说没少」的那一类。
     */
    private static Path forgeProbeWithUnsupportedCtorArgument(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", utf8("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="a1forge"
                version="1.0.0"
                displayName="A1 forge probe"

                [[dependencies.a1forge]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                ordering="NONE"
                side="BOTH"
                """));
        entries.put(
                "com/probe/forge/ForgeProbeMod.class",
                forgeModClass("com/probe/forge/ForgeProbeMod", PROBE_ID, "(Lnet/minecraftforge/api/distmarker/Dist;)V"));
        Files.createDirectories(directory);
        Path jar = directory.resolve("a1forge-1.0.0.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] forgeModClass(String className, String modId, String ctorDescriptor) {
        String internal = className.replace('.', '/');
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation("Lnet/minecraftforge/fml/common/Mod;", true);
        annotation.visit("value", modId);
        annotation.visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", ctorDescriptor, null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        int slots = 1;
        for (Type argument : Type.getArgumentTypes(ctorDescriptor)) {
            slots += argument.getSize();
        }
        ctor.visitMaxs(Math.max(1, slots), slots);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
