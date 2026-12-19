package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.BootCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 游戏目录只认 {@code --gameDir}：**缺了就带码拒绝**，不回退进程当前目录。
 *
 * <h2>为什么必须拒绝而不是回退</h2>
 *
 * <p>回退 {@code Path.of(".")} 时，运行期产物（{@code unimute-report.json}、崩溃报告、模组配置、界面缓存）
 * 全部落到**进程当前目录**：同一个 CWD 起两次，两份输出叠在一起，「这份报告是哪一次启动的」就再也答不出来。
 * 而报告正是我们判断误归因（是模组的缺陷还是我们没看清）的唯一入口——两份混在一起等于把这条判据废掉。
 * 182 曾用 {@code .gitignore} 兜了一手，那是治表；真正的修法是**不接受缺参**。
 *
 * <h2>两条判据（一条不许少）</h2>
 *
 * <ol>
 *   <li><b>无 {@code --gameDir} → 带码拒绝</b>，且人话里点名「缺 --gameDir」与「会落到进程当前目录、两次运行共用」；</li>
 *   <li><b>有 {@code --gameDir} → 行为与今天完全一致</b>：目录取自命令行，产物写在它下面（不是 CWD）。</li>
 * </ol>
 */
class GameDirRequiredTest {

    @Test
    void missingGameDirIsRefusedWithTheGameDirectoryCodeAndTheReason() {
        HostLauncher.LaunchRefused refused = assertThrows(HostLauncher.LaunchRefused.class,
                () -> HostLauncher.gameDirFor(List.of("--username", "dev", "--version", "1.20.1")),
                "缺 --gameDir 时必须拒绝；回退进程当前目录会让两次运行共用同一份输出");

        assertEquals(BootCode.GAME_DIRECTORY_MISSING.name(), refused.code(),
                "码必须是语义唯一匹配的那个（缺游戏目录），不许新登一枚同义码");
        String message = refused.getMessage();
        assertTrue(message.contains("--gameDir"), "人话要点名缺的是什么参数: " + message);
        assertTrue(message.contains("当前目录"), "人话要说清后果（产物落到进程当前目录）: " + message);
        assertTrue(message.contains("两次运行"), "人话要说清「两次运行共用同一份输出」: " + message);
    }

    @Test
    void blankOrDanglingGameDirFlagIsAlsoRefused() {
        assertThrows(HostLauncher.LaunchRefused.class,
                () -> HostLauncher.gameDirFor(List.of("--gameDir")),
                "--gameDir 后面没有值等于没给");
        assertThrows(HostLauncher.LaunchRefused.class,
                () -> HostLauncher.gameDirFor(List.of("--gameDir", "   ")),
                "空白值等于没给，不许被当成目录名字符串");
    }

    @Test
    void givenGameDirIsUsedVerbatim() throws Exception {
        Path expected = Path.of("D:/scratch/unimute-game-dir-probe");

        assertEquals(expected, HostLauncher.gameDirFor(List.of("--gameDir", expected.toString())),
                "给了 --gameDir 就必须原样用它（今天的行为不变）");
    }

    @Test
    void arbitrationArtifactLandsUnderTheGivenGameDirAndNeverInTheWorkingDirectory(@TempDir Path gameDir)
            throws IOException, HostLauncher.LaunchRefused {
        List<String> ledger = new ArrayList<>();
        Path cwdArtifact = Path.of("unimute-arbitration.txt");

        HostLauncher.writeArbitrationFile(
                List.of("--gameDir", gameDir.toString()), List.of(), List.of(), ledger::add);

        Path expected = gameDir.resolve("unimute-arbitration.txt");
        assertTrue(Files.isRegularFile(expected), "裁决摘要必须落在 --gameDir 下面: " + ledger);
        assertFalse(ledger.isEmpty(), "台账行不许为空：写没写盘必须看得见");
        assertTrue(ledger.stream().anyMatch(line -> line.contains(expected.toString())),
                "台账行要点名产物路径（路径取自命令行，不是 CWD）: " + ledger);
        assertFalse(Files.exists(cwdArtifact),
                "产物不许落进进程当前目录：那正是这次要修掉的形态（同一个 CWD 起两次会共用一份输出）");
    }
}
