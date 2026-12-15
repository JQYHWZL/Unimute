package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 模组屏的「框」：遮罩层序、每枚控件落在视口里、落在某一块面板里、Tab 顺序与视觉顺序一致。
 *
 * <h2>修的是什么（用户截图报的两处）</h2>
 *
 * <p>① **没有背景遮盖**：面板直接压在残留像素上，世界/上一屏的按钮从两块面板之间那道 8px 缝里透出来，
 * 于是列表区中间浮着「半个可见的按钮」。判据不是看图，是 {@link #theMaskCoversTheWholeWindowAndIsPaintedFirst()}：
 * 遮罩矩形必须等于整屏，层序里遮罩在面板之前、面板在控件之前、控件在文字之前。
 *
 * <p>② **按钮被裁断**：底栏的 {@code Done} / {@code Open Folder} 用 {@code height - 26} 另算一遍 y，
 * 比底栏面板底（{@code height - 8}）多探 2px，下沿露出屏外的残留像素。
 * {@link #everyWidgetSitsOnAPanel()} 要求每枚控件**完整落在某一块面板里**，旧算式会当场红。
 *
 * <h2>两种尺寸各断言一次</h2>
 *
 * <p>854×480 与 1280×720：窗口高度变了，「按钮 y 是不是按窗口高度算」只有在小窗口上才会露出来。
 *
 * <h2>每条判据都配反例</h2>
 *
 * <p>只断言正例的判据可能从没分过类：所以旧算式（{@code height - 26}）、倒过来的层序、
 * 倒过来的 Tab 顺序各自都有一条「它必须被判违规」的断言。
 */
class ModsScreenChromeTest {

    /** 1.20.1 的字高与行距（{@code class_327#field_2000} = 9）。 */
    private static final int FONT_HEIGHT = 9;
    private static final int LINE_GAP = 3;

    /** 两种真实窗口尺寸：截图那一档，与常见的大窗口。 */
    private static final List<Size> SIZES = List.of(new Size(854, 480), new Size(1280, 720));

    private record Size(int width, int height) {
        @Override
        public String toString() {
            return width + "x" + height;
        }
    }

    /** 判据一：每枚控件（含列表行、底栏两枚）都完整落在视口内。 */
    @Test
    void everyWidgetStaysInsideTheWindow() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            for (List<ModsScreen.Widget> plan : plans(layout, size)) {
                for (ModsScreen.Widget widget : plan) {
                    ModsScreen.Rect rect = widget.rect();
                    assertTrue(rect.left() >= 0, size + " " + widget.id() + " 左边界越界: " + rect);
                    assertTrue(rect.top() >= 0, size + " " + widget.id() + " 上边界越界: " + rect);
                    assertTrue(rect.right() <= size.width(), size + " " + widget.id() + " 右边界越界: " + rect);
                    assertTrue(rect.bottom() <= size.height(), size + " " + widget.id() + " 下边界越界: " + rect);
                    assertTrue(rect.width() > 0 && rect.height() > 0,
                            size + " " + widget.id() + " 没有面积: " + rect);
                }
            }
        }
    }

    /** 判据二：每枚控件完整落在**某一块有底色的面板**里——跨在缝上的控件就是截图里那半个。 */
    @Test
    void everyWidgetSitsOnAPanel() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            for (List<ModsScreen.Widget> plan : plans(layout, size)) {
                for (ModsScreen.Widget widget : plan) {
                    assertTrue(onSomePanel(layout, widget.rect()),
                            size + " " + widget.id() + widget.rect() + " 不在任何面板里（会露在缝上）panels="
                                    + layout.panels());
                }
            }
            // 反例：修复前 Done 的 y 是 height - BUTTON_BOTTOM_GAP - BUTTON_HEIGHT 之外的另一种算法
            // （height - 26），下沿比底栏面板多探 2px。这条必须被判「不在面板里」，否则上面的判据是空的。
            ModsScreen.Rect old = new ModsScreen.Rect(layout.footer().left() + 6, size.height() - 26,
                    layout.footer().left() + 126, size.height() - 6);
            assertFalse(onSomePanel(layout, old),
                    size + " 旧算式算出的 Done " + old + " 竟然还在面板里——判据抓不到修复前那处裁断: panels="
                            + layout.panels());
        }
    }

    /** 判据三：遮罩等于整屏，且层序是「遮罩 → 面板 → 控件 → 文字」。 */
    @Test
    void theMaskCoversTheWholeWindowAndIsPaintedFirst() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            ModsScreen.Rect backdrop = layout.backdrop();
            assertEquals(new ModsScreen.Rect(0, 0, size.width(), size.height()), backdrop,
                    size + " 遮罩必须正好是整屏（差一行就是一道没压住的世界像素）");
            for (ModsScreen.Rect panel : layout.panels()) {
                assertTrue(inside(panel, backdrop), size + " 面板 " + panel + " 越出遮罩 " + backdrop);
            }
        }

        List<ModsScreen.Layer> frame = ModsScreen.FRAME;
        assertEquals(List.of(ModsScreen.Layer.MASK, ModsScreen.Layer.PANELS, ModsScreen.Layer.WIDGETS,
                ModsScreen.Layer.CONTENT), frame, "层序必须自下而上是 遮罩 → 面板 → 控件 → 文字");
        assertNull(ModsScreen.layerOrderViolation(frame), "正例被判违规: " + frame);

        // 反例三条：倒过来的层序、漏掉遮罩、没有面板就把控件画了。三条都必须被判违规。
        assertNotNull(ModsScreen.layerOrderViolation(
                List.of(ModsScreen.Layer.PANELS, ModsScreen.Layer.MASK)), "面板画在遮罩之前，判据没抓到");
        assertNotNull(ModsScreen.layerOrderViolation(
                List.of(ModsScreen.Layer.MASK, ModsScreen.Layer.WIDGETS, ModsScreen.Layer.CONTENT)),
                "没有面板就直接画控件（按钮会落在遮罩上），判据没抓到");
        assertNotNull(ModsScreen.layerOrderViolation(
                List.of(ModsScreen.Layer.WIDGETS, ModsScreen.Layer.MASK, ModsScreen.Layer.PANELS,
                        ModsScreen.Layer.CONTENT)), "控件先于遮罩，判据没抓到");
    }

    /** 判据四：Tab 顺序 = 视觉顺序（上→下）：排序按钮 → 摘要行 → 制品行 → Done → Open Folder。 */
    @Test
    void theTabOrderMatchesTheVisualOrder() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            List<ModsScreen.Widget> plan = plan(layout, size, visibleRows(layout, size));
            assertEquals(List.of(ModsScreen.ID_SORT, ModsScreen.ID_SUMMARY), ids(plan).subList(0, 2),
                    size + " Tab 第一站必须是搜索行右端的排序按钮（视觉最上一行）: " + ids(plan));
            assertEquals(List.of(ModsScreen.ID_DONE, ModsScreen.ID_OPEN_FOLDER),
                    ids(plan).subList(plan.size() - 2, plan.size()),
                    size + " 底栏两枚必须是最后两站: " + ids(plan));
            assertTrue(monotoneViolations(plan).isEmpty(),
                    size + " Tab 顺序与视觉顺序不一致（焦点会往回跳）: " + monotoneViolations(plan)
                            + " plan=" + ids(plan));

            // 反例：修复前的顺序（摘要 → 制品行 → 排序按钮 → Done → Open Folder）必须被判「往回跳」。
            List<ModsScreen.Widget> old = new ArrayList<>(plan);
            ModsScreen.Widget sort = old.remove(0);
            old.add(old.size() - 2, sort);
            assertFalse(monotoneViolations(old).isEmpty(),
                    size + " 旧顺序（排序按钮排在列表之后）竟然算单调: " + ids(old));
        }
    }

    /** 判据五：列表区与底栏不交叠，两块面板之间也不交叠。 */
    @Test
    void theFooterNeverOverlapsTheListArea() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            ModsScreen.Rect list = layout.list();
            ModsScreen.Rect footer = layout.footer();
            assertTrue(list.bottom() < footer.top(),
                    size + " 列表内容区下边界必须严格高于底栏上边界: list=" + list + " footer=" + footer);
            assertFalse(overlaps(list, footer), size + " 列表区与底栏交叠: " + list + " / " + footer);
            assertFalse(overlaps(layout.listPanel(), footer), size + " 列表面板与底栏面板交叠");
            assertFalse(overlaps(layout.detailPanel(), footer), size + " 详情面板与底栏面板交叠");
            assertFalse(overlaps(layout.listPanel(), layout.detailPanel()), size + " 两块面板交叠（中间没有缝了）");
            assertFalse(overlaps(layout.list(), layout.footerText()), size + " 列表区压到底栏说明文字上");

            for (int index = 0; index < visibleRows(layout, size); index++) {
                ModsScreen.Rect row = ModsScreen.rowRect(layout, 0, index);
                assertTrue(inside(row, layout.listPanel()), size + " 第 " + index + " 行越出列表面板: " + row);
                assertFalse(overlaps(row, footer), size + " 第 " + index + " 行压到底栏: " + row);
            }
        }
    }

    /** 判据六：底栏两枚按钮都在底栏面板里、互不重叠、不压说明文字，且离窗口边有边距。 */
    @Test
    void theBottomButtonsSitInsideTheFooter() {
        for (Size size : SIZES) {
            ModsScreen.Layout layout = layout(size);
            assertTrue(inside(layout.done(), layout.footer()),
                    size + " Done 必须完整落在底栏面板里: done=" + layout.done() + " footer=" + layout.footer());
            assertTrue(inside(layout.openFolder(), layout.footer()),
                    size + " Open Folder 必须完整落在底栏面板里: open=" + layout.openFolder());
            assertTrue(layout.done().right() < layout.openFolder().left(),
                    size + " 底栏两枚按钮不许重叠: " + layout.done() + " / " + layout.openFolder());
            assertTrue(layout.footerText().bottom() < layout.buttonsTop(),
                    size + " 底栏说明必须在按钮行之上: text=" + layout.footerText()
                            + " buttonsTop=" + layout.buttonsTop());
            assertTrue(layout.done().bottom() <= size.height() && layout.openFolder().bottom() <= size.height(),
                    size + " 底栏按钮不许画到窗口外");
            assertTrue(layout.done().bottom() < size.height(),
                    size + " 底栏按钮下沿必须留出窗口边（贴边就是被下沿裁断）: " + layout.done());
        }
    }

    // ---- 小工具 ----

    private static ModsScreen.Layout layout(Size size) {
        return ModsScreen.layout(size.width(), size.height(), FONT_HEIGHT, LINE_GAP);
    }

    private static int visibleRows(ModsScreen.Layout layout, Size size) {
        return ModsScreen.visibleRows(layout.summary().top(), size.height());
    }

    /** 两种行数都要过：空列表（0 行）与「一屏装满」。 */
    private static List<List<ModsScreen.Widget>> plans(ModsScreen.Layout layout, Size size) {
        return List.of(plan(layout, size, 0), plan(layout, size, visibleRows(layout, size)));
    }

    private static List<ModsScreen.Widget> plan(ModsScreen.Layout layout, Size size, int rows) {
        List<ModsScreen.RowSlot> slots = new ArrayList<>();
        int room = visibleRows(layout, size);
        for (int index = 0; index < Math.min(rows, room); index++) {
            slots.add(new ModsScreen.RowSlot(index, "artifact-" + index + ".jar"));
        }
        return ModsScreen.widgetPlan(layout, "A-Z", "Mods: 2/2 (gaps: 0)", 0, slots);
    }

    private static List<String> ids(List<ModsScreen.Widget> plan) {
        List<String> ids = new ArrayList<>();
        for (ModsScreen.Widget widget : plan) {
            ids.add(widget.id());
        }
        return ids;
    }

    /** Tab 顺序的判据：相邻两站的 y 不许往回走（相等可以：同一行的左右并排）。 */
    private static List<String> monotoneViolations(List<ModsScreen.Widget> plan) {
        List<String> violations = new ArrayList<>();
        for (int index = 1; index < plan.size(); index++) {
            ModsScreen.Widget previous = plan.get(index - 1);
            ModsScreen.Widget current = plan.get(index);
            if (current.rect().top() < previous.rect().top()) {
                violations.add(previous.id() + "(y=" + previous.rect().top() + ") → "
                        + current.id() + "(y=" + current.rect().top() + ")");
            }
        }
        return violations;
    }

    private static boolean onSomePanel(ModsScreen.Layout layout, ModsScreen.Rect rect) {
        for (ModsScreen.Rect panel : layout.panels()) {
            if (inside(rect, panel)) {
                return true;
            }
        }
        return false;
    }

    private static boolean inside(ModsScreen.Rect inner, ModsScreen.Rect outer) {
        return inner.left() >= outer.left() && inner.top() >= outer.top()
                && inner.right() <= outer.right() && inner.bottom() <= outer.bottom();
    }

    private static boolean overlaps(ModsScreen.Rect a, ModsScreen.Rect b) {
        return a.left() < b.right() && b.left() < a.right() && a.top() < b.bottom() && b.top() < a.bottom();
    }
}
