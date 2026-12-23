package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.BootFailure;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 审③：判决行的 {@code subject=} 用**抛出处给的归属**，不用码名重算（2026-12-22）。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>接缝抛 {@code LaunchRefused} 时，异常对象上已经带着归属（加载器装配 / 单件制品 / 两件撞车 / 安装环境），
 * 那是抛出点拿着证据给的。入口此前把它丢掉，只拿码串去问 {@code BootJudgement.subjectOf}——那张表只认
 * {@code GAME_MAIN_THREW} 与崩溃码，其余一律 {@code host-loader}。于是「两件模组撞车」在判决行上被写成
 * 「加载器坏了」，玩家看不到是哪两件，排查的人去翻错的那一层。
 *
 * <h2>判据</h2>
 *
 * <p>两条方向都钉：给了归属就用归属（即使按码名算会给别的）；没给归属才回落到码名。
 * 只做前一条会让「回落那一路」变成没人看的分支，只做后一条则根本验不到这次的修法。
 */
class EntryVerdictSubjectFromHostTest {

    /** 宿主侧真实存在的一个码，但它不在 {@link BootCode} 里：按码名算只会给层归属 {@code host-loader}。 */
    private static final String HOST_CODE = "MIXIN_TARGET_MEMBER_UNRESOLVED";

    @Test
    void theSubjectComesFromTheThrowSiteWhenItHasOne() {
        List<String> lines = verdict(HOST_CODE, Optional.of("mod-conflict"));

        assertEquals("host-loader", BootJudgement.subjectOf(HOST_CODE),
                "前提不成立：这个码按码名算必须给出另一个值，否则这条用例分不出两种来源");
        String refusal = refusalLine(lines);
        assertTrue(refusal.contains("subject=mod-conflict"),
                "给出了归属就必须用归属（两件模组撞车不能被写成加载器坏了）：" + refusal);
        assertFalse(refusal.contains("subject=host-loader"),
                "按码名重算的那一路还在：归属被丢掉了：" + refusal);
    }

    @Test
    void withoutAnAttributionTheCodeTableStillAnswers() {
        List<String> lines = verdict(HOST_CODE, Optional.empty());

        assertTrue(refusalLine(lines).contains("subject=host-loader"),
                "没有归属可给时必须回落到码表，而不是留一格空的 subject：" + refusalLine(lines));
    }

    /** 机器行只有码与证据：归属改了，脚本按码取数的那一句不许跟着变。 */
    @Test
    void theMachineLineKeepsItsShape() {
        List<String> lines = verdict(HOST_CODE, Optional.of("mod-artifact"));

        List<String> machine = lines.stream().filter(line -> line.startsWith("UNIMUTE_LAUNCH_REFUSED")).toList();
        assertEquals(1, machine.size(), "机器行只许一条：" + lines);
        assertTrue(machine.get(0).contains("code=" + HOST_CODE), "机器行带的码不许变：" + machine.get(0));
        assertFalse(machine.get(0).contains("subject="), "机器行不是判决面，不许长出 subject：" + machine.get(0));
    }

    private static List<String> verdict(String code, Optional<String> subject) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        UnimuteEntry.printVerdict(out, BootFailure.Kind.REFUSED, code, subject, "两件模组撞车：a 与 b");
        return buffer.toString(StandardCharsets.UTF_8).lines().toList();
    }

    private static String refusalLine(List<String> lines) {
        return lines.stream().filter(line -> line.startsWith("refusal ")).findFirst()
                .orElseThrow(() -> new AssertionError("没有 refusal 判决行：" + lines));
    }
}
