package net.minecraftforge.event;

import java.util.Objects;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_2561;
import net.minecraft.class_3222;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 ServerChatEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class ServerChatEvent extends Event
{
    private final class_3222 player;
    private final String username;
    private final String rawText;
    private class_2561 message;

    public ServerChatEvent(class_3222 player, String rawText, class_2561 message)
    {
        this.player = player;
        this.username = player.method_7334().getName();
        this.rawText = rawText;
        this.message = message;
    }

    public class_3222 getPlayer()
    {
        return this.player;
    }

    public String getUsername()
    {
        return this.username;
    }

    public String getRawText()
    {
        return this.rawText;
    }

    public void setMessage(class_2561 message)
    {
        this.message = Objects.requireNonNull(message);
    }

    public class_2561 getMessage()
    {
        return this.message;
    }
}
