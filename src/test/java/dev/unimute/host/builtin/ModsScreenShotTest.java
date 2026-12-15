package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * 模组屏的两张布局图：落进 {@code build/ui-shots}，CI 上传成 artifact {@code screenshot}。
 *
 * <p>图与 {@link ModsScreenChromeTest} 的断言读**同一份**数据（{@code ModsScreen.layout} / {@code widgetPlan} /
 * {@code FRAME} / 颜色常量），所以图不会和判据各说各话；但它是**无头 Java2D 渲的，不是实机 GL 帧**，
 * 图内也写着这一句。写成用例而不是一次性脚本：只要 {@code Test} 跑了，图就重新落一次，artifact 因此可复算。
 *
 * <p>为什么单独一个文件：批 342 已经把 {@code ModsScreenChromeTest} 登记进冻结清单，
 * 再往那个文件里加东西就是「改冻结文件」；图这一格是新能力，按仓库规矩新写文件。
 */
class ModsScreenShotTest {

    /** 两种真实窗口尺寸：截图那一档，与常见的大窗口（与布局断言同一组）。 */
    private static final List<int[]> SIZES = List.of(new int[] {854, 480}, new int[] {1280, 720});

    @Test
    void theScreenDrawsBothSizesIntoTheScreenshotDirectory() throws IOException {
        Path dir = Path.of(System.getProperty("unimute.ui.shots", "build/ui-shots"));
        Files.createDirectories(dir);
        for (int[] size : SIZES) {
            Path file = dir.resolve("mods-" + size[0] + "x" + size[1] + ".png");
            ModsScreenLayoutImage.render(size[0], size[1], file);
            assertTrue(Files.size(file) > 4096,
                    size[0] + "x" + size[1] + " 画出来的图只有 " + Files.size(file) + " 字节，等于什么都没画: " + file);
            BufferedImage drawn = ImageIO.read(file.toFile());
            assertNotNull(drawn, size[0] + "x" + size[1] + " 读不回来，PNG 写坏了: " + file);
            assertEquals(size[0], drawn.getWidth(), "图宽与窗口不一致: " + file);
            assertEquals(size[1], drawn.getHeight(), "图高与窗口不一致: " + file);
        }
    }
}

/**
 * 把这一屏画成 PNG：几何、层序、颜色全部取自 {@link ModsScreen} 本身，列表内容是按 6 件制品填的样例。
 *
 * <p><b>它不是实机 GL 帧</b>：按钮纹理、字体渲染与游戏内不同，图里也写着这一句。
 * 它证明的是「同一个窗口尺寸下，遮罩盖住了整屏、面板在按钮之下、每枚按钮都在自己的面板里」——
 * 与 {@code ModsScreenChromeTest} 的断言读同一份数据，所以图与判据不会各说各话。
 */
final class ModsScreenLayoutImage {

    /** 样例制品：真实内容来自加载报告，图里只要够画出两行文字。 */
    private static final String[] SAMPLE_MODS = {
        "touhou_little_maid-1.0.0-forge.jar",
        "create-0.5.1-forge.jar",
        "sodium-fabric-mc1.20.1-0.5.8.jar",
        "iris-mc1.20.1-1.6.5.jar",
        "jei-1.20.1-forge-15.2.0.27.jar",
        "journeymap-1.20.1-5.9.7-forge.jar",
    };

    private static final String FIXTURE_NOTE =
            "headless layout render of ModsScreen.layout/widgetPlan (fixture list) — not an in-game capture";

    private ModsScreenLayoutImage() {}

