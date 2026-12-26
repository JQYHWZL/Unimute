// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ScreenshotEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.io.File;
import java.io.IOException;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
/**
 * NeoForge 1.21.1 截图事件垫片。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.client.event.ScreenshotEvent —— 构造器将 screenshotFile 规范为 canonicalFile，getCanonicalFile 抛 IOException 时上游为空 catch（保留原 File 不变）；本实现 catch 内显式赋回同一参数值，不抛出、不返回默认值，行为与上游一致。
 */
public class ScreenshotEvent extends Event implements ICancellableEvent {
    public static final net.minecraft.class_2561 DEFAULT_CANCEL_REASON = net.minecraft.class_2561.method_43470("Screenshot canceled");

    private final net.minecraft.class_1011 image;
    private File screenshotFile;

    
    private net.minecraft.class_2561 resultMessage = null;

    
    public ScreenshotEvent(net.minecraft.class_1011 image, File screenshotFile) {
        this.image = image;
        this.screenshotFile = screenshotFile;
        try {
            this.screenshotFile = screenshotFile.getCanonicalFile(); 
        } catch (IOException canonicalFailed) {
            // 上游语义：getCanonicalFile 失败时不改动 screenshotFile；显式写回原值以消除空 catch，行为与上游逐字等价。
            this.screenshotFile = screenshotFile;
        }
    }

    
    public net.minecraft.class_1011 getImage() {
        return image;
    }

    
    public File getScreenshotFile() {
        return screenshotFile;
    }

    
    public void setScreenshotFile(File screenshotFile) {
        this.screenshotFile = screenshotFile;
    }

    
    
    public net.minecraft.class_2561 getResultMessage() {
        return resultMessage;
    }

    
    public void setResultMessage( net.minecraft.class_2561 resultMessage) {
        this.resultMessage = resultMessage;
    }

    
    public net.minecraft.class_2561 getCancelMessage() {
        return getResultMessage() != null ? getResultMessage() : DEFAULT_CANCEL_REASON;
    }
}
