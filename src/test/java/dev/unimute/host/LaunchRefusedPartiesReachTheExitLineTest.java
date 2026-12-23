package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 接缝算好的归因与「哪两件撞车」必须出现在装配出口那一行上。
 *
 * <p>缺陷原形（R3-2 的尾巴）：`LaunchRefused.kind()` 在 `src/main/java` 里除了装配出口的 tally 之外没人读，
 * 而「参与方」只有一句人话躺在 `detail` 里——读日志的人只知道「撞车了」，不知道该卸哪一个。
 * 归因（哪一档）、参与方（哪两件）、判定的脸（`subject=assembly`）是三件事，三者都要在行上。
 *
 * <p>判据钉三头：①冲突拒绝的出口行必须同时带 `MOD_CONFLICT` 与两个制品名；②加载器自己的拒绝不许凭空长出
 * `parties=`（守正方向）；③参与方只从**冲突见证**取，单件制品归因没有「两边」可言。
 */
class LaunchRefusedPartiesReachTheExitLineTest {

    @Test
    void aConflictRefusalNamesBothSidesAtTheAssemblyExit() {
        HostLauncher.LaunchRefused refused = new HostLauncher.LaunchRefused(
                Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT,
                "create.jar 要求摘掉某成员的 final，farmersdelight.jar 的 accesstransformer.cfg 写着 +f：同目标两个相反终态",
                null,
                FailureKind.MOD_CONFLICT,
                List.of("create.jar", "farmersdelight.jar"));

        String line = assemblyExitLine(refused);

        assertTrue(line.contains("refusal MOD_CONFLICT/" + Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT),
                "归因（冲突）必须在行首那一格，不许只在 tally 里: " + line);
        assertTrue(line.contains("parties=create.jar,farmersdelight.jar"),
                "冲突必须点名两侧，否则玩家不知道该卸哪一个: " + line);
        assertTrue(line.contains("subject=assembly"), "subject 说的是「哪张脸判的」，与归因/参与方不互相顶替: " + line);
    }

    @Test
    void aLoaderOwnRefusalDoesNotInventParties() {
        HostLauncher.LaunchRefused refused = new HostLauncher.LaunchRefused(
                HostLauncher.MAPPINGS_ABSENT, "本次启动没有提供映射表（mappings=null）", null);

        String line = assemblyExitLine(refused);

        assertTrue(line.contains("refusal LOADER_DEFECT/" + HostLauncher.MAPPINGS_ABSENT), line);
        assertFalse(line.contains("parties="),
                "加载器自己的拒绝没有「两侧」可言，不许凭空长出一格: " + line);
    }

    @Test
    void partiesComeFromTheConflictWitnessOnly() {
        LoadRefusal conflict = new LoadRefusal(
                Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT,
                "net/minecraft/class_1799#field_1",
                "CLS-022",
                "两件制品对同一成员的 final 要求相反，没有能同时满足两边的终态",
                new Attribution.ConflictWitness(List.of("a.jar", "b.jar"), Map.of("a.jar", true, "b.jar", true)),
                false);
        LoadRefusal single = new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "examplemod",
                "CLS-006",
                "这件制品的元数据缺必填字段，是它自己那一件的事",
                new Attribution.SingleModArtifact("examplemod", "fabric.mod.json", List.of("fabric.mod.json")),
                false);

        assertEquals(List.of("a.jar", "b.jar"), HostLauncher.LaunchRefused.partiesOf(conflict),
                "冲突见证里的最小冲突集就是参与方");
        assertTrue(HostLauncher.LaunchRefused.partiesOf(single).isEmpty(),
                "单件制品归因没有「两边」可言");
        assertTrue(HostLauncher.LaunchRefused.partiesOf(null).isEmpty(), "空记录不许编参与方");
    }

    /** 同一 id 落在两件制品上：参与方按文件名排序（结果与输入顺序无关）。 */
    @Test
    void duplicateModIdUnitsCarryBothArtifactNamesSorted() {
        HostRunner.DuplicateModIdUnits duplicate = new HostRunner.DuplicateModIdUnits(
                "examplemod",
                List.of(mod("examplemod", "zzz.jar"), mod("examplemod", "aaa.jar")));

        assertEquals(List.of("aaa.jar", "zzz.jar"), duplicate.parties(),
                "两件制品名要排序后交出：同一次输入换个顺序，日志行不许跟着变");
    }

    private static String assemblyExitLine(HostLauncher.LaunchRefused refused) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        int exit = LoaderMain.refuseAssembled(refused, out);
        out.flush();
        assertEquals(LoaderMain.EXIT_REFUSED, exit, "装配面的带码拒绝走 EXIT_REFUSED（1），不许落崩溃档");
        return buffer.toString(StandardCharsets.UTF_8);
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
