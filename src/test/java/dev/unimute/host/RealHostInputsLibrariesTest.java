package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 库目录定位点（{@link RealHostInputs#librariesFrom}）的三档：生成目录 → 覆盖变量 → **抛**。
 *
 * <h2>为什么这条用例必须存在</h2>
 *
 * <p>此前第三档写死 {@code D:/Minecraft/meta/libraries}。那是「唯一定位点自带后门」：缺输入时
 * 这批真实宿主用例在本机静默通过、在别的机器上换成另一个原因红，而报表上两行长得一样。
 * 后门被删掉之后必须有一条**能红**的用例钉住它——只在真实机器上跑是钉不住的，因为生成目录
 * 在 CI 上永远存在，第三档走不到。
 *
 * <p>所以这里把判据本体抽成纯函数（{@code librariesFrom}），直接喂「两档都不在」。
 */
class RealHostInputsLibrariesTest {

    @Test
    void generatedDirectoryIsTheFirstChoice(@TempDir Path root) throws Exception {
        Path generated = Files.createDirectories(root.resolve("build/mojang-inputs/libraries"));
        Path override = Files.createDirectories(root.resolve("override"));

        assertEquals(generated, RealHostInputs.librariesFrom(generated, override.toString()),
                "生成目录优先于覆盖变量：CI 里那个变量只带三条最小坐标，不是一棵库树");
    }

    @Test
    void overrideIsUsedWhenTheGeneratedTreeIsAbsent(@TempDir Path root) throws Exception {
        Path absent = root.resolve("build/mojang-inputs/libraries");
        Path override = Files.createDirectories(root.resolve("override"));

        assertEquals(override.toAbsolutePath().normalize(),
                RealHostInputs.librariesFrom(absent, override.toString()));
    }

    @Test
    void missingBothFailsWithACodeInsteadOfAFallbackPath(@TempDir Path root) throws Exception {
        Path absent = root.resolve("build/mojang-inputs/libraries");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> RealHostInputs.librariesFrom(absent, null),
                "两档都不在时必须失败；回落任何一条本机路径都会把「缺输入」变成「这台机器上有」");

        String message = failure.getMessage();
        assertTrue(message.contains("INPUT_MISSING"), message);
        assertTrue(message.contains(RealHostInputs.LIBRARIES_ENV), message);
        assertFalse(message.contains("Minecraft"), "拒绝行不许再点名任何开发机路径: " + message);
    }

    @Test
    void overridePointingAtAFileIsReportedNotSilentlyIgnored(@TempDir Path root) throws Exception {
        Path absent = root.resolve("build/mojang-inputs/libraries");
        Path notADirectory = Files.writeString(root.resolve("libraries.txt"), "not a tree");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> RealHostInputs.librariesFrom(absent, notADirectory.toString()),
                "显式给了变量就不是它；回落生成目录会让「指错了」看起来像「没指」");

        assertTrue(failure.getMessage().contains("INPUT_MISSING"), failure.getMessage());
        assertTrue(failure.getMessage().contains(RealHostInputs.LIBRARIES_ENV), failure.getMessage());
    }
}
