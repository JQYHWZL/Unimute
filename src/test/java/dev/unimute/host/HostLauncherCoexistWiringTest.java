package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.coexist.CoexistMode;
import dev.unimute.coexist.CoexistPath;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 共存模式接进 {@code HostLauncher} 的对照：<b>不接时行为不变</b>——未开显式开关时
 * 不打印房间行、不建房间、容器选择原样返回；开启时才走房间路径并取规范变体。
 */
class HostLauncherCoexistWiringTest {

    private static UmIr.Mod unit(String fileName, String sha) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, sha, 128L),
                new UmIr.Identity("mymod", "1.0.0", null),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static CoexistMode mode(boolean enabled) {
        return enabled
                ? CoexistMode.fromEnvironment(Map.of(CoexistMode.ENV, "1"), List.of())
                : CoexistMode.fromEnvironment(Map.of(), List.of());
    }

    @Test
    void coexistOffLeavesTheNormalChoiceUntouchedAndPrintsNothing() throws Exception {
        List<UmIr.Mod> mods = List.of(unit("alpha.jar", "a".repeat(64)), unit("beta.jar", "b".repeat(64)));
        List<String> lines = new ArrayList<>();

        CoexistPath path = CoexistPath.open(mods, Map.of(), mode(false), line -> { }, lines::add);

        assertFalse(path.active(), "没开开关就不走房间路径");
        assertTrue(path.rooms().isEmpty(), "没开开关不建房间");
        assertTrue(lines.isEmpty(), "没开开关不许多打任何行（行为与接线前逐字一致）: " + lines);
        ContainerChoices.Choice base = (modId, units) -> Optional.of("picked.jar");
        assertSame(base, HostLauncher.coexistChoice(path, base), "未开启时容器选择必须原样返回同一实现");
    }

    @Test
    void coexistOnPrintsRoomAndPicksCanonicalVariant() throws Exception {
        List<UmIr.Mod> mods = List.of(unit("beta.jar", "b".repeat(64)), unit("alpha.jar", "a".repeat(64)));
        List<String> lines = new ArrayList<>();

        CoexistPath path = CoexistPath.open(mods, Map.of(), mode(true), line -> { }, lines::add);

        assertTrue(path.active(), "开了开关就走房间路径");
        assertEquals(1, path.rooms().size(), "同一 mod id 的两个变体放进同一间房");
        assertEquals("alpha.jar", path.canonicalArtifact("mymod"), "规范变体按制品名字典序取第一个");
        assertTrue(lines.stream().anyMatch(line -> line.contains("coexist-mode: enabled")), lines.toString());
        assertTrue(lines.stream().anyMatch(line -> line.contains("COEXIST_ROOM mod=mymod")), lines.toString());

        ContainerChoices.Choice base = (modId, units) -> Optional.of("picked.jar");
        ContainerChoices.Choice choice = HostLauncher.coexistChoice(path, base);
        assertNotSame(base, choice, "开启时用房间的容器选择");
        assertEquals(Optional.of("alpha.jar"), choice.decide("mymod", mods), "房间里的 mod id 取规范变体");
        assertEquals(Optional.of("picked.jar"), choice.decide("other", List.of()), "房间外的 mod id 仍走原选择");
    }
}
