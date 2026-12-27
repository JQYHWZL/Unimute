package net.minecraftforge.client.gui.widget;

import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_4185;
import net.minecraft.class_2561;
import net.minecraft.class_5348;
import net.minecraft.class_5250;
import net.minecraftforge.client.gui.widget.ExtendedButton;

public class UnicodeGlyphButton
extends ExtendedButton {
    public String glyph;
    public float glyphScale;

    public UnicodeGlyphButton(int xPos, int yPos, int width, int height, class_2561 displayString, String glyph, float glyphScale, class_4185.class_4241 handler) {
        super(xPos, yPos, width, height, displayString, handler);
        this.glyph = glyph;
        this.glyphScale = glyphScale;
    }

    public void method_25394(class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (this.field_22764) {
            class_310 mc = class_310.method_1551();
            boolean bl = this.field_22762 = mouseX >= this.method_46426() && mouseY >= this.method_46427() && mouseX < this.method_46426() + this.field_22758 && mouseY < this.method_46427() + this.field_22759;
            int k = !this.field_22763 ? 0 : (this.method_25367() ? 2 : 1);
            guiGraphics.blitWithBorder(field_22757, this.method_46426(), this.method_46427(), 0, 46 + k * 20, this.field_22758, this.field_22759, 200, 20, 2, 3, 2, 2);
            class_5250 buttonText = this.method_25360();
            int glyphWidth = (int)((float)mc.field_1772.method_1727(this.glyph) * this.glyphScale);
            int strWidth = mc.field_1772.method_27525((class_5348)buttonText);
            int ellipsisWidth = mc.field_1772.method_1727("...");
            int totalWidth = strWidth + glyphWidth;
            if (totalWidth > this.field_22758 - 6 && totalWidth > ellipsisWidth) {
                buttonText = class_2561.method_43470((String)(mc.field_1772.method_1714((class_5348)buttonText, this.field_22758 - 6 - ellipsisWidth).getString().trim() + "..."));
            }
            strWidth = mc.field_1772.method_27525((class_5348)buttonText);
            totalWidth = glyphWidth + strWidth;
            guiGraphics.method_51448().method_22903();
            guiGraphics.method_51448().method_22905(this.glyphScale, this.glyphScale, 1.0f);
            guiGraphics.method_27534(mc.field_1772, (class_2561)class_2561.method_43470((String)this.glyph), (int)((float)(this.method_46426() + this.field_22758 / 2 - strWidth / 2) / this.glyphScale - (float)glyphWidth / (2.0f * this.glyphScale) + 2.0f), (int)(((float)this.method_46427() + (float)(this.field_22759 - 8) / this.glyphScale / 2.0f - 1.0f) / this.glyphScale), this.getFGColor());
            guiGraphics.method_51448().method_22909();
            guiGraphics.method_27534(mc.field_1772, (class_2561)buttonText, (int)((float)(this.method_46426() + this.field_22758 / 2) + (float)glyphWidth / this.glyphScale), this.method_46427() + (this.field_22759 - 8) / 2, this.getFGColor());
        }
    }
}
