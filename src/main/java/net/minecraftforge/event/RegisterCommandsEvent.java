package net.minecraftforge.event;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_7157;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 RegisterCommandsEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RegisterCommandsEvent extends Event
{
    private final CommandDispatcher<class_2168> dispatcher;
    private final class_2170.class_5364 environment;
    private final class_7157 context;

    public RegisterCommandsEvent(CommandDispatcher<class_2168> dispatcher, class_2170.class_5364 environment, class_7157 context)
    {
        this.dispatcher = dispatcher;
        this.environment = environment;
        this.context = context;
    }

    public CommandDispatcher<class_2168> getDispatcher()
    {
        return dispatcher;
    }

    public class_2170.class_5364 getCommandSelection()
    {
        return environment;
    }

    public class_7157 getBuildContext()
    {
        return context;
    }
}
