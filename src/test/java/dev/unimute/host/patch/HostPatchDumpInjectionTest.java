package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 注入输出的取证通道：{@code -Dunimute.dumpHostPatches} 要能看见**注入改写之后**的宿主字节。
 *
 * <p>为什么单独有这条：此前这个开关只落静态成员补丁那 9 个类，于是「{@code class_2378} 的 supers 里到底有没有
 * {@code FabricRegistry}」这类字节判据只能靠日志推断——风格上正是本项目最贵的那类错：把「我们没看」写成「没有」。
 *
 * <p>三条用例逐条只动一格：有 before 时两侧都落盘 / 生成的类（jar 里没有对应物，before 为空）只落 after /
 * 开关关着时一个文件都不写（零开销那一侧也要有用例，否则「关着」这条从没被执行过）。
 */
class HostPatchDumpInjectionTest {

    private static final String PROPERTY = "unimute.dumpHostPatches";

    @AfterEach
    void restoreProperty() {
        System.clearProperty(PROPERTY);
    }

    @Test
    void bothSidesAreWrittenWhenTheClassExistsInTheHostJar(@TempDir Path directory) {
        System.setProperty(PROPERTY, directory.toString());

        HostPatchDump.recordInjection("bench/Injected", new byte[] {1, 2, 3}, new byte[] {1, 2, 4});

        assertTrue(Files.isRegularFile(directory.resolve("bench.Injected-injection-before.class")),
                "宿主 jar 里那份原始字节要落盘，实际 " + listing(directory));
        assertTrue(Files.isRegularFile(directory.resolve("bench.Injected-injection-after.class")),
                "注入之后的字节要落盘，实际 " + listing(directory));
    }

    @Test
    void aGeneratedClassWritesOnlyTheAfterSide(@TempDir Path directory) {
        System.setProperty(PROPERTY, directory.toString());

        HostPatchDump.recordInjection("bench/Injected$unimute$Generated", new byte[0], new byte[] {9});

        assertTrue(Files.isRegularFile(directory.resolve("bench.Injected$unimute$Generated-injection-after.class")),
                "生成的类只落 after 一侧，实际 " + listing(directory));
        assertFalse(Files.exists(directory.resolve("bench.Injected$unimute$Generated-injection-before.class")),
                "jar 里没有对应物时不许写一个空 before 当证据");
    }

    @Test
    void nothingIsWrittenWhileTheSwitchIsOff(@TempDir Path directory) throws java.io.IOException {
        HostPatchDump.recordInjection("bench/Injected", new byte[] {1}, new byte[] {2});

        assertEquals(0L, Files.list(directory).count(), "开关关着时不许落盘（零模组那次目录必须仍然为空）");
    }

    private static String listing(Path directory) {
        try (var stream = Files.list(directory)) {
            return stream.map(path -> path.getFileName().toString()).sorted().toList().toString();
        } catch (java.io.IOException unreadable) {
            return "（目录列不出来：" + unreadable + "）";
        }
    }
}
