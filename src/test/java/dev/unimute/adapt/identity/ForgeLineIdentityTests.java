package dev.unimute.adapt.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.SourceJar;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 逐件身份判定：{@code family=forge-line} 之内的 Forge / NeoForge / 分不清，三档都得判过并数得出来。
 *
 * <p>为什么必须逐件判：1.20.1 上 Forge 与 NeoForge 共用 {@code META-INF/mods.toml} 与
 * {@code net.minecraftforge} 包名，所以「按 Forge 线装载」不能替「这件是 Forge 还是 NeoForge」作答。
 * 三条候选（{@code neoforge.mods.toml} / {@code net.neoforged} 的 {@code @Mod} / {@code net/neoforged}
 * 引用面）**全落空时不许默认成 Forge**——那正是 G-18 记的那笔债。
 *
 * <p>端到端那两条与 {@code LoaderClaims.select} 对齐：判定不是旁路算出来的，它接在选型之后，
 * 同一件制品的两条答复必须指同一侧。
 */
class ForgeLineIdentityTests {

    private static final String FORGE_MOD = "Lnet/minecraftforge/fml/common/Mod;";

    @Test
    void chosenNeoForgeDescriptorIsAnsweredNeoForge() {
        ForgeLineIdentity.Judgement judgement = ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(true, 0, 0, 0));

