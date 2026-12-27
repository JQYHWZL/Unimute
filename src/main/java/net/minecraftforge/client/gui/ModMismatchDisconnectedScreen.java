package net.minecraftforge.client.gui;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.class_156;
import net.minecraft.class_2561;
import net.minecraft.class_289;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_364;
import net.minecraft.class_4185;
import net.minecraft.class_437;
import net.minecraft.class_5481;
import net.minecraft.class_5489;
import net.minecraftforge.client.gui.widget.ExtendedButton;
import net.minecraftforge.client.gui.widget.ScrollPanel;
import net.minecraftforge.common.ForgeI18n;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.ConnectionData;

/**
 * 模组/通道不匹配断线界面（对标 Forge 1.20.1-47.4.28 的
 * {@code net.minecraftforge.client.gui.ModMismatchDisconnectedScreen}）。
 *
 * <p>按 1.20.1 的原版 GUI 原语实现：上方标题与原因（{@link class_5489} 自动折行），中间是
 * 不匹配明细滚动面板，底部三个按钮（打开最新日志、打开 mods 目录、返回标题）。
 */
public class ModMismatchDisconnectedScreen
extends class_437 {
    private final class_437 parent;
    private final class_2561 reason;
    private final Path modsDir;
    private final Path logFile;
    private final List<String> detailLines = new ArrayList<>();
    private final int listHeight;
    private class_5489 message = class_5489.field_26528;
    private int textHeight;

    public ModMismatchDisconnectedScreen(class_437 parentScreen, class_2561 title, class_2561 reason,
            ConnectionData.ModMismatchData modMismatchData) {
        super(title);
        this.parent = parentScreen;
        this.reason = reason;
        this.modsDir = FMLPaths.MODSDIR.get();
        this.logFile = FMLPaths.GAMEDIR.get().resolve(Paths.get("logs", "latest.log"));
        boolean hasMismatch = modMismatchData != null && modMismatchData.containsMismatches();
        this.listHeight = hasMismatch ? 140 : 0;
        if (modMismatchData != null && modMismatchData.mismatchedModData() != null) {
            for (Map.Entry<class_2960, String> entry : modMismatchData.mismatchedModData().entrySet()) {
                this.detailLines.add(entry.getKey().method_12836() + " " + entry.getValue());
            }
        }
    }

    @Override
    protected void method_25426() {
        this.message = class_5489.method_30890((class_327) this.field_22793, (net.minecraft.class_5348) this.reason,
                (int) (this.field_22789 - 50));
        this.textHeight = this.message.method_30887() * 9;
        int listLeft = Math.max(8, this.field_22789 / 2 - 220);
        int listWidth = Math.min(440, this.field_22789 - 16);
        int upperButtonHeight = Math.min((this.field_22790 + this.listHeight + this.textHeight) / 2 + 10,
                this.field_22790 - 50);
        int lowerButtonHeight = Math.min((this.field_22790 + this.listHeight + this.textHeight) / 2 + 35,
                this.field_22790 - 25);
        if (this.listHeight > 0) {
            this.method_37063(new MismatchInfoPanel(this.field_22787, listWidth, this.listHeight,
                    (this.field_22790 - this.listHeight) / 2, listLeft));
        }
        int buttonWidth = Math.min(210, this.field_22789 / 2 - 20);
        this.method_37063(new ExtendedButton(Math.max(this.field_22789 / 4 - buttonWidth / 2, listLeft),
                upperButtonHeight, buttonWidth, 20,
                class_2561.method_43470(ForgeI18n.parseMessage("fml.button.open.file", this.logFile.getFileName())),
                button -> class_156.method_668().method_672(this.logFile.toFile())));
        this.method_37063(new ExtendedButton(
                Math.min(this.field_22789 * 3 / 4 - buttonWidth / 2, listLeft + listWidth - buttonWidth),
                upperButtonHeight, buttonWidth, 20,
                class_2561.method_43470(ForgeI18n.parseMessage("fml.button.open.mods.folder", new Object[0])),
                button -> class_156.method_668().method_672(this.modsDir.toFile())));
        this.method_37063(new ExtendedButton((this.field_22789 - buttonWidth) / 2, lowerButtonHeight, buttonWidth, 20,
                class_2561.method_43471("gui.toMenu"),
                button -> this.field_22787.method_1507(this.parent)));
    }

    @Override
    public void method_25394(class_332 guiGraphics, int mouseX, int mouseY, float partialTicks) {
        this.method_25420(guiGraphics);
        int textYOffset = this.listHeight > 0 ? 18 : 0;
        guiGraphics.method_27534(this.field_22793, this.field_22785, this.field_22789 / 2,
                (this.field_22790 - this.listHeight - this.textHeight) / 2 - textYOffset - 18, 0xAAAAAA);
        this.message.method_30888(guiGraphics, this.field_22789 / 2,
                (this.field_22790 - this.listHeight - this.textHeight) / 2 - textYOffset);
        super.method_25394(guiGraphics, mouseX, mouseY, partialTicks);
    }

    class MismatchInfoPanel
    extends ScrollPanel {
        MismatchInfoPanel(class_310 client, int width, int height, int top, int left) {
            super(client, width, height, top, left);
        }

        @Override
        protected int getContentHeight() {
            int height = ModMismatchDisconnectedScreen.this.detailLines.size() * 12 + 8;
            int visible = this.bottom - this.top - 4;
            return Math.max(height, visible);
        }

        @Override
        protected void drawPanel(class_332 guiGraphics, int entryRight, int relativeY, class_289 tess,
                int mouseX, int mouseY) {
            int y = relativeY;
            for (String line : ModMismatchDisconnectedScreen.this.detailLines) {
                class_5481 text = class_2561.method_43470(line).method_30937();
                guiGraphics.method_51430(ModMismatchDisconnectedScreen.this.field_22793, text,
                        this.left + this.border + 4, y, 0xFFFFFF, false);
                y += 12;
            }
        }
    }
}
