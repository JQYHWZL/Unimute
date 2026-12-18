package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import org.junit.jupiter.api.Test;

/**
 * 「字形没就绪就一行都不画」的判据，双向都验。
 *
 * <p>为什么不是「有没有中文字体」而是「这个字体此刻画不画得出这串字」：早期界面画 CJK 时资源还没读完，
 * 逻辑字体的 fallback 会画成方块字（tofu），而「后来变回来了」只说明字库没问题、是时序问题。
 * 所以闸门问的是**此刻**，未就绪就清空标签并记一次抑制。
 *
 * <p>两个方向缺一不可：只验「不可画时为 0」会让闸门退化成「永远不画」也算通过；
 * 只验「可画时大于 0」会让它退化成「永远画」也算通过。
 */
class SplashTextGateTest {

    /** 私用区码位：正常字体画不出它，用它保证「这一串此刻画不出来」。 */
    private static final String UNDRAWABLE = "\uE000\uE001";

    private static final Font FONT = new Font("Dialog", Font.PLAIN, 12);

    @Test
    void undrawableTextIsSuppressedInsteadOfDrawnAsTofu() {
        SplashTextGate gate = new SplashTextGate();

        String shown = gate.gate(FONT, UNDRAWABLE);

        assertEquals("", shown, "画不出就不许把原串交给标签（那就是方块字）");
        assertEquals(0, gate.draws(), "画不出时不许记成绘制");
        assertEquals(1, gate.suppressed(), "画不出要记一次抑制：『没画』与『没有这一行』必须能分开");
    }

    @Test
    void asciiTextIsDrawn() {
        SplashTextGate gate = new SplashTextGate();

        String shown = gate.gate(FONT, "phase 1/7");

        assertEquals("phase 1/7", shown);
        assertEquals(1, gate.draws(), "能画就必须画");
        assertEquals(0, gate.suppressed());
    }

    /**
     * 序列：先不可画、后变可画——第一次 0 次绘制 + 1 次抑制，第二次补上一次绘制。
     *
     * <p>这条钉的是「抑制不是永久的」：字形就绪之后必须恢复，否则玩家整场启动都看不到那一行。
     */
    @Test
    void suppressionIsPerAttemptAndRecoversWhenTextBecomesDrawable() {
        SplashTextGate gate = new SplashTextGate();
        assertEquals("", gate.gate(FONT, UNDRAWABLE));
        assertEquals(0, gate.draws());
        assertEquals(1, gate.suppressed());

        assertEquals("ok", gate.gate(FONT, "ok"));
        assertEquals(1, gate.draws(), "字形就绪后必须恢复绘制");
        assertEquals(1, gate.suppressed(), "上一格的抑制记录不许被这次绘制抹掉");
    }

    /** 空串不构成一次绘制，也不记抑制：清空标签是常规动作，不是被拦下的绘制。 */
    @Test
    void clearingALabelIsNeitherADrawNorASuppression() {
        SplashTextGate gate = new SplashTextGate();

        assertEquals("", gate.gate(FONT, ""));
        assertEquals("", gate.gate(FONT, null));

        assertEquals(0, gate.draws());
        assertEquals(0, gate.suppressed());
    }

    /** 判据本身是纯函数：同一个字体同一串给定，答案不受调用次数影响。 */
    @Test
    void theJudgementItselfIsPure() {
        assertFalse(BootProgress.canDrawText(FONT, UNDRAWABLE));
        assertTrue(BootProgress.canDrawText(FONT, "abc"));
        assertFalse(BootProgress.canDrawText(FONT, ""), "空串不算画得出");
    }
}
