package net.minecraftforge.client.event;

import java.io.File;
import net.minecraft.class_1011;
import net.minecraft.class_2561;
import net.minecraft.class_5250;
import net.minecraftforge.eventbus.api.Event;

/**
 * 截图保存前后的可拦截点（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.event.ScreenshotEvent}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…ScreenshotEvent'} 逐条对照。成员面：{@code DEFAULT_CANCEL_REASON}、
 * 三个私有字段（{@code image} / {@code screenshotFile} / {@code resultMessage}）、构造器与五个访问器。
 *
 * <p><b>类型为什么写成 {@code class_1011}</b>：上游签名里是
 * {@code com.mojang.blaze3d.platform.NativeImage}，那是 <b>mojmap 名</b>；宿主运行在
 * <b>intermediary</b> 命名空间，映射表把它混淆成 {@code net/minecraft/class_1011}
 * （{@code grep -P "^c\tcom/mojang/blaze3d/platform/NativeImage\t" libs/maps/mojmap-intermediary-a577a487.tiny}
 * 一行可查；{@code official-mojmap-intermediary} 里对应的是 {@code ehk}）。
 * <b>垫片一律按运行期命名空间写</b>，写 mojmap 名在宿主里就是 {@code 找不到符号}——
 * 这条经验来自一次错误的「索引少收」结论，见 {@code handoffs/l3-index-blaze3d-gap.md}。
 *
 * <p><b>上游语义与实现范围</b>：<b>全部实现</b>，没有抛异常的成员。
 * <ul>
 *   <li>{@code DEFAULT_CANCEL_REASON} 照字节码：{@code Component.literal("Screenshot canceled")}
 *       （{@code class_2561.method_43470(java.lang.String)}，返回类型就是 {@code class_5250}）。</li>
 *   <li>模组的典型用法是改文件名或改一行提示，所以 {@code screenshotFile} 与 {@code resultMessage}
 *       必须可写（上游就是 {@code setScreenshotFile}/{@code setResultMessage}），{@code image} 只读。</li>
 *   <li>取消这个事件时 {@link #getCancelMessage()} 给出给玩家看的那句话，取自 {@code DEFAULT_CANCEL_REASON}。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ScreenshotEvent extends Event {

    public static final class_2561 DEFAULT_CANCEL_REASON = class_2561.method_43470("Screenshot canceled");

    private final class_1011 image;

    private File screenshotFile;

    private class_2561 resultMessage;

    public ScreenshotEvent(class_1011 image, File screenshotFile) {
        this.image = image;
        this.screenshotFile = screenshotFile;
        this.resultMessage = null;
    }

    public class_1011 getImage() {
        return image;
    }

    public File getScreenshotFile() {
        return screenshotFile;
    }

    public void setScreenshotFile(File screenshotFile) {
        this.screenshotFile = screenshotFile;
    }

    public class_2561 getResultMessage() {
        return resultMessage;
    }

    public void setResultMessage(class_2561 resultMessage) {
        this.resultMessage = resultMessage;
    }

    public class_2561 getCancelMessage() {
        return DEFAULT_CANCEL_REASON;
    }
}
