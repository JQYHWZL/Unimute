package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.BootCode;
import dev.unimute.failure.LoadReport;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code --gameDir} 只有一处判据，且「没给」与「给了但读不懂」是两件事（审③ R3-3）。
 *
 * <p>缺陷原形有两半：
 * <ol>
 *   <li>{@code LoadReportWriter.gameDirOf} 里的 {@code Path.of} 不接 {@link java.nio.file.InvalidPathException}：
 *       从写报告、崩溃页路径这些旁路入口走时，同一个坏参数变成未捕获异常（exit 3「加载器崩了」），
 *       而引导链那一侧是 exit 2「参数错」——同一段输入两种结局，验收脚本分不清谁在说话；</li>
 *   <li>同一件事有四份判据/推导：boot 三态、{@code HostLauncher.gameDirFor}、两处
 *       {@code gameDirOf(gameArgs).orElse(null)}、以及模组目录的几何反推。四份里只要有一份不同步，
 *       「这次到底用了哪个目录」就答不出来。</li>
 * </ol>
 *
 * <p>判据钉两头：①三态本身（给 / 缺 / 读不懂）各自可分辨；②host 侧只剩这一条判据——
 * {@code gameDirFor} 按三态给两枚不同的码，写报告的路不再抛、也不再 {@code orElse(null)}。
 */
class GameDirThreeStatesTest {

    /** 含 NUL 的值在 Windows 与 POSIX 上都不是合法路径，不依赖某个平台的字符规则。 */
    private static final String UNPARSABLE = "a\u0000b";

    @Test
    void theThreeStatesAreDistinguishable() {
        assertInstanceOf(LoadReportWriter.GameDirectory.Given.class,
                LoadReportWriter.gameDirChoice(List.of("--gameDir", "run")), "给了就是 Given");
        assertInstanceOf(LoadReportWriter.GameDirectory.Absent.class,
                LoadReportWriter.gameDirChoice(List.of("--username", "Player")), "旗标缺席是 Absent");
        assertInstanceOf(LoadReportWriter.GameDirectory.Absent.class,
                LoadReportWriter.gameDirChoice(List.of("--gameDir", "  ")), "空白值是 Absent");
        LoadReportWriter.GameDirectory.Unparsable unparsable = assertInstanceOf(
                LoadReportWriter.GameDirectory.Unparsable.class,
                LoadReportWriter.gameDirChoice(List.of("--gameDir", UNPARSABLE)),
                "读不懂是独立的第三态，不许折进 Absent");
        assertEquals(UNPARSABLE, unparsable.rawValue(), "原文要原样留着，拒绝时才说得清是哪一段");
    }

    @Test
    void unparsableGameDirIsAParameterErrorNotAMissingOne() {
        HostLauncher.LaunchRefused refused = assertThrows(HostLauncher.LaunchRefused.class,
                () -> HostLauncher.gameDirFor(List.of("--gameDir", UNPARSABLE)));

        assertEquals(BootCode.USAGE.name(), refused.code(),
                "坏路径是参数错（与引导链那一侧 exit 2 同码），不许说成「缺 --gameDir」");
        assertTrue(String.valueOf(refused.getMessage()).contains(UNPARSABLE),
                "拒绝必须贴出原文，否则玩家不知道该改哪一段: " + refused.getMessage());
    }

    @Test
    void missingGameDirKeepsItsOwnCode() {
        HostLauncher.LaunchRefused refused = assertThrows(HostLauncher.LaunchRefused.class,
                () -> HostLauncher.gameDirFor(List.of("--username", "Player")));

        assertEquals(BootCode.GAME_DIRECTORY_MISSING.name(), refused.code(),
                "「没给」仍然是它自己那一枚码——两态不许合成一枚");
    }

    @Test
    void theReportPathNoLongerThrowsOnABadGameDir() {
        List<String> ledger = new ArrayList<>();

        HostLauncher.writeReport(List.of("--gameDir", UNPARSABLE), LoadReport.empty(), Set.of(), ledger::add);

        assertEquals(1, ledger.size(), "坏路径只该留一行: " + ledger);
        assertTrue(ledger.get(0).contains("code=" + BootCode.USAGE.name()),
                "写报告这条路必须说是参数错，不许静默、也不许抛成「加载器崩了」: " + ledger.get(0));
        assertTrue(ledger.get(0).contains(UNPARSABLE), "那一行要带原文: " + ledger.get(0));
    }

    @Test
    void writableGameDirStillWritesTheReport(@TempDir Path gameDir) throws IOException {
        List<String> ledger = new ArrayList<>();

        HostLauncher.writeReport(List.of("--gameDir", gameDir.toString()), LoadReport.empty(), Set.of(), ledger::add);

        assertTrue(Files.isRegularFile(gameDir.resolve(LoadReportWriter.FILE_NAME)),
                "给了能用的目录就必须照旧落盘: " + ledger);
    }

    /**
     * 结构性守卫：装配后半段不许再从启动参数**重取一遍**目录（那正是 {@code orElse(null)} 的来源）。
     * {@code orElse(null)} 会把上面已经判过的缺失悄悄放过去，等于同一次启动里两个结论。
     */
    @Test
    void theAssemblyNoLongerRedrivesTheGameDirectory() throws IOException {
        String source = Files.readString(Path.of("src/main/java/dev/unimute/host/HostLauncher.java"),
                StandardCharsets.UTF_8);
        assertTrue(!source.contains("gameDirOf(gameArgs).orElse(null)"),
                "装配里又出现了一次 gameDirOf(...).orElse(null)：判据要收敛到 Prepared#gameDirectory 与 gameDirFor");
    }
}
