package net.minecraftforge.event.village;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_1419;
import net.minecraft.class_1657;
import net.minecraft.class_1937;
import net.minecraft.class_243;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 VillageSiegeEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class VillageSiegeEvent extends Event
{
    private final class_1419 siege;
    private final class_1937 level;
    private final class_1657 player;
    private final class_243 attemptedSpawnPos;

    public VillageSiegeEvent(class_1419 siege, class_1937 level, class_1657 player, class_243 attemptedSpawnPos)
    {
       this.siege = siege;
       this.level = level;
       this.player = player;
       this.attemptedSpawnPos = attemptedSpawnPos;
    }

    public class_1419 getSiege()
    {
        return siege;
    }

    public class_1937 getLevel()
    {
        return level;
    }

    public class_1657 getPlayer()
    {
        return player;
    }

    public class_243 getAttemptedSpawnPos()
    {
        return attemptedSpawnPos;
    }
}
