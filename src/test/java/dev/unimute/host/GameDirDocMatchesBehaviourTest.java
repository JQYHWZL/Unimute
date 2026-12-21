package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link HostLauncher} 对「游戏目录从哪来」的说法必须与代码做的事一致（审② C2）。
 *
 * <p>缺陷原形：{@code HostLauncher} 里留着一块孤儿 javadoc（旧 :132-133），写着「给了 {@code --gameDir}
 * 就用它，**没给就落在当前目录**」；而实现（{@link HostLauncher#gameDirFor}）早就改成「缺了就带码拒绝」
 * （{@code GAME_DIRECTORY_MISSING}）。那句话是替换实现时没跟着删的旧说法——读代码的人按它猜行为，
 * 会以为缺参数还能起来，而实际上启动会在最前面直接拒绝。
 *
 * <p>所以判据两头都要有：①源码里不许再出现「缺了就落在当前目录」这类说法；
 * ②真正的行为（不回退）必须写在类 javadoc 上——只删不写，下一次改动就没人知道这里定过什么。
 * 行为本身另有用例钉住（{@code GameDirRequiredTest}），这一条只管「说法与行为对齐」。
 */
class GameDirDocMatchesBehaviourTest {

    private static final Path SOURCE = Path.of("src/main/java/dev/unimute/host/HostLauncher.java");

    @Test
    void noSourceLineClaimsTheGameDirectoryFallsBackToTheCurrentDirectory() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (String line : Files.readAllLines(SOURCE, StandardCharsets.UTF_8)) {
            if (line.contains("--gameDir") && line.contains("落在当前目录")) {
                offenders.add(line.trim());
            }
        }
        assertTrue(offenders.isEmpty(),
                "源码里还有「缺 --gameDir 就落在当前目录」的说法，而实现是带码拒绝：" + offenders);
    }

    @Test
    void theActualBehaviourIsWrittenWhereTheClassIsRead() throws IOException {
        String source = Files.readString(SOURCE, StandardCharsets.UTF_8);
        assertTrue(source.contains("游戏目录也不回退"),
                "类 javadoc 必须写明「游戏目录不回退」——把旧说法删掉而不写新的，下一次改动就没人知道这里定过什么");
        assertTrue(source.contains("GAME_DIRECTORY_MISSING"),
                "类 javadoc 必须点名缺参数时的那枚码，否则读者还要去别处猜");
    }
}
