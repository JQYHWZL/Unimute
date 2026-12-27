/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.client.gui;

import net.minecraft.class_332;
import net.minecraft.class_4185;
import net.minecraft.class_437;
import net.minecraft.class_442;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraftforge.client.loading.ClientModLoader;
import net.minecraftforge.fml.VersionChecker;
import net.minecraftforge.fml.loading.FMLConfig;

public class TitleScreenModUpdateIndicator
extends class_437 {
    private static final class_2960 VERSION_CHECK_ICONS = class_2960.method_60655("forge", "textures/gui/version_check_icons.png");
    private final class_4185 modButton;
    private VersionChecker.Status showNotification = null;
    private boolean hasCheckedForUpdates = false;

    public TitleScreenModUpdateIndicator(class_4185 modButton) {
        super((class_2561)class_2561.method_43471((String)"forge.menu.updatescreen.title"));
        this.modButton = modButton;
    }

    public void method_25426() {
        if (!this.hasCheckedForUpdates) {
            if (this.modButton != null) {
                this.showNotification = ClientModLoader.checkForUpdates();
            }
            this.hasCheckedForUpdates = true;
        }
    }

    public void method_25394(class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (this.showNotification == null || !this.showNotification.shouldDraw() || !FMLConfig.getBoolConfigValue((FMLConfig.ConfigValue)FMLConfig.ConfigValue.VERSION_CHECK)) {
            return;
        }
        int x = this.modButton.method_46426();
        int y = this.modButton.method_46427();
        int w = this.modButton.method_25368();
        int h = this.modButton.method_25364();
        guiGraphics.method_25290(VERSION_CHECK_ICONS, x + w - (h / 2 + 4), y + (h / 2 - 4), (float)(this.showNotification.getSheetOffset() * 8), this.showNotification.isAnimated() && (System.currentTimeMillis() / 800L & 1L) == 1L ? 8.0f : 0.0f, 8, 8, 64, 16);
    }

    public static TitleScreenModUpdateIndicator init(class_442 guiMainMenu, class_4185 modButton) {
        TitleScreenModUpdateIndicator titleScreenModUpdateIndicator = new TitleScreenModUpdateIndicator(modButton);
        titleScreenModUpdateIndicator.method_25410(net.minecraft.class_310.method_1551(), guiMainMenu.field_22789, guiMainMenu.field_22790);
        titleScreenModUpdateIndicator.method_25426();
        return titleScreenModUpdateIndicator;
    }
    // region forge1211gen net/minecraftforge/client/gui/TitleScreenModUpdateIndicator
    public void render(net.minecraft.class_332 a0, int a1, int a2, float a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.TitleScreenModUpdateIndicator#render(Lnet/minecraft/class_332;IIF)V");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/client/gui/TitleScreenModUpdateIndicator
    public void init() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.gui.TitleScreenModUpdateIndicator#init()V");
    }
    // endregion forge1211gen2
}
