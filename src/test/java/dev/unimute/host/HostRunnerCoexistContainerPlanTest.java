package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 共存房间在容器计划层的入口：房间 mod id 的多个原件变体全部保留，
 * 不落回「同 id 多 payload 谁生效无法决定」的拒绝；未标房间时与接线前同形。
 */
class HostRunnerCoexistContainerPlanTest {

    private static UmIr.Mod unit(String fileName, String sha) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, sha, 128L),
                new UmIr.Identity("sharedmod", "1.0.0", null),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    @Test
    void coexistRoomKeepsEveryVariantInsteadOfRefusing() {
        List<UmIr.Mod> mods = List.of(unit("alpha.jar", "a".repeat(64)), unit("beta.jar", "b".repeat(64)));

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(mods, null, Set.of("sharedmod"));

        assertEquals(2, plan.keep().size(), "房间里的多个变体全部保留: " + plan.keep());
        assertTrue(plan.notes().stream().anyMatch(note -> note.contains("共存房间 id=sharedmod")),
                "房间分支必须留一行通知: " + plan.notes());
    }

    @Test
    void withoutRoomMarkTheExistingRefusalIsUnchanged() {
        List<UmIr.Mod> mods = List.of(unit("alpha.jar", "a".repeat(64)), unit("beta.jar", "b".repeat(64)));

        assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(mods, null, Set.of()),
                "未标房间时保持接线前的同 id 多 payload 拒绝");
    }
}
