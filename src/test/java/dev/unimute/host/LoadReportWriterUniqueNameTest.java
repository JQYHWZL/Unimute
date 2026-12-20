package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.ir.UmIr;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 报表里「一个 mod id 一行」的唯一性：两件不同的 jar 各夹带同一份嵌套库时，必须出两行，而不是整批看不到判决。
 *
 * <p>真实事故（CI run 50606189131）：20 件 Fabric 制品一次装配，两件都夹带
 * {@code com_electronwill_night-config_core}，行名按裸 mod id 拼 → {@code LoadReport} 的
 * 「一件制品只能出现一次」不变式抛 {@code IllegalArgumentException}，托底 {@code reportDefect} 再抛一次，
 * 整批变成 {@code LOAD_NOT_RUN}。玩家侧的表现是「20 个模组一个都没判」，而不是「其中一件有问题」。
 */
class LoadReportWriterUniqueNameTest {

    private static final UmIr.Origin ORIGIN =
            new UmIr.Origin("FABRIC", "night.jar!/fabric.mod.json#/id", "/id");

    @Test
    void theSameIdFromTwoJarsGetsTwoRowsInsteadOfKillingTheBatch() {
        UmIr.Mod first = mod("com_electronwill_night-config_core", "night-a.jar");
        UmIr.Mod second = mod("com_electronwill_night-config_core", "night-b.jar");

        LoadReport report = LoadReportWriter.reportDefect(new IllegalStateException("boom"), List.of(first, second));

        assertEquals(2, report.artifacts().size(), "两件制品必须各占一行，报表不许因为同名就少一行");
        String left = report.artifacts().get(0).name();
        String right = report.artifacts().get(1).name();
        assertNotEquals(left, right, "同名两件必须被区分开，否则下一行就是同一个异常");
        assertTrue(
                left.contains("night-a.jar") || right.contains("night-a.jar"),
                () -> "区分要用外层 jar 文件名，玩家才看得出是哪一件: " + left + " / " + right);
        assertTrue(
                left.startsWith("com_electronwill_night-config_core")
                        && right.startsWith("com_electronwill_night-config_core"),
                () -> "名字仍要以 mod id 开头：报表是给玩家看模组的，不是给人看文件名的: " + left + " / " + right);
    }

    @Test
    void aUniqueIdKeepsItsPlainName() {
        Set<String> used = new LinkedHashSet<>();

        assertEquals("sodium", LoadReportWriter.uniqueName(mod("sodium", "sodium.jar"), used));
        assertEquals(
                "create",
                LoadReportWriter.uniqueName(mod("create", "create.jar"), used),
                "不同 id 之间不互相影响名字：45 件里 44 件的读数必须逐字不变");
    }

    private static UmIr.Mod mod(String modId, String fileName) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(fileName, "0".repeat(56) + String.format("%08x", fileName.hashCode()), 128L),
                new UmIr.Identity(modId, "1.0.0", null),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
