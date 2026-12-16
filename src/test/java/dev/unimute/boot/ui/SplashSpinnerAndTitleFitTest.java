package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 启动屏的两件版面判据（D-1）：**转圈不许与任何一行文字相交**，标题超宽要省略而不是被硬裁。
 *
 * <h2>修的是什么</h2>
 *
 * <p>用户报「界面顶层那个版本号一闪一闪」。取证结论：标题标签是透明的，而转圈此前画在
 * {@code (getWidth()-74, 26, 34, 34)}——**正落在标题行矩形 {@code (32, 26, 496, 32)} 里**，
 * 每 60 ms 转 12°，于是弧从文字背后扫过；串越长越明显（长串被硬裁到 {@code x=528}，压进弧区 {@code 486..520}）。
 *
 * <p>两条判据都写成**几何断言**，不靠看图：
 *
 * <ol>
 *   <li>{@link BootProgress#spinBounds} 与 {@code BootProgress.rows()} 的每一行都不相交、且整块在窗口内；</li>
 *   <li>{@link BootProgress#fitTitle} 给出的串宽度 {@code <= avail}、以 {@code "..."} 结尾，且放得下时原样返回。</li>
 * </ol>
 *
 * <p>两条都配反例：旧弧框 {@code (486,26,34,34)} 必须被判「与标题行相交」；而放得下的短串必须**不带**省略号
 * （否则「省略」会变成对正常版的截断）。
 */
class SplashSpinnerAndTitleFitTest {

    /** 真实窗口尺寸：宽由 {@code MARGIN_X*2 + CONTENT_WIDTH} 算出，高由最后一行加底部留白算出。 */
    private static final int WINDOW_WIDTH = 560;
    private static final int WINDOW_HEIGHT = 338;

    private static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 22);

    @Test
    void theSpinnerNeverCrossesATextRow() {
        Rectangle spin = BootProgress.spinBounds(WINDOW_WIDTH, WINDOW_HEIGHT);
        List<Rectangle> rows = BootProgress.rows();
        for (int index = 0; index < rows.size(); index++) {
            Rectangle row = rows.get(index);
            assertFalse(spin.intersects(row),
                    "转圈 " + spin + " 与第 " + index + " 行 " + row + " 相交——弧会从文字背后扫过，"
                            + "那就是用户看到的「一闪一闪」");
        }
        assertTrue(spin.x >= 0 && spin.y >= 0
                        && spin.x + spin.width <= WINDOW_WIDTH && spin.y + spin.height <= WINDOW_HEIGHT,
                "转圈必须整块在窗口内: " + spin + " window=" + WINDOW_WIDTH + "x" + WINDOW_HEIGHT);
        Rectangle last = rows.get(rows.size() - 1);
        assertTrue(spin.y >= last.y + last.height,
                "转圈必须在最后一行文字之下（最后一行底边 " + (last.y + last.height) + "，转圈顶边 " + spin.y + "）");
    }

    @Test
    void theOldSpinnerBoxIsStillJudgedAsCrossingTheTitleRow() {
        // 修复前那一格：正是它与标题行相交，才让弧从版本串背后扫过。这条反例保证上面的判据不是空的。
        Rectangle old = new Rectangle(WINDOW_WIDTH - 74, 26, 34, 34);
        Rectangle titleRow = BootProgress.rows().get(0);
        assertTrue(old.intersects(titleRow),
                "旧弧框 " + old + " 与标题行 " + titleRow + " 竟然不相交——那上面的判据就分不出对错");
        // 而且新的那一格必须与它不同位置（否则等于没挪）。
        assertFalse(old.equals(BootProgress.spinBounds(WINDOW_WIDTH, WINDOW_HEIGHT)),
                "转圈还画在原来那一格，等于没修");
    }

    @Test
    void aTooLongTitleIsEllipsizedInsteadOfHardCut() {
        int available = BootProgress.rows().get(0).width;
        String longVersion = "Unimute 0.0.0-unversioned (1.20.1) - unknown"
                + " / no packaged version or build stamp";
        String fitted = BootProgress.fitTitle(longVersion, TITLE_FONT, available);
        assertTrue(BootProgress.textWidth(TITLE_FONT, fitted) <= available,
                "省略之后仍然超宽（JLabel 还是会硬裁）: fitted=\"" + fitted + "\"");
        assertTrue(fitted.endsWith("..."), "被裁过的串必须画出来「这里砍了」: " + fitted);
        assertFalse(fitted.equals(longVersion), "超宽的串不可能原样返回: " + fitted);
        assertTrue(BootProgress.textWidth(TITLE_FONT, longVersion) > available,
                "前提不成立：这条串本来就放得下，那这条用例没在测「超宽」");
    }

    @Test
    void aTitleThatFitsIsReturnedUnchanged() {
        int available = BootProgress.rows().get(0).width;
        // 字体随平台变（CI 是 Linux、本机是 Windows），所以「放得下」不能靠写死的 px 或写死的串：
        // 用实现自己那把尺子把候选串收到放得下为止，再断言「放得下 ⇒ 原样返回」。
        String candidate = "Unimute 0.1.0-beta1 (1.20.1) - 4647b884";
        String fitting = candidate;
        while (BootProgress.textWidth(TITLE_FONT, fitting) > available && fitting.length() > 1) {
            fitting = fitting.substring(0, fitting.length() - 1);
        }
        assertTrue(BootProgress.textWidth(TITLE_FONT, fitting) <= available,
                "收不出一个放得下的串（avail=" + available + "）: " + fitting);
        assertEquals(fitting, BootProgress.fitTitle(fitting, TITLE_FONT, available),
                "放得下就必须原样返回：省略只能用于超宽，不许把正常版砍掉");
    }
}
