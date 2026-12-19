package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.SourceJar;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import dev.unimute.plan.PlanUniqueness;
import dev.unimute.plan.RegistrationFact;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 注册事实那一档：**没接上时必须说「没判过」，接上了必须真的拒**。
 *
 * <p>这一档以前在生产路径上传的是 {@code List.of()}：空表建不出槽位表，{@code PLAN_REGISTRATION_ID_TWICE}
 * 因此从上线起没产出过一次，而报表上它与「判过了、一个 id 都没撞」长得一模一样。三条用例对应三种结局：
 *
 * <ol>
 *   <li>事实源没接（生产默认）→ 台账第一行是 {@code uniqueness.facts=0 state=not-collected}，**不是静默通过**；</li>
 *   <li>两个单元声称同一个 {@code registryKey#id} → {@code PLAN_REGISTRATION_ID_TWICE}，走的是
 *       {@link LoaderPipeline#planUniqueness}（{@code convert} 调的那一个），不是测试自造的判决；</li>
 *   <li>不同 id 并存 → 放行，且逐条 {@code REGISTRATION} 台账写明主人与来处。</li>
 * </ol>
 */
class RegistrationFactsOnProductPathTest {

    private static final String METADATA = """
            {
              "schemaVersion": 1,
              "id": "factsprobe",
              "version": "1.0.0",
              "entrypoints": { "main": ["factsprobe/Init"] }
            }
            """;

    @Test
    void withoutAFactSourceTheLedgerSaysNotCollectedInsteadOfPassingSilently(@TempDir Path directory)
            throws IOException {
        Fixture fixture = fixture(directory);

        Optional<LoaderPipeline.Stage> outcome = fixture.pipeline().planUniqueness(fixture.jar(), fixture.units());

        assertTrue(outcome.isEmpty(), () -> "空事实表不构成拒绝，但它也绝不能被读成「判过了」: " + outcome);
        String factsLine = factsLine(fixture.pipeline());
        assertTrue(factsLine.startsWith(PlanUniqueness.LEDGER_FACTS), factsLine);
        assertTrue(factsLine.contains("facts=0 state=not-collected"), factsLine);
        assertTrue(factsLine.contains("units=2"), () -> "单元数要印出来：它区分「一个单元都没展开」与「单元在、只是没事实」: "
                + factsLine);
        assertTrue(factsLine.contains("sites=1"),
                () -> "字节里那条注册站点必须作为读数出现，否则「没有站点」与「我们解不出来」分不开: " + factsLine);
    }

    @Test
    void twoUnitsClaimingTheSameRegistrationIdAreRefusedOnTheProductPath(@TempDir Path directory)
            throws IOException {
        Fixture fixture = fixture(directory);
        fixture.pipeline().useRegistrationFactSource(source -> List.of(
                new RegistrationFact("fabric.mod.json#/", "minecraft:block", "factsprobe:ruby", "factsprobe/Init"),
                new RegistrationFact("META-INF/mods.toml#/mods/0", "minecraft:block", "factsprobe:ruby",
                        "factsprobe/ForgeInit")));

        Optional<LoaderPipeline.Stage> outcome = fixture.pipeline().planUniqueness(fixture.jar(), fixture.units());

        LoaderPipeline.Stage.Refused refused =
                assertInstanceOf(LoaderPipeline.Stage.Refused.class, outcome.orElseThrow());
        assertEquals(Refusals.PLAN_REGISTRATION_ID_TWICE, refused.refusals().get(0).code());
        assertTrue(refused.refusals().get(0).detail().contains("factsprobe:ruby"), refused.refusals().get(0).detail());
        String factsLine = factsLine(fixture.pipeline());
        assertTrue(factsLine.contains("facts=2 state=collected"), () -> "拒绝路径也要带着采集读数出去: " + factsLine);
    }

    @Test
    void differentRegistrationIdsCoexistAndTheLedgerNamesTheOwner(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);
        fixture.pipeline().useRegistrationFactSource(source -> List.of(
                new RegistrationFact("fabric.mod.json#/", "minecraft:block", "factsprobe:ruby", "factsprobe/Init"),
                new RegistrationFact("META-INF/mods.toml#/mods/0", "minecraft:item", "factsprobe:gear",
                        "factsprobe/ForgeInit")));

        Optional<LoaderPipeline.Stage> outcome = fixture.pipeline().planUniqueness(fixture.jar(), fixture.units());

        assertTrue(outcome.isEmpty(), () -> "不同 id 并存不是冲突: " + outcome);
        String factsLine = factsLine(fixture.pipeline());
        assertTrue(factsLine.contains("facts=2 state=collected"), factsLine);
        assertTrue(fixture.pipeline().formatNotes().stream()
                        .anyMatch(line -> line.startsWith(PlanUniqueness.LEDGER_REGISTRATION)
                                && line.contains("factsprobe:ruby") && line.contains("owner=fabric.mod.json#/")),
                () -> "每个注册项都要有一行写清主人与来处: " + fixture.pipeline().formatNotes());
    }

    // ---- 夹具 ----

    /**
     * 一件制品 + 两个单元：真实制品只带一份 Fabric 描述符，两个单元是为了走「同一制品两份声明」这条形态
     * （真实语料里有 4 件这样的制品）。单元清单由本夹具显式给出，因为这一档判的正是它。
     */
    private record Fixture(LoaderPipeline pipeline, SourceJar jar, List<UmIr.LoadUnit> units) {}

    private static Fixture fixture(Path directory) throws IOException {
        Path path = ModJarBuilder.write(directory, "factsprobe.jar", Map.of(
                "fabric.mod.json", METADATA.getBytes(StandardCharsets.UTF_8),
                "factsprobe/Init.class", registeringClass("factsprobe/Init")));
        SourceJar.Outcome outcome = SourceJar.read(path);
        SourceJar jar = assertInstanceOf(SourceJar.Outcome.Opened.class, outcome).jar();
        List<UmIr.LoadUnit> units = List.of(
                new UmIr.LoadUnit("FABRIC", "factsprobe", "1.0.0", UmIr.Side.BOTH, "fabric.mod.json", "/", false,
                        UmIr.UnitSharing.SHARED),
                new UmIr.LoadUnit("FORGE", "factsprobe", "1.0.0", UmIr.Side.BOTH, "META-INF/mods.toml", "/mods/0", false,
                        UmIr.UnitSharing.SHARED));
        return new Fixture(new LoaderPipeline(), jar, units);
    }

    /** 一条真实的注册调用形态（规则表里那条），让「站点数」这一格有非零读数。 */
    private static byte[] registeringClass(String name) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null,
                "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor body = writer.visitMethod(
                org.objectweb.asm.Opcodes.ACC_STATIC, "run", "()V", null, null);
        body.visitCode();
        body.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
        body.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
        body.visitInsn(org.objectweb.asm.Opcodes.ACONST_NULL);
        body.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "net/minecraft/class_2378", "method_10230",
                "(Lnet/minecraft/class_2378;Lnet/minecraft/class_2960;Ljava/lang/Object;)Ljava/lang/Object;", false);
        body.visitInsn(org.objectweb.asm.Opcodes.POP);
        body.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        body.visitMaxs(3, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String factsLine(LoaderPipeline pipeline) {
        return pipeline.formatNotes().stream()
                .filter(line -> line.startsWith(PlanUniqueness.LEDGER_FACTS))
                .findFirst()
                .orElseThrow(() -> new AssertionError("台账里没有 uniqueness.facts 行: " + pipeline.formatNotes()));
    }
}
