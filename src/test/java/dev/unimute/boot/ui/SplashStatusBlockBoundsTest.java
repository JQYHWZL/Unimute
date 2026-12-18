package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 状态块必须**贴左下角**：左边界 ≤ 16、下边界 ≥ 高度-16、与进度条不相交。
 *
 * <p>为什么单独一条判据而不复用 {@link BootProgress#rows()} 的「最后一行」：{@code rows()} 是自上而下的
 * 流水排版，加一行它就整体下移；而「左下角」是**由窗口高度决定**的位置，与上面有几行无关。混用会让
 * 「左下角」在某次加行之后悄悄跑掉，而那正是用户报的「位置不对」。
 *
 * <p>三条都配反例：把块挪到中间、挪出底边、压在进度条上，判据必须判红——否则它们可能是恒真的。
 */
class SplashStatusBlockBoundsTest {

    private static final List<int[]> SIZES = List.of(new int[] {560, 338}, new int[] {800, 500});

    @Test
    void theStatusBlockIsPinnedToTheBottomLeftCorner() {
        for (int[] size : SIZES) {
            Rectangle block = BootProgress.statusBlockBounds(size[0], size[1]);

            assertTrue(block.x <= 16, size[0] + "x" + size[1] + "：左边界必须贴着左边，实际 x=" + block.x);
            // 主导者作废了「离窗口底 ≤16px」（与「不压进度条」不能同时成立），现行判据是
            // 「块下边界 ≤ 进度条上沿 − 4」，见下面的 theStatusBlockNeverCrossesTheProgressBar。
            assertTrue(block.y + block.height >= size[1] - 80,
                    size[0] + "x" + size[1] + "：状态块必须落在底部那条带上，实际底边 " + (block.y + block.height));
            assertTrue(block.x >= 0 && block.y >= 0 && block.x + block.width <= size[0],
                    size[0] + "x" + size[1] + "：整块必须在窗口内，实际 " + block);
        }
    }

    @Test
    void theStatusBlockNeverCrossesTheProgressBar() {
        for (int[] size : SIZES) {
            Rectangle block = BootProgress.statusBlockBounds(size[0], size[1]);
            Rectangle bar = BootProgress.barBounds(size[0], size[1]);

            assertFalse(block.intersects(bar),
                    size[0] + "x" + size[1] + "：状态块 " + block + " 压在进度条 " + bar + " 上");
            assertTrue(block.y + block.height <= bar.y - 4,
                    size[0] + "x" + size[1] + "：状态块底边 " + (block.y + block.height)
                            + " 必须在进度条顶边 " + bar.y + " 之上至少 4px");
        }
    }

    /** 反例①：把块挪到屏幕中间——「贴左下角」那条必须判红。 */
    @Test
    void aBlockFloatingInTheMiddleIsJudgedAsNotPinned() {
        Rectangle middle = new Rectangle(200, 120, 300, 18);

        assertFalse(middle.x <= 16, "反例本身要成立：它确实不在左边");
        assertFalse(middle.y + middle.height >= 338 - 80, "反例本身要成立：它确实不在底部那条带上");
    }

    /** 反例②：把块挪到进度条那一格——不相交那条必须判红。 */
    @Test
    void aBlockSittingOnTheBarIsJudgedAsCrossing() {
        Rectangle bar = BootProgress.barBounds(560, 338);
        Rectangle onBar = new Rectangle(8, bar.y - 2, 520, 18);

        assertTrue(onBar.intersects(bar), "反例本身要成立，否则判据是空的");
    }
}
