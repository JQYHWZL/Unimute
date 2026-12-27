package net.minecraftforge.client.gui.widget;

import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_4185;
import net.minecraft.class_2477;
import net.minecraft.class_2561;
import net.minecraft.class_5348;

public class ExtendedButton
extends class_4185 {
    public ExtendedButton(int xPos, int yPos, int width, int height, class_2561 displayString, class_4185.class_4241 handler) {
        this(xPos, yPos, width, height, displayString, handler, field_40754);
    }

    public ExtendedButton(int xPos, int yPos, int width, int height, class_2561 displayString, class_4185.class_4241 handler, class_4185.class_7841 createNarration) {
        super(xPos, yPos, width, height, displayString, handler, createNarration);
    }

    /** 上游 {@code ExtendedButton(Button.Builder)}：本编译视图的 class_4185 没有 Builder 构造器，带码拒绝。 */
    public ExtendedButton(class_4185.class_7840 builder) {
        super(0, 0, 0, 0, class_2561.method_43470(""), null, null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ExtendedButton(Button.Builder)：本编译视图的 class_4185 没有 Builder 构造器");
    }

    public void method_48579(class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
        class_310 mc = class_310.method_1551();
        int k = !this.field_22763 ? 0 : (this.method_25367() ? 2 : 1);
        guiGraphics.blitWithBorder(field_22757, this.method_46426(), this.method_46427(), 0, 46 + k * 20, this.field_22758, this.field_22759, 200, 20, 2, 3, 2, 2);
        class_5348 buttonText = mc.field_1772.ellipsize((class_5348)this.method_25369(), this.field_22758 - 6);
        guiGraphics.method_35719(mc.field_1772, class_2477.method_10517().method_30934(buttonText), this.method_46426() + this.field_22758 / 2, this.method_46427() + (this.field_22759 - 8) / 2, 0xFFFFFF);
    }
    // region forge1211gen net/minecraftforge/client/gui/widget/ExtendedButton
    public void renderWidget(net.minecraft.class_332 a0, int a1, int a2, float a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.widget.ExtendedButton#renderWidget(Lnet/minecraft/class_332;IIF)V");
    }
    // endregion forge1211gen
}
