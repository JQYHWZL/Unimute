package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 「Realms 劈不开」那条兜底分支的两种形态——**此前它在 `src/test` 里 0 命中，只在纸上**。
 *
 * <p>为什么这条不是外观问题：兜底路径唯一的用途就是「认不出 Realms 时按钮还能落在屏内、且不压住任何
 * 原版按钮」。它从未被走到过，也就从未被验过——第一次真走到它的时候，症状会是「玩家看不到 Mods 按钮」，
 * 而日志里一切正常（`install` 打过了、`children_after` 也涨了）。
 *
 * <p>两种形态各一条，互为反例：劈开 → 占 Realms 那一行的左半格；劈不开 → 退到 {@code Quit Game} 下面独占一行。
 */
class ModsButtonFallbackGeometryTest {

    /** Forge 47.4.28 的默认逻辑分辨率（427×240 缩放下实机日志里的那一种）。 */
    private static final int WIDTH = 427;

    private static final int HEIGHT = 240;

    /** 原版四行按钮的顶边：{@code y = h/4 + 48 + k*24}，每行 20 高。 */
    private static final int FIRST_ROW_Y = HEIGHT / 4 + 48;

    private static final int ROW_STEP = 24;

    @Test
    void splitRowPutsUsOnTheLeftHalfOfTheRealmsRow() {
        ModsButton.Placement placement = ModsButton.placementFor(true, WIDTH, HEIGHT);

        assertEquals(WIDTH / 2 - 100, placement.geometry().x(), "劈开时占 Realms 那一行的左半格");
        assertEquals(FIRST_ROW_Y + ROW_STEP * 2, placement.geometry().y(), "与 Realms 同一行（原版第三行）");
        assertEquals(98, placement.geometry().width());
        assertEquals(20, placement.geometry().height());
        assertEquals("realms-split", placement.row(), "日志里的 row= 必须说清走的是哪条路");
        assertEquals("Realms", placement.anchor());
    }

    @Test
    void refusedSplitFallsBackToItsOwnRowBelowQuit() {
        ModsButton.Placement placement = ModsButton.placementFor(false, WIDTH, HEIGHT);

        assertEquals(WIDTH / 2 - 100, placement.geometry().x());
        assertEquals(HEIGHT - 20, placement.geometry().y(),
                "兜底：Quit 那一行下面再放一行，且必须夹在屏内（不夹时这条会到 264、底部 284 掉出屏幕）");
        assertEquals("own-row", placement.row(), "日志里的 row= 必须能区分兜底");
        assertEquals("row3", placement.anchor());
    }

    /**
     * 兜底那一行不许压住任何一条原版按钮，也不许掉出屏幕。
     *
     * <p>这条是兜底存在的理由本身：劈不开时我们没动任何原版控件，那么唯一的失败形态就是「叠字/出界」。
     */
    @Test
    void fallbackRowOverlapsNoVanillaRowAndStaysOnScreen() {
        ModsButton.Placement placement = ModsButton.placementFor(false, WIDTH, HEIGHT);
        int top = placement.geometry().y();
        int bottom = top + placement.geometry().height();

        for (int row = 0; row < 4; row++) {
            int rowTop = FIRST_ROW_Y + row * ROW_STEP;
            int rowBottom = rowTop + 20;
            assertFalse(top < rowBottom && bottom > rowTop,
                    "兜底行 [" + top + "," + bottom + ") 与原版第 " + row + " 行 ["
                            + rowTop + "," + rowBottom + ") 相交");
        }
        assertTrue(bottom <= HEIGHT, "兜底行掉出屏幕了：bottom=" + bottom + " 屏幕高=" + HEIGHT);
    }

    /**
     * 劈开那一格与 Realms 自己那一格并排、不相交——这正是「我们的按钮被 Realms 盖住」那条症状的反证。
     */
    @Test
    void splitRowSitsBesideRealmsInsteadOfUnderIt() {
        ModsButton.Placement ours = ModsButton.placementFor(true, WIDTH, HEIGHT);
        int realmsX = WIDTH / 2 + 2;
        int realmsW = 98;

        assertTrue(ours.geometry().x() + ours.geometry().width() <= realmsX,
                "我们的右边界 " + (ours.geometry().x() + ours.geometry().width())
                        + " 越过了 Realms 的左边界 " + realmsX);
        assertEquals(4, realmsX - (ours.geometry().x() + ours.geometry().width()),
                "两格之间只该隔 Realms 自己的偏移（FORGE_ROW_RIGHT - FORGE_ROW_LEFT - 98 = 4）");
        assertEquals(realmsW, ours.geometry().width(), "两格等宽：劈开就是把一条 200 宽的按钮分成两格 98");
    }

    @Test
    void nonPositiveScreenIsRefusedInsteadOfGuessed() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ModsButton.placementFor(false, 0, HEIGHT));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ModsButton.placementFor(true, WIDTH, 0));
    }
}
