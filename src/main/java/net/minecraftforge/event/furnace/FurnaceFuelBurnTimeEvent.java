package net.minecraftforge.event.furnace;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_1799;
import net.minecraft.class_3956;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 FurnaceFuelBurnTimeEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class FurnaceFuelBurnTimeEvent extends Event
{
    private final class_1799 itemStack;
    private final class_3956<?> recipeType;
    private int burnTime;

    public FurnaceFuelBurnTimeEvent(class_1799 itemStack, int burnTime, class_3956<?> recipeType)
    {
        this.itemStack = itemStack;
        this.burnTime = burnTime;
        this.recipeType = recipeType;
    }

    public class_1799 getItemStack()
    {
        return itemStack;
    }

    public class_3956<?> getRecipeType()
    {
        return recipeType;
    }

    public void setBurnTime(int burnTime)
    {
        if (burnTime >= 0)
        {
            this.burnTime = burnTime;
            setCanceled(true);
        }
    }

    public int getBurnTime()
    {
        return burnTime;
    }
}
