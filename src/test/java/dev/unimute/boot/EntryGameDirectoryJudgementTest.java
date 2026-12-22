package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.BootFailure;
import org.junit.jupiter.api.Test;

/**
 * D1／D2／D4 的判据：{@code --gameDir} 只有**一处**判据，退出码只有**一张**表。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>入口当时是这么拿游戏目录的：{@code Path.of(valueAfter(args, "--gameDir"))}，而 {@code valueAfter}
 * 在开关缺席时返回哨兵 {@code <absent>}。两条后果都实测过：
 *
 * <ul>
 *   <li>Windows：{@code <} 不是合法路径字符 → {@code InvalidPathException} 从 {@code run} 漏出去 →
 *       兜底把它记成「加载器崩溃 {@code 3}」，而真相只是「命令行没给 --gameDir」；</li>
 *   <li>POSIX：{@code <absent>} 是合法文件名 → 游戏目录变成一个**真实相对目录**，崩溃记录、报告、
 *       玩家页全写进那里，谁也不知道证据到底落在哪。</li>
 * </ul>
 *
 * <p>同一件事还有第三个出处：{@code refuseBeforeRun} 自己再判一次「解析出来了没有」，于是
 * 「给了、只是非法」也被写成「连 --gameDir 都没解析出来」——一句话在同一份日志里描述两件相反的事。
 */
class EntryGameDirectoryJudgementTest {

    /** 契约 §2 的第三档：加载器自身崩溃。 */
    private static final int EXIT_CRASHED = 3;

    /**
     * 证据来源那一半：{@link UnimuteEntry#valueAfter} 在缺席时给的就是 {@link UnimuteEntry#ABSENT}。
     *
     * <p>这条用例专门防「哨兵被改成两个」：造哨兵的地方与判哨兵的地方共用一个常量，改了一处而没改另一处，
     * 这里先红，而不是等到某台机器上把 {@code <newabsent>} 当成一条真实路径。
     */
    @Test
    void theAbsentSentinelHasExactlyOneSpelling() {
        assertEquals(UnimuteEntry.ABSENT, UnimuteEntry.valueAfter(new String[] {}, "--gameDir"),
                "缺席时 valueAfter 必须给出同一个常量，否则判据与生产者会各拿一个哨兵");
        assertEquals(UnimuteEntry.ABSENT,
                UnimuteEntry.valueAfter(new String[] {"--gameDir"}, "--gameDir"),
                "开关在末位（没有值）也是缺席：不许把开关名自己当成值");
    }

    /**
     * 没给就是没给：三种缺席形态都必须是 {@code Absent}，而不是一条路径。
     *
     * <p>并且**原文要留在证据里**（{@code Absent(String value)}）：产品在两处拿它说话——
     * 拒绝明细里的「读到的值=&lt;…&gt;」与兜底证据里的「缺席（读到的值=&lt;…&gt;）」。
     * 三态把「没这个开关」「开关在末位没有值」「值就是哨兵本身」记成同一句话，读者就又分不清了。
     * 把 {@code value} 丢掉（或让它恒为空串）时这条红。
     */
    @Test
    void anAbsentGameDirectoryIsNotAPath() {
        UnimuteEntry.GameDirectory missingFlag =
                UnimuteEntry.gameDirectoryOf(new String[] {"--username", "dev"});
        UnimuteEntry.GameDirectory.Absent absent = assertInstanceOf(UnimuteEntry.GameDirectory.Absent.class,
                missingFlag, "没有 --gameDir 时不许给出任何路径");
        assertEquals(UnimuteEntry.ABSENT, absent.value(),
                "缺席时读到的原文就是哨兵本身，证据里要原样说出来");

        UnimuteEntry.GameDirectory.Absent sentinel = assertInstanceOf(UnimuteEntry.GameDirectory.Absent.class,
                UnimuteEntry.gameDirectoryOf(new String[] {"--gameDir", UnimuteEntry.ABSENT}),
                "哨兵不是路径：旧写法把它交给 Path.of，POSIX 上会得到一个真实相对目录");
        assertEquals(UnimuteEntry.ABSENT, sentinel.value(), "显式写了哨兵也要原样记下来");

        UnimuteEntry.GameDirectory.Absent blank = assertInstanceOf(UnimuteEntry.GameDirectory.Absent.class,
                UnimuteEntry.gameDirectoryOf(new String[] {"--gameDir", "  "}),
                "空白值同样是缺席");
        assertEquals("  ", blank.value(),
                "空白与「没给」是两件事：证据里要能看出命令行确实给了一个全空白的值");
    }

