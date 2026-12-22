package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@code --gameDir} 的读取必须**只有一套结局**：不成立的值按「取不到」处理，不许抛。
 *
 * <p>缺陷形态（审③ L3-02-2）：同一段路径文本被算了两次。boot 侧 `Path.of` 的
 * {@code InvalidPathException} 接成「参数错（exit 2）」，而这里没接——于是同一份命令行
 * 从 `UnimuteEntry` 起是 exit 2、从宿主夹具或 `HostLauncher.launch` 直接起就是
 * `RuntimeException` → 最外层 `catch (Throwable)` → **exit 3「加载器崩溃」**。
 * 同一输入两种结局，只取决于先撞到哪个类。
 *
 * <p>能红的读法：把 `catch` 去掉（回到直接 `Optional.of(Path.of(value))`），
 * {@link #anUnparsablePathIsAbsentRatherThanACrash} 红在「抛出来了」。
 */
class LoadReportWriterGameDirTest {

    /** 一段在任何平台上都不成立的路径文本：含 NUL，`Path.of` 必抛 {@code InvalidPathException}。 */
    private static final String UNPARSABLE = "broken\u0000dir";

    @Test
    void anUnparsablePathIsAbsentRatherThanACrash() {
        Optional<Path> directory = assertDoesNotThrow(
                () -> LoadReportWriter.gameDirOf(List.of("--gameDir", UNPARSABLE)),
                "不成立的路径不许以运行时异常逃出去：那会被最外层当成「加载器崩溃 3」");

        assertTrue(directory.isEmpty(), "不成立就是取不到，不是「取到了某个目录」");
    }

    @Test
    void anAbsentFlagOrABlankValueStaysAbsent() {
        assertTrue(LoadReportWriter.gameDirOf(List.of("--username", "someone")).isEmpty(), "旗标缺席即取不到");
        assertTrue(LoadReportWriter.gameDirOf(List.of("--gameDir")).isEmpty(), "旗标后面没有值即取不到");
        assertTrue(LoadReportWriter.gameDirOf(List.of("--gameDir", "   ")).isEmpty(), "空值即取不到，不猜当前目录");
    }

    @Test
    void aUsablePathIsStillReturned() {
        Optional<Path> directory = LoadReportWriter.gameDirOf(List.of("--gameDir", "run/game"));

        assertEquals(Optional.of(Path.of("run/game")), directory, "合法路径照旧给出");
    }
}
