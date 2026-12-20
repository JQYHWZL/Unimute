package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * {@code --keep-going} 的契约：只在装配面有意义。
 *
 * <p>真执行（{@code --run}）时一件制品失败就意味着游戏状态已经脏了，接着跑下一件只会把「第一件的错」
 * 和「后面那些本来没事的件」混成一份读不出来的日志。所以它必须与 {@code --assemble-only} 同用——
 * 这一条钉的是「用错了会在启动前就被拒」，而不是「跑起来之后才慢慢发现」。
 */
class KeepGoingFlagTest {

    @Test
    void keepGoingWithoutAssembleOnlyIsAUsageError() throws java.io.IOException {
        Captured captured = run("--keep-going", "--game-dir", "unused");

        assertEquals(LoaderMain.EXIT_USAGE, captured.exitCode(),
                "少了 --assemble-only 必须在启动前拒绝: " + captured.out() + captured.err());
        assertTrue(captured.err().contains(LoaderMain.KEEP_GOING_FLAG),
                "拒绝信息要点名那个旗标，读的人才知道改哪一处: " + captured.err());
    }

    private static Captured run(String... args) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            int code = LoaderMain.run(args, outStream, errStream);
            return new Captured(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    private record Captured(int exitCode, String out, String err) {}
}
