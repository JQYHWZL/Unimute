package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import org.junit.jupiter.api.Test;

/**
 * 加载屏文字**一律 ASCII**，两向都验。
 *
 * <p>为什么不是「字体画不画得出」为止损：实机证据是 `splash-text suppressed=0` 而屏幕上仍是一片方块——
 * 那个字体声称有字形、渲染出来却是豆腐块。所以判据从「检测」改成「根治」：加载屏这一层根本不许出现 CJK，
 * 中文只出现在字体确实可用之后的界面（Mods 屏、报错屏），那些仍走 {@link SplashTextGate#canDrawText}。
 *
 * <p>两向：中文行必须被改写成 ASCII 且仍然显示；ASCII 行必须原样通过（不许被折叠或丢字）。
 */
class SplashTextGateTest {

    private static final Font FONT = new Font("Dialog", Font.PLAIN, 12);

    /** 一行典型的中文状态：加载屏早期真实会出现的那种。 */
    private static final String CHINESE = "阶段 3/7 · 字节码注入 · 模组=0 · 12s";

    @Test
    void aChineseLineIsRewrittenToAsciiAndStillShown() {
        SplashTextGate gate = new SplashTextGate();

        String shown = gate.textFor(FONT, CHINESE);

        assertTrue(shown.chars().allMatch(code -> code < 128), "加载屏这一层不许出现非 ASCII：" + shown);
        assertFalse(shown.isBlank(), "改写成 ASCII 之后仍必须显示（不许退回「不画」那一档）");
        assertTrue(shown.contains("3/7"), "数字与结构要留下，玩家还得看得懂进度：" + shown);
        assertEquals(1, gate.transliterated(), "换过一次写法就要记一次账");
    }

    @Test
    void anAsciiLinePassesThroughUnchanged() {
        SplashTextGate gate = new SplashTextGate();

        String shown = gate.textFor(FONT, "phase 3/7 - inject - mods=0 - 12s");

        assertEquals("phase 3/7 - inject - mods=0 - 12s", shown, "ASCII 行不许被折叠或丢字");
        assertEquals(0, gate.transliterated());
        assertEquals(1, gate.draws(), "ASCII 行是画出来的，记在 draws 上");
    }

    /** 纯中文（一个 ASCII 字符都没有）也必须留下可读占位，而不是空行或方块。 */
    @Test
    void aLineWithNoAsciiAtAllBecomesAReadablePlaceholder() {
        String shown = SplashTextGate.asciiOf("读不出来");

        assertFalse(shown.isBlank());
        assertEquals("?", shown, "整行没有 ASCII 时就一个字面占位，玩家知道这行存在");
    }

    /** 空值清空标签且不记账：清空不是一次改写。 */
    @Test
    void clearingALabelIsNeitherADrawNorATransliteration() {
        SplashTextGate gate = new SplashTextGate();

        assertEquals("", gate.textFor(FONT, ""));
        assertEquals("", gate.textFor(FONT, null));
        assertEquals(0, gate.transliterated());
    }

    /** 判据本身仍是纯函数，供中文界面（Mods 屏 / 报错屏）继续使用。 */
    @Test
    void theDrawabilityJudgementStaysAvailableForChineseScreens() {
        assertTrue(BootProgress.canDrawText(FONT, "abc"), "ASCII 必须判得出");
        assertFalse(BootProgress.canDrawText(FONT, ""), "空串不算画得出");
        assertFalse(BootProgress.canDrawText(null, "abc"), "没有字体就不算画得出");
    }
}
