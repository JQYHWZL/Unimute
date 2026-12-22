package dev.unimute.host.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * D-29：子命令与启动期开关混用是**参数错**（退出码 2），不是「用户要看版本」。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>{@code parseMode} 在发现混用（{@code stray}）时只往 stderr 印一句 usage，然后
 * {@code return new VersionMode()}。调用方拿到的结果与「用户明确要 {@code --version}」一模一样：
 * 退出码 {@code 0} + 一张版本表，而请求的 {@code --gaps}/{@code --convert-only} 一件都没做。
 * 脚本按退出码读成成功——「命令行拼错」在报表里就变成了「这一轮跑过了」。
 *
 * <p>判据两条：退出码必须是 {@code 2}；stdout 上不许出现版本表（那是「要版本」这个意图的产物）。
 */
class CliSurfaceMixedFlagsIsUsageErrorTest {

    @Test
    void aSubcommandMixedWithLaunchFlagsIsAnArgumentError() throws IOException {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

        Optional<Integer> code = CliSurface.dispatch(new String[] {"--gaps", "x.jar", "--strict"}, out, out);

        String text = captured.toString(StandardCharsets.UTF_8);
        assertEquals(Optional.of(CliSurface.EXIT_USAGE), code,
                "混用是参数错：契约 §2 说这一档是 2，不许落成 0（0 会被脚本读成「跑过了」）// " + text);
        assertFalse(text.contains("version contract="),
                "混用的时候不许把版本表打出来：那是「用户要版本」这一意图的产物 // " + text);
        assertTrue(text.contains("不与启动期开关同时使用"),
                "人读那一句要留着，否则用户不知道是哪条参数不成立 // " + text);
    }

    /** 只给子命令、不给启动期开关时不受影响：这一档仍然正常执行（对照组）。 */
    @Test
    void aCleanSubcommandStillRuns() throws IOException {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

        Optional<Integer> code = CliSurface.dispatch(new String[] {"--version"}, out, out);

        String text = captured.toString(StandardCharsets.UTF_8);
        assertEquals(Optional.of(0), code, "单独一个 --version 仍是 0 // " + text);
        assertTrue(text.contains("version contract="), "这一档才是真的版本表 // " + text);
    }
}