    @Test
    void aGivenPathComesBackAsGiven() {
        UnimuteEntry.GameDirectory resolved = UnimuteEntry.gameDirectoryOf(
                new String[] {"--gameDir", "saves", "--username", "dev"});
        UnimuteEntry.GameDirectory.Given given = assertInstanceOf(UnimuteEntry.GameDirectory.Given.class,
                resolved, "给了合法路径就该原样带回来");
        assertEquals("saves", given.path().toString());
    }

    /**
     * D2 的根落在**两档给的不是同一个码**上：给了但非法 ⇒ 参数错那一档（{@code USAGE}），
     * 没给 ⇒ 游戏目录缺失那一档（{@code GAME_DIRECTORY_MISSING}）。旧写法把两者折成一个
     * {@code Optional.empty()}，调用方只能再猜一次，猜的结果就是把「给了、只是非法」写成
     * 「连 --gameDir 都没解析出来」——一句话在同一份日志里描述两件相反的事。
     *
     * <h2>这条用例钉的是哪一面</h2>
     *
     * <p><b>码的分叉</b>：非法那一档不许落到「没有游戏目录」那个码上，且拒绝里带着命令行给的原文。
     * 拒绝的**类型**（{@code BootRefusal}）与「判据点自己不打印」由 {@code EntryUnparsablePathRefusesTest}
     * 钉——那两条不在本文件里重写一遍（同一事实两处维护，迟早一处退回旧写法另一处还绿着）。
     *
     * <p><b>输入为什么是 NUL</b>：{@code a<b} 只在 Windows 非法，CI 跑在 Linux 上，它是合法相对路径，
     * 这条因此恒 SKIPPED——覆盖写在注释里而没有写在 CI 里。NUL 在 Windows 与 POSIX 上都不是合法路径字符。
     */
    @Test
    void anUnparsableValueKeepsItsOriginalText() {
        String illegal = "a\u0000b";
        assertEquals(illegal, UnimuteEntry.valueAfter(new String[] {"--gameDir", illegal}, "--gameDir"),
                "先确认这一档是「给了值」：原样读回来的是命令行里那一串，不是缺席哨兵");
        BootRefusal refusal = assertThrows(BootRefusal.class,
                () -> UnimuteEntry.gameDirectoryOf(new String[] {"--gameDir", illegal}),
                "非法路径必须是一条拒绝，不许并进「没给」、也不许悄悄返回一个值");
        assertEquals(BootCode.USAGE, refusal.code(), "非法路径是参数错那一档的码");
        assertNotEquals(BootCode.GAME_DIRECTORY_MISSING.text(), refusal.code(),
                "「给了、只是非法」与「连 --gameDir 都没解析出来」必须是两个码：折成一个，玩家就分不清该改哪一处");
        assertTrue(refusal.detail().contains(illegal), "原文要原样留着，拒绝时贴给人看: " + refusal.detail());
        assertFalse(refusal.detail().isBlank(), "拒绝必须带证据: " + refusal.detail());
    }

    /**
     * D4：退出码只有一张表——参数错 {@code 2}、拒绝 {@code 1}、崩溃 {@code 3}。
     *
     * <p>旧写法是 {@code kind == CRASHED ? 3 : 1}，参数错被压成 {@code 1}，与契约 §2 和
     * {@link BootJudgement#exitCodeOf} 都冲突。
     */
    @Test
    void theExitCodeTableSeparatesArgumentsFromRefusals() {
        assertEquals(BootMain.EXIT_USAGE,
                UnimuteEntry.verdictExit(BootFailure.Kind.REFUSED, BootCode.USAGE.text()),
                "参数错是 2：与「带码拒绝」是两种剧情，压成 1 之后脚本分不出谁是谁");
        assertEquals(BootMain.EXIT_REFUSED,
                UnimuteEntry.verdictExit(BootFailure.Kind.REFUSED, BootCode.GAME_DIRECTORY_MISSING.text()),
                "没有游戏目录是拒绝：1");
        assertEquals(EXIT_CRASHED,
                UnimuteEntry.verdictExit(BootFailure.Kind.CRASHED, BootCode.USAGE.text()),
                "崩了就是 3，不管手上的码是什么——崩溃不许被码表折成拒绝");
        assertTrue(UnimuteEntry.isUsage(BootCode.USAGE.text()), "USAGE 走「参数错」那一档");
        assertFalse(UnimuteEntry.isUsage(BootCode.GAME_DIRECTORY_MISSING.text()),
                "没有游戏目录不是参数错：它是带码拒绝");
    }
}
