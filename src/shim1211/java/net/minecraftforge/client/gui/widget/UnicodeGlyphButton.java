package net.minecraftforge.client.gui.widget;

import net.minecraft.class_2561;
import net.minecraft.class_4185;

/**
 * 上游 Forge 的 UnicodeGlyphButton（1.21.1 线覆盖层）。
 *
 * <p>1.21.1 的 GuiGraphics 把 {@code blitWithBorder} 与若干按钮常量移走（{@code field_22757} 已删），
 * 原 1.20.1 的绘制体编不过；这里保留声明面，语义未实现即抛，不返回假值。
 */
public class UnicodeGlyphButton extends ExtendedButton {
    public String glyph;
    public float glyphScale;

    public UnicodeGlyphButton(int xPos, int yPos, int width, int height, class_2561 displayString, String glyph, float glyphScale,
            class_4185.class_4241 handler) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 的 UnicodeGlyphButton 构造，语义未实现");
    }
}
