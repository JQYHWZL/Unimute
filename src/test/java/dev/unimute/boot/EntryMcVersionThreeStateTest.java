package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * A5：{@code --version} 走三态，缺席哨兵不许进人看的字符串。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>{@code versionString(args)} 直接把 {@code valueAfter(args, "--version")} 的返回值括进标题，
 * 而那个返回值在开关缺席时是哨兵 {@code <absent>}。{@code --gameDir} 早已立了三态（有值 / 缺席 / 非法），
 * 版本这一格没有，于是同一份「内部标记」被当成版本号印在窗口标题与品牌串上：
 * {@code Unimute 0.1.0-beta1 (<absent>) - 55a81f89}。玩家读到的是一个不存在的版本。
 *
 * <p>修法与 {@code --gameDir} 同形：{@code mcVersionOf} 把「给了 / 没给 / 给了空值」分成三种事实，
 * 人看的串只由 {@link UnimuteEntry.McVersion#human()} 给，缺席那一格写 {@link BuildStamp#UNKNOWN}。
 */
class EntryMcVersionThreeStateTest {

    @Test
    void anAbsentVersionNeverLetsTheSentinelReachTheTitle() {
        String text = UnimuteEntry.versionString(new String[] {"--username", "dev", "--gameDir", "run"});

        assertFalse(text.contains(UnimuteEntry.ABSENT),
                "哨兵进了窗口标题/品牌串：玩家会把内部标记当成版本号。实际：" + text);
        assertFalse(text.contains("<"), "标题里出现了尖括号：" + text);
        assertTrue(text.contains("(" + BuildStamp.UNKNOWN + ")"),
                "没给 --version 时括注里要写一个玩家读得懂的词（unknown），实际：" + text);
    }

    @Test
    void aGivenVersionStillReachesTheTitle() {
        String text = UnimuteEntry.versionString(
                new String[] {"--version", "1.20.1", "--username", "dev", "--gameDir", "run"});

        assertTrue(text.contains("(1.20.1)"), "给了版本号就必须原样进标题：" + text);
        assertFalse(text.contains(UnimuteEntry.ABSENT), text);
    }

    /**
     * 三态必须真的分得开：缺席、留空是两件事（{@code --gameDir} 那一栏已经这么分了）。
     *
     * <p>只钉「都不含哨兵」不够——把两种「没有值」折成一档，本来可以用一轮排查区分的东西
     * 就再也分不出来了，而这正是三态存在的理由。
     */
    @Test
    void theThreeStatesAreDistinguishable() {
        UnimuteEntry.McVersion given = UnimuteEntry.mcVersionOf(new String[] {"--version", "1.20.1"});
        UnimuteEntry.McVersion absent = UnimuteEntry.mcVersionOf(new String[] {"--username", "dev"});
        UnimuteEntry.McVersion blank = UnimuteEntry.mcVersionOf(new String[] {"--version", ""});

        assertInstanceOf(UnimuteEntry.McVersion.Given.class, given);
        assertInstanceOf(UnimuteEntry.McVersion.Absent.class, absent);
        assertInstanceOf(UnimuteEntry.McVersion.Blank.class, blank);

        assertEquals("1.20.1", given.human(), "给了就原样给出来");
        assertNotEquals(absent.human(), blank.human(), "缺席与留空在人看的取值上也要分得开");
        for (UnimuteEntry.McVersion state : java.util.List.of(given, absent, blank)) {
            assertFalse(state.human().contains(UnimuteEntry.ABSENT),
                    "哨兵漏进了人看的取值：" + state);
        }
    }
}