    static void render(int width, int height, Path file) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));

        // 屏下内容（代表「屏打开前留在帧缓冲里的像素」）：图上要能看出遮罩真的压住了它们。
        graphics.setPaint(new GradientPaint(0, 0, new Color(0x6E8CC8), 0, height, new Color(0x2C4022)));
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(new Color(0x9A9A9A));
        for (int y = height / 4; y < height * 3 / 4; y += 24) {
            graphics.fillRect(width / 3, y, 200, 20);
        }
        graphics.setColor(new Color(0xFFE9A0));
        graphics.drawString("(whatever was on screen before this screen opened)", 12, height / 2 - 6);

        ModsScreen.Layout layout = ModsScreen.layout(width, height, 9, 3);

        // 层序：遮罩 → 面板 → 控件 → 文字（与 ModsScreen.FRAME 同一份）。
        graphics.setColor(argb(ModsScreen.MASK_COLOR));
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(argb(ModsScreen.PANEL_COLOR));
        for (ModsScreen.Rect panel : layout.panels()) {
            graphics.fillRect(panel.left(), panel.top(), panel.width(), panel.height());
        }

        List<ModsScreen.RowSlot> slots = new ArrayList<>();
        int room = ModsScreen.visibleRows(layout.summary().top(), height);
        for (int index = 0; index < Math.min(SAMPLE_MODS.length, room); index++) {
            slots.add(new ModsScreen.RowSlot(index, SAMPLE_MODS[index]));
        }
        for (ModsScreen.Widget widget : ModsScreen.widgetPlan(layout, "A-Z",
                "Mods: 6/6 (gaps: 1)", 0, slots)) {
            drawWidget(graphics, widget);
        }

        graphics.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
        graphics.setColor(argb(ModsScreen.HEADLINE_COLOR));
        graphics.drawString("Search… (type to filter)", layout.search().left(), layout.search().top() + 8);
        graphics.drawString("Load report — summary", layout.detailPanel().left() + 8,
                layout.detailPanel().top() + 8);
        graphics.setColor(argb(ModsScreen.TEXT_COLOR));
        int lineY = layout.summary().top();
        for (String line : List.of("Loaded: 6/6 artifact(s)", "Artifacts with gaps: 1",
                "Capabilities the loader could not apply: 2", "Refused artifacts: 0", "",
                "touhou_little_maid — MIXIN_TARGET_CLASS_UNRESOLVED",
                "  clause=MIX-003 subject=class_1309 detail=…")) {
            lineY += 12;
            graphics.drawString(line, layout.detailPanel().left() + 8, lineY);
        }
        graphics.setColor(argb(ModsScreen.FOOTER_COLOR));
        graphics.drawString("Source: this launch's load report (same object as unimute-report.json) · Config",
                layout.footerText().left(), layout.footerText().top() + 8);
        graphics.drawString("unavailable: this loader has no per-mod config model yet",
                layout.footerText().left(), layout.footerText().top() + 20);

        graphics.setColor(new Color(0x30FF8040));
        graphics.drawString(FIXTURE_NOTE, 8, height - 3);
        graphics.dispose();
        ImageIO.write(image, "png", file.toFile());
    }

    private static void drawWidget(Graphics2D graphics, ModsScreen.Widget widget) {
        ModsScreen.Rect rect = widget.rect();
        graphics.setColor(new Color(0x6B6B6B));
        graphics.fillRect(rect.left(), rect.top(), rect.width(), rect.height());
        graphics.setColor(Color.BLACK);
        graphics.drawRect(rect.left(), rect.top(), rect.width() - 1, rect.height() - 1);
        graphics.setColor(Color.WHITE);
        if (widget.id().startsWith(ModsScreen.ID_ROW)) {
            graphics.drawString(fit(graphics, widget.label(), rect.width() - 6),
                    rect.left() + 3, rect.top() + 10);
            graphics.setColor(argb(ModsScreen.FOOTER_COLOR));
            graphics.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 9));
            graphics.drawString("forge · 1.20.1", rect.left() + 3, rect.top() + rect.height() - 5);
            graphics.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
            return;
        }
        int textWidth = graphics.getFontMetrics().stringWidth(widget.label());
        graphics.drawString(widget.label(), rect.left() + Math.max(1, (rect.width() - textWidth) / 2),
                rect.top() + (rect.height() + graphics.getFontMetrics().getAscent()) / 2 - 2);
    }

    private static String fit(Graphics2D graphics, String label, int maxWidth) {
        String cut = label;
        while (cut.length() > 1 && graphics.getFontMetrics().stringWidth(cut) > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut.equals(label) ? label : cut + "…";
    }

    /** 屏上的色值是 {@code 0xAARRGGBB}；没有 alpha 位的那几个（{@code 0xFFFFFF} 一类）按不透明算。 */
    private static Color argb(int value) {
        int opaque = (value & 0xFF000000) == 0 ? value | 0xFF000000 : value;
        return new Color(opaque, true);
    }
}
