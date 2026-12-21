package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * A2：兜底证据里「在哪一段抛的」必须由调用点给事实，不许在兜底层写死。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>兜底只有一句写死的「在确定 gameDir 之前抛出」，而同一方法还要接住两条<b>确定之后</b>的路径：
 * 启动进度窗口的获取与收尾（{@code BootProgress.open} 与其 {@code close()}）、以及换皮那一步的运行期异常
 * （{@code UI_EARLY_TEXT_NOT_ASCII} 这类我们自己的判据炸了的情形）。于是同一份日志里同一句话
 * 描述两件相反的事——而这句话存在的唯一理由就是让人不再去猜。
 *
 * <p>修法是把事实变成参数：{@link UnimuteEntry#fallbackDetail} 只负责拼，{@code STAGE_BEFORE_…}
 * 与 {@code STAGE_AFTER_…} 各自由知道事实的那一处调用点给。用例钉两件事：两个事实不同；
 * 拼出来的串只用调用点给的那一句——把写死的句子放回去，这条立刻红。
 */
class EntryFallbackStageTest {

    private static final String[] ARGS = {"--headless", "--version", "1.20.1", "--gameDir", "run"};

    @Test
    void theTwoStagesAreDifferentFacts() {
        assertNotEquals(UnimuteEntry.STAGE_BEFORE_GAME_DIRECTORY, UnimuteEntry.STAGE_AFTER_GAME_DIRECTORY,
                "两个阶段必须是两句不同的事实，否则「由调用点传入」等于没传");
    }

    @Test
    void theFallbackEvidenceUsesTheStageItsCallerSupplied() {
        Throwable broken = new IllegalStateException("boom");

        String before = UnimuteEntry.fallbackDetail(
                broken, UnimuteEntry.STAGE_BEFORE_GAME_DIRECTORY, ARGS, "缺席");
        String after = UnimuteEntry.fallbackDetail(
                broken, UnimuteEntry.STAGE_AFTER_GAME_DIRECTORY, ARGS, "C:/saves/demo");

        assertTrue(before.contains(UnimuteEntry.STAGE_BEFORE_GAME_DIRECTORY),
                "确定之前那一档要写出事实：" + before);
        assertTrue(after.contains(UnimuteEntry.STAGE_AFTER_GAME_DIRECTORY),
                "确定之后那一档要写出它自己的事实：" + after);
        assertFalse(after.contains(UnimuteEntry.STAGE_BEFORE_GAME_DIRECTORY),
                "gameDir 已确定的证据里出现了「在确定 gameDir 之前抛出」——"
                        + "旧写法把这一句写死在兜底层，两条确定之后的路径都被描述成相反的事：" + after);
        assertTrue(after.contains("C:/saves/demo"), "落点也要带上，否则不知道证据写去哪：" + after);
    }
}