        assertEquals(ForgeLineIdentity.Verdict.NEOFORGE, judgement.verdict());
        assertEquals(ForgeLineIdentity.Cue.NEOFORGE_DESCRIPTOR, judgement.decisive());
        assertTrue(judgement.isNeoForge(), "选中 neoforge.mods.toml 就是 NeoForge");
        assertFalse(judgement.isForge(), "同一件不许两侧都答 true");
    }

    @Test
    void neoforgedSurfaceOnAForgeLoadIsAmbiguousAndLeavesTheLedgerToForgeLineGap() {
        ForgeLineIdentity.Judgement judgement = ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(false, 0, 2, 9));

        assertEquals(ForgeLineIdentity.Verdict.AMBIGUOUS, judgement.verdict());
        assertEquals(ForgeLineIdentity.Cue.NEOFORGED_REFERENCES, judgement.decisive());
        assertFalse(judgement.isForge(), "字节里有 net/neoforged 面时不许答「就是 Forge」");
        assertFalse(judgement.isNeoForge(), "我们按 Forge 装载，也不许反过来说它是 NeoForge");
        assertFalse(
                judgement.emitsGapCode(),
                "有 net/neoforged 引用的那一档由 convert/ForgeLineGap 记账，这里再记一次就是同一笔两行");
    }

    @Test
    void neoforgeModAnnotationIsItsOwnCue() {
        ForgeLineIdentity.Judgement judgement = ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(false, 1, 1, 3));

        assertEquals(ForgeLineIdentity.Cue.NEOFORGE_MOD_ANNOTATION, judgement.decisive(), "注解那一条要先于引用面被点名");
    }

    @Test
    void forgeApiReferencesMakeItForge() {
        ForgeLineIdentity.Judgement judgement =
                ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(false, 0, 0, 12));

        assertEquals(ForgeLineIdentity.Verdict.FORGE, judgement.verdict());
        assertEquals(ForgeLineIdentity.Cue.MINECRAFTFORGE_API, judgement.decisive());
        assertTrue(judgement.isForge());
        assertFalse(judgement.isNeoForge(), "1.20.1 的 Forge 线制品答 isNeoForge=false");
    }

    @Test
    void everyCandidateSilentIsAmbiguousAndEmitsTheRegisteredCode() {
        ForgeLineIdentity.Judgement judgement = ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(false, 0, 0, 0));

        assertEquals(ForgeLineIdentity.Verdict.AMBIGUOUS, judgement.verdict());
        assertEquals(ForgeLineIdentity.Cue.NONE, judgement.decisive(), "一条都不中要明说是「没有判据」，不是「判成 Forge」");
        assertFalse(judgement.isForge(), "三条候选全落空时不许默认成 Forge");
        assertTrue(judgement.emitsGapCode(), "零引用的纯声明制品 ForgeLineGap 看不见（它要求引用数 > 0），这一档归本类");

        String gap = judgement.gapLine("resourceonly-1.0.0.jar");
        assertTrue(gap.startsWith("LOADER_FAMILY_AMBIGUOUS"), "码必须是登记过的那一枚：" + gap);
        assertTrue(gap.contains("resourceonly-1.0.0.jar"), "证据行要点名制品：" + gap);
        assertTrue(gap.contains("三条 NeoForge 候选"), "要把落空的候选写出来：" + gap);
    }

    @Test
    void identityLineIsCountable() {
        String line = ForgeLineIdentity.judge(new ForgeLineIdentity.Evidence(false, 0, 0, 7))
                .line("create-1.20.1-6.0.8.jar");

        assertTrue(line.startsWith("identity family=forge-line"), "启动摘要按这个前缀 grep：" + line);
        assertTrue(line.contains("artifact=create-1.20.1-6.0.8.jar"), line);
        assertTrue(line.contains("verdict=forge"), line);
        assertTrue(line.contains("isForge=true"), line);
        assertTrue(line.contains("isNeoForge=false"), line);
        assertTrue(
                line.contains("candidates=neoforge-descriptor:absent")
                        && line.contains("net-neoforged-classes:0")
                        && line.contains("net-minecraftforge-classes:7"),
                "三条候选的读数都要在行里，读的人才能对同一份输入复算：" + line);
    }

    @Test
    void negativeReadingsAreRefusedInsteadOfCountedAsZero() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ForgeLineIdentity.Evidence(false, -1, 0, 0),
                "负数只可能是扫描自己出错，不许当成「零引用」——那会把一件制品悄悄判成「没有判据」");
    }

    @Test
    void aVerdictWithoutADecisiveCueIsRefused() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ForgeLineIdentity.Judgement(
                        ForgeLineIdentity.Verdict.FORGE,
                        ForgeLineIdentity.Cue.NONE,
                        new ForgeLineIdentity.Evidence(false, 0, 0, 1),
                        "伪造"),
                "有结论却没有判据 = 判定退化成常量");
    }

    @Test
    void selectOnAForgeArtifactAnswersForgeAndPrintsTheIdentityLine(@TempDir Path directory) throws Exception {
        Path jar = ModJarBuilder.write(
                directory,
                "forge-probe.jar",
                Map.of(
                        "META-INF/mods.toml", modsToml("forgeprobe"),
                        "com/example/ForgeProbe.class", forgeModClass("com/example/ForgeProbe")));

        String printed = printedWhile(() -> LoaderClaims.select(SourceJar.open(jar)));

        assertTrue(
                printed.contains("identity family=forge-line")
                        && printed.contains("verdict=forge")
                        && printed.contains("isForge=true")
                        && printed.contains("isNeoForge=false"),
                "选型判了 Forge，身份行必须指同一侧：" + printed);
    }

    @Test
    void declarationOnlyArtifactIsAmbiguousAtRuntimeToo(@TempDir Path directory) throws Exception {
        // 纯声明制品（只有 mods.toml、零代码引用）：选型照样判 Forge 线，但字节给不出 Forge / NeoForge 的判据。
        Path jar = ModJarBuilder.write(
                directory,
                "resourceonly.jar",
                Map.of(
                        "META-INF/mods.toml", modsToml("resourceonly"),
                        "assets/resourceonly/lang/en_us.json", "{}".getBytes(StandardCharsets.UTF_8)));

        String printed = printedWhile(() -> LoaderClaims.select(SourceJar.open(jar)));

        assertTrue(printed.contains("verdict=ambiguous"), "三条候选全落空必须印出 ambiguous：" + printed);
        assertTrue(
                printed.contains("LOADER_FAMILY_AMBIGUOUS"),
                "这一档 ForgeLineGap 看不见，带码行必须由身份判定自己给出：" + printed);
    }

    @Test
    void identityLineDoesNotInflateTheFormatSummary(@TempDir Path directory) throws Exception {
        // 身份行走自证通道，不塞进 Chosen.notes()：那一栏的条数是既有冻结用例断言过的形态
        // （一个 fabric 桩 + 一个实质化 Forge 声明 = 恰好两行）。这条用例把那个不变量钉在这里。
        Path jar = ModJarBuilder.write(
                directory,
                "hybrid.jar",
                Map.of(
                                "fabric.mod.json",
                                ("{\"schemaVersion\":1,\"id\":\"hybrid\",\"version\":\"1.0.0\","
                                                + "\"preLaunch\":[\"com.example.Wrong\"]}")
                                        .getBytes(StandardCharsets.UTF_8),
                                "com/example/Wrong.class", plainClass("com/example/Wrong"),
                                "META-INF/mods.toml", modsToml("hybrid"),
                                "com/example/Hybrid.class", forgeModClass("com/example/Hybrid")));

        String printed = printedWhile(() -> LoaderClaims.select(SourceJar.open(jar)));
        LoaderClaims.Chosen chosen = assertInstanceOf(
                LoaderClaims.Chosen.class,
                LoaderClaims.select(SourceJar.open(jar)),
                printed);

        assertTrue(
                chosen.notes().stream().noneMatch(note -> note.startsWith("identity ")),
                () -> "身份行不许挤进 format 摘要那一栏（那一栏的条数是冻结用例断言过的形态）: " + chosen.notes());
        assertTrue(printed.contains("identity family=forge-line"), printed);
    }

    // ---- 夹具 ----

    private static String printedWhile(ThrowingSupplier<LoaderClaims.Selection> action) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            action.get();
            capture.flush();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static byte[] modsToml(String modId) {
        return """
                modLoader="javafml"
                loaderVersion="[47,)"

                [[mods]]
                modId="%s"
                version="1.0.0"
                """.formatted(modId)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] forgeModClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitAnnotation(FORGE_MOD, true).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] plainClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private interface ThrowingSupplier<T> {
        T get() throws IOException;
    }
}
