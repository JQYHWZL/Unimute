package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 状态块与「最近发生了什么」那一列的两条版面判据：**不许压进度条、不许与品牌行叠字、整块在窗口内**。
 *
 * <p>几何一律取自 {@link BootProgress#rows()} 与 {@link BootProgress#barBounds}——摆放与验收共用同一份，
 * 两处各算一份的话，坐标一动这条断言就变成空话（转圈压标题那次就是这么来的）。
 *
 * <p>每种断言都配一条**反例**：把块挪到进度条上、挪出窗口，判据必须判红，否则它可能是一条恒真断言。
 */
class SplashStatusBlockGeometryTest {

    /** 真实窗口：宽 = {@code MARGIN_X*2 + CONTENT_WIDTH}；高 = 最后一行底边 + 底部留白。 */
    private static final List<int[]> SIZES = List.of(new int[] {560, 338}, new int[] {800, 500});

    @Test
    void theStatusBlockNeverCrossesTheProgressBarAndStaysInsideTheWindow() {
        for (int[] size : SIZES) {
            int width = size[0];
            int height = size[1];
            Rectangle status = BootProgress.rows().get(BootProgress.statusRowIndex());
            Rectangle bar = BootProgress.barBounds(width, height);

            assertFalse(status.intersects(bar),
                    width + "x" + height + "：状态块 " + status + " 压在进度条 " + bar + " 上");
            assertTrue(status.y + status.height <= bar.y,
                    width + "x" + height + "：状态块底边 " + (status.y + status.height)
                            + " 必须落在进度条顶边 " + bar.y + " 之上");
            assertTrue(status.x >= 0 && status.y >= 0
                            && status.x + status.width <= width && status.y + status.height <= height,
                    width + "x" + height + "：状态块必须整块在窗口内，实际 " + status);
        }
    }

    @Test
    void theStatusBlockStartsAtTheSameLeftOriginAsTheBrandRow() {
        Rectangle brand = BootProgress.rows().get(0);
        Rectangle status = BootProgress.rows().get(BootProgress.statusRowIndex());

        assertEquals(brand.x, status.x, "状态块与品牌行必须同一起点（左对齐），实际 " + status + " vs " + brand);
        assertFalse(status.intersects(brand), "状态块不许与品牌行叠字");
        assertTrue(status.y > brand.y + brand.height, "状态块在品牌行之下，实际 " + status + " vs " + brand);
    }

    /**
     * 状态块是**最后一行**、紧贴进度条之上：这就是「左下角」的可判定形态。
     *
     * <p>判据写成「它是 rows() 的最后一行，且与进度条之间只隔一小段留白」——不钉具体像素，
     * 版面整体上下移动时这条仍然成立；而「夹在中间」的旧版面会立刻判红（那一版它在第 9 行、离进度条 70px）。
     */
    @Test
    void theStatusBlockSitsAtTheBottomLeftJustAboveTheBar() {
        List<Rectangle> rows = BootProgress.rows();
        Rectangle status = rows.get(BootProgress.statusRowIndex());
        Rectangle last = rows.get(rows.size() - 1);

        assertEquals(last, status, "状态块必须是最后一行（旧版面里它在统计之上，不是左下角）");
        Rectangle bar = BootProgress.barBounds(560, 338);
        int gap = bar.y - (status.y + status.height);
        assertTrue(gap >= 0 && gap <= 20,
                "状态块底边到进度条顶边的留白应当很小（这是『紧贴条上方』的形态），实际 " + gap + "px");
    }

    /** 反例：把状态块挪到进度条那一格，上面两条断言必须判红——否则它们是恒真的。 */
    @Test
    void aStatusBlockSittingOnTheBarIsJudgedAsCrossing() {
        Rectangle bar = BootProgress.barBounds(560, 338);
        Rectangle misplaced = new Rectangle(bar.x, bar.y - 2, bar.width, 18);

        assertTrue(misplaced.intersects(bar), "这条反例本身要成立，否则判据是空的");
        assertFalse(misplaced.y + misplaced.height <= bar.y);
    }

    /** 反例：整块推出窗口底边的情况必须能被「整块在窗口内」那条判据抓住。 */
    @Test
    void aStatusBlockPushedBelowTheWindowIsJudgedAsOutside() {
        int height = 338;
        Rectangle outside = new Rectangle(32, height - 4, 496, 18);

        assertFalse(outside.y + outside.height <= height, "这条反例本身要成立");
    }

    /**
     * 滚动追加：容量 4、连加 8 条 → 恒为 4 条、尾是第 8 条、首是第 5 条。
     *
     * <p>钉的是「丢最早的」而不是「满了清空」：清空会让玩家读到一整块空白，而滚动只丢历史。
     */
    @Test
    void appendLineKeepsTheMostRecentLinesAndDropsTheOldest() {
        List<String> lines = List.of();
        for (int index = 1; index <= 8; index++) {
            lines = BootProgress.appendLine(lines, "line-" + index, 4);
            assertEquals(Math.min(index, 4), lines.size(), "第 " + index + " 次追加后长度不对：" + lines);
        }
        assertEquals(List.of("line-5", "line-6", "line-7", "line-8"), lines,
                "容量 4 时必须留下最近四条，且顺序不变");
    }

    @Test
    void appendLineWithZeroCapacityYieldsAnEmptyListInsteadOfUnboundedGrowth() {
        assertEquals(List.of(), BootProgress.appendLine(List.of("a"), "b", 0));
    }
}
