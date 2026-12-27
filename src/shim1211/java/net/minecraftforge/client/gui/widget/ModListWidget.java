package net.minecraftforge.client.gui.widget;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Objects;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_350;
import net.minecraft.class_4280;
import net.minecraft.class_2477;
import net.minecraft.class_2561;
import net.minecraft.class_5348;
import net.minecraft.class_5250;
import net.minecraft.class_2960;
import net.minecraft.class_5481;
import net.minecraft.class_3544;
import net.minecraftforge.client.gui.ModListScreen;
import net.minecraftforge.common.util.MavenVersionStringHelper;
import net.minecraftforge.fml.VersionChecker;
import net.minecraftforge.forgespi.language.IModInfo;

public class ModListWidget
extends class_4280<ModListWidget.ModEntry> {
    private static final class_2960 VERSION_CHECK_ICONS = class_2960.method_60655("forge", "textures/gui/version_check_icons.png");
    private final int listWidth;
    private final ModListScreen parent;

    private static String stripControlCodes(String value) {
        return class_3544.method_15440((String)value);
    }

    public ModListWidget(ModListScreen parent, int listWidth, int top, int bottom) {
        super(parent.getMinecraftInstance(), listWidth, parent.field_22790, top, bottom, 9 * 2 + 8);
        this.parent = parent;
        this.listWidth = listWidth;
        this.refreshList();
    }

    protected int method_25329() {
        return this.listWidth;
    }

    public int method_25322() {
        return this.listWidth;
    }

    public void refreshList() {
        this.method_25339();
        java.util.List<ModEntry> entries = new java.util.ArrayList<>();
        this.parent.buildModList(entries::add, mod -> new ModEntry((IModInfo)mod, this.parent));
        this.method_25314(entries);
    }

    protected void method_25325(class_332 guiGraphics) {
        this.parent.method_25420(guiGraphics);
    }

    public class ModEntry
    extends class_4280.class_4281<ModEntry> {
        private final IModInfo modInfo;
        private final ModListScreen parent;

        ModEntry(IModInfo info, ModListScreen parent) {
            this.modInfo = info;
            this.parent = parent;
        }

        public class_2561 method_37006() {
            return class_2561.method_43469((String)"narrator.select", (Object[])new Object[]{this.modInfo.getDisplayName()});
        }

        public void method_25343(class_332 guiGraphics, int entryIdx, int top, int left, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean isMouseOver, float partialTick) {
            class_5250 name = class_2561.method_43470((String)ModListWidget.stripControlCodes(this.modInfo.getDisplayName()));
            class_5250 version = class_2561.method_43470((String)ModListWidget.stripControlCodes(MavenVersionStringHelper.artifactVersionToString(this.modInfo.getVersion())));
            VersionChecker.CheckResult vercheck = VersionChecker.getResult((IModInfo)this.modInfo);
            class_327 font = this.parent.getFontRenderer();
            guiGraphics.method_51430(font, class_2477.method_10517().method_30934(class_5348.method_29433((class_5348[])new class_5348[]{font.method_1714((class_5348)name, ModListWidget.this.listWidth)})), left + 3, top + 2, 0xFFFFFF, false);
            class_5481 formattedCharSequence = class_2477.method_10517().method_30934(class_5348.method_29433((class_5348[])new class_5348[]{font.method_1714((class_5348)version, ModListWidget.this.listWidth)}));
            Objects.requireNonNull(font);
            guiGraphics.method_51430(font, formattedCharSequence, left + 3, top + 2 + 9, 0xCCCCCC, false);
            if (vercheck.status().shouldDraw()) {
                RenderSystem.setShaderColor((float)1.0f, (float)1.0f, (float)1.0f, (float)1.0f);
                guiGraphics.method_51448().method_22903();
                guiGraphics.method_25290(VERSION_CHECK_ICONS, ModListWidget.this.method_25342() + ModListWidget.this.field_22742 - 12, top + entryHeight / 4, (float)(vercheck.status().getSheetOffset() * 8), vercheck.status().isAnimated() && (System.currentTimeMillis() / 800L & 1L) == 1L ? 8.0f : 0.0f, 8, 8, 64, 16);
                guiGraphics.method_51448().method_22909();
            }
        }

        public boolean method_25402(double p_mouseClicked_1_, double p_mouseClicked_3_, int p_mouseClicked_5_) {
            this.parent.setSelected(this);
            ModListWidget.this.method_25313(this);
            return false;
        }

        public IModInfo getInfo() {
            return this.modInfo;
        }
            // region forge1211gen net/minecraftforge/client/gui/widget/ModListWidget$ModEntry
        public void render(net.minecraft.class_332 a0, int a1, int a2, int a3, int a4, int a5, int a6, int a7, boolean a8, float a9) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.widget.ModListWidget.ModEntry#render(Lnet/minecraft/class_332;IIIIIIIZF)V");
        }
        // endregion forge1211gen
            // region forge1211gen2 net/minecraftforge/client/gui/widget/ModListWidget$ModEntry
        public net.minecraft.class_2561 getNarration() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.widget.ModListWidget.ModEntry#getNarration()Lnet/minecraft/class_2561;");
        }
        public boolean mouseClicked(double a0, double a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.widget.ModListWidget.ModEntry#mouseClicked(DDI)Z");
        }
        // endregion forge1211gen2
    }
    // region forge1211gen2 net/minecraftforge/client/gui/widget/ModListWidget
    public int getRowWidth() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.widget.ModListWidget#getRowWidth()I");
    }
    // endregion forge1211gen2
}
